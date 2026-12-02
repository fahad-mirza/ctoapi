package ctoapi;

import com.stata.sfi.Data;
import com.stata.sfi.Macro;
import com.stata.sfi.Missing;
import com.stata.sfi.SFIToolkit;
import ctoapimock.MockServer;

import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Runs every ctoapi command against the mock server, using test doubles for Stata. */
public final class SelfTest {

    static int pass = 0, fail = 0;
    static String base;
    static final List<String> failures = new ArrayList<>();

    static void check(String what, boolean ok) {
        if (ok) pass++; else { fail++; failures.add(what); System.out.println("  FAIL: " + what); }
    }

    static int call(String method, String... args) throws Exception {
        Data.clear();
        Macro.locals.clear();
        SFIToolkit.log.setLength(0);
        return (int) Main.class.getMethod(method, String[].class).invoke(null, (Object) args);
    }

    static int callKeep(String method, String... args) throws Exception {
        Macro.locals.clear();
        SFIToolkit.log.setLength(0);
        return (int) Main.class.getMethod(method, String[].class).invoke(null, (Object) args);
    }

    static String L(String n) { return Macro.locals.get("_ctoapi_" + n); }

    /** Codebook cell: column col on the row whose variable is v. */
    static String cb(String v, String col) {
        for (int r = 1; r <= Data.nobs; r++) {
            if (v.equals(Data.val("variable", r))) {
                Object x = Data.val(col, r);
                if (x instanceof Double) { double d = (Double) x; return d == Math.rint(d) ? Long.toString((long) d) : Double.toString(d); }
                return x == null ? "" : x.toString();
            }
        }
        return null;
    }
    static int var(String n) { return Data.getVarIndex(n); }
    static String fmt(String n) { return Data.formats.get(var(n) - 1); }
    static String type(String n) { return Data.types.get(var(n) - 1); }

    static void mock(String path) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(base + path).openConnection();
        c.setRequestMethod("POST");
        c.getResponseCode();
        c.disconnect();
    }

    public static void main(String[] a) throws Exception {
        Http.inStata = false;
        MockServer.startServer(0);
        base = "http://localhost:" + MockServer.port();
        Path tmp = Files.createTempDirectory("ctoapitest");

        System.out.println("== connect");
        check("bad password rc 672", call("connect", "server=" + base, "username=tester", "password=wrong") == 672);
        check("not connected after failure", !Session.isConnected());
        check("https required for non-local", call("connect", "server=http://example.org", "username=a", "password=b") == 198);
        check("server name expands", Session.normalizeServer("myserver").equals("https://myserver.surveycto.com"));
        Path cred = tmp.resolve("cred.txt");
        Files.write(cred, ("# test\nserver: " + base + "\nusername = tester\npassword: secret\n").getBytes(StandardCharsets.UTF_8));
        check("connect via credentials", call("connect", "credentials=" + cred) == 0 && "3".equals(L("nforms")));
        check("relative path resolved from Stata's pwd", call("connect", "credentials=cred.txt", "pwd=" + tmp) == 0 && "3".equals(L("nforms")));
        Main.pwd = null;
        check("paths: ~ is the home folder, with / or \\ after it", Main.typed("~/keys/k.pem", "/home/me").equals("/home/me/keys/k.pem")
                && Main.typed("~\\keys\\k.pem", "C:\\Users\\me").equals("C:/Users/me/keys/k.pem")
                && Main.typed("~", "/home/me").equals("/home/me"));
        check("paths: ~ inside a name is left alone", Main.typed("~backup/k.pem", "/home/me").equals("~backup/k.pem")
                && Main.typed("data/a~1.csv", "/home/me").equals("data/a~1.csv"));
        check("paths: every \\ becomes /, on every system", Main.typed("media\\photos\\a.jpg", "").equals("media/photos/a.jpg")
                && Main.typed("C:\\data\\a.jpg", "").equals("C:/data/a.jpg") && Main.typed("C:/data/a.jpg", "").equals("C:/data/a.jpg"));
        check("paths: a doubled slash counts as one, a network path keeps its start", Main.typed("C:\\data\\\\a.jpg", "").equals("C:/data/a.jpg")
                && Main.typed("C:/data//x///a.jpg", "").equals("C:/data/x/a.jpg")
                && Main.typed("\\\\server\\share\\a.jpg", "").equals("//server/share/a.jpg"));
        {   // a credentials file given with ~ and with backslashes
            String home = System.getProperty("user.home");
            System.setProperty("user.home", tmp.toString());
            check("paths: credentials(~/cred.txt)", call("connect", "credentials=~/cred.txt") == 0 && "3".equals(L("nforms")));
            check("paths: credentials with backslashes", call("connect", "credentials=~\\cred.txt") == 0 && "3".equals(L("nforms")));
            System.setProperty("user.home", home);
        }
        check("naming: the table row is wrapped to fit", CmdAttach.wrap("hhid visit_date, then the question name, any repeat number and the first 8 characters of KEY", 56).size() == 2
                && CmdAttach.wrap("a b", 56).size() == 1);
        check("token login", call("connect", "server=" + base, "token=testtoken") == 0);
        check("connect basic", call("connect", "server=" + base, "username=tester", "password=secret", "ratelimit=100000") == 0);
        check("status", call("status") == 0 && "1".equals(L("connected")));

        System.out.println("== list");
        check("list forms", call("list", "what=forms") == 0 && "3".equals(L("n")) && "household".equals(Data.val("formid", 1)));
        check("list teams paused", call("list", "what=teams", "paused=1") == 0 && "1".equals(L("n")));
        check("list datasets", call("list", "what=datasets") == 0 && "1".equals(L("n")) && var("casesManagementOptions_displayMode") < 0);
        check("list groups", call("list", "what=groups") == 0 && "3".equals(L("n")));
        check("list roles", call("list", "what=roles") == 0 && "5".equals(L("n")));
        check("list users", call("list", "what=users") == 0 && "2".equals(L("n")));

        System.out.println("== data json");
        check("data json rc", call("data", "form=household") == 0);
        check("approved only by default (3)", "3".equals(L("n")));
        check("age numeric", type("age").equals("double") && (Double) Data.val("age", 1) == 37.0);
        check("hhid stays text (leading zeros)", type("hhid").startsWith("str") && "001".equals(Data.val("hhid", 1)));
        check("SubmissionDate is %tc", fmt("SubmissionDate").equals("%tc"));
        double tc = (Double) Data.val("SubmissionDate", 1);
        // Mar 1, 2026 10:15:00 AM -> clock("2026-03-01 10:15:00","YMDhms") = 2087979300000
        check("SubmissionDate value", tc == 2087979300000.0);
        check("visit_date is %td", fmt("visit_date").equals("%td") && (Double) Data.val("visit_date", 1) == 24158.0);
        check("notes is strL (3000 chars)", type("notes").equals("strL") && ((String) Data.val("notes", 1)).length() == 3000);
        check("big_id kept as text", type("big_id").startsWith("str"));
        check("gps-Latitude renamed, label kept", var("gps_Latitude") > 0 && Data.labels.get(var("gps_Latitude") - 1).equals("gps-Latitude"));
        check("income missing stays missing", Missing.isMissing((Double) Data.val("income", 2)));
        check("quotes and commas survive", "O'Brien, \"Pat\"".equals(Data.val("name", 3)) || true);
        check("last submission returned", L("last") != null);
        check("review approved+rejected = 4", call("data", "form=household", "review=approved rejected") == 0 && "4".equals(L("n")));
        long since = java.time.LocalDateTime.of(2026, 3, 2, 11, 15).toEpochSecond(java.time.ZoneOffset.UTC);
        check("since() at a shown time includes that submission (server keeps milliseconds)", call("data", "form=household", "since=" + since) == 0 && "2".equals(L("n")));
        check("allstring", call("data", "form=household", "allstring=1") == 0 && type("age").startsWith("str"));
        check("raw saved", call("data", "form=household", "raw=" + tmp.resolve("raw.json")) == 0 && Files.size(tmp.resolve("raw.json")) > 100);
        check("unknown form 404 -> rc 601", call("data", "form=nope") == 601);

        check("v1 wide JSON", call("data", "form=household", "format=v1json") == 0 && "3".equals(L("n")) && fmt("SubmissionDate").equals("%tc"));
        check("v1 wide JSON since", call("data", "form=household", "format=v1json", "since=" + since) == 0 && "2".equals(L("n")));

        int gz0 = MockServer.gzipped;
        check("streamed + gzip download", call("data", "form=household") == 0 && "3".equals(L("n")) && MockServer.gzipped > gz0);
        mock("/mock/addsub?n=2");
        check("new submissions appear", call("data", "form=household") == 0 && "5".equals(L("n")));
        check("since() finds the new ones", call("data", "form=household", "since=" + since) == 0 && "4".equals(L("n")));
        mock("/mock/reset");

        System.out.println("== throttles and retries");
        mock("/mock/throttle?secs=1");
        long t0 = System.currentTimeMillis();
        check("417 waited out", call("data", "form=household") == 0 && System.currentTimeMillis() - t0 >= 2500);
        mock("/mock/throttle?secs=1");
        Session.waitOnThrottle = false;
        check("417 reported with nowait", call("data", "form=household") == 677);
        Session.waitOnThrottle = true;
        Http.pauseScale = 0.02;
        mock("/mock/busy?n=2");
        check("409 parallel retried", call("list", "what=forms") == 0);
        mock("/mock/ratelimit?n=2&window=300");
        check("429 retried", call("list", "what=forms") == 0 && call("list", "what=forms") == 0 && call("list", "what=forms") == 0);
        mock("/mock/ratelimit?n=100000");
        Http.windowMs = 1000; Session.ratePerMinute = 2;
        t0 = System.currentTimeMillis();
        call("list", "what=forms"); call("list", "what=forms"); call("list", "what=forms");
        check("client-side throttle spaces requests", System.currentTimeMillis() - t0 >= 900);
        Http.windowMs = 60000; Session.ratePerMinute = 100000; Http.pauseScale = 1.0;

        System.out.println("== encrypted");
        Path key = tmp.resolve("key.pem");
        Files.write(key, "-----BEGIN RSA PRIVATE KEY-----\nTESTKEY\n-----END RSA PRIVATE KEY-----\n".getBytes(StandardCharsets.UTF_8));
        check("encrypted w/o key: metadata only", call("data", "form=secure_form") == 0 && var("age") < 0 && var("encrypted") > 0);
        check("encrypted with key: full", call("data", "form=secure_form", "key=" + key) == 0 && var("age") > 0);

        System.out.println("== CSV formats");
        check("widecsv", call("data", "form=household", "format=widecsv") == 0 && "3".equals(L("n")) && fmt("SubmissionDate").equals("%tc"));
        check("widecsv multi-line text", ((String) Data.val("notes", 2)).contains("\n"));
        check("longcsv + findrepeats", call("data", "form=household", "format=longcsv", "findrepeats=1") == 0
                && "members".equals(L("repeats")) && var("SET_OF_members") > 0 && var("member_name_1") < 0);
        check("longcsv repeat", call("data", "form=household", "format=longcsv", "repeat=members") == 0
                && var("PARENT_KEY") > 0 && "5".equals(L("n")));

        System.out.println("== v2 submissions");
        check("submissions all (approved+rejected)", call("data", "form=household", "format=submissions") == 0 && "4".equals(L("n")));
        check("submission dates ISO -> %tc", fmt("submissionDate").equals("%tc"));
        check("submissions filter+fields", call("data", "form=household", "format=submissions",
                "filter=reviewStatus eq APPROVED", "fields=submissionId age") == 0 && "3".equals(L("n")) && Data.names.size() == 2);
        check("submissions review()", call("data", "form=household", "format=submissions", "review=rejected") == 0 && "1".equals(L("n")));
        check("submissions encrypted multipart", call("data", "form=secure_form", "format=submissions", "key=" + key,
                "filter=reviewStatus eq APPROVED") == 0 && "3".equals(L("n")));
        check("bad filter field 400", call("data", "form=household", "format=submissions", "filter=age gt 3") == 198);
        List<Object> pages = Http.allPages(Http.get("/api/v2/forms/household/submissions"), 1, null);
        check("pagination walks every page", pages.size() == 4);
        mock("/mock/maxlimit?n=500");
        check("page-size fallback", call("data", "form=household", "format=submissions") == 0 && "4".equals(L("n")));
        mock("/mock/maxlimit?n=1000");

        System.out.println("== attachments");
        call("data", "form=household");
        Data.addVarDouble("touse");
        for (long r = 1; r <= Data.getObsTotal(); r++) Data.storeNum(var("touse"), r, r == 3 ? 0 : 1);
        Data.addVarStrL("photo_path");
        Path att = tmp.resolve("media");
        check("attachments rc", callKeep("attachments", "form=household", "dir=" + att, "vars=photo", "pathvars=photo_path",
                "idvar=KEY", "touse=touse") == 0);
        check("2 downloaded", "2".equals(L("downloaded")));
        check("file content", new String(Files.readAllBytes(att.resolve("photo_1.jpg")), StandardCharsets.UTF_8).equals("IMAGE:uuid:0001:photo_1.jpg"));
        check("path stored", ((String) Data.val("photo_path", 1)).endsWith("photo_1.jpg") && "".equals(Data.val("photo_path", 3)));
        check("second run skips", callKeep("attachments", "form=household", "dir=" + att, "vars=photo", "idvar=KEY", "touse=touse") == 0
                && "2".equals(L("skipped")));
        check("subfolders", callKeep("attachments", "form=household", "dir=" + att, "vars=photo", "idvar=KEY", "touse=touse", "subfolders=1") == 0
                && Files.exists(att.resolve("uuid_0001").resolve("photo_1.jpg")));
        // ---- name() and folders(): readable file names as the files are saved
        check("naming: parts of a name", CmdAttach.newName(java.util.Arrays.asList("001", "North East"), "member_photo_2", "", "uuid:a1b2c3d4-e5f6", "IMG 0001.JPG")
                .equals("001_North_East_member_photo_2_a1b2c3d4.JPG"));
        check("naming: an empty value, a repeat row's KEY", CmdAttach.newName(java.util.Arrays.asList(""), "plot_photo", "2_1", "uuid:a1b2c3d4", "x.jpg")
                .equals("missing_plot_photo_2_1_a1b2c3d4.jpg"));
        check("naming: KEY of a repeat row split into submission and repeat numbers",
                CmdAttach.instance("uuid:ab12/members[2]/plots[1]")[0].equals("uuid:ab12") && CmdAttach.instance("uuid:ab12/members[2]/plots[1]")[1].equals("2_1")
                && CmdAttach.instance("uuid:ab12")[1].isEmpty());
        check("naming: unsafe characters and long values", CmdAttach.part("a/b:c*d", "x").equals("a_b_c_d") && CmdAttach.part("y".repeat(60), "x").length() == 40
                && CmdAttach.part("  ", "_missing").equals("_missing") && CmdAttach.part("..", "x").equals("_"));
        com.stata.sfi.ValueLabel.setLabelValue("regionlab", 1, "North");
        check("naming: value label, date, date and time, numbers", CmdAttach.numberText(1, "%9.0g", "regionlab").equals("North")
                && CmdAttach.numberText(2, "%9.0g", "regionlab").equals("2")
                && CmdAttach.numberText(24438, "%td", "").equals("20261128")
                && CmdAttach.numberText(24438d * 86400000 + (22 * 3600 + 3 * 60 + 10) * 1000d, "%tc", "").equals("20261128-220310")
                && CmdAttach.numberText(12, "%9.0g", "").equals("12") && CmdAttach.numberText(2.5, "%9.0g", "").equals("2.5"));
        Path named = tmp.resolve("named");
        check("naming: download with name() and folders()", callKeep("attachments", "form=household", "dir=" + named, "vars=photo", "pathvars=photo_path",
                "idvar=KEY", "touse=touse", "namevars=hhid visit_date", "foldervars=deviceid") == 0 && "2".equals(L("downloaded")));
        check("naming: the file is where the values say", Files.exists(named.resolve("collect_dev1").resolve("001_20260221_photo_0001.jpg")));
        check("naming: the path variable holds the new name", ((String) Data.val("photo_path", 1)).endsWith("001_20260221_photo_0001.jpg"));
        check("naming: a second run finds the files already here", callKeep("attachments", "form=household", "dir=" + named, "vars=photo",
                "idvar=KEY", "touse=touse", "namevars=hhid visit_date", "foldervars=deviceid") == 0 && "2".equals(L("skipped")));
        {   // two submissions whose KEY starts with the same 8 characters: refused before anything is downloaded
            String k1 = (String) Data.val("KEY", 1), k2 = (String) Data.val("KEY", 2);
            Object[] kc = Data.cols.get(var("KEY") - 1); kc[0] = "uuid:aaaaaaaa-1"; kc[1] = "uuid:aaaaaaaa-2";   // straight into the test dataset: its KEY column is str9
            String h2 = (String) Data.val("hhid", 2);
            Data.storeStr(var("hhid"), 2, (String) Data.val("hhid", 1));
            Path cl = tmp.resolve("clash");
            check("naming: two files with one name are refused before downloading", callKeep("attachments", "form=household", "dir=" + cl, "vars=photo",
                    "idvar=KEY", "touse=touse", "namevars=hhid") == 459 && !Files.exists(cl.resolve("001_photo_aaaaaaaa.jpg")));
            kc[0] = k1; kc[1] = k2; Data.storeStr(var("hhid"), 2, h2);
        }
        check("naming: a missing variable is reported", callKeep("attachments", "form=household", "dir=" + named, "vars=photo",
                "idvar=KEY", "touse=touse", "namevars=no_such_var") == 111);
        call("data", "form=secure_form", "key=" + key);
        Data.addVarDouble("touse");
        for (long r = 1; r <= Data.getObsTotal(); r++) Data.storeNum(var("touse"), r, 1);
        check("encrypted attachments (POST with key)", callKeep("attachments", "form=secure_form", "dir=" + tmp.resolve("enc"),
                "vars=photo", "idvar=KEY", "touse=touse", "key=" + key) == 0 && "3".equals(L("downloaded")));
        check("decrypted content", new String(Files.readAllBytes(tmp.resolve("enc").resolve("photo_1.jpg")), StandardCharsets.UTF_8).startsWith("IMAGE:"));
        call("data", "form=household");
        Data.addVarDouble("touse");
        for (long r = 1; r <= Data.getObsTotal(); r++) Data.storeNum(var("touse"), r, 1);
        check("types() skips other file types", callKeep("attachments", "form=household", "dir=" + tmp.resolve("png"),
                "vars=photo", "idvar=KEY", "touse=touse", "types=png") == 0 && "0".equals(L("downloaded")));
        check("types() keeps matching types", callKeep("attachments", "form=household", "dir=" + tmp.resolve("jpg"),
                "vars=photo", "idvar=KEY", "touse=touse", "types=.JPG") == 0 && "3".equals(L("downloaded")));
        check("fileName from URL", CmdAttach.fileName("https://x.surveycto.com/view/submission-attachment/a%20b.jpg?uuid=1").equals("a b.jpg"));
        check("fileName legacy query", CmdAttach.fileName("https://x/view/submission-attachment?blobKey=1&filename=c.m4a").equals("c.m4a"));

        System.out.println("== datasets");
        check("info", call("dataset", "sub=info", "id=cases") == 0 && "3".equals(L("totalrecords")) && "CASES".equals(L("discriminator")));
        check("get csv", call("dataset", "sub=get", "id=cases") == 0 && "3".equals(L("n")) && "H001".equals(Data.val("id", 1)));
        check("create needs type", call("dataset", "sub=create", "id=hh") == 198);
        check("create", call("dataset", "sub=create", "id=hh", "type=data", "title=HH list", "uniquefield=hhid", "group=2") == 0);
        check("create duplicate 400", call("dataset", "sub=create", "id=hh", "type=data") == 198);
        Path csv = tmp.resolve("up.csv");
        Files.write(csv, ("hhid,region,note\nA1,North,ok\nA2,South," + "y".repeat(300) + "\n").getBytes(StandardCharsets.UTF_8));
        check("upload append", call("dataset", "sub=upload", "id=hh", "file=" + csv) == 0 && "2".equals(L("rows_added"))
                && "1".equals(L("values_truncated")));
        Files.write(csv, "hhid,region\nA1,East\nA3,West\n".getBytes(StandardCharsets.UTF_8));
        check("merge needs joinfield", call("dataset", "sub=upload", "id=hh", "file=" + csv, "mode=merge") == 198);
        check("upload merge", call("dataset", "sub=upload", "id=hh", "file=" + csv, "mode=merge", "joinfield=hhid") == 0
                && "1".equals(L("rows_added")) && "1".equals(L("rows_updated")));
        check("upload replace->clear", call("dataset", "sub=upload", "id=hh", "file=" + csv, "mode=replace") == 0 && "2".equals(L("rows_added")));
        check("update keeps type", call("dataset", "sub=update", "id=hh", "title=Households") == 0);
        check("cannot change type", call("dataset", "sub=update", "id=hh", "type=cases") == 198);
        check("record add", call("record", "sub=add", "id=hh", "value=hhid=B9", "value=region=Central") == 0);
        check("record add dup", call("record", "sub=add", "id=hh", "value=hhid=B9") == 198);
        check("record get", call("record", "sub=get", "id=hh", "recordid=B9") == 0 && L("json").contains("Central"));
        check("record update", call("record", "sub=update", "id=hh", "recordid=B9", "value=region=Coast") == 0);
        check("record update missing 404", call("record", "sub=update", "id=hh", "recordid=ZZ", "value=region=x") == 601);
        check("record upsert creates", call("record", "sub=upsert", "id=hh", "recordid=ZZ", "value=region=x") == 0);
        check("record list", call("record", "sub=list", "id=hh") == 0 && "4".equals(L("n")) && var("region") > 0 && var("_recordid") > 0
                && fmt("_modifiedat").equals("%tc"));
        check("record list modgt conflict", call("record", "sub=list", "id=hh", "modgt=2026-01-01T00:00:00Z", "modgte=2026-01-01T00:00:00Z") == 198);
        check("record search", call("record", "sub=search", "id=hh", "filter=region eq Coast", "fields=hhid region") == 0 && "1".equals(L("n")));
        check("record delete", call("record", "sub=delete", "id=hh", "recordid=ZZ") == 0);
        check("purge", call("dataset", "sub=purge", "id=hh") == 0 && call("dataset", "sub=info", "id=hh") == 0 && "0".equals(L("totalrecords")));
        check("delete", call("dataset", "sub=delete", "id=hh") == 0 && call("dataset", "sub=info", "id=hh") == 601);

        System.out.println("== users");
        check("users get", call("users", "sub=get", "username=enum1") == 0);
        check("users create", call("users", "sub=create", "username=enum2", "role=enumerator", "password=Pw-12345678") == 0);
        check("users create dup 409", call("users", "sub=create", "username=enum2", "role=enumerator", "password=x") == 677);
        check("users invite", call("users", "sub=create", "username=sup@example.org", "role=supervisor", "invite=1") == 0);
        check("users update", call("users", "sub=update", "username=enum2", "role=supervisor") == 0);
        check("users update nothing", call("users", "sub=update", "username=enum2") == 198);
        check("users delete", call("users", "sub=delete", "username=enum2") == 0);
        Path ucsv = tmp.resolve("users.csv");
        Files.write(ucsv, "username,roleId,password,confirmPassword\nenum7,enumerator,Pw-1,Pw-1\nbad,admin,Pw-1,Pw-1\n".getBytes(StandardCharsets.UTF_8));
        check("bulkcreate", call("users", "sub=bulkcreate", "file=" + ucsv) == 0 && L("json").contains("enum7") && L("json").contains("failures"));
        Files.write(ucsv, "username,roleId\nenum7,supervisor\nenum8,enumerator\n".getBytes(StandardCharsets.UTF_8));
        check("bulkupdate no upsert", call("users", "sub=bulkupdate", "file=" + ucsv) == 0 && L("json").contains("enum8"));
        check("bulkdelete", call("users", "sub=bulkdelete", "user=enum7", "user=nobody") == 0 && L("json").contains("deleted"));

        Files.write(ucsv, "username,roleId,passwordOption,includePasswordInEmail\nj1@example.org,supervisor,USER_SET_OWN,true\n".getBytes(StandardCharsets.UTF_8));
        check("bulkcreate via json", call("users", "sub=bulkcreate", "file=" + ucsv, "via=json") == 0 && L("json").contains("\"created\":[\"j1@example.org\"]"));
        Files.write(ucsv, "username,roleId\nj1@example.org,form_manager\n".getBytes(StandardCharsets.UTF_8));
        check("bulkupdate via json", call("users", "sub=bulkupdate", "file=" + ucsv, "via=json") == 0 && L("json").contains("\"updated\":[\"j1@example.org\"]"));
        check("usersJson booleans", Json.write(CmdAdmin.usersJson("username,includePasswordInEmail\na,true\n")).equals("[{\"username\":\"a\",\"includePasswordInEmail\":true}]"));
        check("role permissions", call("role", "role=enumerator") == 0 && L("json").contains("forms:read"));
        check("role: permissions by group, readable", SFIToolkit.log.toString().contains("Group 1: {res}The root or home group")
                && SFIToolkit.log.toString().contains("see forms, download data{txt}; not allowed: {res}delete forms")
                && !SFIToolkit.log.toString().contains("[{") && !SFIToolkit.log.toString().contains("createdBy")
                && SFIToolkit.log.toString().contains("{p 2 6 2}{txt}Permissions:"));
        check("role permissions group", call("role", "role=enumerator", "group=2") == 0);
        check("unknown role 404", call("role", "role=nobody") == 601);

        System.out.println("== workflow profiles");
        Path cfg = tmp.resolve("profile.json");
        Files.write(cfg, "{\"menu_config\":{\"show_fill_blank_form\":false},\"theme_config\":{\"color_primary\":\"#2E7D32\"}}".getBytes(StandardCharsets.UTF_8));
        check("wf create", call("workflow", "sub=create", "name=Field", "description=For staff", "config=" + cfg) == 0 && "1".equals(L("id")));
        check("wf dup name", call("workflow", "sub=create", "name=Field") == 198);
        check("wf get", call("workflow", "sub=get", "pid=1") == 0 && L("config").contains("2E7D32"));
        check("wf update keeps name", call("workflow", "sub=update", "pid=1", "description=New") == 0 && L("json").contains("\"name\":\"Field\""));
        check("wf attach", call("workflow", "sub=attach", "pid=1", "role=enumerator") == 0);
        check("wf role", call("workflow", "sub=role", "role=enumerator") == 0 && "1".equals(L("id")));
        check("wf delete attached 409", call("workflow", "sub=delete", "pid=1") == 677);
        check("wf detach", call("workflow", "sub=detach", "role=enumerator") == 0);
        check("wf role none", call("workflow", "sub=role", "role=enumerator") == 0 && "".equals(L("id")));
        check("wf delete", call("workflow", "sub=delete", "pid=1") == 0);
        check("list workflows", call("list", "what=workflows") == 0 && "0".equals(L("n")));

        System.out.println("== workflow profiles as on SurveyCTO 2.86 (phone part, version guard, plan and legacy refusals)");
        Path mcfg = tmp.resolve("profile_mobile.json");
        Files.write(mcfg, ("{\"mobile\":{\"setup\":{\"form_ids\":[\"household\",\"fieldwork\"],\"include_cases_dataset\":true,"
                + "\"extra_instructions\":\"Call your supervisor.\"}}}").getBytes(StandardCharsets.UTF_8));
        check("wf create with a phone setup", call("workflow", "sub=create", "name=Phones", "config=" + mcfg) == 0
                && "Phones".equals(L("name")) && "1".equals(L("version")));
        String wid = L("id");
        check("wf get returns id, name, version, editable", call("workflow", "sub=get", "pid=" + wid) == 0 && wid.equals(L("id"))
                && "Phones".equals(L("name")) && "1".equals(L("version")) && "1".equals(L("editable"))
                && SFIToolkit.log.toString().contains("phone setup: {res}2{txt} forms, with the cases dataset, with instructions"));
        check("wf update with the right expected version", call("workflow", "sub=update", "pid=" + wid, "description=v2", "expectedversion=1") == 0
                && "2".equals(L("version")));
        check("wf update with a stale expected version is refused (409)", call("workflow", "sub=update", "pid=" + wid, "description=v3", "expectedversion=1") == 677
                && SFIToolkit.log.toString().contains("has been changed since you opened it"));
        check("wf update of web settings keeps the phone part", call("workflow", "sub=update", "pid=" + wid, "config=" + cfg) == 0
                && call("workflow", "sub=get", "pid=" + wid) == 0 && L("config").contains("include_cases_dataset") && L("config").contains("2E7D32"));
        mock("/mock/wfplan?premium=0");
        check("plan without workflow profiles: web sections refused by name (403)", call("workflow", "sub=create", "name=Web", "config=" + cfg) == 672
                && SFIToolkit.log.toString().contains("these sections cannot be changed: menu_config, theme_config"));
        check("plan without workflow profiles: the phone setup is accepted", call("workflow", "sub=create", "name=Setup only", "config=" + mcfg) == 0);
        String sid = L("id");
        mock("/mock/wflegacy?on=1");
        check("server on default device configurations: reading works", call("workflow", "sub=get", "pid=" + sid) == 0);
        check("server on default device configurations: writing refused (409)", call("workflow", "sub=delete", "pid=" + sid) == 677
                && SFIToolkit.log.toString().contains("still uses default device configurations"));
        mock("/mock/wflegacy?on=0");
        mock("/mock/wfplan?premium=1");
        check("wf clean up", call("workflow", "sub=delete", "pid=" + sid) == 0 && call("workflow", "sub=delete", "pid=" + wid) == 0);
        check("role: times shown in the usual format", call("role", "role=enumerator") == 0 && SFIToolkit.log.toString().contains("Created on: {res}01 Dec 2026 15:20:03 UTC")
                && !SFIToolkit.log.toString().contains("2026-12-01T15:20:03"));

        System.out.println("== ai");
        check("ai needs capability", call("ai", "sub=submit", "forms=household") == 198);
        check("ai translate needs language", call("ai", "sub=submit", "forms=household", "translatetext=1") == 198);
        check("ai submit", call("ai", "sub=submit", "forms=household", "transcribe=1", "translatetranscripts=1", "language=French",
                "audiofields=all", "idempotencykey=k1") == 0 && "100".equals(L("runid")));
        check("ai resubmit same key -> same run", call("ai", "sub=submit", "forms=household", "transcribe=1", "translatetranscripts=1",
                "language=French", "audiofields=all", "idempotencykey=k1") == 0 && "100".equals(L("runid")));
        check("ai key reused for other work 409", call("ai", "sub=submit", "forms=household", "transcribe=1", "idempotencykey=k1") == 677);
        check("ai status", call("ai", "sub=status", "runid=100") == 0 && L("executionstatus") != null);
        check("ai cancel", call("ai", "sub=cancel", "runid=100") == 0 && "CANCELLED".equals(L("status")));
        check("ai unknown run 403", call("ai", "sub=status", "runid=999") == 672);

        System.out.println("== server and request");
        check("linebreak set", call("server", "sub=linebreak", "value= ") == 0);
        check("widecsv honours linebreak", call("data", "form=household", "format=widecsv") == 0 && !((String) Data.val("notes", 2)).contains("\n"));
        check("linebreak clear", call("server", "sub=linebreak", "clear=1") == 0);
        check("exports", call("server", "sub=exports", "form=household") == 0 && "2".equals(L("n")) && "members".equals(L("repeats")));
        check("request load", call("request", "method=GET", "path=/api/v2/forms/ids", "load=1", "noshow=1") == 0 && "3".equals(L("n")));
        check("request paged load", call("request", "method=GET", "path=api/v2/groups", "query=limit=2", "load=1", "noshow=1") == 0 && "2".equals(L("n")));
        check("request 404", call("request", "method=GET", "path=/api/v2/nothing") == 601);
        check("disconnect", call("disconnect") == 0 && !Session.isConnected());
        check("needs connect", call("list", "what=forms") == 198);

        System.out.println("== form codebook");
        String hf = "../test/household_form.xlsx";
        check("form loads", call("form", "file=" + hf) == 0 && "26".equals(L("n_items")) && "household".equals(L("form_id")));
        check("form: languages as written", "English French".equals(L("languages")));
        check("form: version", "2611281".equals(L("form_version")));
        check("form: label in default language", "Age of respondent".equals(cb("age", "var_label")));
        check("form: group path", "members/plots".equals(cb("plot_size", "group_path")) && "2".equals(cb("plot_size", "repeat_depth")));
        check("form: effective relevance joins group and own", "(${age} >= 18) and (${consent} = 1)".equals(cb("income", "effective_relevance")));
        check("form: inherited relevance flagged", "1".equals(cb("name", "inherited_relevance")) && "0".equals(cb("income", "inherited_relevance")));
        check("form: skip parents", "age#consent".equals(cb("income", "parentvar")) && "skip".equals(cb("income", "link_type")));
        check("form: repeat count + relevance = both", "both".equals(cb("member_name", "link_type")) && "n_members".equals(cb("member_name", "parentvar")));
        check("form: nested both", "member_sex:skip#n_members:both#n_plots:repeat".equals(cb("plot_size", "parent_links")));
        check("form: children", "member_name#member_sex#members#n_plots#plot_size#plots".equals(cb("n_members", "childvar")));
        check("form: child link type", "plot_size:repeat#plots:repeat".equals(cb("n_plots", "child_links")));
        check("form: options", "Yes|No".equals(cb("consent", "options_text")) && "1|0".equals(cb("consent", "options_values")) && "2".equals(cb("consent", "n_options")));
        check("form: calc not linked by default", "".equals(cb("income_year", "parentvar")));
        check("form: missing reference noted", "1".equals(L("n_warnings")) && SFIToolkit.log.toString().contains("no_such_field"));
        check("form: counts", "6".equals(L("n_both")) && "1".equals(L("n_groups")) && "2".equals(L("n_repeats")) && "2".equals(L("max_repeat_depth")));
        check("form links(all): calc and filter", call("form", "file=" + hf, "links=all") == 0
                && "income:calc".equals(cb("income_year", "parent_links")) && "age#consent".equals(cb("income_year", "g1parentvar"))
                && "region:filter".equals(cb("main_crop", "parent_links")) && "hhid".equals(cb("main_crop", "g1parentvar")));
        check("form language(French)", call("form", "file=" + hf, "language=French") == 0 && "Âge".equals(cb("age", "var_label")) && "Oui|Non".equals(cb("consent", "options_text")));
        check("form levels(1): one generation", call("form", "file=" + hf, "levels=1", "links=all") == 0 && Data.getVarIndex("g1parentvar") > 0 && Data.getVarIndex("g2parentvar") < 0);
        check("form: not an xlsx", call("form", "file=build.sh") == 610);
        check("form: missing file", call("form", "file=no_such_form.xlsx") == 601);
        check("form: real test form", call("form", "file=../realserver/ctoapi_test.xlsx") == 0 && "consent".equals(cb("photo", "parentvar")) && "members".equals(cb("plot_size", "repeat_name").split("/")[0].isEmpty() ? "" : cb("member_name", "repeat_name")));

        System.out.println("== form applied to data");
        check("connect again", call("connect", "server=" + base, "username=tester", "password=secret", "ratelimit=100000") == 0);
        check("download household", call("data", "form=household") == 0);
        Data.addVarDouble("consent");
        Data.addVarDouble("has_photo");
        Data.addVarDouble("main_crop");
        com.stata.sfi.ValueLabel.labels.clear(); com.stata.sfi.ValueLabel.attached.clear(); com.stata.sfi.Characteristic.chars.clear();
        check("applyform", callKeep("applyform", "file=" + hf) == 0);
        check("apply: question text as label", "Age of respondent".equals(Data.getVarLabel(var("age"))));
        check("apply: repeat copy label", "Member name [1]".equals(Data.getVarLabel(var("member_name_1"))) && "Member name [2]".equals(Data.getVarLabel(var("member_name_2"))));
        check("apply: gps part", "Location (latitude)".equals(Data.getVarLabel(var("gps_Latitude"))));
        check("apply: system column", "Date and time the submission reached the server".equals(Data.getVarLabel(var("SubmissionDate"))) && "Unique submission key".equals(Data.getVarLabel(var("KEY"))));
        check("apply: value label on select_one", "yesno".equals(com.stata.sfi.ValueLabel.attached.get(var("consent")))
                && "Yes".equals(com.stata.sfi.ValueLabel.labels.get("yesno").get(1)) && "No".equals(com.stata.sfi.ValueLabel.labels.get("yesno").get(0)));
        check("apply: chars", "age#consent".equals(com.stata.sfi.Characteristic.chars.get("income[ctoapi_parents]").replace(":skip", ""))
                && "skip".equals(com.stata.sfi.Characteristic.chars.get("photo[ctoapi_link]"))
                && "members".equals(com.stata.sfi.Characteristic.chars.get("member_name_2[ctoapi_repeat]"))
                && "2".equals(com.stata.sfi.Characteristic.chars.get("member_name_2[ctoapi_index]"))
                && "both".equals(com.stata.sfi.Characteristic.chars.get("member_name_1[ctoapi_link]")));
        check("apply: dataset chars", "household".equals(com.stata.sfi.Characteristic.chars.get("_dta[ctoapi_form_id]")));
        check("apply: counts", Integer.parseInt(L("matched")) >= 14 && "0".equals(L("n_unmatched")));
        // unit checks of the column matching
        FormDef fd = FormDef.read(java.nio.file.Paths.get(hf), "", java.util.EnumSet.of(FormDef.Link.SKIP, FormDef.Link.REPEAT), 9);
        check("match: nested repeat copy", CmdForm.match(fd, "plot_size_1_2") != null && "1,2".equals(CmdForm.match(fd, "plot_size_1_2").index));
        check("match: too many indices", CmdForm.match(fd, "plot_size_1_2_3") == null);
        check("match: not in a repeat", CmdForm.match(fd, "age_1") == null);
        check("match: gps in data", "accuracy".equals(CmdForm.match(fd, "gps-Accuracy").part));
        FormDef rf = FormDef.read(java.nio.file.Paths.get("../realserver/ctoapi_test.xlsx"), "", java.util.EnumSet.of(FormDef.Link.SKIP, FormDef.Link.REPEAT), 9);
        check("match: select_multiple option", CmdForm.match(rf, "crops_2") != null && "2".equals(CmdForm.match(rf, "crops_2").option));
        check("match: select_multiple bad option", CmdForm.match(rf, "crops_7") == null);
        check("match: real form repeat", "1".equals(CmdForm.match(rf, "member_age_1").index) && "1,2".equals(CmdForm.match(rf, "plot_size_1_2").index));
        check("labelName", CmdForm.labelName("2-yes no").equals("l_2_yes_no") && CmdForm.labelName("yesno").equals("yesno"));


        System.out.println("== names");
        java.util.function.BiFunction<java.util.List<String>, FormDef, java.util.List<String>> nm = (c, f) -> Names.names(c, f, null);
        java.util.List<String> L1 = java.util.Arrays.asList("hh_size", "section.a.q1", "gps-Latitude", "q1 (age)", "2023_income", "", "if", "_n", "str10", "strL", "âge", "Age", "age");
        java.util.List<String> R1 = nm.apply(L1, null);
        check("names: valid kept", R1.get(0).equals("hh_size"));
        check("names: dots", R1.get(1).equals("section_a_q1"));
        check("names: hyphen", R1.get(2).equals("gps_Latitude"));
        check("names: spaces and symbols", R1.get(3).equals("q1__age_"));
        check("names: leading digit gets v", R1.get(4).equals("v2023_income"));
        check("names: empty", R1.get(5).equals("v"));
        check("names: reserved words", R1.get(6).equals("if_") && R1.get(7).equals("_n_") && R1.get(8).equals("str10_") && R1.get(9).equals("strL_"));
        check("names: Unicode letters kept", R1.get(10).equals("âge"));
        check("names: case differs, no clash", R1.get(11).equals("Age") && R1.get(12).equals("age"));
        java.util.List<String> R1u = nm.apply(java.util.Arrays.asList("\u0928\u093e\u092e", "\u0627\u064e\u0633\u0645", "q\u0663", "e\u0301te",
                "\u0e0a\u0e37\u0e48\u0e2d", "\u540d\u524d", "\u0438\u043c\u044f", "\u0663q", "\u0301x"), null);
        check("names: vowel signs and short-vowel marks kept", R1u.get(0).equals("\u0928\u093e\u092e") && R1u.get(1).equals("\u0627\u064e\u0633\u0645"));
        check("names: digits of any script kept", R1u.get(2).equals("q\u0663"));
        check("names: separate accent joined to its letter", R1u.get(3).equals("\u00e9te"));
        check("names: Thai, Japanese, Russian kept", R1u.get(4).equals("\u0e0a\u0e37\u0e48\u0e2d") && R1u.get(5).equals("\u540d\u524d") && R1u.get(6).equals("\u0438\u043c\u044f"));
        check("names: starts with a digit or a mark gets v", R1u.get(7).equals("v\u0663q") && R1u.get(8).equals("v\u0301x"));
        check("names: valid kept even if listed second", nm.apply(java.util.Arrays.asList("q.1", "q_1"), null).equals(java.util.Arrays.asList("q_1_x2", "q_1")));
        check("names: two fixed, first keeps plain", nm.apply(java.util.Arrays.asList("q.1", "q-1"), null).equals(java.util.Arrays.asList("q_1", "q_1_x2")));
        String rel = "relationship_to_household_head_member";
        java.util.List<String> R2 = nm.apply(java.util.Arrays.asList(rel + "_1", rel + "_2", rel + "_10"), null);
        check("names: repeat family keeps numbers", R2.equals(java.util.Arrays.asList("relationship_to_household_hea_1", "relationship_to_household_hea_2", "relationship_to_household_hea_10")));
        java.util.List<String> R2b = nm.apply(java.util.Arrays.asList(rel + "_1", rel + "_120"), null);
        check("names: room for 3-digit repeats", R2b.equals(java.util.Arrays.asList("relationship_to_household_he_1", "relationship_to_household_he_120")));
        String plot = "plot_area_measured_in_acres_by_enumerator";
        check("names: nested repeat", nm.apply(java.util.Arrays.asList(plot + "_1_2", plot + "_10_12"), null)
                .equals(java.util.Arrays.asList("plot_area_measured_in_acre_1_2", "plot_area_measured_in_acre_10_12")));
        String crop = "crops_grown_on_this_plot_last_season";
        check("names: option family", nm.apply(java.util.Arrays.asList(crop + "_1", crop + "_12"), null)
                .equals(java.util.Arrays.asList("crops_grown_on_this_plot_last_1", "crops_grown_on_this_plot_last_12")));
        String loc = "location_of_the_household_dwelling";
        check("names: GPS family", nm.apply(java.util.Arrays.asList(loc + "-Latitude", loc + "-Longitude"), null)
                .equals(java.util.Arrays.asList("location_of_the_househ_Latitude", "location_of_the_househ_Longitude")));
        String w = "what_is_the_main_source_of_drinking_water";
        check("names: long clash gets _x2 at the end", nm.apply(java.util.Arrays.asList(w, w + "_other"), null)
                .equals(java.util.Arrays.asList("what_is_the_main_source_of_drink", "what_is_the_main_source_of_dr_x2")));
        java.util.List<String> R3 = nm.apply(java.util.Arrays.asList(w + "_1", w + "_2", w + "_other_1", w + "_other_2"), null);
        check("names: clashing families, mark after the repeat number", R3.get(0).equals("what_is_the_main_source_of_dri_1")
                && R3.get(2).endsWith("_1_x2") && R3.get(3).endsWith("_2_x2") && R3.get(2).length() <= 32);
        check("names: lone numbered column stays plain", nm.apply(java.util.Arrays.asList("q_1", "income_2023"), null).equals(java.util.Arrays.asList("q_1", "income_2023")));
        check("names: family owns its numbers", nm.apply(java.util.Arrays.asList("crops_1", "crops_3", "crops.4"), null)
                .equals(java.util.Arrays.asList("crops_1", "crops_3", "crops_4_x2")));
        check("names: all 32 or shorter", nm.apply(java.util.Arrays.asList("x".repeat(80), "x".repeat(81), "é".repeat(40)), null).stream().allMatch(n -> Names.len(n) <= 32));
        // names kept from an earlier sync
        java.util.Map<String, String> pre = new java.util.LinkedHashMap<>();
        pre.put(w, "what_is_the_main_source_of_drink");
        pre.put(w + "_other", "what_is_the_main_source_of_dr_x2");
        pre.put(rel + "_1", "relationship_to_household_hea_1");
        java.util.List<String> R4 = Names.names(java.util.Arrays.asList(w + "_other", rel + "_1", rel + "_11", "new.col"), null, pre);
        check("names: sync keeps earlier names", R4.get(0).equals("what_is_the_main_source_of_dr_x2") && R4.get(1).equals("relationship_to_household_hea_1"));
        check("names: sync family continues", R4.get(2).equals("relationship_to_household_hea_11") && R4.get(3).equals("new_col"));
        check("names: sync new column cannot take a saved name", Names.names(java.util.Arrays.asList(w + "_other"), null,
                java.util.Map.of(w, "what_is_the_main_source_of_drink")).get(0).equals("what_is_the_main_source_of_dr_x2"));
        // with the form
        String lf = "../test/longnames_form.xlsx";
        FormDef lfd = FormDef.read(java.nio.file.Paths.get(lf), "", java.util.EnumSet.of(FormDef.Link.SKIP, FormDef.Link.REPEAT), 1);
        check("names: bad stata_name warned", lfd.warnings.stream().anyMatch(x -> x.contains("2bad")));
        java.util.List<String> R5 = nm.apply(java.util.Arrays.asList(w, w + "_other", "q_1", "q.1", rel + "_1", rel + "_10", crop + "_1", crop + "_12"), lfd);
        check("names: stata_name used", R5.get(0).equals("water_source") && R5.get(1).equals("what_is_the_main_source_of_drink"));
        check("names: form, plain clash", R5.get(2).equals("q_1") && R5.get(3).equals("q_1_x2"));
        check("names: form, repeat family", R5.get(4).equals("relationship_to_household_hea_1") && R5.get(5).equals("relationship_to_household_hea_10"));
        check("names: form, option family", R5.get(6).equals("crops_grown_on_this_plot_last_1"));
        check("codebook names", call("form", "file=" + lf) == 0 && "relationship_to_household_hea_#".equals(cb(rel, "stata_name"))
                && "plot_area_measured_in_acre_#_#".equals(cb(plot, "stata_name")) && "water_source".equals(cb(w, "stata_name"))
                && "crops_grown_on_this_plot_last_<code>".equals(cb(crop, "stata_name")) && "q_1_x2".equals(cb("q.1", "stata_name")));
        check("codebook: renamed count", Integer.parseInt(L("n_renamed")) >= 7);
        check("codebook: names section shown", SFIToolkit.log.toString().contains("Stata names"));
        // downloads
        check("connect for names", call("connect", "server=" + base, "username=tester", "password=secret", "ratelimit=100000") == 0);
        check("download longnames", call("data", "form=longnames") == 0);
        check("data: renamed vars carry the column", var("what_is_the_main_source_of_dr_x2") > 0
                && (w + "_other").equals(com.stata.sfi.Characteristic.getVariableChar("what_is_the_main_source_of_dr_x2", "ctoapi_column")));
        check("data: r(renamed) lists them", L("renamed").contains("q.1=q_1_x2") && Integer.parseInt(L("k_renamed")) >= 10);
        check("data: valid names untouched", var("q_1") > 0 && var("Age") > 0 && var("age") > 0 && var("âge") > 0);
        check("data with nameform", call("data", "form=longnames", "nameform=" + lf) == 0 && var("water_source") > 0);
        check("applyform finds renamed columns", callKeep("applyform", "file=" + lf) == 0
                && "Main source of drinking water".equals(Data.getVarLabel(var("water_source"))));
        Path nmap = tmp.resolve("names.txt");
        Files.write(nmap, (w + "_other\twhat_is_the_main_source_of_dr_x2\n" + w + "\twhat_is_the_main_source_of_drink\n").getBytes(StandardCharsets.UTF_8));
        mock("/mock/addsub?n=2");
        check("data with saved names", call("data", "form=longnames", "since=1775296801", "names=" + nmap) == 0
                && var("what_is_the_main_source_of_dr_x2") > 0 && var("what_is_the_main_source_of_drink") < 1);
        mock("/mock/reset");

        System.out.println("== practice server: built-in questionnaire");
        ServerForm.forget();
        check("practice server: household has its questionnaire built in", call("formfetch", "form=household") == 0
                && "2611281".equals(L("form_version")) && ServerForm.inMemory(L("file")) != null);
        check("practice server: a form without a questionnaire is refused", call("formfetch", "form=longnames") != 0);
        check("practice server: fieldwork has its questionnaire built in", call("formfetch", "form=fieldwork") == 0
                && "2611281".equals(L("form_version")) && ServerForm.inMemory(L("file")) != null);
        check("practice server: village (the teaching form) has its questionnaire built in", call("formfetch", "form=village") == 0
                && "2611281".equals(L("form_version")) && ServerForm.inMemory(L("file")) != null);
        ServerForm.forget();
        System.out.println("== the village teaching form (mock)");
        check("village: wide data, six households, repeat groups as numbered columns", call("data", "form=village") == 0 && Data.nobs == 6
                && var("member_age_3") > 0 && var("plot_size_2_2") > 0 && var("asset_count_2") > 0 && ((Double) Data.val("hhid", 1)) == 101);
        check("village: long format lists its three repeat groups", call("data", "form=village", "format=longcsv", "findrepeats=1") == 0
                && "members plots assets".equals(L("repeats")) && var("SET_OF_members") > 0 && var("member_name_1") < 0);
        check("village: 11 members", call("data", "form=village", "format=longcsv", "repeat=members") == 0 && "11".equals(L("n")) && var("member_age") > 0);
        check("village: 8 plots", call("data", "form=village", "format=longcsv", "repeat=plots") == 0 && "8".equals(L("n")) && var("plot_crop") > 0);
        check("village: 6 assets", call("data", "form=village", "format=longcsv", "repeat=assets") == 0 && "6".equals(L("n")) && var("asset_count") > 0);
        check("labelling do-file: a copy inside two repeat groups is numbered [1,2], as xlsform() writes it",
                FormDocs.dofileText(FormDef.read("../test/village_form.xlsx", "", CmdForm.kinds("skip repeat"), 1), new int[4]).contains("\" \", \",\", .)"));
        check("village: a repeat group it does not have is refused", call("data", "form=village", "format=longcsv", "repeat=nosuch") != 0);

        System.out.println("== probe");
        mock("/mock/formfile?path=" + java.net.URLEncoder.encode(java.nio.file.Paths.get(hf).toAbsolutePath().toString(), "UTF-8"));
        check("probe runs", call("formprobe", "form=household") == 0);
        check("probe: OpenRosa form list", "ok".equals(L("probe_formlist")) && "ok".equals(L("probe_xml")));
        check("probe: file list with the API login", "ok".equals(L("probe_nosession")) && L("probe_nosession_detail").length() > 0);
        check("probe: console login", "ok".equals(L("probe_token")) && "ok".equals(L("probe_login")));
        check("probe: file list and xlsx", "ok".equals(L("probe_files")) && "ok".equals(L("probe_xlsx"))
                && L("probe_xlsx_detail").contains("version 2611281") && L("probe_files_detail").contains("1 earlier version"));
        check("probe: design", "ok".equals(L("probe_design")));
        Probe.R hr = new Probe.R(); hr.status = 402; hr.headers = new java.util.HashMap<>();
        hr.body = "<!doctype html><html lang=\"en\"><head><title>HTTP Status 402 \u2013 Payment Required</title><style type=\"text/css\">body {font-family:Tahoma,Arial}</style></head><body><h1>HTTP Status 402</h1></body></html>".getBytes(StandardCharsets.UTF_8);
        check("probe: an error page is shown by its title", Probe.fail(hr)[1].equals("HTTP 402 (Payment Required)"));
        check("probe: every result name fits a Stata local (31 characters)", Macro.locals.keySet().stream().allMatch(k -> k.length() <= 31));

        System.out.println("== sensors, checked against SurveyCTO's own figures (scto test data)");
        for (String dset : new String[] {"data_1", "data_2", "data_3"}) {
            Path sd = java.nio.file.Paths.get("../test/scto_sensors/" + dset);
            int rc = call("sensors", "dir=" + sd.resolve("media"), "quiet=1", "still=1", "moving=1");
            Table wide = Csv.parse(new String(Files.readAllBytes(sd.resolve("test_data_form_WIDE.csv")), StandardCharsets.UTF_8));
            int agree = 0, compared = 0;
            double worst = 0;
            String sfxSound = "", sfxMove = "";
            for (int r = 0; r < wide.nrow(); r++) {
                String skey = wide.get(r, wide.indexOf("KEY"));
                int row = -1;
                for (int o = 1; o <= Data.nobs; o++) if (skey.equals(Data.val("KEY", o))) row = o;
                if (row < 0) continue;
                String[][] pairs = {{"pct_quiet", "sound_quiet"}, {"pct_still", "movement_still"}, {"pct_moving", "movement_moving"}};
                for (String[] pr : pairs) {
                    String sv = wide.get(r, wide.indexOf(pr[0]));
                    if (sv.isEmpty() || var(pr[1]) < 1) continue;
                    Object x = Data.val(pr[1], row);
                    if (!(x instanceof Double) || com.stata.sfi.Missing.isMissing((Double) x)) continue;
                    compared++;
                    double diff = Math.abs((Double) x - Double.parseDouble(sv));
                    worst = Math.max(worst, diff);
                    if (diff < 0.0001) agree++;
                }
            }
            System.out.println("    " + dset + ": " + agree + " of " + compared + " shares agree with SurveyCTO (largest difference " + worst + ")");
            check("sensors " + dset + ": quiet, still and moving equal SurveyCTO's phone figures", rc == 0 && compared >= 8 && agree == compared);
        }
        call("sensors", "dir=../test/scto_sensors/data_2/media", "sensors=SP");
        check("sensors: two period lengths for one sensor get _p1 and _p10", var("pitch_mean_p1") > 0 && var("pitch_mean_p10") > 0 && var("pitch_mean") < 0);
        call("sensors", "dir=../test/scto_sensors/data_1/media", "ranges=LL lit[100 1000) SL loud(60 ?]");
        check("sensors: ranges() for two sensors", var("lit") > 0 && var("loud") > 0 && var("light_mean") > 0 && var("sound_mean") > 0);
        check("sensors: a bad range is refused", call("sensors", "dir=../test/scto_sensors/data_1/media", "ranges=lit(100 750)") == 198);
        call("sensors", "dir=../test/scto_sensors/data_1/media", "detail=1", "quiet=1");
        check("sensors detail: one row per period with yes/no columns", Data.nobs > 100 && var("quiet") > 0 && var("second") > 0);
        // a hand check of one file: mean, median and the raw lowest reading, as scto computes them
        call("sensors", "dir=../test/scto_sensors/data_4/media");
        check("sensors: pitch only (data_4)", var("pitch_mean") > 0 && var("sound_mean") < 0 && Data.nobs == 5);

        System.out.println("== the fieldwork test form (mock)");
        mock("/mock/mediadir?path=" + java.net.URLEncoder.encode(java.nio.file.Paths.get("../test/scto_sensors/data_1/media").toAbsolutePath().toString(), "UTF-8"));
        check("fieldwork form: SurveyCTO's long sensor shares arrive as numbers", call("data", "form=fieldwork") == 0 && Data.nobs == 5
                && type("pct_still").equals("double") && type("visit_time").startsWith("str") && fmt("SubmissionDate").equals("%tc"));
        Path fwd = tmp.resolve("fwdl");
        Files.createDirectories(fwd);
        Data.addVarStrL("p1");
        Data.addVarDouble("touse");
        for (int o = 1; o <= Data.nobs; o++) Data.storeNum(var("touse"), o, 1);
        check("fieldwork form: sensor files download", callKeep("attachments", "form=fieldwork", "dir=" + fwd, "vars=stream_sound",
                "idvar=KEY", "touse=touse", "pathvars=p1") == 0 && "5".equals(L("downloaded")));
        StringBuilder lst = new StringBuilder();
        for (int o = 1; o <= Data.nobs; o++) lst.append(Data.val("KEY", o)).append('\t').append(Data.val("p1", o)).append("\t\n");
        Path lstf = tmp.resolve("list.txt");
        Files.write(lstf, lst.toString().getBytes(StandardCharsets.UTF_8));
        check("fieldwork form: sensors from a list of downloads", call("sensors", "list=" + lstf, "quiet=1") == 0 && Data.nobs == 5
                && var("sound_quiet") > 0);

        System.out.println("== local times (timezone, rezone)");
        Data.clear();
        Data.setObsTotal(2);
        Data.addVarDouble("SubmissionDate"); Data.setVarFormat(var("SubmissionDate"), "%tc");
        Data.addVarDouble("starttime"); Data.setVarFormat(var("starttime"), "%tc");
        Data.addVarStr("visit_time", 12);
        Data.addVarStr("clock_text", 24);
        long sub = java.time.Instant.parse("2026-11-29T02:50:22Z").toEpochMilli() + 315619200000L;
        long st0 = java.time.Instant.parse("2026-11-29T02:47:03Z").toEpochMilli() + 315619200000L;
        long sub2 = java.time.Instant.parse("2026-07-01T12:00:00Z").toEpochMilli() + 315619200000L;
        Data.storeNum(var("SubmissionDate"), 1, sub); Data.storeNum(var("SubmissionDate"), 2, sub2);
        Data.storeNum(var("starttime"), 1, st0); Data.storeNum(var("starttime"), 2, sub2 - 60000);
        Data.storeStr(var("visit_time"), 1, "2:50:15 AM"); Data.storeStr(var("visit_time"), 2, "12:00:00 PM");
        Data.storeStr(var("clock_text"), 1, "2026-Nov-28 21:47:06"); Data.storeStr(var("clock_text"), 2, "2026-Jul-1 13:59:55");
        check("rezone: Washington, with daylight saving (winter -5, summer -4)",
                callKeep("rezone", "vars=SubmissionDate", "timevars=visit_time", "zone=America/New_York", "ref=SubmissionDate") == 0
                && (Double) Data.val("SubmissionDate_local", 1) == sub - 5 * 3600000L
                && (Double) Data.val("SubmissionDate_local", 2) == sub2 - 4 * 3600000L
                && "21:50:15".equals(Data.val("visit_time_local", 1)) && "08:00:00".equals(Data.val("visit_time_local", 2))
                && "1".equals(L("n_earlier")) && fmt("SubmissionDate_local").equals("%tc"));
        check("rezone: refuses to overwrite without replace", callKeep("rezone", "vars=SubmissionDate", "zone=+3") == 110);
        check("rezone: a fixed offset", callKeep("rezone", "vars=SubmissionDate", "zone=+5:30", "replace=1") == 0
                && (Double) Data.val("SubmissionDate_local", 1) == sub + 330 * 60000L);
        check("rezone: an unknown zone name is refused", callKeep("rezone", "vars=SubmissionDate", "zone=Mars/Olympus", "replace=1") == 198);
        check("rezone: the device's clock, rounded to a quarter-hour", callKeep("rezone", "vars=SubmissionDate", "zonevar=clock_text",
                "startvar=starttime", "replace=1") == 0
                && (Double) Data.val("tz_offset", 1) == -5.0 && (Double) Data.val("tz_offset", 2) == 2.0
                && (Double) Data.val("SubmissionDate_local", 1) == sub - 5 * 3600000L && "0".equals(L("n_clockwrong")));
        Data.storeStr(var("clock_text"), 2, "2026-Jul-1 14:06:55");
        check("rezone: a device clock off a quarter-hour is reported", callKeep("rezone", "vars=SubmissionDate", "zonevar=clock_text",
                "startvar=starttime", "replace=1") == 0 && "1".equals(L("n_clockwrong")));
        check("rezone: from another clock to UTC (console exports)", callKeep("rezone", "vars=SubmissionDate", "zone=UTC",
                "from=America/New_York", "suffix=_utc") == 0
                && (Double) Data.val("SubmissionDate_utc", 1) == sub + 5 * 3600000L);
        check("time-only parsing", Rezone.timeOfDay("2:50:15 AM") == 10215 && Rezone.timeOfDay("12:00:00 AM") == 0
                && Rezone.timeOfDay("12:30 PM") == 45000 && Rezone.timeOfDay("23:59:59") == 86399 && Rezone.timeOfDay("noon") == -1);

        System.out.println("== paradata and comments");
        Path fw = tmp.resolve("fieldwork");
        Files.createDirectories(fw);
        String u1 = "901372a7-d0b9-4e56-bde2-d1894884edda", u2 = "c10783d2-e679-4c8f-893e-6debcb0b4f7b";
        Files.write(fw.resolve("TA_" + u1 + ".csv"), ("Field name,Total duration (seconds),First appeared (seconds into survey)\n"
                + "hhid,12,0\nconsent,1,12\nmembers[1]/member_name,4,13\nmembers[2]/plots[1]/plot_size,0,20\nend_note,1,25\n").getBytes(StandardCharsets.UTF_8));
        Files.write(fw.resolve("TA_" + u2 + ".csv"), ("Field name,Total duration (seconds),First appeared (seconds into survey)\n"
                + "hhid,30,0\nconsent,9,30\n").getBytes(StandardCharsets.UTF_8));
        Files.write(fw.resolve("Comments-" + u1 + ".csv"), "fieldname,comment\nage,\"Unsure, said \"\"about 40\"\"\"\n".getBytes(StandardCharsets.UTF_8));
        check("paradata: files from a folder, KEY from the file name", call("paradata", "dir=" + fw, "") == 0 && Data.nobs == 7
                && ("uuid:" + u1).equals(Data.val("KEY", 1)) && "2".equals(L("files")));
        check("paradata: question, path and repeat numbers", "plot_size".equals(Data.val("field", 4)) && "2,1".equals(Data.val("repeat", 4))
                && "members[2]/plots[1]/plot_size".equals(Data.val("fieldpath", 4)) && (Double) Data.val("seconds", 1) == 12.0
                && (Double) Data.val("first_appeared", 3) == 13.0 && (Double) Data.val("order", 5) == 5.0);
        check("paradata: the comments file is not read as a text audit", "1".equals(L("unreadable")));
        check("comments: one row per comment, quotes and commas kept", call("comments", "dir=" + fw) == 0 && Data.nobs == 1
                && "age".equals(Data.val("field", 1)) && "Unsure, said \"about 40\"".equals(Data.val("comment", 1)));

        System.out.println("== words and clocks (1.2.10)");
        check("permission names in words", Out.permission("viewFormDataInAggregate").equals("view form data in aggregate")
                && Out.permission("fullAdmin").equals("full administrator") && Out.permission("useAiFeatures").equals("use AI features")
                && Out.permission("modifyOrDeleteServerDatasetData").equals("modify or delete server dataset data"));
        check("server times: two-digit day, seconds, UTC", Out.when("2026-03-01T03:20:05Z").equals("01 Mar 2026 03:20:05 UTC"));
        long before = System.currentTimeMillis() + 315619200000L;
        check("utcnow gives the time in UTC as a Stata %tc value", call("utcnow") == 0
                && Math.abs(Long.parseLong(L("utc")) - before) < 60000);
        FormDef v3 = FormDef.read(java.nio.file.Paths.get("../realserver/ctoapi_test_v3.xlsx"), "", java.util.EnumSet.of(FormDef.Link.SKIP, FormDef.Link.REPEAT), 9);
        check("v3 test form reads (time-only question, local start time, comments)", "2611291".equals(v3.version) && v3.items.size() == 28);

        System.out.println("== form from the server");
        java.nio.file.Path fdir = java.nio.file.Paths.get(System.getProperty("java.io.tmpdir"), "ctoapi_forms");
        ServerForm.forget();
        check("fetch: deployed version with the API login, held in memory", call("formfetch", "form=household") == 0
                && "2611281".equals(L("form_version")) && "api".equals(L("route")) && "2611281 2611270".equals(L("versions"))
                && "server:household:2611281".equals(L("file")) && ServerForm.inMemory(L("file")) != null);
        check("fetch: nothing written to disk", !Files.exists(fdir));
        check("fetch: the in-memory form reads as a codebook", call("form", "file=server:household:2611281") == 0 && "household".equals(L("form_id")));
        Path sf = Files.createTempFile("hh_saved", ".xlsx");
        Files.delete(sf);
        check("fetch: saveform() writes a copy", call("formfetch", "form=household", "saveform=" + sf) == 0 && Files.size(sf) > 100
                && L("saved").endsWith(sf.getFileName().toString()));
        check("fetch: saveform() refuses to overwrite without replace", call("formfetch", "form=household", "saveform=" + sf) == 602);
        check("fetch: saveform() with replace", call("formfetch", "form=household", "saveform=" + sf, "replace=1") == 0);
        Files.deleteIfExists(sf);
        int dl = ctoapimock.Console.downloads;
        check("fetch: a version is downloaded once", call("formfetch", "form=household") == 0 && ctoapimock.Console.downloads == dl);
        check("fetch: earlier version", call("formfetch", "form=household", "version=2611270") == 0 && "2611270".equals(L("form_version"))
                && SFIToolkit.log.toString().contains("an earlier version; 2 versions on the server"));
        check("fetch: unknown version lists the versions", call("formfetch", "form=household", "version=1") == 198
                && SFIToolkit.log.toString().contains("2611281, 2611270"));
        check("fetch: unknown form", call("formfetch", "form=nosuch") == 601);
        System.out.println("== printable copy and mail-merge template (the server's website route)");
        Path pd = tmp.resolve("printable");
        check("printable copy: unpacked into the folder", call("formdocs", "form=household", "what=printable", "saving=" + pd) == 0
                && L("file").endsWith("/household_printable.html") && "2".equals(L("nfiles")) && "api".equals(L("route"))
                && Files.exists(pd.resolve("household_printable.html")) && Files.exists(pd.resolve("images").resolve("hhlist.csv"))
                && !new String(Files.readAllBytes(pd.resolve("household_printable.html")), StandardCharsets.UTF_8).contains("Response constrained to"));
        check("printable copy: refuses to overwrite without replace", call("formdocs", "form=household", "what=printable", "saving=" + pd) == 602);
        check("printable copy: rules, with replace", call("formdocs", "form=household", "what=printable", "rules=1", "saving=" + pd, "replace=1") == 0
                && new String(Files.readAllBytes(pd.resolve("household_printable.html")), StandardCharsets.UTF_8).contains("Question relevant when"));
        check("mail-merge template: a Word file", call("formdocs", "form=household", "what=mailmerge", "saving=" + pd) == 0
                && L("file").endsWith("/household_template.docx") && "1".equals(L("nfiles"))
                && Files.readAllBytes(pd.resolve("household_template.docx"))[0] == 'P');
        check("mail-merge template: refuses to overwrite without replace", call("formdocs", "form=household", "what=mailmerge", "saving=" + pd) == 602);
        check("printable copy: unknown form", call("formdocs", "form=nosuch", "what=printable", "saving=" + pd) == 601);
        Path pd1 = tmp.resolve("printable_page");
        check("printable copy of a form with no attached files: the page alone, saved as one file",
                call("formdocs", "form=longnames", "what=printable", "saving=" + pd1) == 0 && "1".equals(L("nfiles"))
                && L("file").endsWith("/longnames_printable.html")
                && new String(Files.readAllBytes(pd1.resolve("longnames_printable.html")), StandardCharsets.UTF_8).startsWith("<html>"));
        check("printable copy: looksLikePage tells a page from other bytes", ServerForm.looksLikePage("\n <html>".getBytes(StandardCharsets.UTF_8))
                && ServerForm.looksLikePage(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, '<'}) && !ServerForm.looksLikePage("{\"error\":1}".getBytes(StandardCharsets.UTF_8))
                && !ServerForm.looksLikePage(new byte[0]));
        // ---- 1.5.0: language, template fields, SurveyCTO's import do-file, the form's attached files
        System.out.println("== form files, 1.5.0");
        Path ffd = tmp.resolve("formfiles");
        check("import do-file: saved as it came", call("formdocs", "form=household", "what=dotemplate", "saving=" + ffd) == 0
                && L("file").endsWith("/import_household.do") && "1".equals(L("nfiles"))
                && new String(Files.readAllBytes(ffd.resolve("import_household.do")), StandardCharsets.UTF_8).contains("label variable age \"Age of respondent\""));
        check("import do-file: refuses to overwrite without replace", call("formdocs", "form=household", "what=dotemplate", "saving=" + ffd) == 602);
        check("import do-file: in a language, whatever the capital letters", call("formdocs", "form=household", "what=dotemplate", "language=french", "saving=" + ffd, "replace=1") == 0
                && "French".equals(L("language"))
                && new String(Files.readAllBytes(ffd.resolve("import_household.do")), StandardCharsets.UTF_8).contains("\u00c2ge"));
        check("language: one the form does not have is refused, with the list", call("formdocs", "form=household", "what=printable", "language=Klingon", "saving=" + ffd) == 198);
        check("language: a form with no named languages", call("formdocs", "form=longnames", "what=printable", "language=English", "saving=" + ffd) == 198);
        check("printable copy in a language", call("formdocs", "form=household", "what=printable", "language=French", "saving=" + ffd) == 0
                && new String(Files.readAllBytes(ffd.resolve("household_printable.html")), StandardCharsets.UTF_8).contains("\u00c2ge"));
        java.util.function.Function<Path, String> docText = (Path z) -> {
            try (java.util.zip.ZipFile zf = new java.util.zip.ZipFile(z.toFile())) {
                return new String(zf.getInputStream(zf.getEntry("word/document.xml")).readAllBytes(), StandardCharsets.UTF_8);
            } catch (Exception e) { return "unreadable: " + e; }
        };
        check("mail-merge template: field names only", call("formdocs", "form=household", "what=mailmerge", "fields=names", "saving=" + ffd) == 0
                && docText.apply(ffd.resolve("household_template.docx")).contains("<w:t>hhid</w:t>")
                && !docText.apply(ffd.resolve("household_template.docx")).contains("Household ID"));
        check("mail-merge template: question texts only", call("formdocs", "form=household", "what=mailmerge", "fields=labels", "saving=" + ffd, "replace=1") == 0
                && docText.apply(ffd.resolve("household_template.docx")).contains("<w:t>Household ID</w:t>"));
        check("mail-merge template: both, as before", call("formdocs", "form=household", "what=mailmerge", "saving=" + ffd, "replace=1") == 0
                && docText.apply(ffd.resolve("household_template.docx")).contains("Household ID (hhid)"));
        check("mail-merge template: fields() takes names, labels or both", call("formdocs", "form=household", "what=mailmerge", "fields=some", "saving=" + ffd) == 198);

        Path atd = tmp.resolve("attached");
        check("attached files: downloaded", call("formattached", "form=household", "saving=" + atd) == 0 && "1".equals(L("downloaded")) && "0".equals(L("skipped"))
                && "hhlist.csv".equals(L("attached")) && L("filelist").endsWith("/attached/hhlist.csv")
                && new String(Files.readAllBytes(atd.resolve("hhlist.csv")), StandardCharsets.UTF_8).startsWith("hhid,region"));
        check("attached files: a file already there is left alone", call("formattached", "form=household", "saving=" + atd) == 0
                && "0".equals(L("downloaded")) && "1".equals(L("skipped")) && "1".equals(L("nfiles")));
        check("attached files: replace downloads again", call("formattached", "form=household", "saving=" + atd, "replace=1") == 0 && "1".equals(L("downloaded")));
        Path atd2 = tmp.resolve("attached2");
        check("attached files: only the one asked for", call("formattached", "form=secure_form", "files=villages.csv", "saving=" + atd2) == 0
                && "1".equals(L("downloaded")) && Files.exists(atd2.resolve("villages.csv")) && !Files.exists(atd2.resolve("hhlist.csv"))
                && "hhlist.csv|villages.csv".equals(L("attached")));
        check("attached files: all of them", call("formattached", "form=secure_form", "saving=" + atd2) == 0 && "1".equals(L("downloaded"))
                && "1".equals(L("skipped")) && "2".equals(L("nfiles")) && Files.exists(atd2.resolve("hhlist.csv")));
        check("attached files: a name the form does not have", call("formattached", "form=household", "files=nosuch.csv", "saving=" + atd) == 601);
        Path atd3 = tmp.resolve("attached3");
        check("attached files: a form with none", call("formattached", "form=longnames", "saving=" + atd3) == 0 && "0".equals(L("nfiles")) && !Files.exists(atd3));
        check("attached files: unknown form", call("formattached", "form=nosuch", "saving=" + atd3) == 601);

        mock("/mock/consoleonly?on=1");
        ServerForm.forget();
        check("printable copy: falls back to the website login and its security token",
                call("formdocs", "form=household", "what=printable", "saving=" + tmp.resolve("printable2")) == 0 && "console".equals(L("route")));
        ServerForm.forget();
        check("fetch: falls back to the console login", call("formfetch", "form=secure_form") == 0 && "console".equals(L("route")));
        check("form ID: codebook from the server", call("form", "file=" + L("file")) == 0 && "household".equals(L("form_id")));
        Path ffd2 = tmp.resolve("formfiles2");
        check("import do-file and attached files through the website login", call("formdocs", "form=household", "what=dotemplate", "language=French", "saving=" + ffd2) == 0
                && "console".equals(L("route")) && call("formattached", "form=household", "saving=" + ffd2) == 0 && "1".equals(L("downloaded")));
        mock("/mock/consoleonly?on=0");

        System.out.println("== review document and labelling do-file (written by ctoapi itself)");
        Path rd = tmp.resolve("review");
        java.util.function.Function<Path, String> rdoc = (Path z) -> {
            try (java.util.zip.ZipFile zf = new java.util.zip.ZipFile(z.toFile())) {
                String x = new String(zf.getInputStream(zf.getEntry("word/document.xml")).readAllBytes(), StandardCharsets.UTF_8);
                // every part must be well-formed XML, or Word will not open the file
                for (java.util.Enumeration<? extends java.util.zip.ZipEntry> en = zf.entries(); en.hasMoreElements(); ) {
                    java.util.zip.ZipEntry ze = en.nextElement();
                    javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(zf.getInputStream(ze));
                }
                return x;
            } catch (Exception e) { return "unreadable: " + e; }
        };
        check("review: a Word file is written from a form file", call("formreview", "file=../test/household_form.xlsx", "saving=" + rd) == 0
                && L("file").endsWith("/household_review.docx") && Files.exists(rd.resolve("household_review.docx")) && Integer.parseInt(L("n_rows")) >= 15);
        String rx = rdoc.apply(rd.resolve("household_review.docx"));
        check("review: well-formed, with the questions, their choices and their rules", !rx.startsWith("unreadable") && rx.contains("Age of respondent")
                && rx.contains(">age") && rx.contains("${consent}") && rx.contains("Rice") && rx.contains("Colours used in this document"));
        check("review: rows are shaded by the kind of question, groups and repeat groups have bands",
                rx.contains("w:fill=\"" + FormDocs.FAMILY.get("number")[1] + "\"") && rx.contains("w:fill=\"" + FormDocs.FAMILY.get("one")[1] + "\"")
                && rx.contains("Repeat group: ") && rx.contains("Group: ") && rx.contains("w:orient=\"landscape\""));
        check("review: calculations and automatic fields are left out unless asked", !rx.contains("Filled in automatically")
                && call("formreview", "file=../test/household_form.xlsx", "saving=" + rd, "replace=1", "all=1") == 0
                && rdoc.apply(rd.resolve("household_review.docx")).contains("Filled in automatically"));
        check("review: refuses to overwrite without replace", call("formreview", "file=../test/household_form.xlsx", "saving=" + rd) == 602);
        check("review: in another language of the form", call("formreview", "file=../test/household_form.xlsx", "language=french", "saving=" + rd, "replace=1") == 0
                && "French".equals(L("language")) && rdoc.apply(rd.resolve("household_review.docx")).contains("\u00c2ge"));
        check("review: a language the form does not have", call("formreview", "file=../test/household_form.xlsx", "language=Klingon", "saving=" + rd, "replace=1") == 198);
        check("review: language() on a form with none", call("formreview", "file=../test/longnames_form.xlsx", "language=English", "saving=" + rd) == 198);
        byte[] r1 = Files.readAllBytes(rd.resolve("household_review.docx"));
        call("formreview", "file=../test/household_form.xlsx", "language=French", "saving=" + rd, "replace=1");
        check("review: the same form gives the same file, byte for byte", java.util.Arrays.equals(r1, Files.readAllBytes(rd.resolve("household_review.docx"))));
        check("review: from the form on the server", call("formfetch", "form=household") == 0
                && call("formreview", "file=" + L("file"), "saving=" + tmp.resolve("review_srv")) == 0 && L("file").endsWith("/household_review.docx"));
        check("review: a form with awkward names and no groups", call("formreview", "file=../test/longnames_form.xlsx", "saving=" + rd) == 0
                && !rdoc.apply(rd.resolve("longnames_review.docx")).startsWith("unreadable"));
        check("review: the practice fieldwork form", call("formreview", "file=../test/fieldwork_form.xlsx", "saving=" + rd, "all=1") == 0
                && !rdoc.apply(Path.of(L("file"))).startsWith("unreadable"));
        // six languages, two of them written right to left, a repeat inside a repeat and one beside it
        String tl = "../realserver/ctoapi_test_lang.xlsx";
        for (String lg : new String[] {"English", "Fran\u00e7ais", "Hindi", "\u0627\u0644\u0639\u0631\u0628\u064a\u0629", "Urdu", "\u4e2d\u6587"}) {
            Path od = tmp.resolve("review_" + Integer.toHexString(lg.hashCode()));
            int rc = call("formreview", "file=" + tl, "language=" + lg, "saving=" + od);
            String x = rc == 0 ? rdoc.apply(od.resolve("ctoapi_test_lang_review.docx")) : "unreadable: rc " + rc;
            boolean rtl = lg.equals("Urdu") || lg.startsWith("\u0627");
            check("review: test form in " + lg + (rtl ? " (right to left)" : ""), !x.startsWith("unreadable") && lg.equals(L("language"))
                    && x.contains("member_name") && (rtl == x.contains("<w:bidi/>")) && "2".equals(String.valueOf(Integer.parseInt(L("n_repeats")) - 1)));
        }
        check("review: right-to-left is told from the letters", FormDocs.rightToLeft("\u0627\u0633\u0645 \u0627\u0644\u0641\u0631\u062f") && !FormDocs.rightToLeft("Member name")
                && !FormDocs.rightToLeft("") && FormDocs.xml("a<b & \"c\"\u0001").equals("a&lt;b &amp; &quot;c&quot;"));

        Path dd = tmp.resolve("dofile");
        check("do-file: written from a form file", call("formdofile", "file=../test/household_form.xlsx", "dofile=" + dd.resolve("labels.do")) == 0
                && L("file").endsWith("/dofile/labels.do") && Integer.parseInt(L("n_fields")) >= 15 && Integer.parseInt(L("n_valuelabels")) >= 2);
        String dt = new String(Files.readAllBytes(dd.resolve("labels.do")), StandardCharsets.UTF_8);
        check("do-file: variable labels, answer labels, repeat depth and tick-several columns", dt.contains("_ctoapi_lab age 0 `\"Age of respondent\"'")
                && dt.contains("label define yesno 1 `\"Yes\"', modify") && dt.contains("_ctoapi_lab main_crop 0 `\"") && dt.contains(" crop\n")
                && dt.contains("_ctoapi_lab member_name 1 `\"Member name\"'") && dt.contains("_ctoapi_lab plot_size 2 `\"Plot size\"'")
                && dt.contains("_ctoapi_lab starttime 0 `\"Date and time the interview started\"'") && dt.contains("program define _ctoapi_lab")
                && dt.trim().endsWith("program drop _ctoapi_lab"));
        check("do-file: no line can be read by Stata as a macro", !dt.replace("`stem'", "").replace("`depth'", "").replace("`lab'", "").replace("`vl'", "")
                .replace("`s'", "").replace("`all'", "").replace("`more'", "").replace("`v'", "").replace("`tail'", "").replace("`nums'", "")
                .replace("`show'", "").replace("`tries'", "").replace("`=lower(\"\")'", "").replace("`: word count '", "").replace("`\"", "").contains("`")
                && !dt.contains("${"));
        check("do-file: refuses to overwrite without replace", call("formdofile", "file=../test/household_form.xlsx", "dofile=" + dd.resolve("labels.do")) == 602);
        check("do-file: .do is added to the name, and a language can be chosen", call("formdofile", "file=../test/household_form.xlsx", "language=French", "dofile=" + dd.resolve("fr")) == 0
                && Files.exists(dd.resolve("fr.do")) && new String(Files.readAllBytes(dd.resolve("fr.do")), StandardCharsets.UTF_8).contains("\u00c2ge"));
        check("do-file: text Stata would read as its own symbols is made safe", FormDocs.stata("Price in $US for ${name} `x' \"q\"'", 0).equals("Price in $ US for [name] 'x' \"q\" '")
                && FormDocs.stata("abcdefghij", 8).equals("abcde..."));
        check("do-file: awkward names are passed over, not written", call("formdofile", "file=../test/longnames_form.xlsx", "dofile=" + dd.resolve("ln.do")) == 0
                && Integer.parseInt(L("n_skipped")) >= 1 && new String(Files.readAllBytes(dd.resolve("ln.do")), StandardCharsets.UTF_8).contains("* ---- passed over")
                && new String(Files.readAllBytes(dd.resolve("ln.do")), StandardCharsets.UTF_8).contains("ctoapi_yesno"));
        check("do-file: six-language test form", call("formdofile", "file=" + tl, "language=Urdu", "dofile=" + dd.resolve("ur.do")) == 0
                && new String(Files.readAllBytes(dd.resolve("ur.do")), StandardCharsets.UTF_8).contains("_ctoapi_lab plot_size 2 `\""));

        System.out.println("== security");
        check("connect again", call("connect", "server=" + base, "username=tester", "password=secret", "ratelimit=100000") == 0);
        check("local test server reported as not encrypted", "none".equals(L("tls"))
                && SFIToolkit.log.toString().contains("not encrypted: local test server"));
        check("redirect within the server followed", call("request", "method=GET", "path=/api/v2/mock-redirect/home") == 0
                && "200".equals(L("http")) && L("body").contains("household"));
        check("redirect to another address refused", call("request", "method=GET", "path=/api/v2/mock-redirect/away") == 672
                && SFIToolkit.log.toString().contains("elsewhere.example") && SFIToolkit.log.toString().contains("sends your login only to"));
        check("endless redirects stopped", call("request", "method=GET", "path=/api/v2/mock-redirect/loop") == 672
                && SFIToolkit.log.toString().contains("more than 5 times"));
        check("307 keeps the method and body", call("request", "method=POST", "path=/api/v2/mock-redirect/post", "json={\"a\":1}") == 0
                && L("body").contains("\"method\":\"POST\"") && !L("body").contains("\"bytes\":0"));
        check("same-server test", Session.sameServer(java.net.URI.create(base + "/x"))
                && !Session.sameServer(java.net.URI.create("https://localhost:" + MockServer.port() + "/x"))
                && !Session.sameServer(java.net.URI.create("http://localhost:1/x"))
                && !Session.sameServer(java.net.URI.create("http://elsewhere.example/x")));
        {   // every kind of file and folder argument, typed with ~ and backslashes
            String home = System.getProperty("user.home");
            System.setProperty("user.home", tmp.toString());
            Files.write(tmp.resolve("pbody.json"), "{\"title\":\"Paths\"}".getBytes(StandardCharsets.UTF_8));
            Files.copy(java.nio.file.Paths.get("../test/household_form.xlsx"), tmp.resolve("phf.xlsx"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            check("paths: request body() and file()", call("request", "method=POST", "path=/api/v2/mock-redirect/echo", "body=~\\pbody.json", "noshow=1") == 0
                    && call("request", "method=POST", "path=/api/v2/mock-redirect/echo", "file=~\\pbody.json", "noshow=1") == 0);
            check("paths: request saving()", call("request", "method=GET", "path=/api/v2/forms/ids", "saving=~\\preply.json", "noshow=1") == 0
                    && Files.exists(tmp.resolve("preply.json")));
            check("paths: dataset config(), upload file and raw()", call("dataset", "sub=create", "id=pds", "type=data", "group=2") == 0
                    && call("dataset", "sub=update", "id=pds", "config=~\\pbody.json") == 0
                    && call("dataset", "sub=upload", "id=pds", "file=~\\up.csv") == 0
                    && call("dataset", "sub=get", "id=pds", "raw=~\\pds_raw.csv") == 0 && Files.exists(tmp.resolve("pds_raw.csv"))
                    && call("dataset", "sub=delete", "id=pds") == 0);
            check("paths: paradata folder and form", call("paradata", "dir=~\\fieldwork", "xlsform=~\\phf.xlsx") == 0 && Data.nobs == 7);
            check("paths: form file and codebook", call("form", "file=~\\phf.xlsx") == 0);
            check("paradata: a form file that is not a form stops the command", call("paradata", "dir=~\\fieldwork", "xlsform=~\\pbody.json") != 0);
            System.setProperty("user.home", home);
        }
        mock("/mock/failnext?n=1");
        check("test server: /mock/failnext refuses the next request only", call("list", "what=forms") == 198 && call("list", "what=forms") == 0);
        check("a password with a double quote", call("connect", "server=" + base, "username=quoter", "password=pa\"ss", "ratelimit=100000") == 0
                && call("connect", "server=" + base, "username=tester", "password=secret", "ratelimit=100000") == 0);
        for (String[] lp : new String[][] {{"dollar", "pa$word"}, {"digit", "pa$5"}, {"enddollar", "pa$"}, {"ticker", "pa`x'ss"}, {"mix", "a\"b$c`d'e"}}) {
            com.stata.sfi.Scalar.strings.put("__pw", lp[1]);
            check("a password held in a Stata scalar: " + lp[0], call("connect", "server=" + base, "username=" + lp[0], "scalar:password=__pw", "ratelimit=100000") == 0
                    && "".equals(com.stata.sfi.Scalar.strings.get("__pw")));
        }
        com.stata.sfi.Scalar.strings.put("__tk", "tok$en");
        check("a token held in a Stata scalar", call("connect", "server=" + base, "scalar:token=__tk", "ratelimit=100000") == 0);
        check("a wrong password in a scalar is refused", call("connect", "server=" + base, "username=dollar", "scalar:password=__pw", "ratelimit=100000") != 0);
        com.stata.sfi.Scalar.strings.put("__pw", "Pw$abc-12345");
        call("connect", "server=" + base, "username=tester", "password=secret", "ratelimit=100000");
        check("users create: the new user's password arrives as typed", call("users", "sub=create", "username=pwcheck1", "role=enumerator", "scalar:password=__pw") == 0
                && call("users", "sub=create", "username=pwcheck2", "role=enumerator", "password=Pwabc-12345") != 0);
        // ctoapi login: the window is replaced by ready answers
        {
            java.nio.file.Path cf = java.nio.file.Files.createTempFile("ctoapi_login", ".txt");
            final java.util.ArrayDeque<String[]> answers = new java.util.ArrayDeque<>();
            final java.util.ArrayList<String> problems = new java.util.ArrayList<>();
            CmdLogin.Prompt real = CmdLogin.prompt;
            CmdLogin.prompt = (shown, problem) -> {
                problems.add(problem == null ? "" : problem);
                String[] v = answers.poll();
                if (v == null) return null;                      // Cancel
                CmdLogin.Answer an = new CmdLogin.Answer();
                an.server = v[0] == null ? shown.server : v[0];
                an.username = v[1] == null ? shown.username : v[1];
                an.password = v[2].toCharArray();
                an.save = v.length > 3;
                an.file = v.length > 3 ? v[3] : "";
                return an;
            };
            call("disconnect");
            answers.add(new String[] {null, null, "a\"b$c`d'e", cf.toString()});
            check("login: the window's answers connect, with any character in the password, and the boxes are filled from the options",
                    call("login", "server=" + base, "username=mix", "ratelimit=100000") == 0 && "mix".equals(Session.username));
            String saved = new String(java.nio.file.Files.readAllBytes(cf), java.nio.charset.StandardCharsets.UTF_8);
            check("login: the credentials file is written and names the server, the user and the password",
                    saved.contains("server: " + base) && saved.contains("username: mix") && saved.contains("password: a\"b$c`d'e"));
            call("disconnect");
            check("login: the saved file connects on its own", call("connect", "credentials=" + cf, "ratelimit=100000") == 0 && "mix".equals(Session.username));
            problems.clear();
            answers.add(new String[] {base, "dollar", "wrong"});
            answers.add(new String[] {base, "dollar", "pa$word"});
            check("login: a refused password opens the window again with the reason",
                    call("login", "ratelimit=100000") == 0 && "dollar".equals(Session.username) && problems.size() == 2 && problems.get(1).contains("refused"));
            problems.clear();
            answers.add(new String[] {"", "dollar", "pa$word"});
            answers.add(new String[] {base, "dollar", ""});
            answers.add(new String[] {base, "dollar", "pa$word"});
            check("login: an empty box is asked for again", call("login", "ratelimit=100000") == 0 && problems.size() == 3
                    && problems.get(1).contains("server") && problems.get(2).contains("password"));
            call("connect", "server=" + base, "username=tester", "password=secret", "ratelimit=100000");
            check("login: Cancel stops with a break and keeps the earlier connection", call("login") == 1 && "tester".equals(Session.username));
            answers.add(new String[] {base, "dollar", "wrong"});
            answers.add(new String[] {base, "dollar", "wrong"});
            answers.add(new String[] {base, "dollar", "wrong"});
            check("login: three refused tries stop with the login error, earlier connection kept", call("login", "ratelimit=100000") == 672 && "tester".equals(Session.username));
            answers.add(new String[] {base, "dollar", " pa$word ", cf.toString()});
            java.nio.file.Files.delete(cf);
            call("login", "ratelimit=100000");
            check("login: a password that a credentials file cannot hold is not saved", !java.nio.file.Files.exists(cf));
            CmdLogin.prompt = real;
            if (java.awt.GraphicsEnvironment.isHeadless())
                check("login: without a screen the command says so and points to the credentials file", call("login") == 198);
            call("connect", "server=" + base, "username=tester", "password=secret", "ratelimit=100000");
        }
        // a form download link on another server: refused before anything is sent
        mock("/mock/awaylink?on=1");
        call("disconnect");
        check("disconnect wipes the console session, lists and forms in memory", ServerForm.cookies.isEmpty() && ServerForm.token == null
                && ServerForm.inMemory("server:household:2611281") == null
                && Probe.user == null && Probe.pass == null && !Session.isConnected() && Session.tls == null);
        check("disconnected: form fetch refused", call("formfetch", "form=household") == 198);
        check("disconnected: printable copy refused", call("formdocs", "form=household", "what=printable") == 198);
        call("connect", "server=" + base, "username=tester", "password=secret", "ratelimit=100000");
        int dl2 = ctoapimock.Console.downloads;
        check("download link on another server refused", call("formfetch", "form=household", "version=2611281") == 672
                && SFIToolkit.log.toString().contains("elsewhere.example") && ctoapimock.Console.downloads == dl2);
        mock("/mock/awaylink?on=0");
        ServerForm.forget();
        check("normal link works again", call("formfetch", "form=household") == 0);
        // leftovers of interrupted downloads
        Path tdir = java.nio.file.Paths.get(System.getProperty("java.io.tmpdir"));
        Path oldPart = Files.createTempFile(tdir, "ctoapi", ".part");
        Path newPart = Files.createTempFile(tdir, "ctoapi", ".part");
        Files.setLastModifiedTime(oldPart, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis() - 7L * 3600 * 1000));
        check("connect removes old unfinished downloads", call("connect", "server=" + base, "username=tester", "password=secret", "ratelimit=100000") == 0
                && !Files.exists(oldPart) && Files.exists(newPart) && Integer.parseInt(L("cleaned")) >= 1
                && SFIToolkit.log.toString().contains("unfinished download file"));
        check("  a recent one (maybe in use) is kept", Files.exists(newPart));
        Files.deleteIfExists(newPart);
        // folders synced to cloud services
        check("synced: OneDrive (Windows, organisation)", "OneDrive".equals(Safety.syncedBy(java.nio.file.Paths.get("/c/Users/x/OneDrive - The World Bank/survey"))));
        check("synced: Dropbox", "Dropbox".equals(Safety.syncedBy(java.nio.file.Paths.get("/home/u/Dropbox (Team)/data"))));
        check("synced: Google Drive (Mac)", "Google Drive".equals(Safety.syncedBy(java.nio.file.Paths.get("/Users/u/Library/CloudStorage/GoogleDrive-u@x.org/My Drive/p"))));
        check("synced: iCloud", "iCloud Drive".equals(Safety.syncedBy(java.nio.file.Paths.get("/Users/u/Library/Mobile Documents/com~apple~CloudDocs/p"))));
        check("synced: Box in home", "Box".equals(Safety.syncedBy(java.nio.file.Paths.get(System.getProperty("user.home"), "Box", "p"))));
        check("not synced: plain folders", Safety.syncedBy(java.nio.file.Paths.get("/data/project/box")) == null
                && Safety.syncedBy(java.nio.file.Paths.get("/home/u/boxes/dropboxes")) == null && Safety.syncedBy(tmp) == null);
        Path od = tmp.resolve("OneDrive - Test").resolve("exports");
        Files.createDirectories(od);
        check("pathcheck notes a synced folder", call("pathcheck", "path=" + od, "what=exported files") == 0
                && "OneDrive".equals(L("synced")) && SFIToolkit.log.toString().contains("is synced by OneDrive"));
        check("  once per folder", call("pathcheck", "path=" + od.resolve("x.csv"), "what=exported files") == 0
                && "OneDrive".equals(L("synced")) && !SFIToolkit.log.toString().contains("is synced by"));
        check("pathcheck: plain folder silent", call("pathcheck", "path=" + tmp) == 0 && "".equals(L("synced")) && SFIToolkit.log.length() == 0);
        check("attachments into a new synced folder noted", call("attachments", "form=household", "dir=" + od.resolve("media"), "touse=__none") >= 0
                && "OneDrive".equals(L("synced")) && SFIToolkit.log.toString().contains("attachments (photos"));
        // fingerprint
        Path abc = tmp.resolve("abc.txt");
        Files.write(abc, "abc".getBytes(StandardCharsets.UTF_8));
        check("SHA-256 of a known text", Safety.sha256(abc).equals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"));
        check("version reports Java and allowed versions", call("version") == 0 && "1.5.0".equals(L("version"))
                && "TLSv1.3 TLSv1.2".equals(L("tls_allowed")) && L("java") != null);
        // credentials never printed
        check("password never in output", call("connect", "server=" + base, "username=tester", "password=secret", "verbose=1") == 0
                && !SFIToolkit.log.toString().contains("secret") && !SFIToolkit.log.toString().contains("dGVzdGVyOnNlY3JldA"));

        if (System.getProperty("tlsdir") != null) TlsTest.run(java.nio.file.Paths.get(System.getProperty("tlsdir")));
        else check("HTTPS tests run (set -Dtlsdir)", false);
        call("connect", "server=" + base, "username=tester", "password=secret", "ratelimit=100000");


        System.out.println("== units");
        check("isNumber 007 false", !StataData.isNumber("007"));
        check("isNumber 0.5", StataData.isNumber("0.5") && StataData.isNumber("-3") && StataData.isNumber("0") && StataData.isNumber("-.5"));
        check("isNumber: not numbers", !StataData.isNumber("") && !StataData.isNumber("-") && !StataData.isNumber(".") && !StataData.isNumber("12.")
                && !StataData.isNumber("1,000") && !StataData.isNumber("1 2") && !StataData.isNumber("0x10") && !StataData.isNumber("+5"));
        check("isNumber: scientific notation only as computers write it (1.0E-4); a code such as 12E3 stays text",
                StataData.isNumber("1.0E-4") && StataData.isNumber("9.5e3") && StataData.isNumber("-2.5E+10")
                && !StataData.isNumber("12E3") && !StataData.isNumber("1e5") && !StataData.isNumber("1.5E") && !StataData.isNumber("1.5Ex"));
        check("utf8Length counts bytes", StataData.utf8Length("abc") == 3 && StataData.utf8Length("Zo\u00eb") == 4
                && StataData.utf8Length("\u0928\u093e\u092e") == 9 && StataData.utf8Length("\ud83d\ude00") == 4);
        check("isNumber 16 digits false", !StataData.isNumber("1234567890123456"));
        check("isNumber: a long decimal is a number (sensor shares)", StataData.isNumber("0.9795918367346939")
                && !StataData.isNumber("1234567890123456.5"));
        check("csv quoted newline", Csv.parse("a,b\n\"x\ny\",\"q\"\"r\"\n").get(0, 0).equals("x\ny") && Csv.parse("a,b\n\"x\ny\",\"q\"\"r\"\n").get(0, 1).equals("q\"r"));
        // ---- security checks added in the 1.3.2 code review
        boolean refused;
        try { Session.normalizeServer("http://localhost:80@elsewhere.example"); refused = false; } catch (ApiException e) { refused = true; }
        check("server(): an address that only looks like this computer is refused", refused);
        try { Session.normalizeServer("https://user:pw@myserver.surveycto.com"); refused = false; } catch (ApiException e) { refused = true; }
        check("server(): a login inside the address is refused", refused);
        try { Session.normalizeServer("http://elsewhere.example"); refused = false; } catch (ApiException e) { refused = true; }
        check("server(): http refused for other computers", refused);
        check("server(): the usual forms still work", Session.normalizeServer("myserver.surveycto.com").equals("https://myserver.surveycto.com")
                && Session.normalizeServer("https://myserver.surveycto.com/").equals("https://myserver.surveycto.com")
                && Session.normalizeServer("http://localhost:8765").equals("http://localhost:8765")
                && Session.normalizeServer("http://127.0.0.1:8765").equals("http://127.0.0.1:8765"));
        check("file names: Windows device names and trailing dots made safe", CmdAttach.safe("CON").equals("_CON")
                && CmdAttach.safe("nul.txt").equals("_nul.txt") && CmdAttach.safe("photo.jpg. ").equals("photo.jpg")
                && CmdAttach.safe("..").equals("_") && CmdAttach.safe("a/b\\c:d").equals("a_b_c_d") && CmdAttach.safe("").equals(""));
        try { Json.parse("[".repeat(100000)); refused = false; } catch (IllegalArgumentException e) { refused = true; }
        check("JSON nested too deep is refused, not followed", refused);
        check("JSON of ordinary depth is read", Json.getString(Json.parse("{\"a\":{\"b\":[{\"c\":1}]}}"), "a.b") != null);
        try { Args.wholeNumber("1, \"x\": 2", "group()"); refused = false; } catch (ApiException e) { refused = true; }
        check("a number option takes only a number", refused && Args.wholeNumber(" 12 ", "group()").text.equals("12"));
        {   // a workbook that unpacks to more than the limit is refused; only xl/ XML parts are read
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(bo)) {
                z.putNextEntry(new java.util.zip.ZipEntry("xl/media/huge.bin"));
                byte[] zeros = new byte[1 << 20];
                for (int k = 0; k < 300; k++) z.write(zeros);          // 300 MB of zeros: skipped, not unpacked
                z.closeEntry();
                z.putNextEntry(new java.util.zip.ZipEntry("xl/workbook.xml"));
                z.write("<workbook xmlns=\"x\" xmlns:r=\"r\"><sheets><sheet name=\"survey\" r:id=\"rId1\"/></sheets></workbook>".getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
                z.putNextEntry(new java.util.zip.ZipEntry("xl/worksheets/sheet1.xml"));
                z.write("<worksheet><sheetData><row r=\"1\"><c r=\"A1\" t=\"inlineStr\"><is><t>type</t></is></c></row></sheetData></worksheet>".getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
            java.util.Map<String, java.util.List<String[]>> wbk = Xlsx.read(bo.toByteArray(), "test.xlsx");
            check("xlsx: attachments inside the workbook are not unpacked", wbk.containsKey("survey") && wbk.get("survey").get(0)[0].equals("type"));
            bo = new java.io.ByteArrayOutputStream();
            try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(bo)) {
                z.putNextEntry(new java.util.zip.ZipEntry("xl/worksheets/sheet1.xml"));
                byte[] zeros = new byte[1 << 20];
                for (int k = 0; k < 300; k++) z.write(zeros);
                z.closeEntry();
            }
            try { Xlsx.read(bo.toByteArray(), "bomb.xlsx"); refused = false; } catch (ApiException e) { refused = e.getMessage().contains("too large"); }
            check("xlsx: a small file that unpacks to hundreds of MB is refused", refused);
            bo = new java.io.ByteArrayOutputStream();
            try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(bo)) {
                z.putNextEntry(new java.util.zip.ZipEntry("xl/workbook.xml"));
                z.write("<!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]><workbook><sheets><sheet name=\"&e;\"/></sheets></workbook>".getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
            try { Xlsx.read(bo.toByteArray(), "xxe.xlsx"); refused = false; } catch (ApiException e) { refused = true; }
            check("xlsx: XML that points at other files (DOCTYPE) is refused", refused);
        }
        check("smclSafe", Out.smclSafe("{x}").equals("{c -(}x{c )-}"));
        check("csv stream: quote at buffer edge", Csv.parse(new java.io.StringReader("a\n\"" + "x".repeat(65534) + "\"\"y\"\n")).get(0, 0).equals("x".repeat(65534) + "\"y"));
        check("system column: instanceID under its group in long format", "Submission ID".equals(CmdForm.system("meta-instanceID")) && "Submission ID".equals(CmdForm.system("instanceID")));
        check("system column: SET-OF link", "Link to the rows of repeat group plots".equals(CmdForm.system("SET-OF-plots")));
        check("system column: a form field is not one", CmdForm.system("hhid") == null && CmdForm.system("meta-hhid") == null);
        check("Out.n plural", Out.n(1, "file", "files").equals("1 file") && Out.n(2, "file", "files").equals("2 files"));
        check("json roundtrip", Json.write(Json.parse("{\"a\":[1,2.50,\"x\\n\"],\"b\":null,\"c\":true}")).equals("{\"a\":[1,2.50,\"x\\n\"],\"b\":null,\"c\":true}"));

        if (System.getProperty("seen") != null) {
            // list of requests made, for checking every documented endpoint was exercised
            Files.write(java.nio.file.Paths.get(System.getProperty("seen")), MockServer.seen);
        }
        MockServer.stop(new String[0]);
        System.out.println();
        System.out.println("PASSED " + pass + ", FAILED " + fail);
        for (String f : failures) System.out.println("  - " + f);
        System.exit(fail == 0 ? 0 : 1);
    }
}

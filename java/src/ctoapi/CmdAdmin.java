package ctoapi;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** ctoapi list ..., ctoapi users ..., ctoapi workflow ... */
final class CmdAdmin {

    private CmdAdmin() {}

    // =================================================================== list

    static void list(Args a) throws ApiException {
        String what = a.need("what", "what to list").toLowerCase();
        Table t;
        switch (what) {
            case "forms": {
                List<Object> ids = Json.asArray(Http.send(Http.get(Api.FORM_IDS).q("teamId", a.get("team"))).json());
                t = single("formid", ids);
                break;
            }
            case "teams": {
                List<Object> ids = Json.asArray(Http.send(Http.get(Api.TEAM_IDS).q("paused", pausedParam(a))).json());
                t = single("teamid", ids);
                break;
            }
            case "datasets":
                t = Table.fromObjects(CmdData.pagesWithFallback(Http.get(Api.DATASETS)
                        .q("teamId", a.get("team")).q("orderBy", a.get("orderby", "id")), null));
                break;
            case "groups":
                t = Table.fromObjects(CmdData.pagesWithFallback(Http.get(Api.GROUPS)
                        .q("parentGroupId", a.get("parent")).q("orderBy", a.get("orderby", "id")), null));
                break;
            case "roles":
                t = Table.fromObjects(CmdData.pagesWithFallback(Http.get(Api.ROLES), null));
                break;
            case "users":
                t = Table.fromObjects(CmdData.pagesWithFallback(Http.get(Api.USERS).q("roleId", a.get("role")), null));
                break;
            case "workflows": {
                List<Object> arr = Json.asArray(Http.send(Http.get(Api.PROFILES)).json());
                List<Object> slim = new ArrayList<>();
                if (arr != null) {
                    for (Object o : arr) {
                        Map<String, Object> m = Json.asObject(o);
                        if (m == null) continue;
                        LinkedHashMap<String, Object> s = new LinkedHashMap<>();
                        for (String k : new String[] {"id", "name", "description", "version", "createdAt", "updatedAt"}) {
                            s.put(k, m.getOrDefault(k, Json.NULL));
                        }
                        s.put("config", Json.write(m.getOrDefault("config", Json.NULL)));   // kept whole, as JSON
                        slim.add(s);
                    }
                }
                t = Table.fromObjects(slim);
                break;
            }
            default:
                throw new ApiException("ctoapi list takes forms, datasets, groups, teams, roles, users or workflows");
        }
        StataData.Options opt = new StataData.Options();
        opt.allString = a.flag("allstring");
        opt.dates = !a.flag("nodates");
        long n = StataData.write(t, opt);
        Out.local("_ctoapi_n", n);
        Out.local("_ctoapi_k", t.ncol());
    }

    private static String pausedParam(Args a) {
        String p = a.get("paused");
        if (p == null) return null;
        return a.flag("paused") ? "true" : "false";
    }

    private static Table single(String col, List<Object> vals) {
        Table t = new Table();
        t.columns.add(col);
        if (vals != null) for (Object v : vals) t.rows.add(new String[] { Json.scalarText(v) });
        return t;
    }

    // =================================================================== users

    static void users(Args a) throws ApiException {
        String sub = a.need("sub", "a subcommand").toLowerCase();
        switch (sub) {
            case "get": {
                String u = a.need("username", "a username");
                Object o = Http.send(Http.get(Api.USERS + "/" + Http.seg(u))).json();
                showObject("User " + u, o);
                Out.local("_ctoapi_json", Json.write(o));
                break;
            }
            case "create": {
                LinkedHashMap<String, Object> b = Json.obj("username", a.need("username", "a username"),
                        "roleId", a.need("role", "role()"));
                if (a.flag("invite")) {
                    b.put("passwordOption", "USER_SET_OWN");
                } else {
                    String pw = a.get("password");
                    if (pw != null) {
                        b.put("passwordOption", "SET_NOW");
                        b.put("password", pw);
                        b.put("confirmPassword", pw);
                    }
                    // no password and no invite: let the server decide (external-authentication domains)
                }
                if (a.flag("emailpassword")) b.put("includePasswordInEmail", true);
                Object o = Http.send(Http.post(Api.USERS).json(b)).json();
                Out.line("{txt}Created user {res}" + Out.smclSafe(a.get("username")) + "{txt} with role {res}" + Out.smclSafe(a.get("role")));
                Out.local("_ctoapi_json", Json.write(o));
                break;
            }
            case "update": {
                String u = a.need("username", "a username");
                LinkedHashMap<String, Object> b = new LinkedHashMap<>();
                if (a.has("role")) b.put("roleId", a.get("role"));
                if (a.has("password")) { b.put("password", a.get("password")); b.put("confirmPassword", a.get("password")); }
                if (b.isEmpty()) throw new ApiException("give role() and/or password() to change");
                Object o = Http.send(Http.put(Api.USERS + "/" + Http.seg(u)).json(b)).json();
                Out.line("{txt}Updated user {res}" + Out.smclSafe(u));
                Out.local("_ctoapi_json", Json.write(o));
                break;
            }
            case "delete": {
                String u = a.need("username", "a username");
                Http.send(Http.delete(Api.USERS + "/" + Http.seg(u)));
                Out.line("{txt}Deleted user {res}" + Out.smclSafe(u));
                break;
            }
            case "bulkcreate":
            case "bulkupdate": {
                // the ado-file has written the chosen variables to a CSV file
                Path f = Main.path(a.need("file", "file"));
                byte[] csv;
                try { csv = Files.readAllBytes(f); }
                catch (IOException e) { throw new ApiException(0, "could not read " + f, 601); }
                boolean create = sub.equals("bulkcreate");
                boolean asJson = "json".equalsIgnoreCase(a.get("via", "file"));
                String path = Api.USERS + "/bulk/" + (asJson ? "json" : "file");
                Http.Req r = create ? Http.post(path) : Http.put(path).q("upsert", a.flag("upsert") ? "true" : null);
                if (asJson) r.json(usersJson(new String(csv, java.nio.charset.StandardCharsets.UTF_8)));
                else r.multipart(new Http.Multipart().file("file", "users.csv", "text/csv", csv));
                Object o = Http.send(r).json();
                summarize(sub.equals("bulkcreate") ? "Bulk create" : "Bulk update", o);
                Out.local("_ctoapi_json", Json.write(o));
                break;
            }
            case "bulkdelete": {
                List<String> names = a.all("user");
                if (names.isEmpty()) throw new ApiException("no usernames given");
                // The specification gives no body schema; a JSON array of usernames is sent,
                // with an object form tried if the server rejects that.
                Object o;
                try {
                    o = Http.send(Http.delete(Api.USERS + "/bulk").json(new ArrayList<Object>(names))).json();
                } catch (ApiException e) {
                    if (e.status != 400) throw e;
                    o = Http.send(Http.delete(Api.USERS + "/bulk")
                            .json(Json.obj("usernames", new ArrayList<Object>(names)))).json();
                }
                summarize("Bulk delete", o);
                Out.local("_ctoapi_json", Json.write(o));
                break;
            }
            default: throw new ApiException("unknown users subcommand " + sub);
        }
    }

    /** The bulk CSV rows as the JSON array the /bulk/json endpoints take (UserInput objects). */
    static List<Object> usersJson(String csv) {
        Table t = Csv.parse(csv);
        List<Object> out = new ArrayList<>();
        for (int r = 0; r < t.nrow(); r++) {
            LinkedHashMap<String, Object> u = new LinkedHashMap<>();
            for (int c = 0; c < t.ncol(); c++) {
                String k = t.columns.get(c), v = t.get(r, c);
                if (v.isEmpty()) continue;
                if (k.equals("includePasswordInEmail")) u.put(k, v.equalsIgnoreCase("true") || v.equals("1"));
                else u.put(k, v);
            }
            out.add(u);
        }
        return out;
    }

    // =================================================================== roles

    /** GET /api/v2/roles/{roleId}[?groupId=]: a role's permissions. */
    static void role(Args a) throws ApiException {
        String role = a.need("role", "a role ID");
        Object o = Http.send(Http.get(Api.ROLES + "/" + Http.seg(role)).q("groupId", a.get("group"))).json();
        Out.line("{txt}Permissions of role {res}" + Out.smclSafe(role)
                + (a.has("group") ? "{txt} in group {res}" + Out.smclSafe(a.get("group")) : ""));
        printTree(o, "  ");
        Out.local("_ctoapi_json", Json.write(o));
    }

    private static void printTree(Object o, String indent) {
        Map<String, Object> m = Json.asObject(o);
        if (m == null) { Out.line("{res}" + indent + Out.smclSafe(Json.write(o))); return; }
        for (Map.Entry<String, Object> e : m.entrySet()) {
            Object v = e.getValue();
            // the role's own ID is "roleId" on some servers and "id" on others: "Role ID" on both
            String key = Out.smclSafe(indent.equals("  ") && e.getKey().equals("id") ? "Role ID" : Out.words(e.getKey()));
            java.util.List<Object> arr = Json.asArray(v);
            if (Json.asObject(v) != null && allBoolean(Json.asObject(v))) {
                // a set of yes/no permissions: one line each for what is allowed and what is not
                java.util.List<String> yes = new java.util.ArrayList<>(), no = new java.util.ArrayList<>();
                for (Map.Entry<String, Object> p : Json.asObject(v).entrySet()) (Boolean.TRUE.equals(p.getValue()) ? yes : no).add(Out.permission(p.getKey()));
                int col = indent.length();
                Out.line("{p " + col + " " + (col + 4) + " 2}{txt}" + key + ": {res}"
                        + (yes.isEmpty() ? "{txt}(none allowed)" : Out.smclSafe(String.join(", ", yes)))
                        + (no.isEmpty() ? "" : "{txt}; not allowed: {res}" + Out.smclSafe(String.join(", ", no))) + "{p_end}");
            } else if (Json.asObject(v) != null) {
                Out.line("{txt}" + indent + key + ":");
                printTree(v, indent + "  ");
            } else if (arr != null && !arr.isEmpty() && Json.asObject(arr.get(0)) != null) {
                // a list of objects (e.g. permissions by group): one block per element
                Out.line("{txt}" + indent + key + ":");
                int i = 0;
                for (Object el : arr) {
                    i++;
                    Map<String, Object> em = Json.asObject(el);
                    if (em == null) { Out.line("{res}" + indent + "  " + Out.smclSafe(Json.write(el))); continue; }
                    String title = Json.getString(el, "groupTitle");
                    String id = Json.getString(el, "groupId");
                    Out.line("{txt}" + indent + "  " + (title != null ? "Group " + Out.smclSafe(id == null ? "" : id) + ": {res}" + Out.smclSafe(title) : "[" + i + "]"));
                    Map<String, Object> rest = new java.util.LinkedHashMap<>(em);
                    if (title != null) { rest.remove("groupTitle"); rest.remove("groupId"); }
                    printTree(rest, indent + "    ");
                }
            } else {
                String t = Json.scalarText(v);
                if (t == null || t.isEmpty()) continue;          // empty fields are left out
                if (e.getKey().equals("isSharedGroup")) {
                    Out.line("{txt}" + indent + "Shared group: {res}" + (Boolean.TRUE.equals(v) || "1".equals(t) || "true".equals(t) ? "yes" : "no"));
                    continue;
                }
                if (v instanceof Boolean) t = ((Boolean) v) ? "yes" : "no";
                // server times as people read them ("01 Dec 2026 15:20:03 UTC"), as everywhere else
                String k0 = e.getKey();
                if (k0.endsWith("On") || k0.endsWith("At") || k0.endsWith("Date")) t = Out.when(t);
                Out.line("{txt}" + indent + key + ": {res}" + Out.smclSafe(t));
            }
        }
    }

    private static boolean allBoolean(Map<String, Object> m) {
        if (m.isEmpty()) return false;
        for (Object x : m.values()) if (!(x instanceof Boolean)) return false;
        return true;
    }

    // =================================================================== workflow profiles

    static void workflow(Args a) throws ApiException {
        String sub = a.need("sub", "a subcommand").toLowerCase();
        String base = Api.PROFILES;
        switch (sub) {
            case "get": {
                Object o = Http.send(Http.get(base + "/" + Http.seg(a.need("pid", "a profile ID")))).json();
                showProfile(o);
                Out.local("_ctoapi_json", Json.write(o));
                break;
            }
            case "create": {
                LinkedHashMap<String, Object> b = Json.obj("name", a.need("name", "name()"), "description", a.get("description"));
                if (a.has("config")) b.put("config", configFrom(a.get("config")));
                Object o = Http.send(Http.post(base).json(b)).json();
                String id = Json.getString(o, "id");
                Out.line("{txt}Created workflow profile {res}" + Out.smclSafe(a.get("name")) + "{txt} (ID {res}" + Out.smclSafe(id) + "{txt})");
                Out.local("_ctoapi_id", id);
                Out.local("_ctoapi_name", Json.getString(o, "name"));
                Out.local("_ctoapi_version", Json.getString(o, "version"));
                Out.local("_ctoapi_json", Json.write(o));
                break;
            }
            case "update": {
                String id = a.need("pid", "a profile ID");
                // the server always replaces the name, so keep the current one unless a new one is given
                String name = a.get("name");
                if (name == null) name = Json.getString(Http.send(Http.get(base + "/" + Http.seg(id))).json(), "name");
                LinkedHashMap<String, Object> b = Json.obj("name", name, "description", a.get("description"));
                if (a.has("config")) b.put("config", configFrom(a.get("config")));
                // expectedversion(): the server refuses (error 409) when someone else changed the profile after that version
                if (a.has("expectedversion")) b.put("expectedVersion", Args.wholeNumber(a.get("expectedversion"), "expectedversion()"));
                Object o = Http.send(Http.put(base + "/" + Http.seg(id)).json(b)).json();
                Out.line("{txt}Updated workflow profile {res}" + Out.smclSafe(id) + "{txt}, now version {res}" + Out.smclSafe(Json.getString(o, "version")));
                Out.local("_ctoapi_id", id);
                Out.local("_ctoapi_name", Json.getString(o, "name"));
                Out.local("_ctoapi_version", Json.getString(o, "version"));
                Out.local("_ctoapi_json", Json.write(o));
                break;
            }
            case "delete": {
                String id = a.need("pid", "a profile ID");
                Http.send(Http.delete(base + "/" + Http.seg(id)));
                Out.line("{txt}Deleted workflow profile {res}" + Out.smclSafe(id));
                break;
            }
            case "attach": {
                String role = a.need("role", "role()");
                Object o = Http.send(Http.put(base + "/roles/" + Http.seg(role))
                        .json(Json.obj("workflowProfileId", Args.wholeNumber(a.need("pid", "a profile ID"), "the profile ID")))).json();
                Out.line("{txt}Workflow profile {res}" + Out.smclSafe(a.get("pid")) + "{txt} now applies to role {res}" + Out.smclSafe(role));
                Out.local("_ctoapi_json", Json.write(o));
                break;
            }
            case "detach": {
                String role = a.need("role", "role()");
                Http.send(Http.delete(base + "/roles/" + Http.seg(role)));
                Out.line("{txt}Role {res}" + Out.smclSafe(role) + "{txt} no longer has a workflow profile");
                break;
            }
            case "role": {
                String role = a.need("role", "role()");
                Object o = Http.send(Http.get(base + "/roles/" + Http.seg(role))).json();
                if (Json.get(o, "id") == null) {
                    Out.line("{txt}Role {res}" + Out.smclSafe(role) + "{txt} has no workflow profile attached");
                    Out.local("_ctoapi_id", "");
                } else {
                    showProfile(o);
                    Out.local("_ctoapi_id", Json.getString(o, "id"));
                }
                Out.local("_ctoapi_json", Json.write(o));
                break;
            }
            default: throw new ApiException("unknown workflow subcommand " + sub);
        }
    }

    /** config() is a JSON file holding either the config object or a whole profile with a "config" key. */
    private static Object configFrom(String file) throws ApiException {
        Object o = CmdDataset.readJsonFile(file);
        Map<String, Object> m = Json.asObject(o);
        if (m == null) throw new ApiException(file + " must hold a JSON object");
        if (m.containsKey("config") && Json.asObject(m.get("config")) != null) return m.get("config");
        return m;
    }

    private static void showProfile(Object o) {
        Out.line("{txt}Workflow profile {res}" + Out.smclSafe(Json.getString(o, "id")) + "{txt}: {res}" + Out.smclSafe(Json.getString(o, "name")));
        String d = Json.getString(o, "description");
        if (d != null && !d.isEmpty()) Out.line("{txt}  " + Out.smclSafe(d));
        Out.line("{txt}  version {res}" + Out.smclSafe(Json.getString(o, "version")) + "{txt}, updated {res}" + Out.smclSafe(Out.when(Json.getString(o, "updatedAt"))));
        // the phone part (SurveyCTO 2.86 and later): what a phone downloads at setup, and who sent its settings
        Object setup = Json.get(o, "config.mobile.setup");
        if (Json.asObject(setup) != null) {
            List<Object> forms = Json.asArray(Json.get(setup, "form_ids"));
            int nf = forms == null ? 0 : forms.size();
            boolean cases = Boolean.TRUE.equals(Json.get(setup, "include_cases_dataset"));
            String ins = Json.getString(setup, "extra_instructions");
            if (nf > 0 || cases || (ins != null && !ins.isEmpty()))
                Out.line("{txt}  phone setup: {res}" + nf + "{txt} form" + (nf == 1 ? "" : "s") + (cases ? ", with the cases dataset" : "")
                        + (ins != null && !ins.isEmpty() ? ", with instructions" : ""));
        }
        Object dev = Json.get(o, "config.mobile.device_settings");
        if (Json.asObject(dev) != null) {
            String who = Json.getString(dev, "username");
            if (who != null && !who.isEmpty()) Out.line("{txt}  device settings sent by {res}" + Out.smclSafe(who));
        }
        Object ed = Json.get(o, "editable");
        if (Boolean.FALSE.equals(ed))
            Out.line("{txt}  read-only for you: a role you do not manage also uses this profile");
        if (ed instanceof Boolean) Out.local("_ctoapi_editable", ((Boolean) ed) ? "1" : "0");
        Out.local("_ctoapi_id", Json.getString(o, "id"));
        Out.local("_ctoapi_name", Json.getString(o, "name"));
        Out.local("_ctoapi_version", Json.getString(o, "version"));
        Out.local("_ctoapi_config", Json.write(Json.get(o, "config")));
    }

    // =================================================================== display helpers

    static void showObject(String title, Object o) {
        Out.line("{txt}" + Out.smclSafe(title));
        Map<String, Object> m = Json.asObject(o);
        if (m == null) { Out.line("{res}  " + Out.smclSafe(Json.write(o))); return; }
        for (Map.Entry<String, Object> e : m.entrySet()) {
            Object v = e.getValue();
            String t = v == null || v == Json.NULL ? "" : (Json.asObject(v) != null || Json.asArray(v) != null) ? Json.write(v) : Json.scalarText(v);
            if (t == null || t.isEmpty()) continue;                // empty fields are left out
            if (v instanceof Boolean) t = ((Boolean) v) ? "yes" : "no";
            String k = e.getKey();
            if (k.endsWith("On") || k.endsWith("At") || k.endsWith("Date")) t = Out.when(t);
            Out.line(String.format("{txt}  %-20s {res}%s", Out.smclSafe(Out.words(k)) + ":", Out.smclSafe(t)));
        }
    }

    /** Readable summary of a bulk-operation reply whose exact shape is not published. */
    static void summarize(String what, Object o) {
        Out.line("{txt}" + what + " result:");
        Map<String, Object> m = Json.asObject(o);
        if (m == null) {
            List<Object> arr = Json.asArray(o);
            Out.line("{txt}  " + (arr != null ? arr.size() + " items" : Out.smclSafe(Json.scalarText(o))));
            return;
        }
        for (Map.Entry<String, Object> e : m.entrySet()) {
            Object v = e.getValue();
            List<Object> arr = Json.asArray(v);
            if (arr != null) {
                Out.line(String.format("{txt}  %-16s {res}%d", Out.smclSafe(Out.words(e.getKey())) + ":", arr.size()));
                String k = e.getKey().toLowerCase();
                if (k.contains("fail") || k.contains("error")) {
                    int shown = 0;
                    for (Object item : arr) {
                        if (shown++ >= 25) { Out.line("{txt}    ..."); break; }
                        String who = Json.getString(item, "username");
                        String why = Json.getString(item, "reason");
                        if (why == null) why = Json.getString(item, "message");
                        Out.line("{err}    " + Out.smclSafe(who != null && why != null ? who + ": " + why : Json.write(item)));
                    }
                }
            } else if (Json.asObject(v) != null) {
                Out.line(String.format("{txt}  %-16s {res}%s", Out.smclSafe(Out.words(e.getKey())) + ":", Out.smclSafe(Json.write(v))));
            } else {
                Out.line(String.format("{txt}  %-16s {res}%s", Out.smclSafe(Out.words(e.getKey())) + ":", Out.smclSafe(Json.scalarText(v))));
            }
        }
    }
}

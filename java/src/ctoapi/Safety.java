package ctoapi;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Protection for files on this computer:
 *  - leftover pieces of interrupted downloads are removed;
 *  - a note when ctoapi is about to write respondent data into a folder that a cloud
 *    service (OneDrive, Dropbox, Google Drive, iCloud, Box) copies off this computer;
 *  - the SHA-256 fingerprint of ctoapi.jar, to compare with the published one.
 */
final class Safety {

    private Safety() {}

    /** Files older than this are left from an earlier session (a running download is never that old). */
    static long staleMs = 6L * 3600 * 1000;

    /** Remove pieces of downloads that never finished (Stata closed or crashed mid-download). */
    static int cleanStale() {
        int n = 0;
        Path tmp = Paths.get(System.getProperty("java.io.tmpdir"));
        n += clean(tmp, "ctoapi", ".part");
        n += clean(tmp, "ctoapi_probe", ".xlsx");
        // form definitions kept on disk by ctoapi 1.2.2 to 1.2.9 (1.2.10 holds them in memory): all of them, any age
        Path forms = tmp.resolve("ctoapi_forms");
        clean(forms, "", ".xlsx", 0);     // not counted: these are not unfinished downloads
        try { Files.deleteIfExists(forms); } catch (IOException e) { /* not empty or in use */ }
        return n;
    }

    private static int clean(Path dir, String start, String end) { return clean(dir, start, end, staleMs); }

    private static int clean(Path dir, String start, String end, long olderThanMs) {
        if (!Files.isDirectory(dir)) return 0;
        int n = 0;
        long now = System.currentTimeMillis();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, start + "*" + end)) {
            for (Path p : ds) {
                try {
                    if (Files.isRegularFile(p) && now - Files.getLastModifiedTime(p).toMillis() >= olderThanMs) {
                        Files.delete(p);
                        n++;
                    }
                } catch (IOException e) { /* in use or not ours to delete */ }
            }
        } catch (IOException e) { /* folder not readable */ }
        return n;
    }

    // ---------------------------------------------------------------- synced folders

    /** Folders already mentioned in this Stata session (one note per folder). */
    static final Set<String> noted = new HashSet<>();

    /** Name of the cloud service that syncs this folder, or null. */
    static String syncedBy(Path p) {
        Path abs = p.toAbsolutePath().normalize();
        String s = abs.toString().replace('\\', '/');
        String low = s.toLowerCase(Locale.ROOT);
        for (String env : new String[] {"OneDrive", "OneDriveCommercial", "OneDriveConsumer"}) {
            String v = System.getenv(env);
            if (v != null && !v.isEmpty()) {
                String lv = v.replace('\\', '/').toLowerCase(Locale.ROOT);
                while (lv.endsWith("/")) lv = lv.substring(0, lv.length() - 1);
                if (low.equals(lv) || low.startsWith(lv + "/")) return "OneDrive";
            }
        }
        Path home = Paths.get(System.getProperty("user.home", ""));
        boolean cloud = false;
        for (int k = 0; k < abs.getNameCount(); k++) {
            String seg = abs.getName(k).toString().toLowerCase(Locale.ROOT);
            if (seg.startsWith("onedrive")) return "OneDrive";
            if (seg.equals("dropbox") || seg.startsWith("dropbox (")) return "Dropbox";
            if (seg.equals("google drive") || seg.equals("googledrive") || seg.equals("my drive")
                    || seg.equals("shared drives") || seg.startsWith("googledrive-")) return "Google Drive";
            if (seg.equals("icloud drive") || seg.equals("iclouddrive") || seg.equals("mobile documents")
                    || seg.equals("com~apple~clouddocs")) return "iCloud Drive";
            if (seg.equals("box sync") || seg.equals("box drive") || seg.startsWith("box-box")) return "Box";
            if (seg.equals("box") && k > 0 && abs.getRoot() != null
                    && abs.getRoot().resolve(abs.subpath(0, k)).equals(home.toAbsolutePath().normalize())) return "Box";
            if (seg.equals("cloudstorage")) cloud = true;   // macOS folder for all such services; name it if a later part does
        }
        if (cloud) return "a cloud storage service";
        return null;
    }

    /**
     * Print a note (once per folder) when ctoapi writes respondent data into a synced folder.
     * Returns the service name, or "" when the folder is not synced.
     */
    static String noteSynced(Path target, String what) { return noteSynced(target, what, false); }

    /** isFolder: the target is a folder to write into (it may not exist yet), not a file. */
    static String noteSynced(Path target, String what, boolean isFolder) {
        Path folder = isFolder || Files.isDirectory(target) ? target : target.toAbsolutePath().getParent();
        if (folder == null) return "";
        String by = syncedBy(folder);
        if (by == null) return "";
        String key = folder.toAbsolutePath().normalize().toString();
        if (noted.add(key) && !Out.quiet) {
            Out.line("{txt}note: " + Out.smclSafe(key.replace('\\', '/')) + " is synced by " + by + ", so the "
                    + what + " saved there are also copied to the cloud. If your data protection plan does not"
                    + " allow that, save to a folder outside it.");
        }
        return by;
    }

    // ---------------------------------------------------------------- fingerprint

    /** Where ctoapi.jar was loaded from, or null. */
    static Path jar() {
        try {
            java.net.URL u = Safety.class.getProtectionDomain().getCodeSource().getLocation();
            Path p = Paths.get(u.toURI());
            return Files.isRegularFile(p) ? p : null;
        } catch (Exception e) {
            return null;
        }
    }

    static String sha256(Path p) throws IOException {
        try (InputStream in = Files.newInputStream(p)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[65536];
            int k;
            while ((k = in.read(buf)) > 0) md.update(buf, 0, k);
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 not available");
        }
    }

    // ---------------------------------------------------------------- entries

    /** Internal entry for the ado-files: pathcheck "path=..." "what=..." -> r(synced). */
    static void pathcheck(Args a) throws ApiException {
        Path p = Main.path(a.need("path", "a path"));
        Out.local("_ctoapi_synced", noteSynced(p, a.get("what", "files"), a.flag("folder")));
    }

    static void version(Args a) {
        Out.local("_ctoapi_version", Version.VERSION);
        Out.local("_ctoapi_date", Version.DATE);
        Out.local("_ctoapi_java", Tls.javaVersion());
        Out.local("_ctoapi_tls_allowed", String.join(" ", Tls.allowed()));
        Path j = jar();
        Out.local("_ctoapi_jar", j == null ? "" : j.toString().replace('\\', '/'));
        String h = "";
        if (j != null) try { h = sha256(j); } catch (IOException e) { h = ""; }
        Out.local("_ctoapi_sha256", h);
    }
}

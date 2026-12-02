package ctoapi;

/**
 * javacall entry points. Each takes "key=value" arguments from the ado-file and
 * returns a Stata return code (0 on success). Errors are shown in the Results
 * window here, so the ado-file only has to exit with the code.
 */
public final class Main {

    private Main() {}

    interface Body { void run(Args a) throws Exception; }

    /** Stata's current working directory, passed by the ado-file on every call. */
    static String pwd = null;

    /**
     * A file path as the user meant it: a leading ~ is the home folder, both \ and / separate
     * folders, and relative paths are taken from Stata's working directory (c(pwd)), not from
     * the folder Java happened to start in.
     */
    static java.nio.file.Path path(String s) {
        java.nio.file.Path p = java.nio.file.Paths.get(typed(s, System.getProperty("user.home", "")));
        if (p.isAbsolute() || pwd == null || pwd.isEmpty()) return p;
        return java.nio.file.Paths.get(typed(pwd, "")).resolve(p).normalize();
    }

    /**
     * The path text made ready for any system: ~ expanded, every \ turned into /, and a doubled
     * slash inside the path taken as one (a leading // of a network path is kept).
     */
    static String typed(String s, String home) {
        String t = s == null ? "" : s.trim();
        if (t.startsWith("~") && home != null && !home.isEmpty()
                && (t.length() == 1 || t.charAt(1) == '/' || t.charAt(1) == '\\')) t = home + t.substring(1);
        t = t.replace('\\', '/');
        while (t.indexOf("//", 1) >= 0) t = t.charAt(0) + t.substring(1).replace("//", "/");
        return t;
    }

    static int run(String[] argv, Body body) {
        Args a = new Args(argv);
        Out.verbose = a.flag("verbose");
        Out.quiet = a.flag("quietly");
        if (a.has("pwd")) pwd = a.get("pwd");
        Out.setNames.clear();
        try {
            Http.gzipReplies = 0;
            Http.bytesIn = 0;
            Http.sleptMs = 0;
            long t0 = System.nanoTime();
            body.run(a);
            if (Http.gzipReplies > 0) Out.local("_ctoapi_compressed", Http.gzipReplies);
            if (Http.bytesIn > 0) {
                Out.local("_ctoapi_bytes", Http.bytesIn);
                Out.local("_ctoapi_seconds", String.format(java.util.Locale.ROOT, "%.1f", Math.max(0, (System.nanoTime() - t0) / 1e9 - Http.sleptMs / 1000.0)));
                if (Http.sleptMs >= 1000) Out.local("_ctoapi_waited", String.format(java.util.Locale.ROOT, "%.0f", Http.sleptMs / 1000.0));
            }
            Out.publishNames();
            return 0;
        } catch (ApiException.Break e) {
            return 1;
        } catch (ApiException e) {
            Out.error(e.getMessage());
            Out.local("_ctoapi_http", e.status);
            Out.publishNames();
            return e.rc;
        } catch (OutOfMemoryError e) {
            Out.error("Java ran out of memory; increase it with {bf:set java_heapmax} (for example 4g) and restart Stata");
            return 909;
        } catch (Throwable t) {
            Out.error("ctoapi internal error: " + Out.smclSafe(String.valueOf(t)));
            if (Out.verbose) {
                for (StackTraceElement el : t.getStackTrace()) Out.line("{txt}    at " + Out.smclSafe(el.toString()));
            }
            return 9999;
        }
    }

    // --------------------------------------------------------------- session
    public static int connect(String[] a)    { return run(a, CmdConnect::connect); }
    public static int disconnect(String[] a) { return run(a, CmdConnect::disconnect); }
    public static int status(String[] a)     { return run(a, CmdConnect::status); }
    public static int login(String[] a)      { return run(a, CmdLogin::login); }

    // --------------------------------------------------------------- forms
    public static int data(String[] a)        { return run(a, CmdData::data); }
    public static int attachments(String[] a) { return run(a, CmdAttach::attachments); }

    // --------------------------------------------------------------- lists and admin
    public static int list(String[] a)     { return run(a, CmdAdmin::list); }
    public static int users(String[] a)    { return run(a, CmdAdmin::users); }
    public static int role(String[] a)     { return run(a, CmdAdmin::role); }
    public static int workflow(String[] a) { return run(a, CmdAdmin::workflow); }

    // --------------------------------------------------------------- datasets
    public static int dataset(String[] a) { return run(a, CmdDataset::dataset); }
    public static int record(String[] a)  { return run(a, CmdDataset::record); }

    // --------------------------------------------------------------- AI, server, raw
    public static int ai(String[] a)      { return run(a, CmdAi::ai); }
    public static int server(String[] a)  { return run(a, CmdServer::server); }
    public static int request(String[] a) { return run(a, CmdServer::request); }

    // --------------------------------------------------------------- form definitions
    public static int form(String[] a)      { return run(a, CmdForm::codebook); }
    public static int applyform(String[] a) { return run(a, CmdForm::apply); }
    public static int formprobe(String[] a) { return run(a, Probe::run); }
    public static int formfetch(String[] a) { return run(a, ServerForm::run); }
    public static int formdocs(String[] a) { return run(a, ServerForm::docs); }
    public static int formattached(String[] a) { return run(a, ServerForm::attached); }
    public static int formreview(String[] a) { return run(a, FormDocs::review); }
    public static int formdofile(String[] a) { return run(a, FormDocs::dofile); }

    public static int version(String[] a)   { return run(a, Safety::version); }
    public static int pathcheck(String[] a) { return run(a, Safety::pathcheck); }
    // --------------------------------------------------------------- fieldwork files and local times
    public static int rezone(String[] a)   { return run(a, Rezone::run); }
    public static int paradata(String[] a) { return run(a, Fieldwork::paradata); }
    public static int comments(String[] a) { return run(a, Fieldwork::comments); }
    public static int sensors(String[] a)  { return run(a, Sensors::run); }
    /** Internal: the current time in UTC as a Stata %tc value (r(utc)); Stata itself only knows the local clock. */
    public static int utcnow(String[] a) {
        return run(a, x -> Out.local("_ctoapi_utc", System.currentTimeMillis() + 315619200000L));
    }
}

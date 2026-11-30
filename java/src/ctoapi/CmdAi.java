package ctoapi;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * ctoapi ai submit | status | cancel: batch AI transcription and translation.
 *   POST   /api/v2/ai/batch            (Idempotency-Key header)
 *   GET    /api/v2/ai/batch/{runId}
 *   DELETE /api/v2/ai/batch/{runId}
 */
final class CmdAi {

    private CmdAi() {}

    static void ai(Args a) throws ApiException {
        String sub = a.need("sub", "a subcommand").toLowerCase();
        switch (sub) {
            case "submit": submit(a); break;
            case "status": {
                String run = a.need("runid", "a run ID");
                Object o = a.flag("wait") ? poll(run, a.integer("every", 60)) : status(run);
                show(o);
                break;
            }
            case "cancel": {
                String run = a.need("runid", "a run ID");
                Object o = Http.send(Http.delete(Api.AI_BATCH + "/" + Http.seg(run))).json();
                Out.line("{txt}" + Out.smclSafe(nz(Json.getString(o, "message"), "Cancellation requested for run " + run)));
                Out.note("check progress with {bf:ctoapi ai status " + Out.smclSafe(run) + "}");
                Out.local("_ctoapi_status", nz(Json.getString(o, "status"), ""));
                Out.local("_ctoapi_json", Json.write(o));
                break;
            }
            default: throw new ApiException("unknown ai subcommand " + sub);
        }
    }

    private static void submit(Args a) throws ApiException {
        List<String> forms = a.words("forms");
        if (forms.isEmpty()) throw new ApiException("forms() is required");
        if (forms.size() > 100) throw new ApiException("at most 100 forms per batch");
        boolean tr = a.flag("transcribe"), tt = a.flag("translatetext"), ts = a.flag("translatetranscripts");
        if (!tr && !tt && !ts) throw new ApiException("choose at least one of transcribe, translatetext, translatetranscripts");
        String lang = a.get("language");
        if ((tt || ts) && lang == null) throw new ApiException("language() is required for translation");
        if (lang != null && lang.length() > 64) throw new ApiException("language() can be at most 64 characters");

        LinkedHashMap<String, Object> caps = Json.obj("transcribeAudio", tr, "translateText", tt, "translateTranscripts", ts);
        LinkedHashMap<String, Object> scope = new LinkedHashMap<>();
        if (a.has("from")) scope.put("fromMs", Args.wholeNumber(a.get("from"), "from()"));
        if (a.has("until")) scope.put("untilMs", Args.wholeNumber(a.get("until"), "until()"));
        List<String> uuids = a.words("uuids");
        if (!uuids.isEmpty()) scope.put("uuids", new ArrayList<Object>(uuids));

        LinkedHashMap<String, Object> fieldScope = new LinkedHashMap<>();
        if (a.has("textfields")) fieldScope.put("text", selection(a.words("textfields")));
        if (a.has("audiofields")) fieldScope.put("audio", selection(a.words("audiofields")));

        LinkedHashMap<String, Object> policy = new LinkedHashMap<>();
        for (String k : a.words("reprocess")) {
            switch (k.toLowerCase()) {
                case "transcriptions": policy.put("transcriptions", "REPROCESS"); break;
                case "texttranslations": policy.put("textTranslations", "REPROCESS"); break;
                case "transcripttranslations": policy.put("transcriptTranslations", "REPROCESS"); break;
                case "all":
                    policy.put("transcriptions", "REPROCESS");
                    policy.put("textTranslations", "REPROCESS");
                    policy.put("transcriptTranslations", "REPROCESS");
                    break;
                default: throw new ApiException("reprocess() takes transcriptions, texttranslations, transcripttranslations or all");
            }
        }

        List<Object> items = new ArrayList<>();
        for (String f : forms) {
            LinkedHashMap<String, Object> it = Json.obj("formId", f, "capabilities", caps);
            if (lang != null) it.put("targetLanguage", lang);
            if (!fieldScope.isEmpty()) it.put("fieldScope", fieldScope);
            if (!policy.isEmpty()) it.put("existingResultPolicy", policy);
            if (!scope.isEmpty()) it.put("submissionScope", scope);
            items.add(it);
        }
        String key = a.get("idempotencykey");
        if (key == null) key = UUID.randomUUID().toString();
        if (key.length() > 255) throw new ApiException("key() can be at most 255 characters (it is the repeat-protection key, also called an idempotency key)");

        // safe to retry: the idempotency key returns the same run instead of a second one
        Object o = Http.send(Http.post(Api.AI_BATCH).header("Idempotency-Key", key)
                .json(Json.obj("items", items)).safeToRetry()).json();
        String run = Json.getString(o, "runId");
        String acc = nz(Json.getString(o, "acceptedItems"), "?");
        Out.line("{txt}AI run {res}" + Out.smclSafe(run) + "{txt} accepted for {res}" + Out.smclSafe(acc)
                + "{txt} " + ("1".equals(acc) ? "form" : "forms") + "; status {res}" + Out.smclSafe(nz(Json.getString(o, "status"), "?")));
        Out.note("the results are added as comments on the submissions; this uses the server's AI credits (paid allowance)");
        Out.local("_ctoapi_runid", run);
        Out.local("_ctoapi_idempotencykey", key);
        Out.local("_ctoapi_status", nz(Json.getString(o, "status"), ""));
        Out.local("_ctoapi_json", Json.write(o));
        if (a.flag("wait") && run != null) show(poll(run, a.integer("every", 60)));
    }

    private static Map<String, Object> selection(List<String> fields) {
        if (fields.size() == 1) {
            String w = fields.get(0).toUpperCase();
            if (w.equals("ALL") || w.equals("_ALL")) return Json.obj("mode", "ALL");
            if (w.equals("NONE")) return Json.obj("mode", "NONE");
        }
        return Json.obj("mode", "SPECIFIC", "fields", new ArrayList<Object>(fields));
    }

    private static Object status(String run) throws ApiException {
        return Http.send(Http.get(Api.AI_BATCH + "/" + Http.seg(run))).json();
    }

    /** Poll until done is true (the guide suggests checking every 30-60 seconds). */
    private static Object poll(String run, int everySeconds) throws ApiException {
        int every = Math.max(30, everySeconds);
        Object o = status(run);
        String lastLine = "";
        while (!Boolean.TRUE.equals(Json.get(o, "done"))) {
            String line = Out.smclSafe("preparation " + nz(Json.getString(o, "status"), "?") + ", processing "
                    + nz(Json.getString(o, "executionStatus"), "?") + "; tasks done " + nz(Json.getString(o, "tasksDone"), "0")
                    + ", pending " + nz(Json.getString(o, "tasksPending"), "0"));
            if (!line.equals(lastLine)) Out.progressNote(line);
            lastLine = line;
            String code = Json.getString(o, "blockedCode");
            if (code != null && !code.isEmpty()) {
                Out.note("processing is blocked (" + Out.smclSafe(code) + "): " + Out.smclSafe(nz(Json.getString(o, "guidance"), "")));
                if (!code.equals("provider_throttled")) break;   // needs a person to act; stop waiting
            }
            Http.sleep(every * 1000L);
            o = status(run);
        }
        return o;
    }

    private static void show(Object o) {
        String[][] f = {
            {"runId", "Run"}, {"status", "Preparation"}, {"executionStatus", "Processing"}, {"done", "Done"},
            {"acceptedItems", "Forms"}, {"itemsCompleted", "Forms prepared"}, {"totalEnqueued", "Tasks queued"},
            {"tasksDone", "Tasks done"}, {"tasksPending", "Tasks pending"}, {"tasksClaimed", "Tasks running"},
            {"tasksFailed", "Tasks failed"}, {"tasksSkipped", "Tasks skipped"}, {"blockedCode", "Blocked"},
            {"guidance", "What to do"}, {"lastError", "Last error"}};
        for (String[] s : f) {
            String v = Json.getString(o, s[0]);
            Out.local("_ctoapi_" + s[0].toLowerCase(), v == null ? "" : v);
            if (v == null || v.isEmpty()) continue;
            if (s[0].equals("done")) v = v.equals("1") ? "yes" : "no";
            Out.line(String.format("{txt}  %-15s {res}%s", s[1] + ":", Out.smclSafe(v)));
        }
        Out.local("_ctoapi_json", Json.write(o));
    }

    private static String nz(String s, String d) { return (s == null || s.isEmpty()) ? d : s; }
}

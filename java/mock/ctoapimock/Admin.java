package ctoapimock;

import ctoapimock.lib.Json;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static ctoapimock.MockServer.LOCK;
import static ctoapimock.MockServer.err;
import static ctoapimock.MockServer.ok;

/** Groups, roles, teams, users, workflow profiles and AI batches in the mock server. */
final class Admin {

    private Admin() {}

    static final List<String> ROLES = List.of("admin", "form_manager", "data_manager", "enumerator", "supervisor");

    static MockServer.Reply groups(Map<String, String> q) {
        List<Object> all = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            LinkedHashMap<String, Object> g = Json.obj("id", new Json.Num(Integer.toString(i)), "title", "Group " + i,
                    "parentGroupId", new Json.Num("1"), "createdOn", "2025-02-25T15:38:5" + i + "Z");
            if (q.containsKey("parentGroupId") && !q.get("parentGroupId").equals("1")) continue;
            all.add(g);
        }
        int limit = MockServer.limitOf(q);
        if (limit < 1 || limit > MockServer.maxLimit) return err(400, "Invalid limit value. Must be between 1 and 1000.");
        return MockServer.page(all, q, limit, o -> Json.scalarText(Json.asObject(o).get("id")));
    }

    static MockServer.Reply roles(List<String> s, Map<String, String> q) {
        if (s.size() == 2) {
            if (!ROLES.contains(s.get(1))) return err(404, "Role not found");
            // shaped like a real server's reply (an administrator role on a real server, 28 Nov 2026), plus the older flat permissions
            List<Object> groups = new ArrayList<>();
            groups.add(Json.obj("groupId", new Json.Num("1"), "groupTitle", "The root or home group (outside all groups)", "isSharedGroup", false,
                    "permissions", Json.obj("forms", Json.obj("seeForms", true, "downloadData", true, "deleteForms", false),
                            "datasets", Json.obj("seeServerDatasets", true, "deleteServerDatasets", false))));
            return ok(Json.obj("roleId", s.get(1), "createdBy", "", "createdOn", "2026-12-01T15:20:03.000Z", "permissions", Json.obj("forms:read", true, "datasets:read", true),
                    "systemPermissions", Json.obj("userManagement", Json.obj("add", true, "edit", true, "delete", false)),
                    "groupPermissions", groups));
        }
        List<Object> all = new ArrayList<>();
        for (String r : ROLES) all.add(Json.obj("id", r, "name", r.replace('_', ' ')));
        return MockServer.page(all, q, Math.max(1, MockServer.limitOf(q)), o -> Json.scalarText(Json.asObject(o).get("id")));
    }

    static MockServer.Reply teams(Map<String, String> q) {
        String p = q.get("paused");
        List<Object> out = new ArrayList<>();
        if (p == null || p.equals("false")) { out.add("team-1"); out.add("team-2"); }
        if (p == null || p.equals("true")) out.add("team-paused");
        return ok(out);
    }

    // ------------------------------------------------------------ users

    static MockServer.Reply users(String method, List<String> s, Map<String, String> q, byte[] body, Multipart mp) {
        synchronized (LOCK) {
            if (s.size() == 1) {
                if (method.equals("GET")) {
                    List<Object> all = new ArrayList<>();
                    for (Map<String, Object> u : MockServer.users.values()) {
                        if (q.containsKey("roleId") && !q.get("roleId").equals(Json.scalarText(u.get("roleId")))) continue;
                        all.add(u);
                    }
                    return MockServer.page(all, q, Math.max(1, MockServer.limitOf(q)), o -> Json.scalarText(Json.asObject(o).get("username")));
                }
                if (method.equals("POST")) {
                    Map<String, Object> in = Json.asObject(Json.parse(utf8(body)));
                    if (!in.containsKey("username") || in.get("username") == Json.NULL) return err(500, "Internal Server Error");
                    String res = createUser(in);
                    if (res.startsWith("409")) return err(409, res.substring(4));
                    if (res.startsWith("400")) return err(400, res.substring(4));
                    return ok(MockServer.users.get(res));
                }
            }
            if (s.size() >= 2 && s.get(1).equals("bulk")) {
                if (s.size() == 2 && method.equals("DELETE")) {
                    Object o = Json.parse(utf8(body));
                    List<Object> names = Json.asArray(o);
                    if (names == null) names = Json.asArray(Json.get(o, "usernames"));
                    if (names == null || names.isEmpty()) return err(400, "Empty or invalid usernames");
                    List<Object> deleted = new ArrayList<>(), failed = new ArrayList<>();
                    for (Object n : names) {
                        if (MockServer.users.remove(n.toString()) != null) deleted.add(n.toString());
                        else failed.add(Json.obj("username", n.toString(), "reason", "User does not exist"));
                    }
                    return ok(Json.obj("deleted", deleted, "failures", failed));
                }
                List<Map<String, Object>> items = new ArrayList<>();
                if (s.size() == 3 && s.get(2).equals("file")) {
                    if (mp == null || mp.file("file") == null) return err(400, "The file is missing");
                    ctoapimock.lib.Table t = ctoapimock.lib.Csv.parse(utf8(mp.file("file")));
                    if (t.indexOf("username") < 0) return err(400, "Missing the username column");
                    for (int r = 0; r < t.nrow(); r++) {
                        LinkedHashMap<String, Object> m = new LinkedHashMap<>();
                        for (int c = 0; c < t.ncol(); c++) if (!t.get(r, c).isEmpty()) m.put(t.columns.get(c), t.get(r, c));
                        items.add(m);
                    }
                } else if (s.size() == 3 && s.get(2).equals("json")) {
                    List<Object> arr = Json.asArray(Json.parse(utf8(body)));
                    if (arr == null || arr.isEmpty()) return err(400, "User list cannot be empty");
                    for (Object o : arr) items.add(Json.asObject(o));
                } else {
                    return err(404, "Not found");
                }
                boolean create = method.equals("POST");
                boolean upsert = "true".equals(q.get("upsert"));
                List<Object> okList = new ArrayList<>(), failed = new ArrayList<>();
                for (Map<String, Object> it : items) {
                    String u = Json.scalarText(it.get("username"));
                    String res;
                    if (create || (upsert && !MockServer.users.containsKey(u))) res = createUser(it);
                    else res = updateUser(u, it);
                    if (res.startsWith("4")) failed.add(Json.obj("username", u, "reason", res.substring(4)));
                    else okList.add(u);
                }
                return ok(Json.obj(create ? "created" : "updated", okList, "failures", failed));
            }
            String u = s.get(1);
            Map<String, Object> user = MockServer.users.get(u);
            switch (method) {
                case "GET":
                    return user == null ? err(404, "User with username '" + u + "' does not exist.") : ok(user);
                case "PUT": {
                    if (user == null) return err(404, "User with username '" + u + "' does not exist.");
                    String res = updateUser(u, Json.asObject(Json.parse(utf8(body))));
                    return res.startsWith("400") ? err(400, res.substring(4)) : ok(MockServer.users.get(u));
                }
                case "DELETE":
                    if (user == null) return err(404, "User does not exist");
                    MockServer.users.remove(u);
                    return ok(Json.obj("success", true));
                default: return err(405, "Method not allowed");
            }
        }
    }

    static String createUser(Map<String, Object> in) {
        String u = Json.scalarText(in.get("username")).trim();
        if (u.isEmpty()) return "400 Username is required.";
        String role = in.get("roleId") == null ? "" : Json.scalarText(in.get("roleId"));
        if (role.isEmpty()) return "400 The role is required.";
        if (!ROLES.contains(role)) return "400 Role with ID '" + role + "' does not exist.";
        if (!role.equals("enumerator") && !u.contains("@")) return "400 The username must be an email address for this role.";
        if (MockServer.users.containsKey(u)) return "409 User with username '" + u + "' already exists.";
        String opt = in.get("passwordOption") == null ? "SET_NOW" : Json.scalarText(in.get("passwordOption"));
        if (opt.equals("SET_NOW")) {
            String pw = in.get("password") == null ? "" : Json.scalarText(in.get("password"));
            if (pw.isEmpty()) return "400 The password is required.";
            // test users named pwcheck...: the password must arrive exactly as Pw$abc-12345
            if (Json.scalarText(in.get("username")).startsWith("pwcheck") && !pw.equals("Pw$abc-12345")) {
                return "400 The password did not arrive as typed (test server expects Pw$abc-12345 for pwcheck users).";
            }
            if (!pw.equals(Json.scalarText(in.get("confirmPassword")))) return "400 Password and confirm password do not match.";
        }
        MockServer.users.put(u, Json.obj("username", u, "roleId", role));
        return u;
    }

    static String updateUser(String u, Map<String, Object> in) {
        if (!MockServer.users.containsKey(u)) return "404 User does not exist";
        boolean hasRole = in.get("roleId") != null, hasPw = in.get("password") != null;
        if (!hasRole && !hasPw) return "400 At least one field (password or roleId) must be provided for update.";
        if (hasPw && !Json.scalarText(in.get("password")).equals(Json.scalarText(in.get("confirmPassword")))) {
            return "400 Password and confirm password do not match.";
        }
        if (hasRole) {
            String role = Json.scalarText(in.get("roleId"));
            if (!ROLES.contains(role)) return "400 Role with ID '" + role + "' does not exist.";
            MockServer.users.get(u).put("roleId", role);
        }
        return u;
    }

    // ------------------------------------------------------------ workflow profiles

    /** Whether the plan includes the screen-customising parts of workflow profiles (/mock/wfplan?premium=0 turns it off). */
    static volatile boolean wfPremium = true;
    /** A server that still uses default device configurations: every write gets 409 (/mock/wflegacy?on=1). */
    static volatile boolean wfLegacy = false;

    /** The sections of a config that only a plan with workflow profiles may change: all but mobile.setup. */
    static List<String> premiumSections(Object config) {
        List<String> out = new ArrayList<>();
        Map<String, Object> c = Json.asObject(config);
        if (c == null) return out;
        for (Map.Entry<String, Object> e : c.entrySet()) {
            if (e.getValue() == null || e.getValue() == Json.NULL) continue;
            if (!e.getKey().equals("mobile")) { out.add(e.getKey()); continue; }
            Map<String, Object> m = Json.asObject(e.getValue());
            if (m != null) for (Map.Entry<String, Object> me : m.entrySet())
                if (me.getValue() != null && me.getValue() != Json.NULL && !me.getKey().equals("setup") && !me.getKey().equals("device_settings"))
                    out.add("mobile." + me.getKey());
        }
        return out;
    }

    static MockServer.Reply profiles(String method, List<String> s, byte[] body) {
        synchronized (LOCK) {
            if (wfLegacy && !method.equals("GET"))
                return err(409, "This server still uses default device configurations. Switch it to workflow profiles first.");
            if (s.size() == 1) {
                if (method.equals("GET")) return ok(new ArrayList<Object>(MockServer.profiles.values()));
                if (method.equals("POST")) {
                    Map<String, Object> in = Json.asObject(Json.parse(utf8(body)));
                    String name = in.get("name") == null ? "" : Json.scalarText(in.get("name")).trim();
                    if (name.isEmpty()) return err(400, "Profile name is required.");
                    for (Map<String, Object> p : MockServer.profiles.values()) {
                        if (Json.scalarText(p.get("name")).equals(name)) {
                            return err(400, "A workflow profile with the name &#39;" + name + "&#39; already exists. Please choose a different name.");
                        }
                    }
                    if (!wfPremium && !premiumSections(in.get("config")).isEmpty())
                        return err(403, "Workflow profiles are not enabled on this server, so these sections cannot be changed: "
                                + String.join(", ", premiumSections(in.get("config"))) + ".");
                    int id = MockServer.nextProfile++;
                    String now = Instant.now().toString();
                    LinkedHashMap<String, Object> p = Json.obj("id", new Json.Num(Integer.toString(id)), "name", name,
                            "description", in.get("description"), "config", in.getOrDefault("config", Json.obj()),
                            "createdAt", now, "updatedAt", now, "version", new Json.Num("1"), "editable", true);
                    MockServer.profiles.put(id, p);
                    return MockServer.json(201, p);
                }
            }
            if (s.size() == 3 && s.get(1).equals("roles")) {
                String role = s.get(2);
                if (!ROLES.contains(role)) return err(404, "Role with id '" + role + "' does not exist.");
                switch (method) {
                    case "GET": {
                        Integer pid = MockServer.roleProfile.get(role);
                        if (pid == null) return ok(Json.obj("success", true, "message", "No workflow profile attached to this role."));
                        return ok(MockServer.profiles.get(pid));
                    }
                    case "PUT": {
                        Object w = Json.get(Json.parse(utf8(body)), "workflowProfileId");
                        if (w == null) return err(400, "'workflowProfileId' is required in the request body.");
                        int pid = Integer.parseInt(Json.scalarText(w));
                        if (!MockServer.profiles.containsKey(pid)) return err(404, "Workflow profile with id '" + pid + "' does not exist.");
                        MockServer.roleProfile.put(role, pid);
                        return ok(Json.obj("success", true, "message", "Workflow profile attached to role successfully."));
                    }
                    case "DELETE":
                        MockServer.roleProfile.remove(role);
                        return ok(Json.obj("success", true, "message", "Workflow profile detached from role successfully."));
                    default: return err(405, "Method not allowed");
                }
            }
            if (s.size() == 2) {
                int id;
                try { id = Integer.parseInt(s.get(1)); } catch (NumberFormatException e) { return err(400, "Invalid ID"); }
                Map<String, Object> p = MockServer.profiles.get(id);
                if (p == null) return err(404, "Workflow profile with id '" + id + "' does not exist.");
                switch (method) {
                    case "GET": return ok(p);
                    case "PUT": {
                        Map<String, Object> in = Json.asObject(Json.parse(utf8(body)));
                        String name = in.get("name") == null ? "" : Json.scalarText(in.get("name")).trim();
                        if (name.isEmpty()) return err(400, "Profile name is required.");
                        // expectedVersion: refused when the stored profile has moved on since it was read
                        Object ev = in.get("expectedVersion");
                        if (ev != null && ev != Json.NULL && !Json.scalarText(ev).equals(Json.scalarText(p.get("version"))))
                            return MockServer.json(409, Json.obj("error", Json.obj("code", new Json.Num("409"), "message",
                                    "Workflow profile '" + Json.scalarText(p.get("name")) + "' has been changed since you opened it, so your changes were not saved. "
                                    + "Reload it and make your changes again.", "responseObject", Json.obj("currentVersion", p.get("version")))));
                        if (!wfPremium && !premiumSections(in.get("config")).isEmpty())
                            return err(403, "Workflow profiles are not enabled on this server, so these sections cannot be changed: "
                                    + String.join(", ", premiumSections(in.get("config"))) + ".");
                        p.put("name", name);
                        if (in.get("description") != null && in.get("description") != Json.NULL) p.put("description", in.get("description"));
                        if (in.get("config") != null && in.get("config") != Json.NULL) {
                            // a config with no mobile part keeps the stored mobile part (SurveyCTO 2.86)
                            Map<String, Object> nc = Json.asObject(in.get("config"));
                            Object keep = Json.get(p.get("config"), "mobile");
                            if (nc != null && !nc.containsKey("mobile") && keep != null) nc.put("mobile", keep);
                            p.put("config", in.get("config"));
                        }
                        p.put("updatedAt", Instant.now().toString());
                        p.put("version", new Json.Num(Integer.toString(Integer.parseInt(Json.scalarText(p.get("version"))) + 1)));
                        return ok(p);
                    }
                    case "DELETE":
                        if (MockServer.roleProfile.containsValue(id)) {
                            return err(409, "Cannot delete workflow profile '" + Json.scalarText(p.get("name"))
                                    + "' because it is attached to one or more roles. Detach it from all roles first.");
                        }
                        MockServer.profiles.remove(id);
                        return ok(Json.obj("success", true, "message", "Workflow profile deleted successfully."));
                    default: return err(405, "Method not allowed");
                }
            }
            return err(404, "Not found");
        }
    }

    // ------------------------------------------------------------ AI

    static MockServer.Reply ai(String method, List<String> s, byte[] body, String idemKey) {
        synchronized (LOCK) {
            if (s.size() == 2 && s.get(1).equals("batch") && method.equals("POST")) {
                String b = utf8(body);
                Map<String, Object> in = Json.asObject(Json.parse(b));
                List<Object> items = in == null ? null : Json.asArray(in.get("items"));
                if (items == null || items.isEmpty()) return err(400, "Request must include at least one item.");
                for (Object it : items) {
                    Map<String, Object> m = Json.asObject(it);
                    for (String k : m.keySet()) {
                        if (!List.of("formId", "capabilities", "targetLanguage", "fieldScope", "existingResultPolicy", "submissionScope").contains(k)) {
                            return err(400, "Unknown property in AI batch item: '" + k + "'.");
                        }
                    }
                    if (MockServer.submissions(Json.scalarText(m.get("formId"))) == null) return err(404, "A named form does not exist.");
                    boolean translate = Boolean.TRUE.equals(Json.get(m, "capabilities.translateText"))
                            || Boolean.TRUE.equals(Json.get(m, "capabilities.translateTranscripts"));
                    if (translate && m.get("targetLanguage") == null) return err(400, "targetLanguage is required for translation.");
                }
                if (idemKey != null && !idemKey.isBlank()) {
                    Object[] prev = MockServer.aiKeys.get(idemKey);
                    if (prev != null) {
                        if (!prev[1].equals(b)) return err(409, "The Idempotency-Key was already used for different work.");
                        return MockServer.json(202, Json.obj("runId", new Json.Num(prev[0].toString()), "status", "PENDING",
                                "acceptedItems", new Json.Num(Integer.toString(items.size()))));
                    }
                }
                int run = MockServer.nextRun++;
                MockServer.aiRuns.put(run, new int[] {0, 0});
                if (idemKey != null && !idemKey.isBlank()) MockServer.aiKeys.put(idemKey, new Object[] {run, b});
                return MockServer.json(202, Json.obj("runId", new Json.Num(Integer.toString(run)), "status", "PENDING",
                        "acceptedItems", new Json.Num(Integer.toString(items.size()))));
            }
            if (s.size() == 3 && s.get(1).equals("batch")) {
                int run;
                try { run = Integer.parseInt(s.get(2)); } catch (NumberFormatException e) { return err(403, "Forbidden"); }
                int[] st = MockServer.aiRuns.get(run);
                if (st == null) return err(403, "The run does not exist or belongs to another user.");
                if (method.equals("DELETE")) {
                    st[1] = 1;
                    return ok(Json.obj("runId", new Json.Num(Integer.toString(run)), "status", "CANCELLED", "acceptedItems", new Json.Num("1"),
                            "message", "Cancel requested. Already queued AI tasks may still run; no additional work will be queued."));
                }
                if (method.equals("GET")) {
                    st[0]++;
                    boolean done = st[0] >= 2 || st[1] == 1;
                    return ok(Json.obj("runId", new Json.Num(Integer.toString(run)),
                            "status", st[1] == 1 ? "CANCELLED" : (st[0] >= 1 ? "DONE" : "RUNNING"),
                            "executionStatus", st[1] == 1 ? "CANCELLED" : (done ? "SUCCEEDED" : "RUNNING"),
                            "done", done, "executionDone", done, "acceptedItems", new Json.Num("1"),
                            "itemsCompleted", new Json.Num("1"), "totalEnqueued", new Json.Num("8"),
                            "tasksDone", new Json.Num(done ? "8" : "3"), "tasksPending", new Json.Num(done ? "0" : "5"),
                            "tasksClaimed", new Json.Num("0"), "tasksFailed", new Json.Num("0"), "tasksSkipped", new Json.Num("0"),
                            "blockedCode", Json.NULL, "items", new ArrayList<Object>()));
                }
            }
            return err(404, "Not found");
        }
    }

    static String utf8(byte[] b) { return new String(b, StandardCharsets.UTF_8); }
}

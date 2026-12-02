package ctoapimock;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/**
 * The practice form "village": one small, consistent survey made for the step-by-step guides.
 * Six household interviews; household members (name, age, sex); the plots each member farms
 * (a repeat group inside a repeat group); and the things the household owns (a repeat group
 * beside the members). The same answers are served in wide format (numbered columns) and in
 * long format (one file for each level), and they match the questionnaire test/village_form.xlsx,
 * which is built into this jar.
 *
 * 11 members, 8 plots, 6 assets. Mean member age (11 members) is 34.727...; mean plot size 0.975.
 */
final class Village {
    private Village() {}

    // hhid, village, region, interviewer, day of March 2026, minutes the interview took, notes
    static final String[][] HH = {
        {"101", "1", "1", "E01", "2", "42", "Gate is on the river side.\nCall before visiting."},
        {"102", "1", "1", "E01", "2", "25", ""},
        {"103", "2", "2", "E02", "3", "48", "Two households share this yard."},
        {"104", "2", "2", "E02", "4", "12", ""},
        {"105", "1", "1", "E02", "5", "39", ""},
        {"106", "2", "2", "E01", "6", "31", "Respondent is hard of hearing; speak slowly."},
    };
    // for each household: members as name, age, sex (1 Female, 2 Male)
    static final String[][][] MEMBERS = {
        {{"Yusuf", "41", "2"}, {"Amina", "34", "1"}, {"Bilal", "12", "2"}},
        {{"Grace", "29", "1"}},
        {{"Daniel", "52", "2"}, {"Ruth", "47", "1"}},
        {{"Hana", "23", "1"}},
        {{"Omar", "38", "2"}, {"Leila", "36", "1"}, {"Sami", "9", "2"}},
        {{"Maria", "61", "1"}},
    };
    // for each household and member: plots as size (acres), crop (1 Maize, 2 Rice, 3 Beans)
    static final String[][][][] PLOTS = {
        {{}, {{"0.5", "1"}, {"1.2", "2"}}, {}},
        {{{"0.8", "3"}}},
        {{{"2", "1"}}, {{"0.3", "3"}, {"0.6", "2"}}},
        {{}},
        {{{"1.5", "2"}}, {}, {}},
        {{{"0.9", "1"}}},
    };
    // for each household: assets as name, count
    static final String[][][] ASSETS = {
        {{"Bicycle", "2"}, {"Radio", "1"}},
        {},
        {{"Plough", "1"}},
        {{"Radio", "1"}, {"Phone", "2"}},
        {{"Bicycle", "1"}},
        {},
    };
    static final int MAX_MEMBERS = 3, MAX_PLOTS = 2, MAX_ASSETS = 2;

    static String key(int h) { return "uuid:v" + HH[h][0]; }

    /** The household's own answers, without any repeat group. */
    static LinkedHashMap<String, String> head(int h) {
        LinkedHashMap<String, String> m = new LinkedHashMap<>();
        int day = Integer.parseInt(HH[h][4]), mins = Integer.parseInt(HH[h][5]);
        LocalDateTime end = LocalDateTime.of(2026, 3, day, 9 + h, 30, 0);
        m.put("SubmissionDate", end.plusMinutes(2).format(MockServer.CTO));
        m.put("starttime", end.minusMinutes(mins).format(MockServer.CTO));
        m.put("endtime", end.format(MockServer.CTO));
        m.put("deviceid", "collect:tablet" + HH[h][3].substring(2));
        m.put("enum_id", HH[h][3]);
        m.put("hhid", HH[h][0]);
        m.put("village", HH[h][1]);
        m.put("region", HH[h][2]);
        m.put("visit_date", LocalDateTime.of(2026, 3, day, 0, 0).toLocalDate().format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)));
        m.put("consent", "1");
        return m;
    }

    static void tail(LinkedHashMap<String, String> m, int h) {
        m.put("notes", HH[h][6]);
        m.put("instanceID", key(h));
        m.put("KEY", key(h));
        m.put("review_status", "approved");
    }

    /** A member aged 15 or more is asked whether they farm plots. */
    static String hasPlots(int h, int k) {
        if (Integer.parseInt(MEMBERS[h][k][1]) < 15) return "";
        return PLOTS[h][k].length > 0 ? "1" : "0";
    }

    /** Wide format: one row for each household, repeat groups as numbered columns. */
    static List<LinkedHashMap<String, String>> wide() {
        List<LinkedHashMap<String, String>> out = new ArrayList<>();
        for (int h = 0; h < HH.length; h++) {
            LinkedHashMap<String, String> m = head(h);
            for (int k = 0; k < MAX_MEMBERS; k++) {
                boolean has = k < MEMBERS[h].length;
                m.put("member_name_" + (k + 1), has ? MEMBERS[h][k][0] : "");
                m.put("member_age_" + (k + 1), has ? MEMBERS[h][k][1] : "");
                m.put("member_sex_" + (k + 1), has ? MEMBERS[h][k][2] : "");
                m.put("has_plots_" + (k + 1), has ? hasPlots(h, k) : "");
                for (int j = 0; j < MAX_PLOTS; j++) {
                    boolean hp = has && j < PLOTS[h][k].length;
                    m.put("plot_size_" + (k + 1) + "_" + (j + 1), hp ? PLOTS[h][k][j][0] : "");
                    m.put("plot_crop_" + (k + 1) + "_" + (j + 1), hp ? PLOTS[h][k][j][1] : "");
                }
            }
            for (int j = 0; j < MAX_ASSETS; j++) {
                boolean ha = j < ASSETS[h].length;
                m.put("asset_name_" + (j + 1), ha ? ASSETS[h][j][0] : "");
                m.put("asset_count_" + (j + 1), ha ? ASSETS[h][j][1] : "");
            }
            tail(m, h);
            out.add(m);
        }
        return out;
    }

    /**
     * Long format: the main file ("") or the file of one repeat group, for the submissions in rows
     * (those the review and date filters let through). Null for a repeat group the form does not have.
     */
    static List<LinkedHashMap<String, String>> longPart(String part, List<LinkedHashMap<String, String>> rows) {
        if (!(part.isEmpty() || part.equals("members") || part.equals("plots") || part.equals("assets"))) return null;
        List<LinkedHashMap<String, String>> out = new ArrayList<>();
        for (int h = 0; h < HH.length; h++) {
            boolean in = false;
            for (LinkedHashMap<String, String> r : rows) if (key(h).equals(r.get("KEY"))) in = true;
            if (!in) continue;
            if (part.isEmpty()) {
                LinkedHashMap<String, String> m = head(h);
                m.put("SET-OF-members", key(h) + "/members");
                m.put("SET-OF-assets", ASSETS[h].length > 0 ? key(h) + "/assets" : "");
                tail(m, h);
                out.add(m);
            } else if (part.equals("members")) {
                for (int k = 0; k < MEMBERS[h].length; k++) {
                    LinkedHashMap<String, String> m = new LinkedHashMap<>();
                    String mk = key(h) + "/members[" + (k + 1) + "]";
                    m.put("member_name", MEMBERS[h][k][0]);
                    m.put("member_age", MEMBERS[h][k][1]);
                    m.put("member_sex", MEMBERS[h][k][2]);
                    m.put("has_plots", hasPlots(h, k));
                    m.put("SET-OF-plots", PLOTS[h][k].length > 0 ? mk + "/plots" : "");
                    m.put("PARENT_KEY", key(h));
                    m.put("KEY", mk);
                    m.put("SET-OF-members", key(h) + "/members");
                    out.add(m);
                }
            } else if (part.equals("plots")) {
                for (int k = 0; k < MEMBERS[h].length; k++) for (int j = 0; j < PLOTS[h][k].length; j++) {
                    LinkedHashMap<String, String> m = new LinkedHashMap<>();
                    String mk = key(h) + "/members[" + (k + 1) + "]";
                    m.put("plot_size", PLOTS[h][k][j][0]);
                    m.put("plot_crop", PLOTS[h][k][j][1]);
                    m.put("PARENT_KEY", mk);
                    m.put("KEY", mk + "/plots[" + (j + 1) + "]");
                    m.put("SET-OF-plots", mk + "/plots");
                    out.add(m);
                }
            } else {
                for (int j = 0; j < ASSETS[h].length; j++) {
                    LinkedHashMap<String, String> m = new LinkedHashMap<>();
                    m.put("asset_name", ASSETS[h][j][0]);
                    m.put("asset_count", ASSETS[h][j][1]);
                    m.put("PARENT_KEY", key(h));
                    m.put("KEY", key(h) + "/assets[" + (j + 1) + "]");
                    m.put("SET-OF-assets", key(h) + "/assets");
                    out.add(m);
                }
            }
        }
        return out;
    }
}

package ctoapi;

/**
 * Every SurveyCTO endpoint path used by ctoapi, in one place.
 *
 * Source: SurveyCTO's OpenAPI specifications for Server API v1 (7 operations) and
 * v2 (46 operations), November 2026. When SurveyCTO publishes a new version, compare
 * its paths with this list (the self-test also checks that every documented operation
 * is called). Paths ending in "/" take an ID appended by the caller.
 */
final class Api {

    private Api() {}

    // ---------------------------------------------------------------- Server API v1
    /** GET {formID}[/{repeatName}]: long-format CSV. */
    static final String V1_LONG_CSV = "/api/v1/forms/data/csv/";
    /** GET {formID}: wide CSV (fields cut at 16,384 characters). */
    static final String V1_WIDE_CSV = "/api/v1/forms/data/wide/csv/";
    /** GET {formID}: wide JSON (legacy). */
    static final String V1_WIDE_JSON = "/api/v1/forms/data/wide/json/";
    /** GET {formID}: newline-separated list of CSV export file URLs. */
    static final String V1_CSV_FILES = "/api/v1/forms/files/csv/";
    /** POST (v=...) / DELETE: server-wide CSV line-break replacement. */
    static final String V1_LINEBREAK = "/api/v1/forms/settings/csv/linebreak";

    // ---------------------------------------------------------------- Server API v2
    /** GET: form IDs (teamId). */
    static final String FORM_IDS = "/api/v2/forms/ids";
    /** POST/GET {formID}: wide JSON (date, r, private_key). */
    static final String WIDE_JSON = "/api/v2/forms/data/wide/json/";
    /** {formID}/submissions[/search | /{instanceID}/attachments/{filename}]. */
    static final String FORMS = "/api/v2/forms/";
    /** Datasets and, under {datasetId}/record(s), their records; data/csv/{id} exports. */
    static final String DATASETS = "/api/v2/datasets";
    /** GET: groups (parentGroupId). */
    static final String GROUPS = "/api/v2/groups";
    /** GET: roles; GET /{roleId}: permissions (groupId). */
    static final String ROLES = "/api/v2/roles";
    /** GET: team IDs (paused). */
    static final String TEAM_IDS = "/api/v2/teams/ids";
    /** Users; /{username}; /bulk; /bulk/file; /bulk/json. */
    static final String USERS = "/api/v2/users";
    /** Workflow profiles; /{id}; /roles/{roleId}. */
    static final String PROFILES = "/api/v2/workflow-profiles";
    /** POST: submit an AI batch; GET/DELETE /{runId}. */
    static final String AI_BATCH = "/api/v2/ai/batch";
}

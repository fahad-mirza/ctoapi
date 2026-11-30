package ctoapi;

/** An error the user should see: an HTTP error from the server, or a usage problem. */
public class ApiException extends Exception {
    private static final long serialVersionUID = 1L;

    /** HTTP status, or 0 for errors that did not come from the server. */
    public final int status;
    /** Stata return code to exit with. */
    public final int rc;

    public ApiException(String message) {
        this(0, message, 198);
    }

    public ApiException(int status, String message) {
        this(status, message, rcFor(status));
    }

    public ApiException(int status, String message, int rc) {
        super(message);
        this.status = status;
        this.rc = rc;
    }

    /** Map HTTP status codes to Stata return codes that read sensibly. */
    static int rcFor(int status) {
        switch (status) {
            case 401: case 403: case 412: return 672;   // not authorised
            case 404: return 601;                          // not found
            case 400: return 198;                          // invalid request
            case 409: case 417: case 429: return 677;      // server busy / throttled
            default: return status >= 500 ? 677 : 198;
        }
    }

    /** Thrown when the user presses Break while ctoapi is waiting. */
    public static final class Break extends ApiException {
        private static final long serialVersionUID = 1L;
        public Break() { super(0, "--Break--", 1); }
    }
}

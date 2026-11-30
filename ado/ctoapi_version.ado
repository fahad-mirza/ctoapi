*! ctoapi_version 1.4.10  29nov2026  Fahad Mirza
program define ctoapi_version, rclass
    version 17
    syntax
    _ctoapi_jcall version
    return add
    * keep what is shown in locals: the file commands below replace r()
    local ver  `"`return(version)'"'
    local date `"`return(date)'"'
    local jar  `"`return(jar)'"'
    local sha  `"`return(sha256)'"'
    local java `"`return(java)'"'
    local tls  `"`return(tls_allowed)'"'
    di as txt "ctoapi version " as res "`ver'" as txt " (`date')"
    if `"`sha'"' != "" {
        di as txt "  ctoapi.jar  " as res `"`jar'"'
        di as txt "  SHA-256     " as res "`sha'"
        * the list of fingerprints that came with the package (ctoapi_sha256.txt): next to the jar
        * in a downloaded kit; after net install Stata keeps jars in their own folder, so the list
        * is looked for along the ado-path as well
        local listed ""
        local lf = substr(`"`jar'"', 1, strlen(`"`jar'"') - strlen("ctoapi.jar")) + "ctoapi_sha256.txt"
        capture confirm file `"`lf'"'
        if _rc {
            local lf ""
            capture findfile ctoapi_sha256.txt
            if !_rc local lf `"`r(fn)'"'
        }
        if `"`lf'"' != "" {
            tempname fh
            capture file open `fh' using `"`lf'"', read text
            if !_rc {
                file read `fh' line
                while r(eof) == 0 {
                    if word(`"`line'"', 2) == "ctoapi.jar" local listed = word(`"`line'"', 1)
                    file read `fh' line
                }
                file close `fh'
            }
        }
        if "`listed'" == "" {
            di as txt "  (compare with the fingerprint on the release page; they must be identical)"
        }
        else if "`listed'" == "`sha'" {
            di as txt "  (the same as in ctoapi_sha256.txt, the list that came with the package; to be"
            di as txt "   fully sure, compare it with the fingerprint on the release page as well)"
            return local sha256_listed "match"
        }
        else {
            di as err "  this is NOT the fingerprint in ctoapi_sha256.txt, the list that came with the package:"
            di as err "  the jar file was changed, or it comes from another version. Install ctoapi again."
            return local sha256_listed "differs"
        }
    }
    di as txt "  Java        " as res "`java'" as txt " (allows " subinstr("`tls'", " ", ", ", .) ")"
end

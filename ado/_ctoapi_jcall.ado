*! _ctoapi_jcall 1.5.0  01dec2026  Fahad Mirza
*! Calls a ctoapi Java entry point and passes its results back as r()
program define _ctoapi_jcall, rclass
    version 17
    gettoken method 0 : 0

    * Java shows its own error message and returns the Stata error code
    * relative file paths are resolved from Stata's working directory, so pass it along
    javacall ctoapi.Main `method', jar(ctoapi.jar) args(`macval(0)' `"pwd=`c(pwd)'"')

    * results Java left in local macros _ctoapi_*; these stay text even when they look like numbers
    local strings server url username repeats last json config id           ///
        idempotencykey status executionstatus blockedcode guidance lasterror ///
        urls body dir title discriminator uniquerecordfield fieldnames       ///
        createdon modifiedon lastincomingdatadate allowofflineupdates        ///
        version date done form_id form_title form_version languages renamed  ///
        dupids versions frames unmatched file route                     ///
        sha256 jar java tls tls_cipher tls_allowed cert_subject cert_issuer  ///
        cert_root cert_expires inspection proxy truststore synced saved      ///
        tzvars timezone sensorvars name language filelist attached dropped
    * the names Java set during this call
    local names `"`_ctoapi__names'"'
    foreach s of local names {
        * copied and passed on as they are: text from the server that holds a $ or a left quote
        * (a title such as "Cost in $US") must not be read as a Stata macro
        local v : copy local _ctoapi_`s'
        if `"`macval(v)'"' == "" continue
        local rn = cond("`s'" == "n", "N", "`s'")
        if `: list s in strings' {
            return local `rn' `"`macval(v)'"'
            continue
        }
        capture confirm number `macval(v)'
        if !_rc & strlen(`"`macval(v)'"') <= 15 return scalar `rn' = `macval(v)'
        else return local `rn' `"`macval(v)'"'
    }
end

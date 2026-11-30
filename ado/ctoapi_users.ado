*! ctoapi_users 1.4.10  29nov2026  Fahad Mirza
*! ctoapi users list|get|create|update|delete|bulkcreate|bulkupdate|bulkdelete ...
program define ctoapi_users, rclass
    version 17
    gettoken sub 0 : 0, parse(" ,")
    local sub = lower(`"`sub'"')
    if "`sub'" == "list" {
        ctoapi_list users `0'
        return add
        exit
    }
    local subs get create update delete bulkcreate bulkupdate bulkdelete
    if !`: list sub in subs' {
        di as err "ctoapi users takes one of: list `subs'"
        exit 198
    }

    * ---------------------------------------------------------------- one user
    if inlist("`sub'", "get", "create", "update", "delete") {
        syntax anything(name=user id="username") [, ROLE(string) PASSword(string) ///
            INVite EMAILpassword CONFIRM VERbose]
        local user : subinstr local user `"""' "", all
        local user = strtrim(`"`user'"')
        local args `""sub=`sub'" "username=`user'""'
        if "`sub'" == "create" {
            if `"`role'"' == "" {
                di as err "role() is required"
                exit 198
            }
            if `"`macval(password)'"' == "" & "`invite'" == "" {
                di as txt "note: no password() and no invite: this works only when your organisation signs in through another service (external sign-in, such as single sign-on)"
            }
            if `"`macval(password)'"' != "" & "`invite'" != "" {
                di as err "password() and invite cannot be combined"
                exit 184
            }
        }
        if "`sub'" == "delete" & "`confirm'" == "" {
            di as err "{bf:ctoapi users delete} cannot be undone; add the {bf:confirm} option"
            exit 198
        }
        if `"`role'"'        != "" local args `"`args' "role=`role'""'
        * the new user's password goes to Java through a temporary scalar, exactly as typed
        tempname spw
        if `"`macval(password)'"' != "" {
            mata: st_strscalar("`spw'", st_local("password"))
            local args `"`args' "scalar:password=`spw'""'
        }
        if "`invite'"        != "" local args `"`args' "invite=1""'
        if "`emailpassword'" != "" local args `"`args' "emailpassword=1""'
        if "`verbose'"       != "" local args `"`args' "verbose=1""'
        _ctoapi_jcall users `args'
        return add
        exit
    }

    * ---------------------------------------------------------------- bulk delete
    if "`sub'" == "bulkdelete" {
        syntax [anything(name=list)] [if] [in] [, USERname(varname string) CONFIRM VERbose]
        if "`confirm'" == "" {
            di as err "{bf:ctoapi users bulkdelete} cannot be undone; add the {bf:confirm} option"
            exit 198
        }
        local args `""sub=bulkdelete""'
        local n 0
        if "`username'" != "" {
            marksample touse, novarlist
            quietly levelsof `username' if `touse' & `username' != "", local(names) clean
            foreach u of local names {
                local args `"`args' "user=`u'""'
                local ++n
            }
        }
        foreach u of local list {
            local args `"`args' "user=`u'""'
            local ++n
        }
        if `n' == 0 {
            di as err "no usernames given: list them after {bf:bulkdelete} or use username(varname)"
            exit 198
        }
        if "`verbose'" != "" local args `"`args' "verbose=1""'
        _ctoapi_jcall users `args'
        return add
        exit
    }

    * ---------------------------------------------------------------- bulk create / update
    * one row per user in memory; the chosen variables become the CSV columns the API expects
    syntax [if] [in], USERname(varname string) [ROLE(varname string) PASSword(varname string) ///
        CONFirmpassword(varname string) INVite EMAILpassword UPSERT VIA(string) VERbose]
    if `"`via'"' == "" local via file
    local via = lower(`"`via'"')
    if !inlist("`via'", "file", "json") {
        di as err "via() must be file (CSV upload, the default) or json"
        exit 198
    }
    if "`sub'" == "bulkcreate" & "`role'" == "" {
        di as err "role(varname) is required for bulkcreate"
        exit 198
    }
    if "`sub'" == "bulkupdate" & "`role'`password'" == "" {
        di as err "give role(varname) and/or password(varname) to change"
        exit 198
    }
    marksample touse, novarlist
    quietly count if `touse'
    if r(N) == 0 error 2000

    tempfile base
    local csv "`base'.csv"
    preserve
    quietly {
        keep if `touse'
        tempvar u r p c po ie
        generate strL `u' = `username'
        local keep `u'
        if "`role'" != "" {
            generate strL `r' = `role'
            local keep `keep' `r'
        }
        if "`password'" != "" {
            generate strL `p' = `password'
            if "`confirmpassword'" != "" generate strL `c' = `confirmpassword'
            else generate strL `c' = `password'
            local keep `keep' `p' `c'
        }
        if "`sub'" == "bulkcreate" {
            generate str12 `po' = cond("`invite'" != "", "USER_SET_OWN", cond("`password'" != "", "SET_NOW", ""))
            generate str5 `ie' = cond("`emailpassword'" != "", "true", "")
            local keep `keep' `po' `ie'
        }
        keep `keep'
        rename `u' username
        if "`role'" != "" rename `r' roleId
        if "`password'" != "" {
            rename `p' password
            rename `c' confirmPassword
        }
        if "`sub'" == "bulkcreate" {
            rename `po' passwordOption
            rename `ie' includePasswordInEmail
        }
        export delimited using `"`csv'"', replace quote
    }
    restore

    local args `""sub=`sub'" "file=`csv'" "via=`via'""'
    if "`upsert'"  != "" local args `"`args' "upsert=1""'
    if "`verbose'" != "" local args `"`args' "verbose=1""'
    capture noisily _ctoapi_jcall users `args'
    local rc = _rc
    capture erase `"`csv'"'
    if `rc' exit `rc'
    return add
end

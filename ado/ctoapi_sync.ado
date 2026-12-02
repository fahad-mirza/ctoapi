*! ctoapi_sync 1.5.0  01dec2026  Fahad Mirza
*! ctoapi sync formid using file.dta [, review() key() id() full clear xlsform() enumerator() respid()
*!     target() short() days() notes export() exportdir() nosummary]
*! Keeps a local copy of a form up to date: the first run downloads everything,
*! later runs download only submissions received since the last run and add them.
*! The monitoring summary and export() describe the whole updated copy.
program define ctoapi_sync, rclass
    version 17
    syntax anything(name=form id="form ID") using/ [, REView(string) KEY(string) ///
        ID(name) FULL CLEAR VERbose                                            ///
        XLSform(string) LANGuage(string) FORMLinks(string) NOLABels NOVALuelabels ///
        NOSUMmary ENUMerator(string) RESPid(string) TARget(integer 0)          ///
        SHORT(real 15) DAYS(integer 7) NOTES EXPort(string) EXPORTDir(string) TIMEZone(string) ORIGnames]
    * paths may be typed with \ or /, and ~ stands for the home folder
    foreach o in using key xlsform exportdir {
        if `"``o''"' != "" _ctoapi_path `o' `"``o''"'
    }

    local dopts
    if `"`xlsform'"' != "" {
        if lower(`"`xlsform'"') == "server" local xlsform server
        else confirm file `"`xlsform'"'
        local dopts `"`dopts' xlsform(`"`xlsform'"')"'
        if `"`language'"'  != "" local dopts `"`dopts' language(`language')"'
        if `"`formlinks'"' != "" local dopts `"`dopts' formlinks(`formlinks')"'
        if "`nolabels'"    != "" local dopts `"`dopts' nolabels"'
        if "`novaluelabels'" != "" local dopts `"`dopts' novaluelabels"'
    }
    if "`notes'" != "" local dopts `"`dopts' notes"'
    local copts
    foreach o in full clear verbose {
        if "``o''" != "" local copts `copts' `o'
    }
    if `"`review'"' != "" local copts `"`copts' review(`review')"'
    if `"`key'"' != ""    local copts `"`copts' key(`"`key'"')"'
    if "`id'" != ""       local copts `"`copts' id(`id')"'

    * a note (once per folder) when the local copy goes into a folder synced to OneDrive, Dropbox and the like
    _ctoapi_jcall pathcheck `"path=`using'"' "what=local copies of the submissions (respondent data)"
    local synced `"`r(synced)'"'
    _ctoapi_sync_core `form' using `"`using'"', `copts' dataopts(`dopts')
    * read r() before return add, which empties it
    local N = r(N)
    local nnew = r(N_new)
    local nref = cond(r(N_refreshed) < ., r(N_refreshed), 0)
    return add
    if `"`synced'"' != "" return local synced `"`synced'"'
    if `N' == 0 | `N' == . exit

    * labels from the form, on the whole updated file: given now, or remembered from earlier runs
    local ff `"`xlsform'"'
    if `"`ff'"' == "" local ff `"`_ctoapi_ff0'"'
    local ffile `"`ff'"'
    if `"`ff'"' == "server" {
        * the form on the server (the version in use now, which may have changed since the last run)
        capture _ctoapi_jcall formfetch "form=`form'" "quietly=1"
        if _rc local ffile ""
        else local ffile `"`r(file)'"'
    }
    if `"`ff'"' != "" {
        * the server's form is held in memory (a marker server:form:version), not in a file
        if `"`ff'"' == "server" local rc = cond(`"`ffile'"' == "", 601, 0)
        else {
            capture confirm file `"`ffile'"'
            local rc = _rc
        }
        if `rc' & `"`ff'"' == "server" di as txt "note: the form definition could not be fetched from the server; labels were not refreshed"
        else if `rc' di as txt `"note: the form file used before (`ff') is not there any more; labels were not refreshed"'
        else {
            local fargs `""file=`ffile'" "quietly=1""'
            if `"`ff'"' == "server" local fargs `"`fargs' "fileas=server""'
            if `"`language'"'  != "" local fargs `"`fargs' "language=`language'""'
            if `"`formlinks'"' != "" local fargs `"`fargs' "links=`formlinks'""'
            if "`nolabels'"    != "" local fargs `"`fargs' "nolabels=1""'
            if "`novaluelabels'" != "" local fargs `"`fargs' "novaluelabels=1""'
            _ctoapi_jcall applyform `fargs'
            local resave 1
            if `"`xlsform'"' == "" & `"`ff'"' == "server" di as txt "(labels from the form on the server applied again, as on earlier runs)"
            else if `"`xlsform'"' == "" di as txt `"(labels from {bf:`ff'} applied again, as on earlier runs)"'
        }
    }

    * local times on the whole updated copy: the zone given now, or the one remembered from earlier runs
    local tzlabel
    local tz `"`timezone'"'
    if `"`tz'"' == "" local tz `"`_ctoapi_tz0'"'
    if `"`tz'"' != "" {
        if `"`timezone'"' == "" _ctoapi_tz, zone(`"`tz'"') replace quietly
        else _ctoapi_tz, zone(`"`tz'"') replace
        local tzlabel `"`r(timezone)'"'
        return local tzvars `"`r(tzvars)'"'
        return local timezone `"`r(timezone)'"'
        local resave 1
        if `"`timezone'"' == "" di as txt `"(local times for `tz' added again, as on earlier runs)"'
    }

    * labels and local times are written to the file in one go
    if "`resave'" == "1" quietly save `"`using'"', replace

    * the file as saved (Stata adds .dta when no extension is given)
    local usingf `"`using'"'
    if lower(substr(`"`usingf'"', -4, .)) != ".dta" local usingf `"`usingf'.dta"'
    local sargs form(`form') review(`review') target(`target') short(`short') days(`days') ///
        nnew(`nnew') nrefreshed(`nref') file(`"`usingf'"') title(ctoapi sync)
    if `"`enumerator'"' != "" local sargs `"`sargs' enumerator(`enumerator')"'
    if `"`respid'"' != ""     local sargs `"`sargs' id(`respid')"'
    if "`nosummary'" != ""    local sargs `"`sargs' noshow"'
    if `"`tzlabel'"' != "" {
        capture confirm variable SubmissionDate_local, exact
        if !_rc local sargs `"`sargs' datevar(SubmissionDate_local) tzlabel(`"`tzlabel'"')"'
    }
    _ctoapi_summary, `sargs'
    return add

    if `"`export'"' != "" {
        local ex = lower(`"`export'"')
        if `: list posof "json" in ex' {
            di as txt "note: export(json) is not available with sync: the local copy is written as csv, xlsx or dta"
            local ex : list ex - json
        }
        if `"`ex'"' != "" {
            _ctoapi_export, form(`form') what(`ex') main(`c(frame)') dir(`exportdir') localcsv `orignames'
            return local exported `"`r(exported)'"'
            if `"`r(synced)'"' != "" return local synced `"`r(synced)'"'
        }
    }
end

program define _ctoapi_sync_core, rclass
    version 17
    syntax anything(name=form id="form ID") using/ [, REView(string) KEY(string) ///
        ID(name) FULL CLEAR VERbose DATAOPTS(string asis)]

    local form : subinstr local form `"""' "", all
    local form = strtrim(`"`form'"')
    if `: word count `form'' != 1 {
        di as err "give exactly one form ID"
        exit 198
    }
    if !regexm(`"`using'"', "\.dta$") local using `"`using'.dta"'
    if "`id'" == "" local id KEY
    if "`clear'" == "" & c(changed) {
        di as err "no; dataset in memory has changed since last saved"
        di as err "{p 4 4 2}add {bf:clear}: {bf:ctoapi sync} leaves the updated data in memory{p_end}"
        exit 4
    }

    local opts
    if `"`review'"'  != "" local opts `"`opts' review(`review')"'
    if `"`key'"'     != "" local opts `"`opts' key(`"`key'"')"'
    if "`verbose'"   != "" local opts `"`opts' verbose"'
    local opts `"`opts' `dataopts' nosyncsum"'

    capture confirm file `"`using'"'
    local exists = (_rc == 0)

    * ------------------------------------------------------------ first run, or full refresh
    if !`exists' | "`full'" != "" {
        ctoapi data `form', clear `opts'
        local N = r(N)
        local last `"`r(last)'"'
        if `N' == 0 {
            di as txt "(no submissions yet; nothing saved)"
            return scalar N = 0
            return scalar N_new = 0
            exit
        }
        _ctoapi_sync_save `"`using'"' `"`form'"' "`last'" `"`review'"'
        di as txt "(" as res `N' as txt " submission" cond(`N' == 1, "", "s") " saved to " as res `"`using'"' as txt ")"
        return scalar N = `N'
        return scalar N_new = `N'
        return local last "`last'"
        return local file `"`using'"'
        exit
    }

    * ------------------------------------------------------------ later runs: only what is new
    quietly use `"`using'"', clear
    local last  : char _dta[ctoapi_last]
    * the form file used on earlier runs, so its labels can be applied again
    local ff0 : char _dta[ctoapi_form_file]
    c_local _ctoapi_ff0 `"`ff0'"'
    * the time zone used on earlier runs (the appended batch does not carry the file's characteristics)
    local tz0 : char _dta[ctoapi_timezone]
    c_local _ctoapi_tz0 `"`tz0'"'
    local form0 : char _dta[ctoapi_form]
    local rev0  : char _dta[ctoapi_review]
    if "`last'" == "" {
        di as err `"`using' was not made by {bf:ctoapi sync}; use another file name, or add {bf:full}"'
        exit 198
    }
    if `"`form0'"' != `"`form'"' {
        di as err `"`using' holds form {bf:`form0'}, not {bf:`form'}"'
        exit 198
    }
    if `"`review'"' != `"`rev0'"' {
        di as txt `"note: review() differs from the earlier runs ("`rev0'"); add {bf:full} to download everything again with the new setting"'
    }
    local N_old = _N
    tempfile old
    quietly save `"`old'"'

    * the SurveyCTO column behind each variable, so the new batch gets the same Stata names
    tempfile nmap
    tempname fh
    quietly file open `fh' using `"`nmap'"', write text replace
    foreach v of varlist _all {
        local c : char `v'[ctoapi_column]
        if `"`c'"' == "" local c `v'
        file write `fh' `"`c'"' _tab "`v'" _n
    }
    file close `fh'
    local nopts `"namemap(`"`nmap'"')"'
    if strpos(`"`dataopts'"', "xlsform(") == 0 & `"`ff0'"' != "" {
        local nf `"`ff0'"'
        if `"`ff0'"' == "server" {
            capture _ctoapi_jcall formfetch "form=`form'" "quietly=1"
            local nf = cond(_rc, "", `"`r(file)'"')
        }
        if `"`ff0'"' == "server" local rc = cond(`"`nf'"' == "", 601, 0)
        else {
            capture confirm file `"`nf'"'
            local rc = _rc
        }
        if !`rc' local nopts `"`nopts' nameform(`"`nf'"')"'
    }

    * the saved copy is safe in a temporary file: memory is emptied for the new batch, and comes
    * back with the saved copy if the download fails
    clear
    capture noisily ctoapi data `form', clear since(`last') `opts' `nopts'
    if _rc {
        local rc = _rc
        quietly use `"`old'"', clear
        exit `rc'
    }
    local N_new = r(N)
    local newlast `"`r(last)'"'
    if `N_new' == 0 {
        quietly use `"`old'"', clear
        di as txt "(no new submissions since the last run; " as res `N_old' as txt " in " as res `"`using'"' as txt ")"
        return scalar N = `N_old'
        return scalar N_new = 0
        return local last "`last'"
        return local file `"`using'"'
        exit
    }

    * line up variable types between the new batch (in memory) and the saved data
    tempname oldf
    frame create `oldf'
    frame `oldf': quietly use `"`old'"'
    foreach v of varlist _all {
        capture frame `oldf': confirm variable `v', exact
        if _rc continue
        frame `oldf': local ot : type `v'
        frame `oldf': local of : format `v'
        local nt : type `v'
        local os = substr("`ot'", 1, 3) == "str"
        local ns = substr("`nt'", 1, 3) == "str"
        if `os' == `ns' continue
        if `ns' {
            * new batch has text where the saved data has numbers (often an all-empty column)
            capture quietly destring `v', replace
            capture confirm numeric variable `v'
            if !_rc format `v' `of'
            else frame `oldf': quietly tostring `v', replace format(%21.0g) force
        }
        else {
            capture frame `oldf': quietly destring `v', replace
            capture frame `oldf': confirm numeric variable `v'
            if !_rc {
                local nf : format `v'
                frame `oldf': format `v' `nf'
            }
            else quietly tostring `v', replace format(%21.0g) force
        }
    }
    tempfile oldfix
    frame `oldf': quietly save `"`oldfix'"'
    frame drop `oldf'

    * new submissions first, then the saved ones; keep the newest copy of each submission
    tempvar src order dup
    quietly generate byte `src' = 1
    quietly append using `"`oldfix'"'
    quietly replace `src' = 0 if missing(`src')
    capture confirm variable `id'
    local dups 0
    if !_rc {
        quietly generate long `order' = _n
        quietly bysort `id' (`src' `order'): generate byte `dup' = _n < _N
        quietly count if `dup'
        local dups = r(N)
        quietly drop if `dup'
        drop `dup' `order'
    }
    drop `src'
    capture confirm variable SubmissionDate
    if !_rc sort SubmissionDate

    * remember the latest submission time
    if "`newlast'" == "" local newlast `last'
    if real("`newlast'") < real("`last'") local newlast `last'
    _ctoapi_sync_save `"`using'"' `"`form'"' "`newlast'" `"`review'"'

    * the server can send back submissions already saved (the last one of the previous run, or
    * ones changed since, e.g. by review); those replace the saved copy and are not counted as new
    local N_new = `N_new' - `dups'
    local refreshed = cond(`dups' > 0, string(`dups') + " saved submission" + cond(`dups' == 1, "", "s") + " refreshed; ", "")
    if `N_new' == 0 di as txt "(no new submissions since the last run; `refreshed'" as res _N as txt " in " as res `"`using'"' as txt ")"
    else di as txt "(" as res `N_new' as txt " new submission" cond(`N_new' == 1, "", "s") "; `refreshed'" ///
        as res _N as txt " in " as res `"`using'"' as txt ")"
    return scalar N = _N
    return scalar N_new = `N_new'
    return scalar N_refreshed = `dups'
    return local last "`newlast'"
    return local file `"`using'"'
end

program define _ctoapi_sync_save
    version 17
    args file form last review
    char _dta[ctoapi_form] `"`form'"'
    char _dta[ctoapi_last] "`last'"
    char _dta[ctoapi_review] `"`review'"'
    _ctoapi_utcnow
    char _dta[ctoapi_synced] `"`r(text)'"'
    label data `"SurveyCTO `form', synced `r(text)'"'
    quietly save `"`file'"', replace
end

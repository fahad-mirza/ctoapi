*! _ctoapi_fw 1.4.12  29nov2026  Fahad Mirza
*! Shared steps of ctoapi paradata, comments and sensors.
*!   _ctoapi_fw get varlist if, form() list(file) dir(folder) [key() id() enumerator()]
*!       downloads the files the variables point to into dir() and writes list(): one line per file,
*!       KEY <tab> local path <tab> enumerator
*!   _ctoapi_fw put method args, [clear frame() replace saving()]
*!       runs the Java call that builds the result, into memory, a frame or a .dta file
*!   _ctoapi_fw start what vars using form keepfiles
*!       checks the input and picks the folder for downloads (keepfiles() or a temporary one)
*!   _ctoapi_fw tidy dir
*!       deletes the downloaded files and the folder
program define _ctoapi_fw
    version 17
    gettoken step 0 : 0
    _ctoapi_fw_`step' `0'
end

program define _ctoapi_fw_get, rclass
    version 17
    syntax varlist(string) [if] [in], FORM(string) LIST(string) DIR(string) [KEY(string) ID(string) ENUMerator(string)]
    marksample touse, novarlist
    if "`id'" == "" local id KEY
    capture confirm string variable `id', exact
    if _rc {
        di as err "variable `id' (the submission ID) not found; name it with id()"
        exit 111
    }
    * one path variable per file variable, dropped again at the end
    local pv
    local i 0
    foreach v of local varlist {
        local ++i
        tempvar p`i'
        quietly generate strL `p`i'' = ""
        local pv `pv' `p`i''
    }
    local args `""form=`form'" "dir=`dir'" "vars=`varlist'" "idvar=`id'" "touse=`touse'" "pathvars=`pv'""'
    if `"`key'"' != "" local args `"`args' "key=`key'""'
    * notable: the files go to a temporary folder, so the table of files is left out;
    * progress, pauses for the rate limit and notes on failed files are still shown
    _ctoapi_jcall attachments `args' "notable=1"
    return scalar downloaded = r(downloaded)
    return scalar failed = r(failed)
    if r(failed) > 0 di as err "note: " r(failed) " file" cond(r(failed) == 1, "", "s") " could not be downloaded (see the notes above); the result leaves " cond(r(failed) == 1, "it", "them") " out"
    * the enumerator as text
    tempvar en
    if `"`enumerator'"' != "" {
        capture confirm string variable `enumerator'
        if !_rc quietly generate strL `en' = `enumerator'
        else {
            local vl : value label `enumerator'
            if "`vl'" != "" quietly decode `enumerator', generate(`en')
            else quietly generate strL `en' = string(`enumerator')
        }
    }
    else quietly generate byte `en' = .
    tempname fh
    quietly file open `fh' using `"`list'"', write text replace
    local nf 0
    forvalues r = 1/`=_N' {
        if !`touse'[`r'] continue
        local k = `id'[`r']
        local e ""
        if `"`enumerator'"' != "" local e = `en'[`r']
        foreach p of local pv {
            local f = `p'[`r']
            if `"`f'"' == "" continue
            file write `fh' `"`k'"' _tab `"`f'"' _tab `"`e'"' _n
            local ++nf
        }
    }
    file close `fh'
    drop `pv' `en'
    return scalar files = `nf'
end

program define _ctoapi_fw_put, rclass
    version 17
    gettoken method 0 : 0
    syntax [anything(everything)] [, CLEAR FRAME(string) REPLACE SAVing(string) NEEDdest]
    if "`needdest'" != "" & `"`frame'`saving'"' == "" & "`clear'" == "" {
        di as err "say where the result goes: {bf:clear} (replace the data in memory), {bf:frame(}{it:name}{bf:)} or {bf:saving(}{it:file.dta}{bf:)}"
        exit 198
    }
    if `"`saving'"' != "" & `"`frame'"' == "" & "`clear'" == "" {
        * only a file: build it in a frame of its own, save it, and leave the data in memory alone
        tempname tf
        frame create `tf'
        capture noisily frame `tf': _ctoapi_jcall `method' `anything'
        if _rc {
            local rc = _rc
            capture frame drop `tf'
            exit `rc'
        }
        return add
        frame `tf' {
            if c(k) > 0 quietly compress
            capture quietly save `"`saving'"', `replace'
            local rc = _rc
            if `rc' capture noisily save `"`saving'"', `replace'
        }
        frame drop `tf'
        if `rc' exit `rc'
        di as txt `"(saved to {browse `"`saving'"'})"'
        exit
    }
    _ctoapi_load `"`frame'"' "`clear'" "`replace'" `method' `anything'
    return add
    if `"`saving'"' != "" {
        local fr = cond(`"`frame'"' == "", c(frame), `"`frame'"')
        frame `fr': quietly save `"`saving'"', `replace'
        di as txt `"(also saved to {browse `"`saving'"'})"'
    }
end

program define _ctoapi_fw_tidy
    version 17
    args dir
    if `"`dir'"' == "" exit
    local fs : dir `"`dir'"' files "*"
    foreach f of local fs {
        capture erase `"`dir'/`f'"'
    }
    capture rmdir `"`dir'"'
end

* where downloaded files go: keepfiles(), or a temporary folder deleted at the end
program define _ctoapi_fw_start, rclass
    version 17
    args what vars using form keep
    if `"`using'"' == "" & `"`vars'"' == "" {
        di as err "name the variable with the files (e.g. `=cond("`what'" == "paradata", "text_audit", cond("`what'" == "comments", "comments", "stream_sound"))'), or give a folder: {bf:using} {it:folder}"
        exit 198
    }
    if `"`using'"' != "" & `"`vars'"' != "" {
        di as err "give either variables (files on the server) or using folder (files on this computer), not both"
        exit 198
    }
    if `"`using'"' != "" {
        mata: st_local("ok", strofreal(direxists(`"`using'"')))
        if !`ok' {
            di as err `"folder `using' not found"'
            exit 601
        }
        return local dir ""
        return scalar temp = 0
        exit
    }
    if `"`form'"' == "" {
        di as err "form() is required to download the files from the server"
        exit 198
    }
    if `"`keep'"' != "" {
        capture mkdir `"`keep'"'
        return local dir `"`keep'"'
        return scalar temp = 0
        exit
    }
    tempfile t
    local d `"`t'_files"'
    capture mkdir `"`d'"'
    return local dir `"`d'"'
    return scalar temp = 1
end


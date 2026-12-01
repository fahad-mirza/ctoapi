*! ctoapi_dataset 1.4.14  01dec2026  Fahad Mirza
*! ctoapi dataset info|get|create|update|upload|purge|delete datasetid [, options]
program define ctoapi_dataset, rclass
    version 17
    gettoken sub 0 : 0, parse(" ,")
    local sub = lower(`"`sub'"')
    if "`sub'" == "list" {
        ctoapi_list datasets `0'
        return add
        exit
    }
    local subs info get create update upload purge delete
    if !`: list sub in subs' {
        di as err "ctoapi dataset takes one of: list `subs'"
        exit 198
    }

    if "`sub'" == "upload" {
        syntax anything(name=id id="dataset ID") [using/] [if] [in] [, MODE(string) ///
            JOINfield(string) VARiables(varlist) NOLabel VERbose]
    }
    else {
        syntax anything(name=id id="dataset ID") [, TYPE(string) TITLE(string)     ///
            UNIQUEfield(string) GROUP(integer -1) OFFLINE NOOFFLINE CONFIG(string) ///
            CLEAR FRAME(string) REPLACE RAW(string) ALLSTRing NODATES CONFIRM VERbose]
    }
    * paths may be typed with \ or /, and ~ stands for the home folder
    foreach o in using config raw {
        if `"``o''"' != "" _ctoapi_path `o' `"``o''"'
    }
    local id : subinstr local id `"""' "", all
    local id = strtrim(`"`id'"')

    local args `""sub=`sub'" "id=`id'""'
    if "`verbose'" != "" local args `"`args' "verbose=1""'

    if inlist("`sub'", "purge", "delete") & "`confirm'" == "" {
        di as err "{bf:ctoapi dataset `sub'} cannot be undone; add the {bf:confirm} option"
        exit 198
    }

    if "`sub'" == "get" {
        if `"`raw'"' != ""     local args `"`args' "raw=`raw'""'
        if "`allstring'" != "" local args `"`args' "allstring=1""'
        if "`nodates'" != ""   local args `"`args' "nodates=1""'
        _ctoapi_load `"`frame'"' "`clear'" "`replace'" dataset `args'
        local N = r(N)
        return add
        di as txt "(" as res `N' as txt cond(`N' == 1, " record", " records") " from dataset " as res "`id'" as txt ")"
        exit
    }

    if inlist("`sub'", "create", "update") {
        if "`offline'" != "" & "`nooffline'" != "" {
            di as err "offline and nooffline cannot be combined"
            exit 184
        }
        if `"`type'"'        != "" local args `"`args' "type=`type'""'
        if `"`title'"'       != "" local args `"`args' "title=`title'""'
        if `"`uniquefield'"' != "" local args `"`args' "uniquefield=`uniquefield'""'
        if `group'           >= 0  local args `"`args' "group=`group'""'
        if "`offline'"       != "" local args `"`args' "offline=1""'
        if "`nooffline'"     != "" local args `"`args' "offline=0""'
        if `"`config'"'      != "" {
            confirm file `"`config'"'
            local args `"`args' "config=`config'""'
        }
    }

    if "`sub'" == "upload" {
        if `"`mode'"' == "" local mode append
        local mode = lower(`"`mode'"')
        * replace and clear are the same (SurveyCTO calls it clear); Java turns replace into clear
        if !inlist("`mode'", "append", "merge", "replace", "clear") {
            di as err "mode() must be append, merge or replace"
            exit 198
        }
        if "`mode'" == "merge" & `"`joinfield'"' == "" {
            di as err "mode(merge) needs joinfield(), the column used to match rows"
            exit 198
        }
        if `"`using'"' != "" {
            if `"`if'`in'`variables'"' != "" {
                di as err "if, in and variables() apply to the data in memory, not to a using file"
                exit 198
            }
            confirm file `"`using'"'
            local file `"`using'"'
        }
        else {
            * upload the data in memory: write it to a temporary CSV file first
            if c(N) == 0 error 2000
            tempfile csvbase
            local csv "`csvbase'.csv"
            if "`variables'" == "" unab variables : _all
            preserve
            quietly {
                if `"`if'`in'"' != "" keep `if' `in'
                keep `variables'
                if _N == 0 error 2000
                export delimited `variables' using `"`csv'"', replace `nolabel' quote
            }
            restore
            local file `"`csv'"'
        }
        local args `"`args' "file=`file'" "mode=`mode'""'
        if `"`joinfield'"' != "" local args `"`args' "joinfield=`joinfield'""'
    }

    capture noisily _ctoapi_jcall dataset `args'
    local rc = _rc
    if "`csv'" != "" capture erase `"`csv'"'
    if `rc' exit `rc'
    return add
end

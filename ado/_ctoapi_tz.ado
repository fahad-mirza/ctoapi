*! _ctoapi_tz 1.4.14  01dec2026  Fahad Mirza
*! Local times for the data in memory: adds var_local next to every date-time (%tc) variable
*! and every time-only answer (text such as 2:50:15 AM), keeping the UTC originals.
*! zone(): a time zone name (Africa/Nairobi), an offset (+3, -4:30), or a text variable holding
*! the device's own clock at the start (a calculate field), compared with starttime.
*! from(): the clock the data is on now (default UTC; ctoapi rezone uses it for console exports).
program define _ctoapi_tz, rclass
    version 17
    syntax , ZONE(string) [FROM(string) SUFfix(string) VARlist(string) REPLACE QUIETLY]
    if "`suffix'" == "" local suffix _local
    local zone = strtrim(`"`zone'"')

    * a variable in the data holding the device's clock, or a zone name / offset
    local zargs
    local zvar
    capture confirm string variable `zone', exact
    if !_rc & `: word count `zone'' == 1 {
        local zvar `zone'
        local zargs `""zonevar=`zone'""'
        local sv
        foreach s in starttime startTime {
            if "`sv'" == "" {
                capture confirm numeric variable `s', exact
                if !_rc local sv `s'
            }
        }
        if "`sv'" == "" {
            di as err "timezone(`zone') compares the device's clock with starttime, which is not in the data"
            exit 111
        }
        local zargs `"`zargs' "startvar=`sv'""'
    }
    else local zargs `""zone=`zone'""'

    * the variables to convert: given, or every date-time and time-only answer
    if `"`varlist'"' != "" {
        local cand
        foreach v of local varlist {
            confirm variable `v'
            local cand `cand' `v'
        }
    }
    else {
        quietly ds
        local cand `r(varlist)'
    }
    local tcv
    local tov
    foreach v of local cand {
        * skip variables ctoapi made for local times (rerun with replace instead)
        local made : char `v'[ctoapi_from]
        if `"`made'"' != "" continue
        if "`v'" == "`zvar'" continue
        local f : format `v'
        capture confirm numeric variable `v'
        if !_rc {
            if substr("`f'", 1, 3) == "%tc" local tcv `tcv' `v'
            continue
        }
        * text that is either empty or always a time of day with AM/PM, as SurveyCTO sends time-only answers
        quietly count if !missing(`v')
        if r(N) == 0 continue
        quietly count if !missing(`v') & !ustrregexm(`v', "^ *[0-9]{1,2}:[0-9]{2}(:[0-9]{2})? ?[AaPp]\.?[Mm]\.? *$")
        if r(N) == 0 local tov `tov' `v'
    }
    if "`tcv'`tov'" == "" {
        if "`quietly'" == "" di as txt "(no date-time or time-only variables to convert to local time)"
        return local tzvars ""
        exit
    }
    * the date a time-only answer belongs to: SubmissionDate (or the first date-time found)
    local ref
    foreach r in SubmissionDate submissionDate CompletionDate completionDate starttime {
        if "`ref'" == "" & `: list r in tcv' local ref `r'
    }
    if "`ref'" == "" local ref : word 1 of `tcv'

    local args `""vars=`tcv'" "timevars=`tov'" `zargs' "suffix=`suffix'" "ref=`ref'""'
    if `"`from'"' != ""    local args `"`args' "from=`from'""'
    if "`replace'" != ""   local args `"`args' "replace=1""'
    if "`quietly'" != ""   local args `"`args' "quietly=1""'
    _ctoapi_jcall rezone `args'
    local made `"`r(tzvars)'"'
    local zt `"`r(timezone)'"'
    return add
    * the local copies sit right after their originals
    foreach v of local made {
        local o : char `v'[ctoapi_from]
        capture order `v', after(`o')
    }
    char _dta[ctoapi_timezone] `"`zone'"'
    return local tzvars `"`made'"'
    return local timezone `"`zt'"'
end

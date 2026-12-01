*! ctoapi_ai 1.4.14  01dec2026  Fahad Mirza
*! ctoapi ai submit|status|cancel ...  (batch AI transcription and translation)
program define ctoapi_ai, rclass
    version 17
    gettoken sub 0 : 0, parse(" ,")
    local sub = lower(`"`sub'"')
    local subs submit status cancel
    if !`: list sub in subs' {
        di as err "ctoapi ai takes one of: `subs'"
        exit 198
    }

    if inlist("`sub'", "status", "cancel") {
        syntax anything(name=run id="run ID") [, WAIT EVERY(integer 60) VERbose]
        capture confirm integer number `run'
        if _rc {
            di as err "give the numeric run ID returned by {bf:ctoapi ai submit} (r(runid))"
            exit 198
        }
        local args `""sub=`sub'" "runid=`run'""'
        if "`wait'"    != "" local args `"`args' "wait=1" "every=`every'""'
        if "`verbose'" != "" local args `"`args' "verbose=1""'
        _ctoapi_jcall ai `args'
        return add
        exit
    }

    syntax , FORMs(string) [TRANScribe TRANSLATEText TRANSLATETRanscripts         ///
        LANGuage(string) FROM(string) UNTIL(string) UUIDs(string)                ///
        TEXTfields(string) AUDIOfields(string) REPROCESS(string) KEY(string)     ///
        WAIT EVERY(integer 60) VERbose]

    local args `""sub=submit" "forms=`forms'""'
    if "`transcribe'"           != "" local args `"`args' "transcribe=1""'
    if "`translatetext'"        != "" local args `"`args' "translatetext=1""'
    if "`translatetranscripts'" != "" local args `"`args' "translatetranscripts=1""'
    if `"`language'"'   != "" local args `"`args' "language=`language'""'
    if `"`uuids'"'      != "" local args `"`args' "uuids=`uuids'""'
    if `"`textfields'"' != "" local args `"`args' "textfields=`textfields'""'
    if `"`audiofields'"' != "" local args `"`args' "audiofields=`audiofields'""'
    if `"`reprocess'"'  != "" local args `"`args' "reprocess=`reprocess'""'
    if `"`key'"'        != "" local args `"`args' "idempotencykey=`key'""'
    foreach o in from until {
        if `"``o''"' != "" {
            _ctoapi_time `"``o''"' "`o'()"
            local args `"`args' "`o'=`r(ms)'""'
        }
    }
    if "`wait'"    != "" local args `"`args' "wait=1" "every=`every'""'
    if "`verbose'" != "" local args `"`args' "verbose=1""'

    _ctoapi_jcall ai `args'
    return add
end

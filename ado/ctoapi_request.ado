*! ctoapi_request 1.4.10  29nov2026  Fahad Mirza
*! ctoapi request METHOD /api/path [, query() json() body() file() saving() load ...]
program define ctoapi_request, rclass
    version 17
    gettoken method 0 : 0, parse(" ,")
    gettoken path 0 : 0, parse(" ,")
    local method = upper(`"`method'"')
    if !inlist("`method'", "GET", "POST", "PUT", "PATCH", "DELETE") {
        di as err "method must be GET, POST, PUT, PATCH or DELETE"
        exit 198
    }
    if `"`path'"' == "" | `"`path'"' == "," {
        di as err "give the path, e.g. {bf:ctoapi request GET /api/v2/forms/ids}"
        exit 198
    }
    syntax [, QUERY(string asis) JSON(string asis) BODY(string) FILE(string) ///
        FILEPart(string) HEADer(string asis) SAVing(string) LOAD CLEAR       ///
        FRAME(string) REPLACE NOSHOW VERbose]
    * paths may be typed with \ or /, and ~ stands for the home folder
    foreach o in body file saving {
        if `"``o''"' != "" _ctoapi_path `o' `"``o''"'
    }

    local args `""method=`method'" "path=`path'""'
    foreach q of local query {
        local args `"`args' "query=`q'""'
    }
    foreach h of local header {
        local args `"`args' "header=`h'""'
    }
    if `"`json'"' != "" {
        * json() holds JSON text; strip one layer of compound quotes if given
        local j `json'
        local args `"`args' `"json=`j'"'"'
    }
    if `"`body'"' != "" {
        confirm file `"`body'"'
        local args `"`args' "body=`body'""'
    }
    if `"`file'"' != "" {
        confirm file `"`file'"'
        local args `"`args' "file=`file'""'
        if `"`filepart'"' != "" local args `"`args' "filepart=`filepart'""'
    }
    if `"`saving'"' != "" local args `"`args' "saving=`saving'""'
    if "`noshow'"   != "" local args `"`args' "noshow=1""'
    if "`verbose'"  != "" local args `"`args' "verbose=1""'

    if "`load'" != "" {
        if `"`saving'"' != "" {
            di as err "load and saving() cannot be combined"
            exit 184
        }
        _ctoapi_load `"`frame'"' "`clear'" "`replace'" request `args' "load=1"
    }
    else _ctoapi_jcall request `args'
    return add
end

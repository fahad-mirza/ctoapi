*! ctoapi_workflow 1.4.14  01dec2026  Fahad Mirza
*! ctoapi workflow list|get|create|update|delete|attach|detach|role ...
program define ctoapi_workflow, rclass
    version 17
    gettoken sub 0 : 0, parse(" ,")
    local sub = lower(`"`sub'"')
    if "`sub'" == "list" {
        ctoapi_list workflows `0'
        return add
        exit
    }
    local subs get create update delete attach detach role
    if !`: list sub in subs' {
        di as err "ctoapi workflow takes one of: list `subs'"
        exit 198
    }
    syntax [anything(name=target)] [, NAME(string) DEScription(string) CONFIG(string) ///
        ROLE(string) CONFIRM VERbose EXPECTEDversion(string)]
    * paths may be typed with \ or /, and ~ stands for the home folder
    foreach o in config {
        if `"``o''"' != "" _ctoapi_path `o' `"``o''"'
    }
    local target : subinstr local target `"""' "", all
    local target = strtrim(`"`target'"')

    local args `""sub=`sub'""'
    if inlist("`sub'", "get", "update", "delete", "attach") {
        capture confirm integer number `target'
        if _rc {
            di as err "give the workflow profile's numeric ID, e.g. {bf:ctoapi workflow `sub' 3}"
            exit 198
        }
        local args `"`args' "pid=`target'""'
    }
    if "`sub'" == "role" {
        if `"`target'"' == "" local target `"`role'"'
        local role `"`target'"'
    }
    if inlist("`sub'", "attach", "detach", "role") & `"`role'"' == "" {
        di as err "role() is required"
        exit 198
    }
    if "`sub'" == "create" & `"`name'"' == "" {
        di as err "name() is required"
        exit 198
    }
    if "`sub'" == "delete" & "`confirm'" == "" {
        di as err "{bf:ctoapi workflow delete} cannot be undone; add the {bf:confirm} option"
        exit 198
    }
    if `"`config'"' != "" {
        confirm file `"`config'"'
        local args `"`args' "config=`config'""'
    }
    if `"`expectedversion'"' != "" {
        if "`sub'" != "update" {
            di as err "expectedversion() goes with {bf:ctoapi workflow update}"
            exit 198
        }
        capture confirm integer number `expectedversion'
        if _rc {
            di as err "expectedversion() takes the profile's version number, e.g. expectedversion(3)"
            exit 198
        }
        local args `"`args' "expectedversion=`expectedversion'""'
    }
    if `"`name'"'        != "" local args `"`args' "name=`name'""'
    if `"`description'"' != "" local args `"`args' "description=`description'""'
    if `"`role'"'        != "" local args `"`args' "role=`role'""'
    if "`verbose'"       != "" local args `"`args' "verbose=1""'

    _ctoapi_jcall workflow `args'
    return add
    * said only after the server has accepted the change (a refused update changes nothing)
    if "`sub'" == "update" & `"`config'"' != "" di as txt "note: the new settings (config) replaced the stored web settings completely; any web setting the file left out is back at its default. Phone settings were kept unless the file has a mobile part"
end

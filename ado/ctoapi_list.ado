*! ctoapi_list 1.4.13  30nov2026  Fahad Mirza
*! ctoapi list forms|datasets|groups|teams|roles|users|workflows [, options]
program define ctoapi_list, rclass
    version 17
    syntax anything(name=what) [, TEAM(string) PARENT(integer -1) ROLE(string) ///
        PAUSED ACTIVE ORDERby(string) CLEAR FRAME(string) REPLACE ALLSTRing NODATES VERbose]

    local what = lower(strtrim(`"`what'"'))
    if "`what'" == "workflow" | "`what'" == "profiles" local what workflows
    local ok forms datasets groups teams roles users workflows
    if !`: list what in ok' {
        di as err "ctoapi list takes one of: `ok'"
        exit 198
    }
    if "`paused'" != "" & "`active'" != "" {
        di as err "paused and active cannot be combined"
        exit 184
    }

    local args `""what=`what'""'
    if `"`team'"'    != "" local args `"`args' "team=`team'""'
    if `parent'      >= 0  local args `"`args' "parent=`parent'""'
    if `"`role'"'    != "" local args `"`args' "role=`role'""'
    if "`paused'"    != "" local args `"`args' "paused=1""'
    if "`active'"    != "" local args `"`args' "paused=0""'
    if `"`orderby'"' != "" local args `"`args' "orderby=`orderby'""'
    if "`allstring'" != "" local args `"`args' "allstring=1""'
    if "`nodates'"   != "" local args `"`args' "nodates=1""'
    if "`verbose'"   != "" local args `"`args' "verbose=1""'

    _ctoapi_load `"`frame'"' "`clear'" "`replace'" list `args'
    local N = r(N)
    return add
    return local what "`what'"
    local word "`what'"
    if `N' == 1 local word = substr("`what'", 1, strlen("`what'") - 1)
    di as txt "(" as res `N' as txt " `word')"
end

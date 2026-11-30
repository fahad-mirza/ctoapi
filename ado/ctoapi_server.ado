*! ctoapi_server 1.4.12  29nov2026  Fahad Mirza
*! ctoapi server linebreak [, value() clear]  |  ctoapi server exports formid
program define ctoapi_server, rclass
    version 17
    gettoken sub 0 : 0, parse(" ,")
    local sub = lower(`"`sub'"')
    if "`sub'" == "linebreak" {
        syntax [, VALue(string asis) CLEAR VERbose]
        if `"`value'"' != "" & "`clear'" != "" {
            di as err "value() and clear cannot be combined"
            exit 184
        }
        * value("") or value(" ") are allowed: strip one layer of quotes
        local v `value'
        local args `""sub=linebreak""'
        if "`clear'" != "" local args `"`args' "clear=1""'
        else local args `"`args' "value=`v'""'
        if "`verbose'" != "" local args `"`args' "verbose=1""'
        _ctoapi_jcall server `args'
        return add
        exit
    }
    if "`sub'" == "exports" {
        syntax anything(name=form id="form ID") [, VERbose]
        local form : subinstr local form `"""' "", all
        local args `""sub=exports" "form=`form'""'
        if "`verbose'" != "" local args `"`args' "verbose=1""'
        _ctoapi_jcall server `args'
        return add
        exit
    }
    di as err "ctoapi server takes {bf:linebreak} or {bf:exports}"
    exit 198
end

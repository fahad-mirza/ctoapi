*! ctoapi_record 1.4.14  01dec2026  Fahad Mirza
*! ctoapi record get|add|update|upsert|delete|list|search datasetid [, options]
program define ctoapi_record, rclass
    version 17
    gettoken sub 0 : 0, parse(" ,")
    local sub = lower(`"`sub'"')
    local subs get add update upsert delete list search
    if !`: list sub in subs' {
        di as err "ctoapi record takes one of: `subs'"
        exit 198
    }
    syntax anything(name=id id="dataset ID") [, RECordid(string) VALues(string asis) ///
        MODAFTer(string) MODFROM(string) MODBEFore(string) MODTO(string)             ///
        FILTers(string asis) FIELDS(string) ORDERby(string) DIRection(string)        ///
        CLEAR FRAME(string) REPLACE ALLSTRing NODATES CONFIRM VERbose]
    local id : subinstr local id `"""' "", all
    local id = strtrim(`"`id'"')

    local args `""sub=`sub'" "id=`id'""'
    if "`verbose'" != "" local args `"`args' "verbose=1""'

    if inlist("`sub'", "get", "update", "upsert", "delete") {
        if `"`recordid'"' == "" {
            di as err "recordid() is required"
            exit 198
        }
        local args `"`args' "recordid=`recordid'""'
    }
    if "`sub'" == "delete" & "`confirm'" == "" {
        di as err "{bf:ctoapi record delete} cannot be undone; add the {bf:confirm} option"
        exit 198
    }
    if inlist("`sub'", "add", "update", "upsert") {
        if `"`values'"' == "" {
            di as err `"values() is required, e.g. values("id=H001" "label=Household 1")"'
            exit 198
        }
        * each "field=value" pair is one item; unquoted pairs are split at spaces
        foreach v of local values {
            local args `"`args' "value=`v'""'
        }
    }

    if inlist("`sub'", "list", "search") {
        foreach o in modafter modfrom modbefore modto {
            if `"``o''"' != "" {
                if "`sub'" == "search" {
                    di as err `"`o'() works with {bf:record list}; with {bf:record search} use filters("modifiedAt gte ...")"'
                    exit 198
                }
                _ctoapi_time `"``o''"' "`o'()"
                local key = cond("`o'" == "modafter", "modgt", cond("`o'" == "modfrom", "modgte", ///
                            cond("`o'" == "modbefore", "modlt", "modlte")))
                local args `"`args' "`key'=`r(iso)'""'
            }
        }
        if `"`filters'"' != "" {
            local first = substr(strtrim(`"`filters'"'), 1, 1)
            if inlist(`"`first'"', char(34), char(96)) {
                foreach f of local filters {
                    local args `"`args' "filter=`f'""'
                }
            }
            else local args `"`args' "filter=`filters'""'
        }
        if `"`fields'"'    != "" local args `"`args' "fields=`fields'""'
        if `"`orderby'"'   != "" local args `"`args' "orderby=`orderby'""'
        if `"`direction'"' != "" local args `"`args' "direction=`direction'""'
        if "`allstring'"   != "" local args `"`args' "allstring=1""'
        if "`nodates'"     != "" local args `"`args' "nodates=1""'
        _ctoapi_load `"`frame'"' "`clear'" "`replace'" record `args'
        local N = r(N)
        return add
        di as txt "(" as res `N' as txt cond(`N' == 1, " record", " records") " from dataset " as res "`id'" as txt ")"
        exit
    }

    _ctoapi_jcall record `args'
    return add
end

*! ctoapi_rezone 1.4.10  29nov2026  Fahad Mirza
*! ctoapi rezone [varlist], to(zone) [from(zone) suffix() replace]
*! Adds copies of date-time and time-only variables on another clock, keeping the originals.
*! Data from ctoapi is in UTC (the default from()); files exported from the SurveyCTO console
*! are on the exporting computer's clock, so give that zone in from().
program define ctoapi_rezone, rclass
    version 17
    syntax [varlist(default=none)], TO(string) [FROM(string) SUFfix(string) REPLACE]
    if _N == 0 error 2000
    if "`suffix'" == "" {
        local t = upper(strtrim(`"`to'"'))
        local suffix = cond(inlist("`t'", "UTC", "GMT", "0", "+0"), "_utc", "_local")
    }
    local fargs
    if `"`from'"' != "" local fargs `"from(`"`from'"')"'
    _ctoapi_tz, zone(`"`to'"') suffix(`suffix') varlist(`varlist') `fargs' `replace'
    return add
end

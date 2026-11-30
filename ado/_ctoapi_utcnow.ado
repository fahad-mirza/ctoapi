*! _ctoapi_utcnow 1.4.12  29nov2026  Fahad Mirza
*! The current time in UTC (Stata's own clock is the computer's local time):
*! r(tc) as a %tc value and r(text) as "29 Nov 2026 00:17:21 UTC"
program define _ctoapi_utcnow, rclass
    version 17
    quietly _ctoapi_jcall utcnow
    * kept as a number throughout (a %tc value has 13 digits, more than a macro shows by default)
    return local text = string(r(utc), "%tcDD_Mon_CCYY_HH:MM:SS") + " UTC"
    return scalar tc = r(utc)
end

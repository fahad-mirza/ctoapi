*! _ctoapi_time 1.4.13  30nov2026  Fahad Mirza
*! Turns a date/time given by the user into Unix seconds, ms and an ISO 8601 (UTC) string.
*! Accepts: 0 | Unix seconds (e.g. r(last)) | Unix ms | 2026-03-01 | 2026-03-01 10:15[:30]
*!          | 2026-03-01T10:15:30Z | 01mar2026 [10:15[:30]] | a Stata %tc or %td value via tc()/td()
program define _ctoapi_time, rclass
    version 17
    args s what
    if `"`what'"' == "" local what "date"
    local s = strtrim(`"`s'"')

    if inlist(`"`s'"', "", "0") {
        return local epoch "0"
        return local ms "0"
        return local iso ""
        exit
    }

    tempname tc
    capture confirm number `s'
    if !_rc {
        * a plain number is Unix time: seconds, or milliseconds if very large
        if `s' > 1e11 scalar `tc' = `s' + 315619200000
        else          scalar `tc' = `s' * 1000 + 315619200000
    }
    else {
        local t = subinstr(`"`s'"', "T", " ", 1)
        local t = regexr(`"`t'"', "(\.[0-9]+)?Z$", "")
        scalar `tc' = clock(`"`t'"', "YMDhms")
        if missing(`tc') scalar `tc' = clock(`"`t'"', "YMDhm")
        if missing(`tc') scalar `tc' = clock(`"`t'"', "DMYhms")
        if missing(`tc') scalar `tc' = clock(`"`t'"', "DMYhm")
        if missing(`tc') scalar `tc' = date(`"`t'"', "YMD") * 86400000
        if missing(`tc') scalar `tc' = date(`"`t'"', "DMY") * 86400000
        if missing(`tc') {
            di as err `"`what' {bf:`s'} not understood; use e.g. 2026-03-01, "2026-03-01 14:30" or 01mar2026"'
            exit 198
        }
    }
    local epoch = string(floor((`tc' - 315619200000) / 1000), "%16.0f")
    local ms    = string(`tc' - 315619200000, "%18.0f")
    local iso   = strtrim(string(`tc', "%tcCCYY-NN-DD!THH:MM:SS!Z"))
    return local epoch "`epoch'"
    return local ms "`ms'"
    return local iso "`iso'"
    return scalar tc = `tc'
end

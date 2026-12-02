*! _ctoapi_export 1.5.0  01dec2026  Fahad Mirza
*! export(csv json xlsx dta) for ctoapi data / sync: CSV and JSON exactly as the server sends
*! them, Excel and .dta written from the data just loaded (repeat-group frames as extra sheets).
program define _ctoapi_export, rclass
    version 17
    syntax, FORM(string) WHAT(string) MAIN(name) [DIR(string) XARGS(string asis) ///
        RAWJSON(string) FRAMES(string) STAMP(string) LOCALcsv ORIGnames]

    local what = lower(`"`what'"')
    foreach w of local what {
        if !inlist("`w'", "csv", "json", "xlsx", "excel", "dta") {
            di as err "export() takes csv, json, xlsx and dta; not `w'"
            exit 198
        }
    }
    if `"`dir'"' == "" local dir `"`c(pwd)'"'
    local dir = subinstr(`"`dir'"', "\", "/", .)
    if substr(`"`dir'"', -1, 1) == "/" local dir = substr(`"`dir'"', 1, strlen(`"`dir'"') - 1)
    capture mkdir `"`dir'"'
    * a note (once per folder) when the folder is synced to OneDrive, Dropbox and the like
    _ctoapi_jcall pathcheck `"path=`dir'"' "folder=1" "what=exported files (respondent data)"
    local synced `"`r(synced)'"'
    if "`stamp'" == "" {
        local stamp = string(date("`c(current_date)'", "DMY"), "%tdCCYYNNDD") + "_" + subinstr("`c(current_time)'", ":", "", .)
    }
    local stem `"`dir'/`form'_`stamp'"'
    local files

    foreach w of local what {
        if "`w'" == "json" {
            if `"`rawjson'"' != "" {
                local files `"`files' "`rawjson'""'
                continue
            }
            _ctoapi_jcall data `xargs' "format=json" `"raw=`stem'.json"' "rawonly=1"
            local files `"`files' "`stem'.json""'
        }
        else if "`w'" == "csv" & "`localcsv'" != "" & "`orignames'" != "" {
            * the first line holds SurveyCTO's own column names (a renamed variable remembers its column)
            tempfile body
            frame `main' {
                quietly export delimited using `"`body'"', novarnames replace quote
                mata: _ctoapi_csvhead(st_local("body"), st_local("stem") + ".csv")
            }
            local files `"`files' "`stem'.csv""'
        }
        else if "`w'" == "csv" & "`localcsv'" != "" {
            * quote: every text in double quotes, so an answer typed on several lines stays one row
            frame `main': quietly export delimited using `"`stem'.csv"', replace quote
            local files `"`files' "`stem'.csv""'
        }
        else if "`w'" == "csv" {
            _ctoapi_jcall data `xargs' "format=widecsv" `"raw=`stem'.csv"' "rawonly=1"
            local files `"`files' "`stem'.csv""'
        }
        else if "`w'" == "dta" {
            * labels, value labels and notes travel with the data into the .dta
            frame `main': quietly save `"`stem'.dta"', replace
            local files `"`files' "`stem'.dta""'
            foreach fr of local frames {
                capture frame `fr': quietly save `"`stem'_`fr'.dta"', replace
                if !_rc local files `"`files' "`stem'_`fr'.dta""'
            }
        }
        else {
            local x `"`stem'.xlsx"'
            local ok 1
            frame `main' {
                if _N > 1048575 | c(k) > 16384 {
                    di as err "export(xlsx): " _N " rows and " c(k) " columns exceed Excel's limits (1,048,575 rows, 16,384 columns); not written"
                    local ok 0
                }
                else {
                    _ctoapi_longcells
                    quietly export excel using `"`x'"', firstrow(variables) sheet("data") replace
                }
            }
            if !`ok' continue
            * a sheet with each variable's name, label and type
            tempname vf
            frame create `vf'
            frame `main' {
                local vars
                foreach v of varlist _all {
                    local vars `vars' `v'
                }
            }
            capture noisily frame `vf' {
                quietly set obs `: word count `vars''
                quietly generate variable = ""
                quietly generate label = ""
                quietly generate type = ""
                quietly generate surveycto_column = ""
                local j 0
                foreach v of local vars {
                    local ++j
                    frame `main': local lb : variable label `v'
                    frame `main': local ty : type `v'
                    frame `main': local oc : char `v'[ctoapi_column]
                    quietly replace variable = "`v'" in `j'
                    quietly replace label = `"`lb'"' in `j'
                    quietly replace type = "`ty'" in `j'
                    quietly replace surveycto_column = `"`oc'"' in `j'
                }
                quietly export excel using `"`x'"', firstrow(variables) sheet("variables") sheetmodify
            }
            local rc = _rc
            frame drop `vf'
            if `rc' exit `rc'
            foreach fr of local frames {
                capture frame `fr' {
                    local sh = substr("`fr'", 1, 31)
                    if _N <= 1048575 & c(k) <= 16384 {
                        _ctoapi_longcells
                        quietly export excel using `"`x'"', firstrow(variables) sheet("`sh'") sheetmodify
                    }
                }
            }
            local files `"`files' "`x'""'
        }
    }
    local nf : word count `files'
    di as txt "Saved " as res `nf' as txt " file" cond(`nf' == 1, "", "s") ":"
    foreach f of local files {
        di as txt `"  {browse `"`f'"'}"'
    }
    return local exported `"`files'"'
    return local synced `"`synced'"'
end

* warns about text over 32,767 characters, the most an Excel cell holds
program define _ctoapi_longcells
    foreach v of varlist _all {
        local t : type `v'
        if "`t'" != "strL" continue
        quietly count if strlen(`v') > 32767
        if r(N) > 0 di as txt "note: export(xlsx): " r(N) " value" cond(r(N) == 1, "", "s") " of `v' " cond(r(N) == 1, "is", "are") " longer than an Excel cell holds (32,767 characters) and will be cut"
    }
end

version 17
mata:
// Writes out = one line of column names + the lines of body (a csv file written without names).
// A column's name is the SurveyCTO column the variable came from (its characteristic ctoapi_column),
// or the variable's own name when it was not renamed. Uses the data in the current frame.
void _ctoapi_csvhead(string scalar body, string scalar out)
{
    real scalar j, n, fo, fi
    string scalar h, nm, q
    string matrix b

    q = char(34)
    n = st_nvar()
    h = ""
    for (j = 1; j <= n; j++) {
        nm = st_global(st_varname(j) + "[ctoapi_column]")
        if (nm == "") nm = st_varname(j)
        if (strpos(nm, q) | strpos(nm, ",")) nm = q + subinstr(nm, q, q + q) + q
        h = h + (j > 1 ? "," : "") + nm
    }
    if (fileexists(out)) unlink(out)
    fo = fopen(out, "w")
    fput(fo, h)
    fi = fopen(body, "r")
    while ((b = fread(fi, 1048576)) != J(0, 0, "")) fwrite(fo, b)
    fclose(fi)
    fclose(fo)
}
end

*! ctoapi_paradata 1.4.12  29nov2026  Fahad Mirza
*! ctoapi paradata textauditvar [if] [in], form() {clear|frame()|saving()} [enumerator() xlsform() rushed() key() id() keepfiles() replace nosummary]
*! ctoapi paradata using folder, {clear|frame()|saving()} [xlsform() rushed() replace nosummary]
*! Text audits stacked into one long dataset: one row per question visit, with the seconds on screen.
program define ctoapi_paradata, rclass
    version 17
    syntax [varname(default=none string)] [if] [in] [using/] [, FORM(string) KEY(string) ID(string) ///
        ENUMerator(string) XLSform(string) CLEAR FRAME(string) REPLACE SAVing(string) KEEPfiles(string) ///
        RUSHed(real 2) NOSUMmary]
    * paths may be typed with \ or /, and ~ stands for the home folder
    foreach o in using key xlsform saving keepfiles {
        if `"``o''"' != "" _ctoapi_path `o' `"``o''"'
    }
    * asked before anything is downloaded
    if `"`frame'`saving'"' == "" & "`clear'" == "" {
        di as err "say where the result goes: {bf:clear} (replace the data in memory), {bf:frame(}{it:name}{bf:)} or {bf:saving(}{it:file.dta}{bf:)}"
        exit 198
    }
    _ctoapi_fw start paradata `"`varlist'"' `"`using'"' `"`form'"' `"`keepfiles'"'
    local dir `"`r(dir)'"'
    local temp = r(temp)
    * from here on, anything that stops the command also removes the temporary folder of downloaded files
    capture noisily {
        local args
        if `"`xlsform'"' != "" {
            if lower(`"`xlsform'"') == "server" {
                if `"`form'"' == "" {
                    di as err "xlsform(server) needs form()"
                    exit 198
                }
                _ctoapi_jcall formfetch "form=`form'" "quietly=1"
                local xlsform `"`r(file)'"'
            }
            else confirm file `"`xlsform'"'
        }
        if `"`using'"' != "" local args `""dir=`using'""'
        else {
            tempfile lf
            local kopt
            if `"`key'"' != "" local kopt `"key(`"`key'"')"'
            _ctoapi_fw get `varlist' `if' `in', form(`form') list(`"`lf'"') dir(`"`dir'"') `kopt' id(`id') enumerator(`enumerator')
            local args `""list=`lf'""'
        }
        if `"`xlsform'"' != "" local args `"`args' "xlsform=`xlsform'""'
        _ctoapi_fw put paradata `args', `clear' frame(`frame') `replace' saving(`saving') needdest
    }
    local rc = _rc
    if `rc' == 0 return add
    if `temp' _ctoapi_fw tidy `"`dir'"'
    if `rc' exit `rc'
    local N = return(N)
    di as txt "(" as res `N' as txt " question visit" cond(`N' == 1, "", "s") " from " as res return(files) as txt " text audit file" ///
        cond(return(files) == 1, "", "s") cond(return(unreadable) > 0, "; " + string(return(unreadable)) + cond(return(unreadable) == 1, " file was not a text audit and was", " files were not text audits and were") + " left out", "") ")"
    if "`nosummary'" == "" & `N' > 0 {
        local fr = cond(`"`frame'"' != "", `"`frame'"', cond("`clear'" != "", c(frame), ""))
        if "`fr'" != "" frame `fr': _ctoapi_pdsum, rushed(`rushed') form(`form')
        else {
            tempname sf
            frame create `sf'
            frame `sf' {
                quietly use `"`saving'"'
                _ctoapi_pdsum, rushed(`rushed') form(`form')
            }
            frame drop `sf'
        }
        return add
    }
    return scalar rushed = `rushed'
end

* the summary of a paradata dataset in memory: rushed questions, by question and by enumerator
program define _ctoapi_pdsum, rclass
    version 17
    syntax , RUSHed(real) [FORM(string)]
    local W 78
    tempvar fast
    quietly generate byte `fast' = seconds < `rushed' if !missing(seconds)
    local typed 0
    capture confirm variable field_type
    if !_rc {
        local typed 1
        quietly replace `fast' = . if inlist(field_type, "note", "calculate", "group", "repeat", "metadata", "paradata")
    }
    quietly count
    local nv = r(N)
    tempvar tag
    quietly egen byte `tag' = tag(KEY)
    quietly count if `tag'
    local ns = r(N)
    quietly drop `tag'
    quietly egen byte `tag' = tag(field)
    quietly count if `tag'
    local nq = r(N)
    drop `tag'
    quietly count if `fast' == 1
    local nr = r(N)
    quietly count if !missing(`fast')
    local nc = r(N)
    local pct = cond(`nc' > 0, 100 * `nr' / `nc', 0)
    return scalar N_rushed = `nr'
    return scalar N_counted = `nc'
    return scalar N_submissions = `ns'
    return scalar N_questions = `nq'

    di _n as txt "{hline `W'}"
    di as txt " {bf:ctoapi paradata}  " as res "`form'" as txt "{col `=`W' - 14'}" as res %6.0fc `nv' as txt " visits"
    di as txt "{hline `W'}"
    di as txt " Submissions{col 22}" as res `ns' as txt "   (" as res `nq' as txt " question" cond(`nq' == 1, "", "s") " visited)"
    local pcts = strtrim(string(`pct', "%5.1f"))
    di as txt " Rushed{col 22}" as res `nr' as txt " of " as res `nc' as txt " visits under " as res "`rushed'" as txt " seconds (" as res "`pcts'" as txt "%)" ///
        cond(`nr' > 0, "{err}  <- check these questions", "")
    if !`typed' di as txt "{col 22}(notes and calculations are counted too; add xlsform() to leave them out)"
    else di as txt "{col 22}(notes, calculations and groups are left out)"

    * questions: visits, median seconds, share rushed; the 10 most rushed
    tempname qf
    frame put field seconds `fast', into(`qf')
    frame `qf' {
        quietly drop if missing(`fast')
        if _N > 0 {
            quietly collapse (count) visits = seconds (median) med = seconds (mean) share = `fast', by(field)
            * only questions with at least one rushed visit
            quietly drop if share == 0
            quietly gsort -share -visits field
        }
        if _N > 0 {
            di as txt "{hline `W'}"
            di as txt " {bf:Most rushed questions}{col 40}visits{col 50}median seconds{col 68}rushed"
            local n = min(_N, 10)
            forvalues i = 1/`n' {
                local f = abbrev(field[`i'], 36)
                di as txt "   `f'{col 40}" as res %6.0f visits[`i'] as txt "{col 50}" as res %14.1f med[`i'] ///
                    as txt "{col 68}" as res %5.0f 100 * share[`i'] as txt "%"
            }
            if _N > 10 di as txt "   ... " _N - 10 " more question" cond(_N - 10 == 1, "", "s") " with rushed visits"
        }
    }
    frame drop `qf'

    * enumerators, when the data has them
    capture confirm variable enumerator
    if !_rc {
        tempname ef
        frame put enumerator seconds `fast', into(`ef')
        frame `ef' {
            quietly drop if missing(`fast')
            if _N > 0 {
                quietly collapse (count) visits = seconds (median) med = seconds (mean) share = `fast', by(enumerator)
                quietly gsort -share -visits enumerator
                di as txt "{hline `W'}"
                di as txt " {bf:By enumerator}{col 40}visits{col 50}median seconds{col 68}rushed"
                local n = min(_N, 15)
                forvalues i = 1/`n' {
                    local e = abbrev(enumerator[`i'], 36)
                    di as txt "   `e'{col 40}" as res %6.0f visits[`i'] as txt "{col 50}" as res %14.1f med[`i'] ///
                        as txt "{col 68}" as res %5.0f 100 * share[`i'] as txt "%"
                }
                if _N > 15 di as txt "   ... " _N - 15 " more enumerators"
            }
        }
        frame drop `ef'
    }
    di as txt "{hline `W'}"
    drop `fast'
end

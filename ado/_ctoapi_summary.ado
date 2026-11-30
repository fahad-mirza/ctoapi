*! _ctoapi_summary 1.4.10  29nov2026  Fahad Mirza
*! The monitoring summary shown after ctoapi data / ctoapi sync, from the data in memory:
*! progress, period, review status, form versions, duplicates, interview length,
*! recent days, enumerators, variables, repeat groups and the download itself.
program define _ctoapi_summary, rclass
    version 17
    syntax [, FORM(string) TITLE(string) SINCEtxt(string) REView(string) ENUMerator(string) ID(string) ///
        TARget(integer 0) SHORT(real 15) DAYS(integer 7) NNEW(integer -1) NREFreshed(integer -1) ///
        FRAMES(string) FSTATE(string) BYTES(string) SECONDS(string) WAITED(string) COMPressed(string) FILE(string) NOSHOW ///
        DATEVAR(string) TZlabel(string)]

    local N = _N
    * every time in this table is UTC (SurveyCTO's clock); the header shows the time of the run in UTC too
    _ctoapi_utcnow
    local now `"`r(text)'"'
    local show = "`noshow'" == ""
    tempvar order day dur dup
    quietly generate long `order' = _n

    * ---------------------------------------------------------------- dates
    * with timezone(): the period and the days follow the local copy (e.g. SubmissionDate_local)
    local tzl = cond(`"`tzlabel'"' != "", `"`tzlabel'"', "UTC")
    local tzshort = cond(`"`tzlabel'"' == "", "UTC", cond(strlen(`"`tzlabel'"') <= 14, `"`tzlabel'"', "local"))
    local dv `datevar'
    foreach v in SubmissionDate submissionDate CompletionDate completionDate {
        if "`dv'" != "" continue
        capture confirm numeric variable `v', exact
        if _rc continue
        local f : format `v'
        if substr("`f'", 1, 3) == "%tc" local dv `v'
    }
    local unix0 = clock("01jan1970 00:00:00", "DMYhms")
    if "`dv'" != "" & `N' > 0 {
        quietly summarize `dv', meanonly
        local tfirst = r(min)
        local tlast = r(max)
        quietly generate long `day' = dofc(`dv')
        local dlast = dofc(`tlast')
        return scalar first = round((`tfirst' - `unix0') / 1000)
        return local period = trim(string(`tfirst', "%tcDD_Mon_CCYY_HH:MM:SS")) + " to " + trim(string(`tlast', "%tcDD_Mon_CCYY_HH:MM:SS")) + " `tzshort'"
    }

    * ---------------------------------------------------------------- review status
    local rv
    foreach v in review_status reviewStatus {
        if "`rv'" != "" continue
        capture confirm string variable `v', exact
        if !_rc local rv `v'
    }
    if "`rv'" != "" & `N' > 0 {
        quietly count if lower(`rv') == "approved"
        local nA = r(N)
        quietly count if lower(`rv') == "rejected"
        local nR = r(N)
        local nP = `N' - `nA' - `nR'
        return scalar N_approved = `nA'
        return scalar N_rejected = `nR'
        return scalar N_pending = `nP'
    }

    * ---------------------------------------------------------------- form versions
    local vv
    foreach v in formdef_version formDefinitionVersion {
        if "`vv'" != "" continue
        capture confirm variable `v', exact
        if !_rc local vv `v'
    }
    local vtxt
    if "`vv'" != "" & `N' > 0 {
        tempvar vn
        capture confirm string variable `vv'
        if !_rc quietly generate double `vn' = real(`vv')
        else quietly generate double `vn' = `vv'
        quietly summarize `vn', meanonly
        if r(N) > 0 {
            local vmax = r(max)
            quietly count if `vn' < `vmax'
            local nold = r(N)
            return scalar N_oldversion = `nold'
            quietly levelsof `vn', local(vers)
            return local versions "`vers'"
            local vtxt = string(`vmax', "%15.0f") + ": " + string(`N' - `nold', "%9.0fc")
            if `nold' > 0 local vtxt "`vtxt'   older: `nold'"
        }
    }

    * ---------------------------------------------------------------- duplicates
    local kv
    foreach v in KEY submissionId instanceID {
        if "`kv'" != "" continue
        capture confirm variable `v', exact
        if !_rc local kv `v'
    }
    local dupk .
    if "`kv'" != "" & `N' > 0 {
        quietly bysort `kv' (`order'): generate byte `dup' = _N > 1
        quietly count if `dup' & `kv' == `kv'[_n - 1]
        local dupk = r(N)
        drop `dup'
        sort `order'
        return scalar N_dupkey = `dupk'
    }
    local dupi .
    if "`id'" != "" & `N' > 0 {
        confirm variable `id'
        tempvar dupid
        quietly bysort `id' (`order'): generate byte `dupid' = _N > 1 & !missing(`id')
        quietly count if `dupid' & `id' != `id'[_n - 1]
        local dupi = r(N)
        quietly count if `dupid'
        local dupirows = r(N)
        if `dupi' > 0 {
            quietly levelsof `id' if `dupid', local(dl) clean
            local dl : list retokenize dl
            if `: word count `dl'' > 20 {
                local short20
                forvalues j = 1/20 {
                    local short20 `short20' `: word `j' of `dl''
                }
                local dl "`short20' ..."
            }
            return local dupids `"`dl'"'
        }
        sort `order'
        return scalar N_dupid = `dupi'
    }

    * ---------------------------------------------------------------- interview length (minutes)
    local hasdur 0
    capture confirm numeric variable duration, exact
    if !_rc {
        quietly generate double `dur' = duration / 60
        local hasdur 1
    }
    else {
        local st
        local en
        foreach v in starttime start {
            capture confirm numeric variable `v', exact
            if !_rc & "`st'" == "" local st `v'
        }
        foreach v in endtime end {
            capture confirm numeric variable `v', exact
            if !_rc & "`en'" == "" local en `v'
        }
        if "`st'" != "" & "`en'" != "" {
            local f1 : format `st'
            local f2 : format `en'
            if substr("`f1'", 1, 3) == "%tc" & substr("`f2'", 1, 3) == "%tc" {
                quietly generate double `dur' = (`en' - `st') / 60000
                quietly replace `dur' = . if `dur' < 0
                local hasdur 1
            }
        }
    }
    if `hasdur' & `N' > 0 {
        quietly summarize `dur', detail
        if r(N) > 0 {
            local dmed = r(p50)
            local dmin = r(min)
            local dmax = r(max)
            quietly count if `dur' < `short'
            local nshort = r(N)
            return scalar dur_median = `dmed'
            return scalar dur_min = `dmin'
            return scalar dur_max = `dmax'
            return scalar N_short = `nshort'
        }
        else local hasdur 0
    }

    * ---------------------------------------------------------------- recent days
    if "`dv'" != "" & `N' > 0 & `days' > 0 {
        tempname bd
        matrix `bd' = J(`days', 1, 0)
        local rn
        local daytxt
        forvalues j = 1/`days' {
            local d = `dlast' - `days' + `j'
            quietly count if `day' == `d'
            matrix `bd'[`j', 1] = r(N)
            local rn `rn' `=string(`d', "%tdCCYY-NN-DD")'
            local dl`j' = string(`d', "%tdDay_DD")
            local dc`j' = r(N)
        }
        matrix rownames `bd' = `rn'
        matrix colnames `bd' = submissions
        return matrix by_day = `bd'
    }

    * ---------------------------------------------------------------- enumerators
    local nenum 0
    if "`enumerator'" != "" & `N' > 0 {
        confirm variable `enumerator'
        tempname ef be
        tempvar es
        capture confirm string variable `enumerator'
        if !_rc quietly generate `es' = substr(`enumerator', 1, 240)
        else {
            local vl : value label `enumerator'
            if "`vl'" != "" quietly decode `enumerator', generate(`es')
            else quietly generate `es' = string(`enumerator')
        }
        quietly replace `es' = "(missing)" if `es' == ""
        local dayvar = cond("`dv'" != "", "`day'", "")
        local durvar = cond(`hasdur', "`dur'", "")
        frame put `es' `dayvar' `durvar', into(`ef')
        frame `ef' {
            rename `es' enum
            generate byte _one = 1
            if "`dayvar'" != "" generate byte _today = `dayvar' == `dlast'
            else generate byte _today = .
            if "`durvar'" != "" rename `durvar' _dur
            else generate double _dur = .
            collapse (sum) total = _one today = _today (median) med = _dur, by(enum)
            gsort -total enum
            local nenum = _N
            matrix `be' = J(_N, 3, .)
            local rn
            forvalues j = 1/`=_N' {
                matrix `be'[`j', 1] = today[`j']
                matrix `be'[`j', 2] = total[`j']
                matrix `be'[`j', 3] = med[`j']
                local nm = substr(strtoname(enum[`j']), 1, 32)
                local rn `rn' `nm'
                local en`j' = enum[`j']
                local et`j' = today[`j']
                local eT`j' = total[`j']
                local em`j' = med[`j']
            }
            matrix rownames `be' = `rn'
            matrix colnames `be' = today total median_minutes
        }
        frame drop `ef'
        return scalar N_enum = `nenum'
        return matrix by_enum = `be'
    }

    * ---------------------------------------------------------------- variables
    local knum 0
    local kstr 0
    local kdate 0
    local kempty 0
    local empties
    foreach v of varlist _all {
        if inlist("`v'", "`order'", "`day'", "`dur'") continue
        if substr("`v'", 1, 2) == "__" continue
        capture confirm string variable `v'
        if !_rc local ++kstr
        else {
            local f : format `v'
            if substr("`f'", 1, 2) == "%t" local ++kdate
            else local ++knum
        }
        if `N' > 0 {
            quietly count if !missing(`v')
            if r(N) == 0 {
                local ++kempty
                local empties `empties' `v'
            }
        }
    }
    return scalar k_num = `knum'
    return scalar k_str = `kstr'
    return scalar k_date = `kdate'
    return scalar k_empty = `kempty'
    if "`empties'" != "" return local empty "`empties'"
    drop `order'
    capture drop `day'
    capture drop `dur'
    capture drop `dupid'
    capture drop `vn'

    * ---------------------------------------------------------------- display
    * one layout for every ctoapi table: 78 characters wide, labels at column 2,
    * values from column 22, numbers right-aligned
    if !`show' exit
    if `"`title'"' == "" local title "ctoapi data"
    local W 78
    di _n as txt "{hline `W'}"
    di as txt " {bf:`title'}  " as res "`form'" as txt "{col `=`W' - strlen("`now'")'}`now'"
    di as txt "{hline `W'}"

    local sub
    if `nnew' >= 0 {
        local sub = strtrim(string(`nnew', "%12.0fc")) + " new"
        if `nrefreshed' > 0 local sub = "`sub', " + strtrim(string(`nrefreshed', "%12.0fc")) + " refreshed"
    }
    else if `"`sincetxt'"' != "" local sub "received after `sincetxt'"
    if `target' > 0 {
        local pct = strtrim(string(100 * `N' / `target', "%5.1f"))
        local sub = cond("`sub'" != "", "`sub'   ", "") + "target " + strtrim(string(`target', "%12.0fc")) + ": `pct'%"
    }
    _ctoapi_row "Submissions" `"{res}`=strtrim(string(`N', "%12.0fc"))'{txt}`=cond("`sub'" != "", "   (`sub')", "")'"'
    if `N' == 0 {
        di as txt "{hline `W'}"
        exit
    }
    if "`dv'" != "" {
        _ctoapi_row "Period" `"{res}`=string(`tfirst', "%tcDD_Mon_CCYY_HH:MM:SS")'{txt}  to  {res}`=string(`tlast', "%tcDD_Mon_CCYY_HH:MM:SS")'{txt} `tzshort'"'
        if `"`tzlabel'"' != "" _ctoapi_row "Times" `"{res}`tzl'{txt} (local; UTC originals kept, local copies end in _local)"'
    }
    if "`rv'" != "" {
        local t "approved {res}`=strtrim(string(`nA', "%12.0fc"))'{txt}   rejected {res}`=strtrim(string(`nR', "%12.0fc"))'"
        if `nP' > 0 local t "`t'{txt}   awaiting review {res}`=strtrim(string(`nP', "%12.0fc"))'"
        _ctoapi_row "Review status" `"`t'"'
    }
    else if `"`review'"' == "" _ctoapi_row "Review status" "approved only (SurveyCTO's default; review() adds others)"
    if "`vtxt'" != "" {
        local t "{res}`=strtrim("`vtxt'")'"
        if `nold' > 0 local t "`t'{err}   <- older version: check these devices"
        _ctoapi_row "Form version" `"`t'"'
    }
    if `dupk' < . | `dupi' < . {
        local t
        if `dupk' < . local t "`kv' {res}`=strtrim(string(`dupk', "%12.0fc"))'{txt}"
        if `dupi' < . {
            if "`t'" != "" local t "`t'   "
            local t "`t'`id' {res}`=strtrim(string(`dupi', "%12.0fc"))'{txt}"
        }
        if `dupk' > 0 & `dupk' < . local t "`t'{err}   <- repeated submissions"
        if `dupi' > 0 & `dupi' < . local t "`t'{err}   <- see r(dupids)"
        _ctoapi_row "Duplicates" `"`t'"'
    }
    if `hasdur' {
        local t "median {res}`=strtrim(string(`dmed', "%9.1f"))'{txt}   shortest {res}`=strtrim(string(`dmin', "%9.1f"))'{txt}   longest {res}`=strtrim(string(`dmax', "%9.1f"))'"
        local t "`t'{txt}   under `short' min: {res}`nshort'"
        _ctoapi_row "Length (minutes)" `"`t'"'
        if `nshort' > 0 _ctoapi_row "" `"{err}<- `nshort' shorter than `short' minutes: check these interviews"'
    }

    * recent days: day names on one line, counts under them, 7 to a line
    if "`dv'" != "" & `days' > 0 {
        di as txt "{hline `W'}"
        local per 7
        forvalues s = 1(`per')`days' {
            local e = min(`s' + `per' - 1, `days')
            local l1
            local l2
            forvalues j = `s'/`e' {
                local c = 22 + 8 * (`j' - `s')
                local l1 "`l1'{col `c'}{ralign 7:`dl`j''}"
                local c2 = `c'
                local l2 "`l2'{col `c2'}{res}{ralign 7:`dc`j''}{txt}"
            }
            local lab = cond(`s' == 1, "Last `days' days (" + cond("`tzshort'" == "UTC", "UTC", "local") + ")", "")
            di as txt " `lab'" `"`l1'"'
            di as txt `"`l2'"'
        }
    }

    * enumerators
    if `nenum' > 0 {
        di as txt "{hline `W'}"
        di as txt " {bf:By enumerator}{col 36}{ralign 10:last day}{col 48}{ralign 10:total}{col 60}{ralign 14:median minutes}"
        local show_n = min(`nenum', 30)
        local nflag 0
        forvalues j = 1/`show_n' {
            local flag
            if `em`j'' < `short' & `em`j'' < . {
                local flag "{err}  <-"
                local ++nflag
            }
            local nm = abbrev(`"`en`j''"', 30)
            local a1 = cond(`et`j'' < ., strtrim(string(`et`j'', "%10.0fc")), ".")
            local a2 = strtrim(string(`eT`j'', "%10.0fc"))
            local a3 = cond(`em`j'' < ., strtrim(string(`em`j'', "%10.1f")), ".")
            di as txt "   `nm'{col 36}{res}{ralign 10:`a1'}{col 48}{ralign 10:`a2'}{col 60}{ralign 14:`a3'}`flag'"
        }
        if `nenum' > 30 di as txt "   ... `=`nenum' - 30' more in r(by_enum)"
        if `nflag' > 0 di as err "   <- at least half of this enumerator's interviews were under `short' minutes"
    }

    di as txt "{hline `W'}"
    local t "{res}`=`knum' + `kstr' + `kdate''{txt}   numeric {res}`knum'{txt}   text {res}`kstr'{txt}   dates {res}`kdate'"
    if `kempty' > 0 local t "`t'{txt}   entirely empty {res}`kempty'"
    _ctoapi_row "Variables" `"`t'"'
    if "`frames'" != "" {
        local t
        foreach fr of local frames {
            capture frame `fr': local nr = _N
            if _rc continue
            if "`t'" != "" local t "`t'{txt}, "
            local t "`t'{txt}`fr' {res}`=strtrim(string(`nr', "%12.0fc"))'"
        }
        local fs = cond("`fstate'" == "dropped", "own frames, dropped after this; keepframes keeps them", "own frames, kept in memory")
        _ctoapi_row "Repeat groups" `"`t'{txt} rows (`fs')"'
    }
    if "`bytes'" != "" {
        local mb = `bytes' / 1048576
        local sz = cond(`mb' >= 1, strtrim(string(`mb', "%9.1f")) + " MB", cond(`bytes' >= 1024, strtrim(string(`bytes' / 1024, "%9.0f")) + " KB", "`bytes' bytes"))
        local t "{res}`sz'"
        if "`compressed'" != "" local t "`t'{txt}, compressed"
        if "`seconds'" != "" {
            * shown with a leading zero (0.3, not .3); time spent waiting for the rate limit is left out
            local secs = cond(real("`seconds'") < 0.1, "under 0.1", strtrim(string(real("`seconds'"), "%9.1f")))
            local t "`t'{txt}, `secs' s"
            if "`waited'" != "" local t "`t' (plus `waited' s waiting for the server)"
        }
        _ctoapi_row "Download" `"`t'"'
    }
    if `"`file'"' != "" _ctoapi_row "Saved to" `"{res}`file'"'
    di as txt "{hline `W'}"
end

* one row of a ctoapi table: label at column 2, value from column 22
program define _ctoapi_row
    args label value
    di as txt " `label'{col 22}" `"`value'"'
end

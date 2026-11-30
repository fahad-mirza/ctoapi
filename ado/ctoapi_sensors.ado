*! ctoapi_sensors 1.4.12  29nov2026  Fahad Mirza
*! ctoapi sensors streamvars [if] [in], form() [quiet still moving ranges() sensors() saving() frame() clear replace detail() keepfiles() key() id() nocompare]
*! ctoapi sensors using folder, {clear|frame()|saving()} [quiet still moving ranges() sensors() detail() replace]
*! Sensor streams (light, sound level, sound pitch, movement) summarised per submission.
program define ctoapi_sensors, rclass
    version 17
    syntax [varlist(default=none)] [if] [in] [using/] [, FORM(string) KEY(string) ID(string) ///
        QUIET STILL MOVING RANGES(string) SENSors(string) CLEAR FRAME(string) REPLACE SAVing(string) ///
        DETail(string) KEEPfiles(string) NOCOMPare]
    * paths may be typed with \ or /, and ~ stands for the home folder
    foreach o in using key saving keepfiles {
        if `"``o''"' != "" _ctoapi_path `o' `"``o''"'
    }
    * stream columns that are entirely empty may arrive as numbers: leave those out
    local sv
    foreach v of local varlist {
        capture confirm string variable `v'
        if !_rc local sv `sv' `v'
    }
    if "`varlist'" != "" & "`sv'" == "" {
        di as txt "(no sensor files: the stream columns are empty)"
        return scalar N = 0
        exit
    }
    _ctoapi_fw start sensors `"`sv'"' `"`using'"' `"`form'"' `"`keepfiles'"'
    local dir `"`r(dir)'"'
    local temp = r(temp)
    if "`id'" == "" local id KEY
    * adding to the data in memory: refuse a clash before anything is downloaded
    if `"`using'"' == "" & `"`frame'`saving'"' == "" & "`clear'" == "" & "`replace'" == "" {
        local clash
        foreach v of local sv {
            quietly levelsof `v' if `v' != "", local(f1) clean
            local f1 : word 1 of `f1'
            if !ustrregexm(`"`f1'"', "(LL|SL|SP|MV)_[0-9a-fA-F-]{36}") continue
            local c = ustrregexs(1)
            local nm = cond("`c'" == "LL", "light", cond("`c'" == "SL", "sound", cond("`c'" == "SP", "pitch", "movement")))
            foreach x in mean sd median min max rows readings period quiet still moving {
                capture confirm variable `nm'_`x', exact
                if !_rc local clash `clash' `nm'_`x'
            }
        }
        if "`clash'" != "" {
            if `temp' _ctoapi_fw tidy `"`dir'"'
            di as err "variables already in the data: `clash'; add {bf:replace} to overwrite them"
            exit 110
        }
    }
    * from here on, anything that stops the command also removes the temporary folder of downloaded files
    capture noisily {
        if `"`using'"' != "" local args `""dir=`using'""'
        else {
            tempfile lf
            local kopt
            if `"`key'"' != "" local kopt `"key(`"`key'"')"'
            _ctoapi_fw get `sv' `if' `in', form(`form') list(`"`lf'"') dir(`"`dir'"') `kopt' id(`id')
            local args `""list=`lf'""'
        }
        foreach o in quiet still moving {
            if "``o''" != "" local args `"`args' "`o'=1""'
        }
        * ranges() with mixed brackets, e.g. lit[100 1000), must be typed in quotes; drop them here
        if `"`ranges'"' != "" {
            local ranges : subinstr local ranges `"""' "", all
            local args `"`args' "ranges=`ranges'""'
        }
        if `"`sensors'"' != "" local args `"`args' "sensors=`sensors'""'

        * one row per period, with the yes/no columns, when asked
        if `"`detail'"' != "" {
            _ctoapi_load `"`detail'"' "" "`replace'" sensors `args' "detail=1"
            di as txt "(" as res r(N) as txt " rows, one per period of each file, in frame {bf:`detail'})"
        }
        * the summary: to a destination, or added to the data in memory
        if `"`using'"' != "" | `"`frame'`saving'"' != "" | "`clear'" != "" {
            _ctoapi_fw put sensors `args', `clear' frame(`frame') `replace' saving(`saving') needdest
            local N = r(N)
            local svars `"`r(sensorvars)'"'
            local mode put
        }
        else {
            tempname sf lnk
            frame create `sf'
            frame `sf': _ctoapi_jcall sensors `args'
            local N = r(N)
            local svars `"`r(sensorvars)'"'
            local mode add
            local clash
            foreach v of local svars {
                capture confirm variable `v', exact
                if !_rc local clash `clash' `v'
            }
            if "`clash'" != "" & "`replace'" == "" {
                di as err "variables already in the data: `clash'; add {bf:replace} to overwrite them"
                frame drop `sf'
                exit 110
            }
            if "`clash'" != "" drop `clash'
            if `N' > 0 {
                quietly frlink m:1 `id', frame(`sf' KEY) generate(`lnk')
                quietly frget `svars', from(`lnk')
                drop `lnk'
            }
            frame drop `sf'
        }
    }
    local rc = _rc
    * the frame the statistics were built in, if the command stopped before dropping it
    if "`sf'" != "" capture frame drop `sf'
    if `temp' _ctoapi_fw tidy `"`dir'"'
    if `rc' exit `rc'
    local nv : word count `svars'
    if "`mode'" == "add" di as txt "(sensor statistics of " as res `N' as txt " submission" cond(`N' == 1, "", "s") ": " ///
        as res `nv' as txt " variables added, e.g. " as res "`: word 1 of `svars''" as txt "; see {bf:describe `: word 1 of `svars''-`: word `nv' of `svars''})"
    else {
        local where = cond(`"`frame'"' != "", "in frame {bf:`frame'}", cond("`clear'" != "", "now in memory", "in the file"))
        di as txt "(sensor statistics of " as res `N' as txt " submission" cond(`N' == 1, "", "s") " `where': " as res `nv' as txt " variables)"
    }
    return scalar N = `N'
    return local sensorvars `"`svars'"'

    * SurveyCTO's own figures, when the form has a sensor_statistics field named pct_quiet etc.
    if "`mode'" == "add" & "`nocompare'" == "" {
        local cmp
        foreach pr in "pct_quiet sound_quiet" "pct_still movement_still" "pct_moving movement_moving" {
            local a : word 1 of `pr'
            local b : word 2 of `pr'
            capture confirm numeric variable `a' `b', exact
            if _rc continue
            quietly count if !missing(`a', `b')
            local nn = r(N)
            if `nn' == 0 continue
            tempvar dd
            quietly generate double `dd' = abs(`a' - `b') if !missing(`a', `b')
            quietly count if `dd' < 0.0001
            local ok = r(N)
            quietly summarize `dd'
            local mx = r(max)
            drop `dd'
            di as txt "  `b' and SurveyCTO's `a' agree on " as res `ok' as txt " of " as res `nn' as txt " submissions" ///
                cond(`ok' < `nn', " (largest difference " + strtrim(string(`mx', "%9.4f")) + ")", "")
            local cmp `cmp' `b':`ok'/`nn'
        }
        if "`cmp'" != "" return local compare "`cmp'"
    }
end

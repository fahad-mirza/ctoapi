*! _ctoapi_levels 1.5.0  01dec2026  Fahad Mirza
*! One dataset for each level of a form (ctoapi data ..., bylevel): the submissions, and each repeat
*! group in its own frame. After _ctoapi_links has tied each repeat-group row to the row above it,
*! this adds to every repeat-group frame
*!   submission_key      the KEY of the submission the row belongs to
*!   <repeat>_no         the row's number in its repeat group, and in each repeat group above it
*!                       (KEY uuid:x/members[2]/plots[1] gives members_no 2 and plots_no 1)
*!   the variables of the rows above it (all of them, or those named in carry())
*! and to the submissions _count_<repeat> for every repeat group, however deep.
*! Repeat groups that sit side by side stay in separate frames: they are never paired row by row.
program define _ctoapi_levels, rclass
    version 17
    syntax, MAIN(name) [FRAMES(string) PREFix(string) CARRY(string) LINKS(string)]

    * ---- the frames that were linked, outer repeat groups before the ones inside them
    local nf 0
    foreach fr of local frames {
        capture frame `fr': confirm variable _parent
        if _rc continue
        frame `fr' {
            local k1 = KEY[1]
            local depth = strlen(`"`k1'"') - strlen(subinstr(`"`k1'"', "/", "", .))
        }
        if `depth' < 1 continue
        local ++nf
        local F`nf' `fr'
        local D`nf' `depth'
    }
    local order
    forvalues d = 1/20 {
        forvalues i = 1/`nf' {
            if `D`i'' == `d' local order `order' `i'
        }
    }

    local W 78
    di _n as txt "{hline `W'}"
    di as txt " {bf:ctoapi bylevel}  " as res "one dataset for each level" as txt "{col `=`W' - 14'}" %4.0f `=`nf' + 1' " levels"
    di as txt "{hline `W'}"
    di as txt " {bf:Frame}{col 28}{ralign 9:rows}{col 40}{bf:One row for each}{col 60}{bf:Taken from above}"
    frame `main': local nmain = _N
    di as txt "   `=abbrev("`main'", 22)'{col 28}" as res "{ralign 9:`=strtrim(string(`nmain', "%12.0fc"))'}" as txt "{col 40}submission"

    local levels `main'
    foreach i of local order {
        local fr `F`i''
        local rep = substr("`fr'", strlen("`prefix'") + 1, .)
        * the frame above this one, as _ctoapi_links found it (links holds child:parent pairs)
        local pfr `main'
        foreach pair of local links {
            if substr("`pair'", 1, strlen("`fr'") + 1) == "`fr':" local pfr = substr("`pair'", strlen("`fr'") + 2, .)
        }
        frame `fr' {
            * ---- which submission, and the row's number at each level (read from KEY)
            capture drop submission_key
            quietly generate submission_key = cond(strpos(KEY, "/") > 0, substr(KEY, 1, strpos(KEY, "/") - 1), KEY)
            label variable submission_key "KEY of the submission this row belongs to"
            tempvar rest seg
            quietly generate strL `rest' = cond(strpos(KEY, "/") > 0, substr(KEY, strpos(KEY, "/") + 1, .), "")
            quietly generate strL `seg' = ""
            local ids
            forvalues j = 1/`D`i'' {
                quietly replace `seg' = cond(strpos(`rest', "/") > 0, substr(`rest', 1, strpos(`rest', "/") - 1), `rest')
                quietly replace `rest' = cond(strpos(`rest', "/") > 0, substr(`rest', strpos(`rest', "/") + 1, .), "")
                local s1 = `seg'[1]
                local b = strpos(`"`s1'"', "[")
                if `b' < 2 continue
                local lv = substr(strtoname(substr(`"`s1'"', 1, `b' - 1) + "_no"), 1, 31)
                * a question of the form that happens to have this name is left alone
                capture confirm variable `lv', exact
                if !_rc {
                    local mine : char `lv'[ctoapi_level]
                    if "`mine'" == "" local lv "_`lv'"
                }
                capture drop `lv'
                quietly generate long `lv' = real(substr(`seg', strpos(`seg', "[") + 1, strpos(`seg', "]") - strpos(`seg', "[") - 1))
                label variable `lv' "Row number in repeat group `=substr(`"`s1'"', 1, `b' - 1)'"
                char `lv'[ctoapi_level] "`=substr(`"`s1'"', 1, `b' - 1)'"
                local ids `ids' `lv'
            }
            drop `rest' `seg'

            * ---- the variables of the row above (which already carries those above it)
            frame `pfr' {
                local pvars
                foreach v of varlist _all {
                    local pvars `pvars' `v'
                }
            }
            local skip KEY PARENT_KEY _parent _level submission_key
            local want
            foreach v of local pvars {
                if `: list v in skip' continue
                if substr("`v'", 1, 7) == "SET_OF_" | substr("`v'", 1, 7) == "_count_" continue
                if `"`carry'"' != "" & !`: list v in carry' continue
                capture confirm variable `v', exact
                if !_rc continue
                local want `want' `v'
            }
            local ngot 0
            local missed
            if "`want'" != "" {
                capture frget `want', from(_parent)
                if _rc {
                    * one at a time, so a variable that cannot be copied does not stop the others
                    foreach v of local want {
                        capture frget `v', from(_parent)
                        if _rc local missed `missed' `v'
                        else local ++ngot
                    }
                }
                else local ngot : word count `want'
            }
            order submission_key `ids'
            local nrows = _N
            local idtxt : subinstr local ids " " ", ", all
        }
        di as txt "   `=abbrev("`fr'", 22)'{col 28}" as res "{ralign 9:`=strtrim(string(`nrows', "%12.0fc"))'}" ///
            as txt "{col 40}`=abbrev("`rep'", 18)' row{col 60}" as res `ngot' as txt " variable" cond(`ngot' == 1, "", "s") " of `=abbrev("`pfr'", 12)'"
        if "`missed'" != "" di as txt "{p 5 7 2}note: could not be copied down: `missed'{p_end}"

        * ---- how many rows of this repeat group each submission has
        local cv = substr("_count_`rep'", 1, 32)
        tempname cf
        frame `fr': frame put submission_key, into(`cf')
        frame `cf' {
            quietly contract submission_key, freq(_count)
            rename submission_key KEY
        }
        frame `main' {
            capture drop `cv'
            tempvar lk
            quietly frlink 1:1 KEY, frame(`cf') generate(`lk')
            quietly frget `cv' = _count, from(`lk')
            quietly replace `cv' = 0 if missing(`cv')
            drop `lk'
            label variable `cv' "Rows in repeat group `rep'"
        }
        frame drop `cf'
        local levels `levels' `fr'
    }
    di as txt "{hline `W'}"
    di as txt " Every repeat-group row has {bf:submission_key} (which submission it belongs to) and a"
    di as txt " row number for each level (such as {bf:members_no}), and carries the variables of the"
    di as txt " rows above it. The submissions have {bf:_count_}{it:repeat}: how many rows each has."
    di as txt " Save them with {bf:export(dta)}; the frames stay in memory until you drop them."
    di as txt "{hline `W'}"
    return local levels "`levels'"
    return scalar n_levels = `nf' + 1
end

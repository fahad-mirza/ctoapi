*! _ctoapi_links 1.4.13  30nov2026  Fahad Mirza
*! Links repeat-group frames to their parent (ctoapi data ..., format(longcsv) allrepeats link).
*! Each child row's PARENT_KEY is the KEY of the row it belongs to: a plot points to its member,
*! a member to its household. The parent repeat is the last part of PARENT_KEY, e.g.
*! uuid:.../members[2] -> members. Adds, in each child frame, _parent (an frlink to the parent
*! frame) and _level; in each parent, _count_<repeat> (rows in that repeat group).
program define _ctoapi_links, rclass
    version 17
    syntax, MAIN(name) FRAMES(string) [PREFix(string) NOSHOW]

    local links
    local norph 0
    local k 0
    foreach fr of local frames {
        local rep = substr("`fr'", strlen("`prefix'") + 1, .)
        capture frame `fr': confirm string variable PARENT_KEY
        if _rc {
            di as txt "note: frame `fr' has no PARENT_KEY column (the pointer to the row above it), so it was not linked"
            continue
        }
        frame `fr': local nrows = _N
        if `nrows' == 0 {
            di as txt "note: frame `fr' is empty, so it was not linked"
            continue
        }
        local parent `main'
        if `nrows' > 0 {
            frame `fr': local pk = PARENT_KEY[1]
            local pos = strrpos(`"`pk'"', "/")
            if `pos' > 0 {
                local seg = substr(`"`pk'"', `pos' + 1, .)
                local b = strpos(`"`seg'"', "[")
                if `b' > 1 local seg = substr(`"`seg'"', 1, `b' - 1)
                local parent = substr(strtoname("`prefix'`seg'"), 1, 32)
            }
        }
        capture frame `parent': confirm string variable KEY
        if _rc {
            di as txt "note: the frame above `fr' (`parent') is not loaded or has no KEY column, so `fr' was not linked"
            continue
        }
        frame `fr' {
            capture drop _parent
            capture drop _level
            quietly frlink m:1 PARENT_KEY, frame(`parent' KEY) generate(_parent)
            quietly count if missing(_parent)
            local orph = r(N)
            quietly generate _level = "`rep'"
            label variable _level "Repeat group of this row"
            label variable _parent "Link to the parent row in frame `parent' (use frget ..., from(_parent))"
        }
        local norph = `norph' + `orph'

        * number of child rows on each parent row
        local cv = substr("_count_`rep'", 1, 32)
        tempname cf
        frame `fr': frame put PARENT_KEY, into(`cf')
        frame `cf' {
            quietly contract PARENT_KEY, freq(_count)
            rename PARENT_KEY KEY
        }
        frame `parent' {
            capture drop `cv'
            tempvar lk
            quietly frlink 1:1 KEY, frame(`cf') generate(`lk')
            quietly frget `cv' = _count, from(`lk')
            quietly replace `cv' = 0 if missing(`cv')
            drop `lk'
            label variable `cv' "Rows in repeat group `rep'"
        }
        frame drop `cf'
        local links `links' `fr':`parent'
        local ++k
        local f`k' `fr'
        local l`k' `rep'
        local p`k' `parent'
        local n`k' `nrows'
        local o`k' `orph'
    }
    return local links "`links'"
    return scalar N_orphans = `norph'
    if "`noshow'" != "" | `k' == 0 exit

    frame `main': local nmain = _N
    local W 78
    di _n as txt "{hline `W'}"
    di as txt " {bf:ctoapi link}  " as res "repeat groups" as txt "{col `=`W' - 14'}" %4.0f `k' " linked"
    di as txt "{hline `W'}"
    di as txt " {bf:Frame}{col 30}{bf:Level}{col 44}{ralign 9:rows}{col 56}{bf:Parent frame}{col 70}{ralign 8:no parent}"
    di as txt "   `=abbrev("`main'", 24)'{col 30}main{col 44}" as res "{ralign 9:`=strtrim(string(`nmain', "%12.0fc"))'}"
    forvalues j = 1/`k' {
        local ind = cond("`p`j''" == "`main'", "   ", "     ")
        local oc = cond(`o`j'' > 0, "{err}", "{res}")
        di as txt "`ind'`=abbrev("`f`j''", 24)'{col 30}`=abbrev("`l`j''", 12)'{col 44}" as res "{ralign 9:`=strtrim(string(`n`j'', "%12.0fc"))'}" ///
            as txt "{col 56}`=abbrev("`p`j''", 12)'{col 70}`oc'{ralign 8:`o`j''}"
    }
    di as txt "{hline `W'}"
    di as txt " Each row of a repeat group (child) has {bf:_parent}, which points to its row in the"
    di as txt " frame above it (parent). Copy variables down from the parent with {help frget}, e.g."
    di as txt "   {cmd:frame `f1': frget SubmissionDate, from(_parent)}"
    di as txt " The repeat-group frames stay in memory; remove them with {cmd:frame drop} when done."
    di as txt "{hline `W'}"
end

*! ctoapi_data 1.5.0  01dec2026  Fahad Mirza
*! ctoapi data formid [, format(json|widecsv|longcsv|submissions) since() review() key() ...
*!     xlsform(form.xlsx) link enumerator() respid() target() short() days() notes export() ...]
program define ctoapi_data, rclass
    version 17
    syntax anything(name=form id="form ID") [,                                ///
        FORMat(string) SINCE(string) REView(string) KEY(string)               ///
        CLEAR FRAME(string) REPLACE RAW(string) ALLSTRing NODATES             ///
        REPeats(string) ALLREPeats RPREfix(string)                            ///
        FILTers(string asis) FIELDS(string) ORDERby(string) DIRection(string) ///
        VERbose                                                               ///
        XLSform(string) LANGuage(string) FORMLinks(string) NOLABels NOVALuelabels ///
        LINK NOSUMmary ENUMerator(string) RESPid(string) TARget(integer 0)    ///
        SHORT(real 15) DAYS(integer 7) NOTES EXPort(string) EXPORTDir(string) ///
        KEEPframes TIMEZone(string) BYLEVel CARRY(string) DROPEMPty           ///
        NOSYNCSUM NAMEMAP(string) NAMEFORM(string)]
    * paths may be typed with \ or /, and ~ stands for the home folder
    foreach o in key raw xlsform exportdir {
        if `"``o''"' != "" _ctoapi_path `o' `"``o''"'
    }

    local form = strtrim(`"`form'"')
    local form : subinstr local form `"""' "", all
    if `: word count `form'' != 1 {
        di as err "give exactly one form ID"
        exit 198
    }
    * bylevel reads SurveyCTO's long format with its repeat groups, so it asks for both itself
    if "`bylevel'" != "" {
        if `"`format'"' != "" & lower(subinstr(`"`format'"', "_", "", .)) != "longcsv" {
            di as err "bylevel reads SurveyCTO's long format, format(longcsv), so it cannot be combined with format(`format')"
            exit 198
        }
        local format longcsv
        if "`repeats'" == "" local allrepeats allrepeats
    }
    if `"`format'"' == "" local format json
    local format = lower(`"`format'"')
    local format : subinstr local format "_" "", all
    if !inlist("`format'", "json", "widecsv", "longcsv", "submissions", "v1json") {
        di as err "format() must be json, widecsv, longcsv, submissions or v1json"
        exit 198
    }
    if `"`key'"' != "" confirm file `"`key'"'

    * since(): only for json and submissions (CSV exports have no date filter)
    local epoch 0
    if `"`since'"' != "" {
        if inlist("`format'", "widecsv", "longcsv") {
            di as err "since() works with format(json), format(submissions) and format(v1json); CSV downloads always hold every submission"
            exit 198
        }
        _ctoapi_time `"`since'"' "since()"
        local epoch `r(epoch)'
        * shown as a date in UTC, whatever form since() was given in (e.g. r(last) is Unix seconds)
        if "`epoch'" != "0" local sincetxt = string(r(tc), "%tcDD_Mon_CCYY_HH:MM:SS") + " UTC"
    }
    if `"`review'"' != "" {
        local review = lower(`"`review'"')
        foreach r of local review {
            if !inlist("`r'", "approved", "rejected", "pending", "awaiting") {
                di as txt "note: review status {bf:`r'} is passed to the server as given"
            }
        }
    }
    if ("`repeats'" != "" | "`allrepeats'" != "") & "`format'" != "longcsv" {
        di as err "repeats() and allrepeats need format(longcsv)"
        exit 198
    }
    if `"`filters'`fields'`orderby'`direction'"' != "" & "`format'" != "submissions" {
        di as err "filters(), fields(), orderby() and direction() need format(submissions)"
        exit 198
    }
    if "`link'" != "" & ("`format'" != "longcsv" | ("`repeats'" == "" & "`allrepeats'" == "")) {
        di as err "link needs format(longcsv) with allrepeats or repeats()"
        exit 198
    }
    * bylevel: one dataset for each level (submissions, and each repeat group), each row with the
    * variables of the rows above it. It needs the repeat groups, so it asks for them itself.
    if `"`carry'"' != "" & "`bylevel'" == "" {
        di as err "carry() goes with {bf:bylevel}: it names the variables each repeat-group row takes from the rows above it"
        exit 198
    }
    * xlsform(server): the form definition is fetched from the server (the version in use now)
    local xlsserver 0
    local xlsroute
    local xlsver
    if lower(`"`xlsform'"') == "server" {
        _ctoapi_jcall formfetch "form=`form'" "quietly=1"
        local xlsform `"`r(file)'"'
        local xlsroute `"`r(route)'"'
        local xlsver `"`r(form_version)'"'
        local xlsserver 1
    }
    if `"`xlsform'"' != "" & !`xlsserver' confirm file `"`xlsform'"'
    if `"`xlsform'"' == "" & `"`language'`formlinks'`nolabels'`novaluelabels'"' != "" {
        di as err "language(), formlinks(), nolabels and novaluelabels go with xlsform()"
        exit 198
    }
    * export(): the server's JSON is saved during the main download when the format is json
    * export file names carry the computer's local date and time, with seconds
    local stamp = string(date("`c(current_date)'", "DMY"), "%tdCCYYNNDD") + "_" + subinstr("`c(current_time)'", ":", "", .)
    local rawjson
    if `"`export'"' != "" {
        local ex = lower(`"`export'"')
        if `: list posof "json" in ex' & "`format'" == "json" {
            if `"`raw'"' == "" {
                local edir = cond(`"`exportdir'"' == "", `"`c(pwd)'"', `"`exportdir'"')
                local edir = subinstr(`"`edir'"', "\", "/", .)
                capture mkdir `"`edir'"'
                local raw `"`edir'/`form'_`stamp'.json"'
            }
            local rawjson `"`raw'"'
        }
    }

    * ---------------------------------------------------------------- arguments
    * the time of the download, in UTC, for the data label and notes
    _ctoapi_utcnow
    local nowtxt `"`r(text)'"'
    local args `""form=`form'" "format=`format'" "since=`epoch'""'
    if `"`review'"'  != "" local args `"`args' "review=`review'""'
    if `"`key'"'     != "" local args `"`args' "key=`key'""'
    if `"`raw'"'     != "" local args `"`args' "raw=`raw'""'
    if "`allstring'" != "" local args `"`args' "allstring=1""'
    if "`nodates'"   != "" local args `"`args' "nodates=1""'
    if "`verbose'"   != "" local args `"`args' "verbose=1""'
    if `"`fields'"'  != "" local args `"`args' "fields=`fields'""'
    if `"`orderby'"' != "" local args `"`args' "orderby=`orderby'""'
    if `"`direction'"' != "" local args `"`args' "direction=`direction'""'
    if `"`filters'"' != "" {
        local first = substr(strtrim(`"`filters'"'), 1, 1)
        if inlist(`"`first'"', char(34), char(96)) {
            foreach f of local filters {
                local args `"`args' "filter=`f'""'
            }
        }
        else local args `"`args' "filter=`filters'""'
    }
    * Stata names: the form tells repeat copies, options and GPS parts apart (and gives stata_name);
    * sync passes the names already used in its saved file (namemap) so new batches line up
    if `"`xlsform'"' != "" local args `"`args' "nameform=`xlsform'""'
    else if `"`nameform'"' != "" local args `"`args' "nameform=`nameform'""'
    if `"`namemap'"' != "" local args `"`args' "names=`namemap'""'
    local base `"`args'"'
    if "`allrepeats'" != "" & "`repeats'" == "" local args `"`args' "findrepeats=1""'

    * ---------------------------------------------------------------- main data
    _ctoapi_load `"`frame'"' "`clear'" "`replace'" data `args'
    local N = r(N)
    local found `"`r(repeats)'"'
    local bytes `"`r(bytes)'"'
    local secs `"`r(seconds)'"'
    local waited `"`r(waited)'"'
    local comp `"`r(compressed)'"'
    local server `"`r(server)'"'
    return add
    local mainframe = cond(`"`frame'"' == "", c(frame), `"`frame'"')
    if `"`frame'"' == "" & c(k) > 0 {
        label data `"SurveyCTO `form' (`format'), downloaded `nowtxt'"'
        char _dta[ctoapi_form] `"`form'"'
        char _dta[ctoapi_format] "`format'"
    }

    * ---------------------------------------------------------------- repeat groups
    if "`format'" == "longcsv" {
        local reps `"`repeats'"'
        if "`reps'" == "" & "`allrepeats'" != "" local reps `"`found'"'
        if "`allrepeats'" != "" & "`reps'" == "" {
            di as txt "note: the server listed no repeat groups for this form; if it has some, name them with repeats()"
        }
        if "`rprefix'" == "" local rprefix "rep_"
        local frames
        foreach rp of local reps {
            local fr = substr(strtoname(`"`rprefix'`rp'"'), 1, 32)
            _ctoapi_load "`fr'" "" "`replace'" data `base' "repeat=`rp'"
            local nr = r(N)
            local frames `frames' `fr'
            di as txt "  repeat group {bf:`rp'}: " as res `nr' as txt " rows in frame {bf:`fr'}"
        }
        return local repeats `"`reps'"'
        return local frames "`frames'"
    }

    * ---------------------------------------------------------------- the form definition
    if `"`xlsform'"' != "" & `N' > 0 {
        local fargs `""file=`xlsform'""'
        if `"`language'"'  != "" local fargs `"`fargs' "language=`language'""'
        if `"`formlinks'"' != "" local fargs `"`fargs' "links=`formlinks'""'
        if "`nolabels'"    != "" local fargs `"`fargs' "nolabels=1""'
        if "`novaluelabels'" != "" local fargs `"`fargs' "novaluelabels=1""'
        if `xlsserver' local fargs `"`fargs' "fileas=server""'
        frame `mainframe': _ctoapi_jcall applyform `fargs'
        return scalar matched = r(matched)
        return scalar n_unmatched = r(n_unmatched)
        if `"`r(unmatched)'"' != "" return local unmatched `"`r(unmatched)'"'
        foreach fr of local frames {
            frame `fr': _ctoapi_jcall applyform `fargs' "quietly=1"
        }
        if `xlsserver' {
            return local form_route `"`xlsroute'"'
            return local form_server_version `"`xlsver'"'
        }
    }

    * ---------------------------------------------------------------- local times
    local tzlabel
    if `"`timezone'"' != "" & `N' > 0 {
        frame `mainframe': _ctoapi_tz, zone(`"`timezone'"') replace
        return local tzvars `"`r(tzvars)'"'
        return local timezone `"`r(timezone)'"'
        local tzlabel `"`r(timezone)'"'
        foreach fr of local frames {
            frame `fr': _ctoapi_tz, zone(`"`timezone'"') replace quietly
        }
    }

    * ---------------------------------------------------------------- links between repeat frames
    if "`link'`bylevel'" != "" & "`frames'" != "" {
        * (bylevel shows its own table, so the links table is left out unless link was asked for too)
        _ctoapi_links, main(`mainframe') frames(`frames') prefix(`rprefix') `=cond("`link'" == "", "noshow", "")'
        return local links `"`r(links)'"'
        return scalar N_orphans = r(N_orphans)
    }
    * ---------------------------------------------------------------- one dataset for each level
    if "`bylevel'" != "" & `N' > 0 {
        _ctoapi_levels, main(`mainframe') frames(`frames') prefix(`rprefix') carry(`carry') links(`return(links)')
        return local levels `"`r(levels)'"'
        return scalar n_levels = r(n_levels)
    }

    * ---------------------------------------------------------------- columns with nothing in them
    if "`dropempty'" != "" & `N' > 0 {
        local alldropped
        foreach fr in `mainframe' `frames' {
            frame `fr' {
                local gone
                foreach v of varlist _all {
                    * the columns that tie rows together stay, whatever they hold
                    if inlist("`v'", "KEY", "PARENT_KEY", "_parent", "_level", "submission_key") continue
                    quietly count if !missing(`v')
                    if r(N) == 0 local gone `gone' `v'
                }
                if "`gone'" != "" drop `gone'
                local ng : word count `gone'
                if `ng' > 0 {
                    di as txt "{p 0 4 2}(" as res `ng' as txt " entirely empty column" cond(`ng' == 1, "", "s") ///
                        cond("`fr'" == "`mainframe'", "", " of frame `fr'") " dropped: " as res "`gone'" as txt "){p_end}"
                }
                if "`fr'" == "`mainframe'" {
                    return local dropped "`gone'"
                    return scalar k_dropped = `ng'
                }
            }
        }
    }

    * ---------------------------------------------------------------- notes for the record
    if "`notes'" != "" & `N' > 0 {
        local rtxt = cond(`"`review'"' == "", "approved (default)", `"`review'"')
        local stxt = cond("`epoch'" == "0", "everything", `"after `sincetxt'"')
        frame `mainframe' {
            note: ctoapi `nowtxt': `N' submissions of `form' from `server'; format `format'; `stxt'; review status `rtxt'`=cond(`"`key'"' != "", "; decrypted with a key", "")'`=cond(`xlsserver', "; form definition from the server, version `xlsver'", cond(`"`xlsform'"' != "", "; form definition " + `"`xlsform'"', ""))'
        }
    }

    return local form `"`form'"'
    return local format "`format'"
    return local frame "`mainframe'"
    * (sync reports its own counts, so these lines are left to it)
    if "`nosyncsum'" == "" {
        if `N' == 0 & "`epoch'" != "0" di as txt "(no new submissions from " as res "`form'" as txt " since that time)"
        else if `N' == 0 di as txt "(no submissions from " as res "`form'" as txt ")"
        else if "`nosummary'" != "" {
            di as txt "(" as res `N' as txt " submission" cond(`N' == 1, "", "s") " from " as res "`form'" as txt ")"
        }
    }

    * ---------------------------------------------------------------- monitoring summary
    if `N' > 0 & "`nosyncsum'" == "" {
        local fkeep = cond("`keepframes'`link'`bylevel'" != "", "kept", "dropped")
        local sargs form(`form') review(`review') target(`target') short(`short') days(`days') ///
            frames(`frames') fstate(`fkeep') bytes(`bytes') seconds(`secs') waited(`waited') compressed(`comp')
        if "`epoch'" != "0" local sargs `"`sargs' sincetxt(`sincetxt')"'
        if `"`tzlabel'"' != "" {
            frame `mainframe': capture confirm variable SubmissionDate_local, exact
            if !_rc local sargs `"`sargs' datevar(SubmissionDate_local) tzlabel(`"`tzlabel'"')"'
        }
        if `"`enumerator'"' != "" local sargs `"`sargs' enumerator(`enumerator')"'
        if `"`respid'"' != "" local sargs `"`sargs' id(`respid')"'
        if `"`rawjson'"' != "" local sargs `"`sargs' file(`rawjson')"'
        if "`nosummary'" != "" local sargs `"`sargs' noshow"'
        frame `mainframe': _ctoapi_summary, `sargs'
        return add
    }

    * ---------------------------------------------------------------- export()
    if `"`export'"' != "" & `N' > 0 {
        local xargs `""form=`form'" "since=`epoch'""'
        if `"`review'"' != "" local xargs `"`xargs' "review=`review'""'
        if `"`key'"'    != "" local xargs `"`xargs' "key=`key'""'
        _ctoapi_export, form(`form') what(`export') main(`mainframe') dir(`exportdir') ///
            xargs(`xargs') rawjson(`rawjson') frames(`frames') stamp(`stamp')
        return local exported `"`r(exported)'"'
        if `"`r(synced)'"' != "" return local synced `"`r(synced)'"'
    }

    * ---------------------------------------------------------------- repeat frames: dropped unless asked to keep
    * (link and bylevel keep them: the links and the level datasets are only useful while the frames exist)
    if "`frames'" != "" & "`keepframes'" == "" & "`link'" == "" & "`bylevel'" == "" {
        foreach fr of local frames {
            capture frame drop `fr'
        }
        di as txt "(the repeat-group frames were used and then dropped; add {bf:keepframes} to keep them in memory)"
        return local frames ""
        return local frames_dropped "`frames'"
    }
end

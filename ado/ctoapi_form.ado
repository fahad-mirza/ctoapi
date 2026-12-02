*! ctoapi_form 1.5.0  01dec2026  Fahad Mirza
*! ctoapi form using form.xlsx [, clear frame() replace save() links() levels() language() nosummary]
*! ctoapi form formid [, version() saveform() ...]   (the form definition is fetched from the server)
*! Files about a form (each needs a form ID; the file comes from the server):
*!   ctoapi form formid, printable [rules language()] [saving(folder) replace]   a printable copy of the questionnaire
*!   ctoapi form formid, mailmerge [groupnames fields(names|labels|both)] [saving(folder) replace]   a Word mail-merge template
*!   ctoapi form formid, dotemplate [language()] [saving(folder) replace]        SurveyCTO's own import do-file
*!   ctoapi form formid, attached [files(names)] [saving(folder) replace]        the files attached to the form
*! Documents ctoapi writes itself (a form ID, or using form.xlsx):
*!   ctoapi form ..., review [all language()] [saving(folder) replace]           a Word file for reviewing the questionnaire
*!   ctoapi form ..., dofile(file.do) [language() replace]                       a do-file that labels the data
*! A codebook of a SurveyCTO form definition: one row per form item, with skip logic,
*! repeats, and the parent/child links between fields (like suso_qnr for Survey Solutions).
program define ctoapi_form, rclass
    version 17
    syntax [anything(name=formid id="form ID")] [using/] [, CLEAR FRame(string) REPLACE SAVE(string) LINKS(string) ///
        LEVels(integer 9) LANGuage(string) NOSUMmary VERsion(string) SAVEForm(string) ///
        PRINTable RULES MAILMerge GROUPNames SAVIng(string) ///
        REView ALL ATTached FILES(string asis) DOTemplate DOFile(string) FIELDS(string)]
    * paths may be typed with \ or /, and ~ stands for the home folder
    foreach o in using save saveform saving dofile {
        if `"``o''"' != "" _ctoapi_path `o' `"``o''"'
    }

    local formid : subinstr local formid `"""' "", all
    local formid = strtrim(`"`formid'"')
    if `"`using'"' != "" & `"`formid'"' != "" {
        di as err "give either a form ID (the definition is fetched from the server) or {bf:using} {it:file.xlsx}, not both"
        exit 198
    }
    if `"`using'"' == "" & `"`formid'"' == "" {
        di as err "give a form ID, e.g. {bf:ctoapi form myform}, or {bf:ctoapi form using} {it:file.xlsx}"
        exit 198
    }
    if `"`using'"' != "" & `"`version'"' != "" {
        di as err "version() goes with a form ID: it picks a version of the form on the server"
        exit 198
    }
    * ---- what is asked for: a file about the form, or (none of these) the codebook
    local dofmode = cond(`"`dofile'"' != "", "dofile", "")
    local mode `printable' `mailmerge' `dotemplate' `attached' `review' `dofmode'
    if `: word count `mode'' > 1 {
        di as err "choose one of {bf:printable}, {bf:mailmerge}, {bf:dotemplate}, {bf:attached}, {bf:review} and {bf:dofile()} at a time (you gave: `mode')"
        exit 198
    }
    * options that belong to one of them
    if "`rules'" != "" & "`mode'" != "printable" {
        di as err "{bf:rules} goes with {bf:printable}: it adds the skip rules and answer checks to the printable copy"
        exit 198
    }
    if "`groupnames'" != "" & "`mode'" != "mailmerge" {
        di as err "{bf:groupnames} goes with {bf:mailmerge}: it puts the group names in front of the template's fields"
        exit 198
    }
    if `"`fields'"' != "" & "`mode'" != "mailmerge" {
        di as err "{bf:fields()} goes with {bf:mailmerge}: it chooses whether the template shows field names, question texts or both"
        exit 198
    }
    if `"`files'"' != "" & "`mode'" != "attached" {
        di as err "{bf:files()} goes with {bf:attached}: it names the attached files to download"
        exit 198
    }
    if "`all'" != "" & "`mode'" != "review" {
        di as err "{bf:all} goes with {bf:review}: it adds the calculations and automatic fields to the review document"
        exit 198
    }
    if `"`saving'"' != "" & !inlist("`mode'", "printable", "mailmerge", "dotemplate", "attached", "review") {
        di as err "saving() goes with {bf:printable}, {bf:mailmerge}, {bf:dotemplate}, {bf:attached} or {bf:review}; to save the codebook use save(), and to save the questionnaire use saveform()"
        exit 198
    }
    if `"`fields'"' != "" {
        local fields = lower(strtrim(`"`fields'"'))
        if !inlist(`"`fields'"', "names", "labels", "both") {
            di as err "fields() takes {bf:names} (the field names), {bf:labels} (the question texts) or {bf:both}"
            exit 198
        }
    }

    * ---- files the server prepares or keeps: they need a form ID
    if inlist("`mode'", "printable", "mailmerge", "dotemplate", "attached") {
        if `"`formid'"' == "" | `: word count `formid'' != 1 {
            di as err "{bf:`mode'} needs one form ID, e.g. {bf:ctoapi form myform, `mode'}; the file comes from the server"
            exit 198
        }
        local not clear frame save links version saveform nosummary
        if inlist("`mode'", "mailmerge", "attached") local not `not' language
        foreach o of local not {
            if `"``o''"' != "" {
                di as err "{bf:`o'} cannot be combined with {bf:`mode'}"
                exit 198
            }
        }
        local dargs `""form=`formid'""'
        if `"`saving'"' != ""   local dargs `"`dargs' "saving=`saving'""'
        if "`replace'" != ""    local dargs `"`dargs' "replace=1""'
        if "`mode'" == "attached" {
            * files(): one or more names; a name with a space goes in double quotes
            local want
            foreach f of local files {
                local want `"`want'|`f'"'
            }
            if `"`want'"' != "" local dargs `"`dargs' "files=`want'""'
            _ctoapi_jcall formattached `dargs'
            return add
            exit
        }
        local dargs `"`dargs' "what=`mode'""'
        if "`rules'" != ""      local dargs `"`dargs' "rules=1""'
        if "`groupnames'" != "" local dargs `"`dargs' "groupnames=1""'
        if `"`fields'"' != ""   local dargs `"`dargs' "fields=`fields'""'
        if `"`language'"' != "" local dargs `"`dargs' "language=`language'""'
        _ctoapi_jcall formdocs `dargs'
        return add
        exit
    }

    * ---- documents ctoapi writes itself from the form definition: a form ID or a file
    if inlist("`mode'", "review", "dofile") {
        foreach o in clear frame save links nosummary saveform {
            if `"``o''"' != "" {
                di as err "{bf:`o'} cannot be combined with {bf:`mode'}"
                exit 198
            }
        }
        local spec `"`using'"'
        if `"`formid'"' != "" {
            if `: word count `formid'' != 1 {
                di as err "give exactly one form ID"
                exit 198
            }
            local fargs `""form=`formid'" "quietly=1""'
            if `"`version'"' != "" local fargs `"`fargs' "version=`version'""'
            _ctoapi_jcall formfetch `fargs'
            local spec `"`r(file)'"'
            local route `"`r(route)'"'
            local srvver `"`r(form_version)'"'
        }
        else confirm file `"`using'"'
        local wargs `""file=`spec'""'
        if `"`language'"' != "" local wargs `"`wargs' "language=`language'""'
        if "`replace'" != ""    local wargs `"`wargs' "replace=1""'
        if "`mode'" == "review" {
            if `"`saving'"' != "" local wargs `"`wargs' "saving=`saving'""'
            if "`all'" != ""      local wargs `"`wargs' "all=1""'
            _ctoapi_jcall formreview `wargs'
        }
        else _ctoapi_jcall formdofile `wargs' `"dofile=`dofile'"'
        return add
        if `"`formid'"' != "" {
            return local route `"`route'"'
            return local server_version `"`srvver'"'
        }
        exit
    }

    local route
    local versions
    if `"`formid'"' != "" {
        if `: word count `formid'' != 1 {
            di as err "give exactly one form ID"
            exit 198
        }
        local fargs `""form=`formid'""'
        if `"`version'"' != "" local fargs `"`fargs' "version=`version'""'
        * the form is held in memory by ctoapi (nothing is written to disk unless saveform() asks)
        if `"`saveform'"' != "" local fargs `"`fargs' "saveform=`saveform'""'
        if "`replace'" != "" local fargs `"`fargs' "replace=1""'
        _ctoapi_jcall formfetch `fargs'
        local using `"`r(file)'"'
        local route `"`r(route)'"'
        local versions `"`r(versions)'"'
        local srvver `"`r(form_version)'"'
        local savedto `"`r(saved)'"'
        if `"`savedto'"' != "" di as txt `"(form definition saved to {browse `"`savedto'"'})"'
    }
    else if `"`saveform'"' != "" {
        di as err "saveform() goes with a form ID"
        exit 198
    }

    if `"`formid'"' == "" confirm file `"`using'"'
    local args `""file=`using'""'
    if `"`links'"' != ""    local args `"`args' "links=`links'""'
    if `"`language'"' != "" local args `"`args' "language=`language'""'
    local args `"`args' "levels=`levels'""'
    if "`nosummary'" != ""  local args `"`args' "nosummary=1""'

    _ctoapi_load `"`frame'"' "`clear'" "`replace'" form `args'
    return add
    local N = return(N)
    if `"`formid'"' != "" {
        * r(file): the saved copy, if saveform() was given (the server's form is otherwise only in memory)
        return local file `"`savedto'"'
        return local route `"`route'"'
        return local versions `"`versions'"'
        return local server_version `"`srvver'"'
    }

    local fr = cond(`"`frame'"' == "", c(frame), `"`frame'"')
    frame `fr' {
        if c(k) > 0 {
            label data `"SurveyCTO form `return(form_id)' version `return(form_version)' (codebook)"'
            if `"`formid'"' != "" char _dta[ctoapi_form_file] "server"
            else char _dta[ctoapi_form_file] `"`using'"'
            char _dta[ctoapi_form_id] `"`return(form_id)'"'
            char _dta[ctoapi_form_version] `"`return(form_version)'"'
        }
        if `"`save'"' != "" _ctoapi_form_save `"`save'"' "`replace'"
    }
    di as txt "(" as res `N' as txt " form item" cond(`N' == 1, "", "s") ///
        cond(`"`frame'"' != "", " in frame " + `"`frame'"', "") ")"
end

program define _ctoapi_form_save
    args file replace
    local low = lower(`"`file'"')
    if substr(`"`low'"', -5, .) == ".xlsx" | substr(`"`low'"', -4, .) == ".xls" {
        quietly export excel using `"`file'"', firstrow(variables) sheet("codebook") `=cond("`replace'" != "", "sheetreplace", "")'
    }
    else if substr(`"`low'"', -4, .) == ".csv" {
        quietly export delimited using `"`file'"', `replace' quote
    }
    else {
        quietly save `"`file'"', `replace'
    }
    di as txt `"(codebook saved to {browse `"`file'"'})"'
end

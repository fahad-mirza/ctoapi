*! ctoapi_form 1.4.14  01dec2026  Fahad Mirza
*! ctoapi form using form.xlsx [, clear frame() replace save() links() levels() language() nosummary]
*! ctoapi form formid [, version() saveform() ...]   (the form definition is fetched from the server)
*! ctoapi form formid, printable [rules] [saving(folder) replace]    (a printable copy of the questionnaire)
*! ctoapi form formid, mailmerge [groupnames] [saving(folder) replace]   (a Word mail-merge template)
*! A codebook of a SurveyCTO form definition: one row per form item, with skip logic,
*! repeats, and the parent/child links between fields (like suso_qnr for Survey Solutions).
program define ctoapi_form, rclass
    version 17
    syntax [anything(name=formid id="form ID")] [using/] [, CLEAR FRame(string) REPLACE SAVE(string) LINKS(string) ///
        LEVels(integer 9) LANGuage(string) NOSUMmary VERsion(string) SAVEForm(string) ///
        PRINTable RULES MAILMerge GROUPNames SAVIng(string)]
    * paths may be typed with \ or /, and ~ stands for the home folder
    foreach o in using save saveform saving {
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
    * ---- a printable copy or a mail-merge template: files the server's website prepares (not a codebook)
    if "`printable'" != "" | "`mailmerge'" != "" {
        if "`printable'" != "" & "`mailmerge'" != "" {
            di as err "choose one: {bf:printable} or {bf:mailmerge}"
            exit 198
        }
        if `"`formid'"' == "" | `: word count `formid'' != 1 {
            di as err "{bf:`printable'`mailmerge'} needs one form ID, e.g. {bf:ctoapi form myform, `printable'`mailmerge'}; the file comes from the server"
            exit 198
        }
        if "`rules'" != "" & "`printable'" == "" {
            di as err "{bf:rules} goes with {bf:printable}"
            exit 198
        }
        if "`groupnames'" != "" & "`mailmerge'" == "" {
            di as err "{bf:groupnames} goes with {bf:mailmerge}"
            exit 198
        }
        foreach o in clear frame save links language version saveform nosummary {
            if `"``o''"' != "" {
                di as err "{bf:`o'} cannot be combined with {bf:`printable'`mailmerge'}"
                exit 198
            }
        }
        local dargs `""form=`formid'" "what=`printable'`mailmerge'""'
        if "`rules'" != ""      local dargs `"`dargs' "rules=1""'
        if "`groupnames'" != "" local dargs `"`dargs' "groupnames=1""'
        if `"`saving'"' != ""   local dargs `"`dargs' "saving=`saving'""'
        if "`replace'" != ""    local dargs `"`dargs' "replace=1""'
        _ctoapi_jcall formdocs `dargs'
        return add
        exit
    }
    if "`rules'" != "" {
        di as err "{bf:rules} goes with {bf:printable}: it adds the skip rules and answer checks to the printable copy"
        exit 198
    }
    if "`groupnames'" != "" {
        di as err "{bf:groupnames} goes with {bf:mailmerge}: it puts the group names in front of the template's fields"
        exit 198
    }
    if `"`saving'"' != "" {
        di as err "saving() goes with {bf:printable} or {bf:mailmerge}; to save the codebook use save(), and to save the questionnaire use saveform()"
        exit 198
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
        quietly export delimited using `"`file'"', `replace'
    }
    else {
        quietly save `"`file'"', `replace'
    }
    di as txt `"(codebook saved to {browse `"`file'"'})"'
end

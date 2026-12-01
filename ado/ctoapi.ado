*! ctoapi 1.4.14  01dec2026  Fahad Mirza
*! Full SurveyCTO REST API (Server API v1 and v2) from Stata, through Java (no curl)
program define ctoapi, rclass
    version 17

    gettoken sub 0 : 0, parse(" ,")
    local sub = lower(`"`sub'"')

    if `"`sub'"' == "" {
        di as err "subcommand required; see {help ctoapi}"
        exit 198
    }

    local known connect login disconnect status version data attachments list ///
                dataset record users role workflow ai server request sync form ///
                rezone paradata comments sensors
    if !`: list sub in known' {
        di as err `"unknown subcommand {bf:`sub'}; see {help ctoapi}"'
        exit 199
    }

    * A backslash just before a macro (C:\data\ then a macro) makes Stata drop the backslash and leave
    * the macro unfilled, before ctoapi sees the line. The leftover macro is found here, in the text
    * as typed, and explained. The pieces are built with char() so this file holds no macro marks
    * of its own: char(96) is the left quote, char(39) the apostrophe, char(36) the dollar sign.
    * password() and token() are left out of this search: what is typed there is kept exactly as it
    * is (see ctoapi_connect), so a dollar sign or a left quote in a password is not a mistake.
    mata: st_local("rest", ustrregexra(st_local("0"), "(pass[a-z]*|tok[a-z]*)[(]" + char(96) + char(34) + ".*?" + char(34) + char(39) + "[)]", ""))
    mata: st_local("rest", ustrregexra(st_local("rest"), "(pass[a-z]*|tok[a-z]*)[(].*?[)]", ""))
    mata: st_local("unfilled", ustrregexm(st_local("rest"), char(96) + "([A-Za-z_][A-Za-z0-9_]*)" + char(39)) ? ustrregexs(1) : "")
    if "`unfilled'" != "" {
        di as err "{p 0 4 2}the command still contains the macro {bf:{c 96}`unfilled'{c 39}}, which Stata did not fill in. " ///
            "This happens when a backslash comes just before a macro, as in {bf:C:{c 92}data{c 92}{c 96}`unfilled'{c 39}}: " ///
            "Stata drops that backslash and leaves the macro as it is. Write a forward slash or two backslashes there: " ///
            "{bf:C:/data/{c 96}`unfilled'{c 39}} or {bf:C:{c 92}data{c 92}{c 92}{c 96}`unfilled'{c 39}}{p_end}"
        exit 198
    }
    mata: st_local("unfilled", ustrregexm(st_local("rest"), "[" + char(36) + "][{]?([A-Za-z_][A-Za-z0-9_]*)") ? ustrregexs(1) : "")
    if "`unfilled'" != "" {
        di as txt "{p 0 6 2}note: the command contains {bf:{c 36}`unfilled'} right after a backslash, so Stata dropped the backslash. " ///
            "Stata fills {c 36}`unfilled' in a moment later and joins it to the text before it, with no slash between them. " ///
            "If this is part of a path, write {bf:/{c 36}`unfilled'} or {bf:{c 92}{c 92}{c 36}`unfilled'}{p_end}"
    }

    * macval() hands the text over exactly as typed (nothing in it is read as a macro again)
    ctoapi_`sub' `macval(0)'
    return add
end

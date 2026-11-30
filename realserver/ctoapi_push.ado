*! ctoapi_push 1.0.0  27nov2026  -- test aid for the ctoapi kit (not part of the ctoapi package)
*! Sends made-up test submissions to a SurveyCTO form, the way SurveyCTO Collect does.
program define ctoapi_push, rclass
    version 17
    syntax name(name=form id="form ID"), [CREDentials(string) SERver(string) USERname(string) ///
        PASSword(string) n(integer 12) SEED(integer 20261127) HHlist(string)]
    if `n' < 1 | `n' > 200 {
        di as err "n() must be between 1 and 200"
        exit 198
    }
    local args `"form=`form' n=`n' seed=`seed'"'
    foreach o in credentials server username password hhlist {
        if `"``o''"' != "" local args `"`args' `"`o'=``o''"'"'
    }
    javacall ctoapipush.Push run, jar(ctoapi_push.jar) args(`args' `"pwd=`c(pwd)'"')
    return scalar sent = `_push_sent'
    return scalar failed = `_push_failed'
end

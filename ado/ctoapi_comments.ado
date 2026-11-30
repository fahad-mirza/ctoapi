*! ctoapi_comments 1.4.12  29nov2026  Fahad Mirza
*! ctoapi comments commentsvar [if] [in], form() {clear|frame()|saving()} [enumerator() key() id() keepfiles() replace]
*! ctoapi comments using folder, {clear|frame()|saving()} [replace]
*! Comments that enumerators added to questions (the comments field), one row per comment.
program define ctoapi_comments, rclass
    version 17
    syntax [varname(default=none)] [if] [in] [using/] [, FORM(string) KEY(string) ID(string) ///
        ENUMerator(string) CLEAR FRAME(string) REPLACE SAVing(string) KEEPfiles(string)]
    * paths may be typed with \ or /, and ~ stands for the home folder
    foreach o in using key saving keepfiles {
        if `"``o''"' != "" _ctoapi_path `o' `"``o''"'
    }
    * a comments column with no comments at all may arrive as a number
    if "`varlist'" != "" {
        capture confirm string variable `varlist'
        if _rc {
            di as txt "(no comments in {bf:`varlist'}: the column is empty)"
            return scalar N = 0
            exit
        }
    }
    * asked before anything is downloaded
    if `"`frame'`saving'"' == "" & "`clear'" == "" {
        di as err "say where the result goes: {bf:clear} (replace the data in memory), {bf:frame(}{it:name}{bf:)} or {bf:saving(}{it:file.dta}{bf:)}"
        exit 198
    }
    _ctoapi_fw start comments `"`varlist'"' `"`using'"' `"`form'"' `"`keepfiles'"'
    local dir `"`r(dir)'"'
    local temp = r(temp)
    * from here on, anything that stops the command also removes the temporary folder of downloaded files
    capture noisily {
        if `"`using'"' != "" local args `""dir=`using'""'
        else {
            tempfile lf
            local kopt
            if `"`key'"' != "" local kopt `"key(`"`key'"')"'
            _ctoapi_fw get `varlist' `if' `in', form(`form') list(`"`lf'"') dir(`"`dir'"') `kopt' id(`id') enumerator(`enumerator')
            local args `""list=`lf'""'
        }
        _ctoapi_fw put comments `args', `clear' frame(`frame') `replace' saving(`saving') needdest
    }
    local rc = _rc
    if `rc' == 0 return add
    if `temp' _ctoapi_fw tidy `"`dir'"'
    if `rc' exit `rc'
    local N = return(N)
    di as txt "(" as res `N' as txt " comment" cond(`N' == 1, "", "s") " from " as res return(files) as txt " comments file" ///
        cond(return(files) == 1, "", "s") cond(return(unreadable) > 0, "; " + string(return(unreadable)) + cond(return(unreadable) == 1, " file was not a comments file and was", " files were not comments files and were") + " left out", "") ")"
end

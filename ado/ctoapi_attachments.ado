*! ctoapi_attachments 1.4.12  29nov2026  Fahad Mirza
*! ctoapi attachments mediavars [if] [in], form() saving() [id() key() replace name() folders() subfolders generate() types()]
program define ctoapi_attachments, rclass
    version 17
    syntax varlist(string) [if] [in], FORM(string) SAVing(string) ///
        [ID(varname string) KEY(string) REPLACE SUBfolders GENerate(string) TYPes(string) VERbose ///
         NAMe(varlist) FOLDers(varlist)]
    * paths may be typed with \ or /, and ~ stands for the home folder
    foreach o in saving key {
        if `"``o''"' != "" _ctoapi_path `o' `"``o''"'
    }

    marksample touse, novarlist
    quietly count if `touse'
    if r(N) == 0 error 2000
    if "`id'" == "" {
        capture confirm string variable KEY
        if _rc {
            di as err "variable KEY (the submission ID) not found; name the ID variable with id()"
            exit 111
        }
        local id KEY
    }
    if `"`key'"' != "" confirm file `"`key'"'
    * name(): values that start each file's name; folders(): values that become subfolders
    if "`folders'" != "" & "`subfolders'" != "" {
        di as err "{p 0 4 2}folders() and subfolders cannot be combined: folders() sorts the files by the values of the variables you name, subfolders gives every submission its own folder{p_end}"
        exit 198
    }

    * optional variables to hold the local path of each downloaded file
    local pathvars
    if `"`generate'"' != "" {
        foreach v of local varlist {
            local pv = substr(`"`generate'`v'"', 1, 32)
            confirm new variable `pv'
            quietly generate strL `pv' = ""
            label variable `pv' "Local file for `v'"
            local pathvars `pathvars' `pv'
        }
    }

    local args `""form=`form'" "dir=`saving'" "vars=`varlist'" "idvar=`id'" "touse=`touse'""'
    if "`pathvars'"   != "" local args `"`args' "pathvars=`pathvars'""'
    if `"`key'"'      != "" local args `"`args' "key=`key'""'
    if "`replace'"    != "" local args `"`args' "replace=1""'
    if "`subfolders'" != "" local args `"`args' "subfolders=1""'
    if "`name'"       != "" local args `"`args' "namevars=`name'""'
    if "`folders'"    != "" local args `"`args' "foldervars=`folders'""'
    if `"`types'"'    != "" local args `"`args' "types=`types'""'
    if "`verbose'"    != "" local args `"`args' "verbose=1""'

    capture noisily _ctoapi_jcall attachments `args'
    if _rc {
        local rc = _rc
        if "`pathvars'" != "" capture drop `pathvars'
        exit `rc'
    }
    local bytype `"`r(bytype)'"'
    return add
    * files by type as a matrix: rows = kinds of file, columns = downloaded, present, failed, bytes
    if `"`bytype'"' != "" {
        tempname bt
        local rn
        local i 0
        local rows = 1 + length(`"`bytype'"') - length(subinstr(`"`bytype'"', ";", "", .))
        matrix `bt' = J(`rows', 4, .)
        tokenize `"`bytype'"', parse(";")
        local j 1
        while `"``j''"' != "" {
            if `"``j''"' != ";" {
                local ++i
                local w ``j''
                local rn `rn' `: word 1 of `w''
                forvalues c = 1/4 {
                    matrix `bt'[`i', `c'] = `: word `=`c' + 1' of `w''
                }
            }
            local ++j
        }
        matrix rownames `bt' = `rn'
        matrix colnames `bt' = downloaded present failed bytes
        return matrix by_type = `bt'
    }
    if "`pathvars'" != "" return local pathvars "`pathvars'"
end

*! _ctoapi_path 1.4.10  29nov2026  Fahad Mirza
*! _ctoapi_path macroname "path"
*! A file or folder path as the user typed it, made ready for use on any system: a leading ~
*! becomes the home folder, every backslash becomes a forward slash, and a doubled slash inside
*! the path counts as one (a leading // of a network path is kept). The result goes back into
*! the caller's local macro of the given name. Every ctoapi command calls this for each of its
*! file and folder options, right after syntax.
program define _ctoapi_path
    version 17
    args lname p
    local p = strtrim(`"`p'"')
    if substr(`"`p'"', 1, 1) == "~" {
        local next = substr(`"`p'"', 2, 1)
        if inlist(`"`next'"', "", "/", char(92)) {
            local home : environment HOME
            if "`c(os)'" == "Windows" {
                local up : environment USERPROFILE
                if `"`up'"' != "" local home : copy local up
            }
            if `"`home'"' != "" {
                local rest = substr(`"`p'"', 2, .)
                local p = `"`home'"' + `"`rest'"'
            }
        }
    }
    * every backslash becomes a forward slash, which Stata and Java read on Windows, Mac and Linux
    * (char(92) is the backslash, written this way so nothing here depends on how Stata reads \ in a do-file)
    local p = subinstr(`"`p'"', char(92), "/", .)
    * a doubled slash inside the path (C:/data//media) means one; a leading // (a network path) is kept
    while strpos(substr(`"`p'"', 2, .), "//") {
        local p = substr(`"`p'"', 1, 1) + subinstr(substr(`"`p'"', 2, .), "//", "/", .)
    }
    c_local `lname' `"`p'"'
end

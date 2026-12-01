*! ctoapi_connect 1.4.14  01dec2026  Fahad Mirza
program define ctoapi_connect, rclass
    version 17
    syntax [, Server(string) USERname(string) PASSword(string) TOKen(string) ///
              CREDentials(string) RATElimit(integer 30) TIMEout(integer 300) ///
              NOWAIT NOTEST VERbose]
    * paths may be typed with \ or /, and ~ stands for the home folder
    foreach o in credentials {
        if `"``o''"' != "" _ctoapi_path `o' `"``o''"'
    }

    if `"`credentials'"' == "" & `"`server'"' == "" {
        di as err "server() or credentials() is required"
        exit 198
    }
    if `"`credentials'"' != "" {
        confirm file `"`credentials'"'
    }
    if `"`credentials'"' == "" & `"`macval(token)'"' == "" & (`"`username'"' == "" | `"`macval(password)'"' == "") {
        di as err "give username() and password(), token(), or credentials()"
        di as err "{p 4 4 2}Tip: keep the password out of your do-file with a credentials file; see {help ctoapi##connect:help ctoapi}{p_end}"
        exit 198
    }

    local args
    foreach o in server username credentials {
        if `"``o''"' != "" local args `"`args' "`o'=``o''""'
    }
    * A password or token may hold a double quote, a dollar sign or a left quote. Mata copies it,
    * exactly as typed, into a temporary Stata scalar that Java reads and then empties, so the text
    * never passes through Stata's macros again. (Temporary scalars are dropped when this program ends.)
    tempname spw stk
    if `"`macval(password)'"' != "" {
        mata: st_strscalar("`spw'", st_local("password"))
        local args `"`args' "scalar:password=`spw'""'
    }
    if `"`macval(token)'"' != "" {
        mata: st_strscalar("`stk'", st_local("token"))
        local args `"`args' "scalar:token=`stk'""'
    }
    local args `"`args' "ratelimit=`ratelimit'" "timeout=`timeout'""'
    if "`nowait'"  != "" local args `"`args' "nowait=1""'
    if "`notest'"  != "" local args `"`args' "notest=1""'
    if "`verbose'" != "" local args `"`args' "verbose=1""'

    capture noisily _ctoapi_jcall connect `args'
    local rc = _rc
    * a refused login with password(): Stata may have changed the password before ctoapi received it
    if `rc' == 672 & `"`macval(password)'"' != "" {
        di as txt "{p 0 6 2}note: if the password has a {c 36} followed by a letter, or a left quote ({c 96}), Stata changed " ///
            "it before {cmd:ctoapi} received it (Stata reads those as its own symbols). Use a credentials file, or type the " ///
            "password in the window of {bf:ctoapi login}; see {help ctoapi##connect:help ctoapi}{p_end}"
    }
    if `rc' exit `rc'
    return add
end

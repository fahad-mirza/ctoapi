*! ctoapi_login 1.4.10  29nov2026  Fahad Mirza
*! ctoapi login: a window asks for the server, username and password (typed hidden), then connects
program define ctoapi_login, rclass
    version 17
    syntax [, Server(string) USERname(string) SAVE(string) NOTE(string) ///
              RATElimit(integer 30) TIMEout(integer 300) NOWAIT NOTEST VERbose]
    * paths may be typed with \ or /, and ~ stands for the home folder
    foreach o in save {
        if `"``o''"' != "" _ctoapi_path `o' `"``o''"'
    }

    * server(), username() and save() only fill the window's boxes in advance; the password is
    * typed in the window, so it never appears on a command line, in a log or in a do-file
    local args
    * note() puts one line of your own at the top of the window (the by-hand test uses it)
    foreach o in server username save note {
        if `"``o''"' != "" local args `"`args' "`o'=``o''""'
    }
    local args `"`args' "ratelimit=`ratelimit'" "timeout=`timeout'""'
    if "`nowait'"  != "" local args `"`args' "nowait=1""'
    if "`notest'"  != "" local args `"`args' "notest=1""'
    if "`verbose'" != "" local args `"`args' "verbose=1""'

    _ctoapi_jcall login `args'
    return add
end

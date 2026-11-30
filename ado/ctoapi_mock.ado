*! ctoapi_mock 1.4.13  30nov2026  Fahad Mirza
*! A pretend SurveyCTO server on this computer, for trying and testing ctoapi.
*! ctoapi_mock start [, port(#)]  |  ctoapi_mock stop [, port(#)]
program define ctoapi_mock
    version 17
    gettoken sub 0 : 0, parse(" ,")
    syntax [, PORT(integer 8765)]
    if "`sub'" == "start" {
        javacall ctoapimock.MockServer start, jar(ctoapi_mock.jar) args("port=`port'")
        di as txt "Test SurveyCTO server running at " as res "http://localhost:`port'"
        di as txt "Connect with:"
        di as txt `"  {cmd:ctoapi connect, server(http://localhost:`port') username(tester) password(secret)}"'
        di as txt "Forms the server lists (2): household; secure_form (encrypted: key file text"
        di as txt "       must contain TESTKEY)."
        di as txt "Forms that answer by name but are not listed (2): longnames (awkward column"
        di as txt "       names); fieldwork (text audits, comments, sensor files, a time-only"
        di as txt "       question). Dataset: cases."
        di as txt "The questionnaires of household and fieldwork are built in, so xlsform(server)"
        di as txt "       works with them."
        exit
    }
    if "`sub'" == "stop" {
        javacall ctoapimock.MockServer stop, jar(ctoapi_mock.jar) args("port=`port'")
        di as txt "Test server stopped"
        exit
    }
    di as err "ctoapi_mock takes {bf:start} or {bf:stop}"
    exit 198
end

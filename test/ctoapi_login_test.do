* ============================================================================
* ctoapi_login_test.do  --  checks the window of  ctoapi login  by hand.
*
* The other test (ctoapi_test.do) runs on its own. This one cannot: a window
* waits for someone to type. It opens the window three times. Each time, a line
* in blue at the top of the window says what to do (the same text is printed in
* the Results window). Please follow that line exactly and leave the other
* boxes as they are: the test uses the built-in test server and a made-up user,
* NOT your SurveyCTO login. It takes about a minute.
*
* How to run:  cd to the unzipped ctoapi folder, then  do test/ctoapi_login_test.do
* If the window is hidden behind Stata, look for it on the taskbar.
* ============================================================================

version 17
clear all
set more off
discard

local adodir ""
foreach d in "ado" "../ado" "ctoapi/ado" {
    capture confirm file `"`d'/ctoapi.ado"'
    if !_rc & `"`adodir'"' == "" local adodir `"`d'"'
}
if `"`adodir'"' == "" {
    di as err "cannot find the ado folder of the ctoapi kit from `c(pwd)'; cd to the unzipped ctoapi folder first"
    exit 601
}
local here `"`c(pwd)'"'
quietly cd `"`adodir'"'
local adodir `"`c(pwd)'"'
quietly cd `"`here'"'
adopath ++ `"`adodir'"'
which ctoapi

global ct_pass 0
global ct_fail 0
capture program drop ck
program define ck
    gettoken label 0 : 0
    capture assert `0'
    if _rc {
        di as err "FAIL: `label'"
        global ct_fail = $ct_fail + 1
    }
    else {
        di as txt "ok:   `label'"
        global ct_pass = $ct_pass + 1
    }
end

local tmp = subinstr(`"`c(tmpdir)'"', "\", "/", .)
if !inlist(substr(`"`tmp'"', -1, 1), "/", "\") local tmp `"`tmp'/"'
local cf `"`tmp'ctoapi_login_test_cred.txt"'
capture erase `"`cf'"'
* the same file name typed with backslashes, as many people type paths on Windows
local cfb = subinstr(`"`cf'"', "/", "\", .)

capture ctoapi_mock stop
ctoapi_mock start, port(8765)
local srv "http://localhost:8765"
capture ctoapi disconnect

* ---------------------------------------------------------------- window 1: log in and save the file
di _n as res "WINDOW 1 of 3" _n as txt "  The server and username boxes are already filled, and the save box is ticked."
di as txt "  Type this password, then press OK:    " as res "pa{c 36}word"
capture noisily ctoapi login, server(`srv') username(dollar) save(`"`cfb'"') ratelimit(1000) ///
    note("TEST 1 of 3. Leave the other boxes as they are. In Password type: pa, then a dollar sign, then word (7 characters). Then press OK.")
local rc = _rc
local who `"`r(username)'"'
local rf `"`r(file)'"'
ck "window 1: logged in with a password that holds a dollar sign" `rc' == 0 & `"`who'"' == "dollar"
capture confirm file `"`cf'"'
ck "window 1: the credentials file was saved, and r(file) names it" _rc == 0 & `"`rf'"' != ""
capture ctoapi disconnect
capture noisily ctoapi connect, credentials(`"`cf'"') ratelimit(1000)
ck "window 1: the saved file connects on its own, with no window" _rc == 0 & `"`r(username)'"' == "dollar"

* ---------------------------------------------------------------- window 2: a wrong password first
di _n as res "WINDOW 2 of 3" _n as txt "  First type a wrong password (for example " as res "nope" as txt ") and press OK."
di as txt "  The window should open again with a line in red saying the login was refused."
di as txt "  Then type the right one and press OK:  " as res "pa{c 36}word"
capture noisily ctoapi login, server(`srv') username(dollar) ratelimit(1000) ///
    note("TEST 2 of 3. First type a wrong password (for example nope) and press OK: a red line should appear. Then type the right one (pa, a dollar sign, word) and press OK.")
ck "window 2: after a refused try the window came back and the second try worked" _rc == 0 & `"`r(username)'"' == "dollar"

* ---------------------------------------------------------------- window 3: Cancel
di _n as res "WINDOW 3 of 3" _n as txt "  Press " as res "Cancel" as txt " (type nothing)."
capture noisily ctoapi login, note("TEST 3 of 3. Type nothing. Press Cancel.")
local rc = _rc
ck "window 3: Cancel stops the command (r(1))" `rc' == 1
capture quietly ctoapi status
ck "window 3: the earlier connection is still there" r(connected) == 1

* ---------------------------------------------------------------- tidy up
capture ctoapi disconnect
ctoapi_mock stop
capture erase `"`cf'"'

di _n as txt "{hline 60}"
di as txt "ctoapi login tests: " as res $ct_pass as txt " passed, " as res $ct_fail as txt " failed"
di as txt "Please also say: did the title bar of Stata or the Do-file Editor say (Not Responding) while a window was open?"

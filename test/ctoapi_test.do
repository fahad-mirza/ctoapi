* ============================================================================
* ctoapi_test.do  --  checks every ctoapi command against the built-in test
*                     server (ctoapi_mock), so no SurveyCTO account is needed.
*
* How to run (nothing needs installing):
*   1. Unzip the ctoapi kit (ctoapi_vX.Y.Z.zip) anywhere, e.g. C:/projects/ctoapi
*   2. In Stata:   cd "C:/projects/ctoapi"
*                  do test/ctoapi_test.do
*      (Double-clicking this file also works: Stata then starts in the test
*       folder, and the ado folder is found one level up.)
* The do-file uses the package straight from the kit's ado/ folder.
* Takes about two minutes (a few checks wait out deliberate rate limits).
* Results: a list of ok/FAIL lines and a summary at the end.
* Requires Stata 17 or newer.
* ============================================================================

version 17
clear all
set more off
discard

* ---------------------------------------------------------------- find the kit's ado folder
* works from the kit folder (ado/) or from inside test/ (../ado/)
local adodir ""
foreach d in "ado" "../ado" "ctoapi/ado" {
    capture confirm file `"`d'/ctoapi.ado"'
    if !_rc & `"`adodir'"' == "" local adodir `"`d'"'
}
if `"`adodir'"' == "" {
    di as err "cannot find the ado folder of the ctoapi kit from `c(pwd)'"
    di as err `"{p 4 4 2}cd to the unzipped ctoapi folder first, e.g. {cmd:cd "C:/projects/ctoapi"}, then {cmd:do test/ctoapi_test.do}{p_end}"'
    exit 601
}
* make it an absolute path, and put it first so it wins over any installed ctoapi
local here `"`c(pwd)'"'
quietly cd `"`adodir'"'
local adodir `"`c(pwd)'"'
quietly cd `"`here'"'
adopath ++ `"`adodir'"'
di as txt "Using ctoapi from " as res `"`adodir'"'
which ctoapi

global ct_pass 0
global ct_fail 0
global ct_failed ""

capture program drop ck
program define ck
    * ck "label" expression  -- records a pass or a failure, never stops the run
    gettoken label 0 : 0
    capture assert `0'
    if _rc {
        di as err "FAIL: `label'"
        global ct_fail = $ct_fail + 1
        global ct_failed `"$ct_failed | `label'"'
    }
    else {
        di as txt "ok:   `label'"
        global ct_pass = $ct_pass + 1
    }
end

* outck "label" "text" : command  -- runs the command and checks that what it printed contains the
* text (the output is read back from a small log of its own, with the lines joined). The return
* code is kept in $ct_orc and r(N) in $ct_oN for the checks that follow.
capture program drop outck
program define outck
    gettoken label 0 : 0
    gettoken want 0 : 0
    gettoken colon 0 : 0
    tempfile lg
    local ls = c(linesize)
    capture log close ct_out
    set linesize 255
    quietly log using `"`lg'"', text replace name(ct_out)
    capture noisily `macval(0)'
    global ct_orc = _rc
    global ct_oN = r(N)
    quietly log close ct_out
    set linesize `ls'
    mata: st_local("found", strofreal(strpos(stritrim(invtokens(cat(st_local("lg"))', " ")), st_local("want")) > 0))
    ck `"`label'"' `found' == 1
end

* outno "label" "text" : command  -- the opposite of outck: what the command printed must NOT contain the text
capture program drop outno
program define outno
    gettoken label 0 : 0
    gettoken want 0 : 0
    gettoken colon 0 : 0
    tempfile lg
    local ls = c(linesize)
    capture log close ct_out
    set linesize 255
    quietly log using `"`lg'"', text replace name(ct_out)
    capture noisily `macval(0)'
    global ct_orc = _rc
    quietly log close ct_out
    set linesize `ls'
    mata: st_local("found", strofreal(strpos(stritrim(invtokens(cat(st_local("lg"))', " ")), st_local("want")) > 0))
    ck `"`label'"' `found' == 0
end

* scratch folder for test files, in Stata's temporary directory
local tmp = subinstr(`"`c(tmpdir)'"', "\", "/", .)
if !inlist(substr(`"`tmp'"', -1, 1), "/", "\") local tmp `"`tmp'/"'
* a new folder for every run, so files left by an earlier run cannot affect the checks
local stamp = string(clock("`c(current_date)' `c(current_time)'", "DMYhms") / 1000, "%15.0f")
local tmp `"`tmp'ctoapi_test_`stamp'"'
capture mkdir `"`tmp'"'
di as txt "Test files go to " as res `"`tmp'"'

* ---------------------------------------------------------------- test server
capture ctoapi_mock stop
ctoapi_mock start, port(8765)
local srv "http://localhost:8765"

* ---------------------------------------------------------------- connect
capture noisily ctoapi connect, server(`srv') username(tester) password(wrong)
local rc = _rc
ck "wrong password gives r(672)" `rc' == 672

capture noisily ctoapi connect, server(http://example.org) username(a) password(b)
local rc = _rc
ck "unencrypted http:// refused for real servers" `rc' == 198

tempname fh
quietly file open `fh' using `"`tmp'/cred.txt"', write text replace
file write `fh' "# test credentials" _n "server: `srv'" _n "username: tester" _n "password: secret" _n
file close `fh'
ctoapi connect, credentials(`"`tmp'/cred.txt"') ratelimit(1000)
ck "credentials file" r(nforms) == 3

* a relative path is read from Stata's working directory
local here `"`c(pwd)'"'
quietly cd `"`tmp'"'
capture noisily ctoapi connect, credentials(cred.txt) ratelimit(1000)
local rc = _rc
quietly cd `"`here'"'
ck "relative file path follows Stata's cd" `rc' == 0

ctoapi connect, server(`srv') token(testtoken) ratelimit(1000)
ck "access token" r(nforms) == 3

ctoapi connect, server(`srv') username(tester) password(secret) ratelimit(1000)
ck "username and password" r(nforms) == 3 & "`r(username)'" == "tester"

ctoapi request POST /mock/reset, noshow
ctoapi status
ck "status" r(connected) == 1
ctoapi version
ck "version" "`r(version)'" == "1.5.0"

* ---------------------------------------------------------------- list
ctoapi list forms, clear
ck "list forms" r(N) == 3 & formid[1] == "household" & formid[3] == "village"
ctoapi list datasets, clear
ck "list datasets" r(N) == 1 & id[1] == "cases"
ctoapi list groups, clear
ck "list groups" r(N) == 3
ctoapi list teams, clear paused
ck "list paused teams" r(N) == 1
ctoapi list roles, frame(roles) replace
ck "list into a frame" r(N) == 5
frame roles: ck "frame holds roles" _N == 5
ctoapi users list, clear
ck "users list" r(N) == 2

* ---------------------------------------------------------------- form data (wide JSON)
ctoapi data household, clear
ck "approved submissions only by default" r(N) == 3
ck "r(last) for the next since()" "`r(last)'" != ""
local last `r(last)'
ck "reply arrived gzip-compressed" r(compressed) >= 1 & !missing(r(compressed))
ck "age is numeric" !missing(age[1]) & age[1] == 37
capture confirm string variable hhid
local rc = _rc
ck "hhid kept as text (leading zeros)" `rc' == 0
ck "hhid value" hhid[1] == "001"
local f : format SubmissionDate
ck "SubmissionDate is %tc" "`f'" == "%tc"
ck "SubmissionDate value" SubmissionDate[1] == clock("2026-03-01 10:15:00", "YMDhms")
local f : format visit_date
ck "visit_date is %td" "`f'" == "%td"
ck "visit_date value" visit_date[1] == td(21feb2026)
local t : type notes
ck "long text is strL" "`t'" == "strL"
ck "3000 characters kept" strlen(notes[1]) == 3000
local l : variable label gps_Latitude
ck "renamed column keeps original name as label" "`l'" == "gps-Latitude"
ck "missing income" missing(income[2])
capture confirm string variable big_id
local rc = _rc
ck "18-digit ID kept as text" `rc' == 0

capture noisily ctoapi data household
local rc = _rc
ck "refuses to overwrite changed data without clear" `rc' == 4

ctoapi data household, clear review(approved rejected)
ck "review(approved rejected)" r(N) == 4
ck "quotes and commas kept" name[3] == `"O'Brien, "Pat""'
ctoapi data household, clear since(2026-03-02 11:15:00)
ck "since() at a shown time includes that submission" r(N) == 2
ctoapi data household, clear since(`last')
ck "since(r(last)) gives back at most the last one" r(N) <= 1
ctoapi data household, clear allstring
capture confirm string variable age
local rc = _rc
ck "allstring" `rc' == 0
ctoapi data household, clear raw(`"`tmp'/raw.json"')
capture confirm file `"`tmp'/raw.json"'
local rc = _rc
ck "raw() saves the server reply" `rc' == 0
capture noisily ctoapi data nosuchform, clear
local rc = _rc
ck "unknown form gives r(601)" `rc' == 601

ctoapi data household, clear format(v1json)
ck "legacy v1 wide JSON" r(N) == 3

* ---------------------------------------------------------------- sync: keep a local copy up to date
capture erase `"`tmp'/hh_sync.dta"'
ctoapi sync household using `"`tmp'/hh_sync"', clear
ck "sync first run downloads everything" r(N) == 3 & r(N_new) == 3
capture confirm file `"`tmp'/hh_sync.dta"'
local rc = _rc
ck "sync saves the file" `rc' == 0
ctoapi sync household using `"`tmp'/hh_sync"', clear
ck "sync with nothing new" r(N_new) == 0 & _N == 3
ctoapi request POST /mock/addsub, query("n=2") noshow
ctoapi sync household using `"`tmp'/hh_sync"', clear
ck "sync adds only the new submissions" r(N_new) == 2 & _N == 5
capture confirm numeric variable income
local rc = _rc
ck "sync lines up types (empty column in new batch)" `rc' == 0
ck "sync keeps dates" !missing(SubmissionDate[5])
local l : char _dta[ctoapi_last]
ck "sync remembers the last submission time" "`l'" != ""
ctoapi sync household using `"`tmp'/hh_sync"', clear full
ck "sync full refresh" r(N) == 5
ctoapi request POST /mock/reset, noshow

* ---------------------------------------------------------------- throttles and retries
ctoapi request POST /mock/throttle, query("secs=1") noshow
ctoapi data household, clear
ck "waits out a 417 'please wait' reply" r(N) == 3
ck "time waiting for the server is reported apart from the download time" r(waited) >= 1 & r(seconds) < r(waited)
ctoapi request POST /mock/busy, query("n=1") noshow
ctoapi list forms, clear
ck "retries a 409 'parallel request' reply" r(N) == 3
* the server allows 1 request every 2 seconds: the second one is refused (429) and tried again after a wait
ctoapi request POST /mock/ratelimit, query("n=1" "window=2000") noshow
quietly ctoapi list forms, clear
outck "a 429 'too many requests' reply gets a note about the rate limit" "rate limit" : ctoapi list forms, clear
ck "retries a 429 'too many requests' reply" $ct_orc == 0 & $ct_oN == 3
ctoapi request POST /mock/ratelimit, query("n=100000") noshow

* ---------------------------------------------------------------- encrypted form
quietly file open `fh' using `"`tmp'/key.pem"', write text replace
file write `fh' "-----BEGIN RSA PRIVATE KEY-----" _n "TESTKEY" _n "-----END RSA PRIVATE KEY-----" _n
file close `fh'
ctoapi data secure_form, clear
capture confirm variable age
local rc = _rc
ck "encrypted form without key: metadata only" `rc' != 0
ctoapi data secure_form, clear key(`"`tmp'/key.pem"')
capture confirm variable age
local rc = _rc
ck "encrypted form with key: all fields" `rc' == 0

* ---------------------------------------------------------------- CSV formats
ctoapi data household, clear format(widecsv)
ck "wide CSV" r(N) == 3
ck "wide CSV keeps line breaks" strpos(notes[2], char(10)) > 0
ctoapi data household, clear format(longcsv) allrepeats replace keepframes
ck "long CSV main" r(N) == 3
ck "repeat groups found" "`r(repeats)'" == "members"
frame rep_members: ck "repeat group in its own frame" _N == 5
frame rep_members: capture confirm variable PARENT_KEY
local rc = _rc
ck "repeat rows link to parent" `rc' == 0
ctoapi data household, clear format(longcsv) repeats(members) rprefix(r_) replace keepframes
frame r_members: ck "repeats() with rprefix()" _N == 5

* repeat frames are dropped by default once the command has used them
ctoapi data household, clear format(longcsv) allrepeats replace rprefix(d_) nosummary
local fd "`r(frames_dropped)'"
capture frame d_members: describe
local rc = _rc
ck "repeat frames dropped by default" `rc' != 0 & "`fd'" == "d_members"

* ---------------------------------------------------------------- v2 submissions
ctoapi data household, clear format(submissions)
ck "submissions (paged)" r(N) == 4
local f : format submissionDate
ck "ISO dates become %tc" "`f'" == "%tc"
ctoapi data household, clear format(submissions) filters("reviewStatus eq APPROVED") fields(submissionId age)
ck "filters() and fields()" r(N) == 3 & c(k) == 2
ctoapi data household, clear format(submissions) review(rejected)
ck "review() on submissions" r(N) == 1
ctoapi data household, clear format(submissions) since(2026-03-03)
ck "since() on submissions" r(N) == 2
ctoapi data secure_form, clear format(submissions) key(`"`tmp'/key.pem"') review(approved)
ck "encrypted submissions" r(N) == 3
capture noisily ctoapi data household, clear format(submissions) filters("age gt 3")
local rc = _rc
ck "filters on non-metadata fields refused (400)" `rc' == 198

* ---------------------------------------------------------------- attachments
ctoapi data household, clear review(approved rejected)
ctoapi attachments photo if review_status != "rejected", form(household) saving(`"`tmp'/media"') generate(file_) replace
ck "3 files downloaded" r(downloaded) == 3
capture confirm file `"`tmp'/media/photo_1.jpg"'
local rc = _rc
ck "file saved" `rc' == 0
ck "local path stored" strpos(file_photo[1], "photo_1.jpg") > 0
ck "if respected" file_photo[3] == ""
drop file_photo
ctoapi attachments photo, form(household) saving(`"`tmp'/media"')
ck "existing files skipped" r(skipped) == 3
ctoapi attachments photo, form(household) saving(`"`tmp'/media3"') types(png)
ck "types() skips other file types" r(downloaded) == 0
ctoapi attachments photo, form(household) saving(`"`tmp'/media2"') subfolders
capture confirm file `"`tmp'/media2/uuid_0001/photo_1.jpg"'
local rc = _rc
ck "subfolders per submission" `rc' == 0

* ---------------------------------------------------------------- readable file names: name() and folders()
ctoapi data household, clear
generate byte zone = 1 + mod(_n, 2)
label define zonelab 1 "North East" 2 "South"
label values zone zonelab
ctoapi attachments photo, form(household) saving(`"`tmp'/named"') name(hhid visit_date) folders(deviceid) generate(file_)
ck "name(): 3 files downloaded" r(downloaded) == 3
capture confirm file `"`tmp'/named/collect_dev1/001_20260221_photo_0001.jpg"'
local rc = _rc
ck "name(): file saved as folder/hhid_date_question_KEY" `rc' == 0
ck "name(): generate() holds the new name" strpos(file_photo[1], "001_20260221_photo_0001.jpg") > 0
drop file_photo
ctoapi attachments photo, form(household) saving(`"`tmp'/named"') name(hhid visit_date) folders(deviceid)
ck "name(): a second run finds the files already there" r(skipped) == 3 & r(downloaded) == 0
ctoapi attachments photo, form(household) saving(`"`tmp'/named2"') folders(zone) generate(file_)
ck "folders(): a value label names the folder, spaces become _" strpos(file_photo[2], "/North_East/photo_0002.jpg") > 0
drop file_photo
* two submissions that would give one file name: refused before anything is downloaded
generate str20 fakeid = "uuid:aaaaaaaa-" + string(_n)
generate str3 same = "x"
capture noisily ctoapi attachments photo, form(household) saving(`"`tmp'/named3"') name(same) id(fakeid) generate(file_)
local rc = _rc
ck "name(): two files with one name are refused (r(459))" `rc' == 459
capture confirm variable file_photo
local rc = _rc
ck "name(): nothing left in the data after the refusal" `rc' != 0
capture confirm file `"`tmp'/named3/x_photo_aaaaaaaa.jpg"'
local rc = _rc
ck "name(): nothing was downloaded after the refusal" `rc' != 0
capture noisily ctoapi attachments photo, form(household) saving(`"`tmp'/named3"') folders(zone) subfolders
local rc = _rc
ck "folders() with subfolders is refused" `rc' == 198
capture noisily ctoapi attachments photo, form(household) saving(`"`tmp'/named3"') name(no_such_var)
local rc = _rc
ck "name(): a variable that does not exist is refused" `rc' == 111
drop zone fakeid same

* ---------------------------------------------------------------- file paths: \ or /, and ~ for the home folder
* the same folder written three ways: with forward slashes, with backslashes, and from the home folder (~)
local bs = subinstr(`"`tmp'"', "/", "\", .)
ctoapi attachments photo, form(household) saving(`"`bs'\media_bs"') generate(file_)
capture confirm file `"`tmp'/media_bs/photo_1.jpg"'
local rc = _rc
ck "paths: saving() written with backslashes" `rc' == 0 & r(downloaded) == 3
ck "paths: generate() stores forward slashes" strpos(file_photo[1], "\") == 0 & strpos(file_photo[1], "/media_bs/photo_1.jpg") > 0
drop file_photo
capture noisily ctoapi connect, credentials(`"`bs'\cred.txt"') ratelimit(1000)
local rc = _rc
ck "paths: credentials() written with backslashes" `rc' == 0
local home : environment HOME
if "`c(os)'" == "Windows" local home : environment USERPROFILE
local home = subinstr(`"`home'"', "\", "/", .)
local inhome = `"`home'"' != "" & lower(substr(`"`tmp'"', 1, strlen(`"`home'"'))) == lower(`"`home'"')
if `inhome' {
    * Stata's temporary folder is inside the home folder (the usual case on Windows and Mac)
    local rel = substr(`"`tmp'"', strlen(`"`home'"') + 1, .)
    capture noisily ctoapi connect, credentials(`"~`rel'/cred.txt"') ratelimit(1000)
    local rc = _rc
    ck "paths: credentials() starting with ~ (the home folder)" `rc' == 0
    ctoapi data household, clear nosummary raw(`"~`rel'/raw_home.json"')
    capture confirm file `"`tmp'/raw_home.json"'
    local rc = _rc
    ck "paths: raw() starting with ~" `rc' == 0
}
else {
    di as txt "(Stata's temporary folder is not inside the home folder, so ~ is checked on the home folder itself)"
    _ctoapi_path p1 "~/x/y.txt"
    ck "paths: credentials() starting with ~ (the home folder)" `"`p1'"' == `"`home'/x/y.txt"'
    _ctoapi_path p2 "~\x\y.txt"
    ck "paths: raw() starting with ~" `"`p2'"' == `"`home'/x/y.txt"'
}
* a backslash just before a macro stops Stata from filling the macro in; a doubled backslash
* (or a forward slash) there works, and a doubled forward slash counts as one
local sub "media_bb"
quietly ctoapi attachments photo, form(household) saving(`"`bs'\\`sub'"')
capture confirm file `"`tmp'/media_bb/photo_1.jpg"'
local rc = _rc
ck "paths: a doubled backslash before a macro" `rc' == 0
quietly ctoapi attachments photo, form(household) saving(`"`tmp'//media_ds"') generate(file_)
capture confirm file `"`tmp'/media_ds/photo_1.jpg"'
local rc = _rc
ck "paths: a doubled forward slash counts as one" `rc' == 0 & strpos(file_photo[1], "//") == 0
drop file_photo
* a single backslash before a macro: Stata leaves the macro unfilled; ctoapi stops and says why
outck "paths: a backslash before a macro is explained" "which Stata did not fill in" : ctoapi attachments photo, form(household) saving(`"`bs'\`sub'"')
ck "paths: a backslash before a macro is caught (r(198))" $ct_orc == 198
* the same before a global macro: a note is shown and the command still runs. Which folder it
* used shows what Stata does with the leftover $name later on.
global ct_sub "x"
outck "paths: a backslash before a global macro gets a note" "right after a backslash" : ctoapi attachments photo, form(household) saving(`"`tmp'/p_dollar\$ct_sub"')
mata: st_local("d1", strofreal(direxists(st_local("tmp") + "/p_dollarx")))
mata: st_local("d2", strofreal(direxists(st_local("tmp") + "/p_dollar" + char(36) + "ct_sub")))
ck "paths: after that note the command still ran and saved its files" $ct_orc == 0 & (`d1' | `d2')
if `d1' di as txt "(the files went to p_dollarx: Stata filled the global macro in later, without the backslash)"
if `d2' di as txt "(the files went to a folder named with the dollar sign and the macro's name: it stayed as text)"
macro drop ct_sub
_ctoapi_path p3 "data/a~1.csv"
_ctoapi_path p4 "~backup/a.csv"
ck "paths: ~ inside a name is left alone" "`p3'" == "data/a~1.csv" & "`p4'" == "~backup/a.csv"
ctoapi connect, server(`srv') username(tester) password(secret) ratelimit(1000)

* ---------------------------------------------------------------- server datasets
ctoapi dataset info cases
ck "dataset info" r(totalrecords) == 3 & "`r(discriminator)'" == "CASES"
ctoapi dataset get cases, clear
ck "dataset get" r(N) == 3 & id[1] == "H001"
capture noisily ctoapi dataset create hh
local rc = _rc
ck "create needs type()" `rc' == 198
ctoapi dataset create hh, type(data) title("HH list") uniquefield(hhid) group(2)
ctoapi dataset create hh_nogroup, type(data)
ctoapi dataset info hh_nogroup
ck "create without group() uses the top-level group" "`r(groupid)'" == "1"
ctoapi dataset delete hh_nogroup, confirm
clear
input str4 hhid str8 region
"A1" "North"
"A2" "South"
end
ctoapi dataset upload hh
ck "upload data in memory (append)" r(rows_added) == 2
replace region = "East" in 1
replace hhid = "A3" in 2
ctoapi dataset upload hh, mode(merge) joinfield(hhid)
ck "merge: 1 added, 1 updated" r(rows_added) == 1 & r(rows_updated) == 1
quietly export delimited using `"`tmp'/hh.csv"', replace
ctoapi dataset upload hh using `"`tmp'/hh.csv"', mode(replace)
ck "upload from a file in replace mode" r(rows_added) == 2
ctoapi dataset update hh, title("Households")
capture noisily ctoapi dataset update hh, type(cases)
local rc = _rc
ck "type cannot change" `rc' == 198

ctoapi record add hh, values("hhid=B9" "region=Central")
capture noisily ctoapi record add hh, values("hhid=B9")
local rc = _rc
ck "duplicate record refused" `rc' == 198
ctoapi record get hh, recordid(B9)
ck "record get" strpos(`"`r(json)'"', "Central") > 0
ctoapi record update hh, recordid(B9) values("region=Coast")
ctoapi record upsert hh, recordid(ZZ) values("region=New")
ctoapi record list hh, clear
ck "record list" r(N) == 4
local f : format _modifiedat
ck "modifiedAt is %tc" "`f'" == "%tc"
ctoapi record search hh, clear filters("region eq Coast") fields(hhid region)
ck "record search" r(N) == 1 & region[1] == "Coast"
ctoapi record list hh, clear modafter(2000-01-01)
ck "record list modafter()" r(N) == 4
capture noisily ctoapi record delete hh, recordid(ZZ)
local rc = _rc
ck "record delete needs confirm" `rc' == 198
ctoapi record delete hh, recordid(ZZ) confirm
ctoapi dataset purge hh, confirm
ctoapi dataset info hh
ck "purge empties the dataset" r(totalrecords) == 0
ck "purge keeps the dataset's columns" "`r(fieldnames)'" != "id"
ctoapi dataset delete hh, confirm
capture noisily ctoapi dataset info hh
local rc = _rc
ck "deleted dataset is gone" `rc' == 601

* ---------------------------------------------------------------- users
ctoapi users get enum1
ctoapi users create enum2, role(enumerator) password(Pw-12345678)
capture noisily ctoapi users create enum2, role(enumerator) password(x)
local rc = _rc
ck "duplicate user gives r(677)" `rc' == 677
ctoapi users create sup@example.org, role(supervisor) invite
ctoapi users update enum2, role(supervisor)
ctoapi users delete enum2, confirm
clear
input str20 user str12 role str12 pw
"enum7" "enumerator" "Pw-1"
"bad"   "admin"      "Pw-1"
end
ctoapi users bulkcreate, username(user) role(role) password(pw)
ck "bulk create reports per row" strpos(`"`r(json)'"', "enum7") > 0 & strpos(`"`r(json)'"', "failures") > 0
replace role = "supervisor" in 1
replace user = "enum8" in 2
ctoapi users bulkupdate, username(user) role(role) upsert
ck "bulk update with upsert" strpos(`"`r(json)'"', "enum8") > 0
ctoapi users bulkdelete, username(user) confirm
ck "bulk delete" strpos(`"`r(json)'"', "deleted") > 0
clear
input str20 user str12 role
"j1@example.org" "supervisor"
end
ctoapi users bulkcreate, username(user) role(role) invite via(json)
ck "bulk create via JSON" strpos(`"`r(json)'"', "j1@example.org") > 0
ctoapi role enumerator
ck "role permissions" strpos(`"`r(json)'"', "forms:read") > 0

* ---------------------------------------------------------------- workflow profiles
quietly file open `fh' using `"`tmp'/profile.json"', write text replace
file write `fh' `"{"menu_config":{"show_fill_blank_form":false},"theme_config":{"color_primary":"#2E7D32"}}"' _n
file close `fh'
ctoapi workflow create, name("Field staff") description("Simple menu") config(`"`tmp'/profile.json"')
local pid = r(id)
ck "workflow create" "`pid'" == "1"
ctoapi workflow get `pid'
ck "workflow get" strpos(`"`r(config)'"', "2E7D32") > 0
ctoapi workflow update `pid', description("New text")
ck "update keeps the name" strpos(`"`r(json)'"', "Field staff") > 0
ctoapi workflow attach `pid', role(enumerator)
ctoapi workflow role enumerator
ck "profile attached to role" "`r(id)'" == "`pid'"
capture noisily ctoapi workflow delete `pid', confirm
local rc = _rc
ck "cannot delete an attached profile (409)" `rc' == 677
ctoapi workflow detach, role(enumerator)
ctoapi workflow delete `pid', confirm
ctoapi workflow list, clear
ck "no profiles left" r(N) == 0

* SurveyCTO 2.86: the phone part of a profile, the version guard, and the server's two refusals
quietly file open `fh' using `"`tmp'/profile_mobile.json"', write text replace
file write `fh' `"{"mobile":{"setup":{"form_ids":["household","fieldwork"],"include_cases_dataset":true}}}"' _n
file close `fh'
ctoapi workflow create, name("Phones") config(`"`tmp'/profile_mobile.json"')
local pid2 = r(id)
ck "workflow create returns the name and version" "`r(name)'" == "Phones" & "`r(version)'" == "1"
outck "workflow get shows the phone setup" "phone setup: 2 forms, with the cases dataset" : ctoapi workflow get `pid2'
ctoapi workflow get `pid2'
ck "workflow get returns id, name, version and editable" "`r(id)'" == "`pid2'" & "`r(name)'" == "Phones" & "`r(version)'" == "1" & r(editable) == 1
ctoapi workflow update `pid2', description("second") expectedversion(1)
ck "update based on the current version goes through" "`r(version)'" == "2"
outck "update based on an old version is refused, with the reason" "has been changed since you opened it" : ctoapi workflow update `pid2', description("third") expectedversion(1)
ck "... and the return code is 677" $ct_orc == 677
capture noisily ctoapi workflow get `pid2', expectedversion(1)
ck "expectedversion() goes with update only" _rc == 198
ctoapi request POST /mock/wfplan, query("premium=0") noshow
outck "plan without workflow profiles: the server names the locked parts" "these sections cannot be changed: menu_config, theme_config" : ctoapi workflow create, name("Web") config(`"`tmp'/profile.json"')
ck "... and the return code is 672" $ct_orc == 672
outno "a refused change of settings is not followed by the note about replacing them" "replaced the stored web settings" : ctoapi workflow update `pid2', config(`"`tmp'/profile.json"')
ck "... and that update was refused (672)" $ct_orc == 672
ctoapi request POST /mock/wfplan, query("premium=1") noshow
outck "an accepted change of settings is followed by the note about replacing them" "replaced the stored web settings" : ctoapi workflow update `pid2', config(`"`tmp'/profile.json"')
ctoapi request POST /mock/wflegacy, query("on=1") noshow
outck "server still on default device configurations: changes are refused" "still uses default device configurations" : ctoapi workflow delete `pid2', confirm
ctoapi request POST /mock/wflegacy, query("on=0") noshow
ctoapi workflow delete `pid2', confirm
ctoapi workflow list, clear
ck "no profiles left after the 2.86 checks" r(N) == 0

* ---------------------------------------------------------------- AI batches
capture noisily ctoapi ai submit, forms(household) translatetext
local rc = _rc
ck "translation needs language()" `rc' == 198
ctoapi ai submit, forms(household) transcribe translatetranscripts language(French) audiofields(all) key(test-key-1)
local run = r(runid)
ck "AI run accepted" "`run'" != ""
ctoapi ai submit, forms(household) transcribe translatetranscripts language(French) audiofields(all) key(test-key-1)
ck "same key returns the same run" "`r(runid)'" == "`run'"
ctoapi ai status `run'
ctoapi ai status `run'
ck "AI run finishes" "`r(done)'" == "1"
ctoapi ai cancel `run'
ck "AI cancel" "`r(status)'" == "CANCELLED"

* ---------------------------------------------------------------- server settings and raw requests
ctoapi server linebreak, value(" ")
ctoapi data household, clear format(widecsv)
ck "line breaks replaced in CSV" strpos(notes[2], char(10)) == 0
ctoapi server linebreak, clear
ctoapi server exports household
ck "export file list" r(N) == 2 & "`r(repeats)'" == "members"
ctoapi request GET /api/v2/forms/ids, load clear noshow
ck "request ... load" r(N) == 3
ctoapi request GET /api/v2/groups, query("limit=2") load clear noshow
ck "request with query()" r(N) == 2
capture noisily ctoapi request GET /api/v2/nothing
local rc = _rc
ck "request 404 gives r(601)" `rc' == 601

* ---------------------------------------------------------------- form definitions: codebook and parent/child links
local hf `"`adodir'/../test/household_form.xlsx"'
ctoapi form using `"`hf'"', clear
ck "form codebook: one row per item" r(N) == 26 & "`r(form_id)'" == "household"
ck "form: 6 items depend on both skip logic and a repeat" r(n_both) == 6
quietly levelsof parentvar if variable == "income", local(p) clean
ck "form: income's parents (group + own relevance)" "`p'" == "age#consent"
quietly levelsof link_type if variable == "plot_size", local(p) clean
ck "form: plot_size depends through skip logic and repeats" "`p'" == "both"
quietly levelsof childvar if variable == "n_plots", local(p) clean
ck "form: children of n_plots" "`p'" == "plot_size#plots"
quietly levelsof inherited_relevance if variable == "name", local(p) clean
ck "form: relevance inherited from the group" "`p'" == "1"
ctoapi form using `"`hf'"', frame(cb) replace links(all) language(French) save(`"`tmp'/codebook.xlsx"') nosummary
capture confirm file `"`tmp'/codebook.xlsx"'
local rc = _rc
ck "form: codebook saved as Excel" `rc' == 0
frame cb {
    quietly levelsof parent_links if variable == "main_crop", local(p) clean
    ck "form links(all): choice filter link" "`p'" == "region:filter"
    quietly levelsof var_label if variable == "age", local(p) clean
    ck "form language(French)" `"`p'"' == "Âge"
}

* ---------------------------------------------------------------- the form applied to downloaded data
ctoapi data household, clear xlsform(`"`hf'"')
ck "xlsform: variables matched to form fields" r(matched) >= 14 & r(n_unmatched) == 0
local l : variable label age
ck "xlsform: question text as label" `"`l'"' == "Age of respondent"
local l : variable label member_name_2
ck "xlsform: repeat copy labelled with its instance" `"`l'"' == "Member name [2]"
local l : variable label gps_Latitude
ck "xlsform: GPS part" `"`l'"' == "Location (latitude)"
local c : char income[ctoapi_parents]
ck "xlsform: parents in characteristics" `"`c'"' == "age:skip#consent:skip"
local c : char member_name_1[ctoapi_link]
ck "xlsform: link type in characteristics" `"`c'"' == "both"
local vl : value label main_crop
local t2 : label (main_crop) 2
ck "xlsform: a numbered-choice question gets the value labels of its choice list" "`vl'" == "crop" & "`t2'" == "Rice"
local vl : value label consent
local t1 : label (consent) 1
ck "xlsform: a yes/no question reads Yes and No" "`vl'" == "yesno" & "`t1'" == "Yes"
local l : variable label SubmissionDate
ck "xlsform: SurveyCTO's own columns labelled" `"`l'"' == "Date and time the submission reached the server"

* ---------------------------------------------------------------- monitoring summary and r()
ctoapi data household, clear review(approved rejected) enumerator(deviceid) respid(hhid) target(10) short(30) days(5) notes
ck "summary: review status counts" r(N_approved) == 3 & r(N_rejected) == 1 & r(N_pending) == 0
ck "summary: no repeated keys or IDs" r(N_dupkey) == 0 & r(N_dupid) == 0
ck "summary: interview length from start/end times" r(dur_median) == 35 & r(N_short) == 0
ck "summary: submissions per day" rowsof(r(by_day)) == 5 & r(by_day)[5, 1] == 1
ck "summary: enumerators" r(N_enum) == 4 & rowsof(r(by_enum)) == 4
ck "summary: kinds of variables" r(k_date) >= 3 & r(k_num) >= 2 & r(k_str) >= 5
ck "summary: download size" r(bytes) > 0 & r(seconds) < .
notes _count n : _dta
ck "notes: the download is recorded" `n' >= 1
ctoapi data household, clear short(40) nosummary
ck "summary: short interviews counted" r(N_short) == 3

* ---------------------------------------------------------------- linked repeat frames
ctoapi data household, clear format(longcsv) allrepeats link replace
ck "link: members linked to the main frame" "`r(links)'" == "rep_members:`c(frame)'" & r(N_orphans) == 0
frame rep_members: capture confirm variable _parent _level
local rc = _rc
ck "link: _parent and _level in the child frame" `rc' == 0
capture confirm variable _count_members
local rc = _rc
ck "link: child counts in the parent" `rc' == 0
quietly summarize _count_members
ck "link: 5 member rows counted" r(sum) == 5
frame rep_members: frget SubmissionDate, from(_parent)
frame rep_members: quietly count if missing(SubmissionDate)
ck "link: frget brings parent variables in" r(N) == 0

* ---------------------------------------------------------------- one dataset for each level (bylevel)
foreach fr in rep_members rep_plots rep_assets {
    capture frame drop `fr'
}
ctoapi data household, clear bylevel
local lv `"`r(levels)'"'
ck "bylevel: the submissions and each repeat group" "`lv'" == "`c(frame)' rep_members" & r(n_levels) == 2
frame rep_members: capture confirm variable submission_key members_no hhid age
ck "bylevel: a repeat-group row has its submission, its number and the submission's variables" _rc == 0
frame rep_members: capture isid submission_key members_no
ck "bylevel: submission_key and members_no identify a row" _rc == 0
frame rep_members: quietly count if missing(hhid) | missing(members_no) | substr(KEY, 1, strlen(submission_key)) != submission_key
ck "bylevel: every row has its household's ID" r(N) == 0
frame rep_members: local l : variable label members_no
ck "bylevel: the row number is labelled" `"`l'"' == "Row number in repeat group members"
quietly summarize _count_members
ck "bylevel: the submissions count their rows" r(sum) == 5
frame drop rep_members
ctoapi data household, clear bylevel carry(hhid visit_date) nosummary
frame rep_members: capture confirm variable hhid visit_date
local rc1 = _rc
frame rep_members: capture confirm variable age
ck "bylevel carry(): only the variables named come down" `rc1' == 0 & _rc != 0
frame drop rep_members
* a repeat group inside a repeat group, and one beside them (the practice form fieldwork)
ctoapi data fieldwork, clear bylevel nosummary
ck "bylevel, nested: four levels" r(n_levels) == 4 & "`r(levels)'" == "`c(frame)' rep_members rep_assets rep_plots"
frame rep_plots: capture isid submission_key members_no plots_no
ck "bylevel, nested: submission, member number and plot number identify a plot" _rc == 0
frame rep_plots: local np = _N
frame rep_plots: quietly count if members_no != 2 | !inlist(plots_no, 1, 2) | member_name != "Member 2" | missing(deviceid)
ck "bylevel, nested: a plot carries its member's and its submission's variables" r(N) == 0 & `np' == 10
frame rep_assets: capture confirm variable assets_no deviceid
local rc1 = _rc
frame rep_assets: capture confirm variable members_no
ck "bylevel: a repeat group beside the others stays on its own" `rc1' == 0 & _rc != 0
frame rep_assets: ck "bylevel: submissions with no rows in a repeat group are simply absent from it" _N == 2
quietly summarize _count_plots
local sp = r(sum)
quietly summarize _count_assets
ck "bylevel, nested: the submissions count every level" `sp' == 10 & r(sum) == 2
quietly count if _count_assets == 0
ck "bylevel: a submission with none has a count of 0" r(N) == 3
foreach fr in rep_members rep_plots rep_assets {
    capture frame drop `fr'
}
ctoapi data fieldwork, clear bylevel nosummary export(dta) exportdir(`"`tmp'/bylevel"')
local nx : word count `r(exported)'
local fp
foreach f in `r(exported)' {
    if strpos(`"`f'"', "rep_plots") > 0 local fp `"`f'"'
}
ck "bylevel with export(dta): one file for each level" `nx' == 4
preserve
capture noisily use `"`fp'"', clear
capture confirm variable submission_key members_no plots_no member_name
ck "bylevel with export(dta): the saved plot file has the IDs and the member's variables" _rc == 0 & _N == 10
restore
foreach fr in rep_members rep_plots rep_assets {
    capture frame drop `fr'
}
capture noisily ctoapi data household, clear bylevel format(widecsv)
ck "bylevel reads the long format only" _rc == 198
capture noisily ctoapi data household, clear carry(hhid)
ck "carry() goes with bylevel" _rc == 198

* ---------------------------------------------------------------- dropempty
* (the rejected submission of the practice form has one column with nothing in it)
ctoapi data household, clear format(submissions) review(rejected) nosummary
local k0 = c(k)
ctoapi data household, clear format(submissions) review(rejected) nosummary dropempty
local kd = r(k_dropped)
local dl `"`r(dropped)'"'
local allfull 1
foreach v of varlist _all {
    quietly count if !missing(`v')
    if r(N) == 0 local allfull 0
}
ck "dropempty: no entirely empty column is left, and r(dropped) lists what went" `allfull' == 1 & `kd' >= 1 & `kd' == `: word count `dl'' & c(k) == `k0' - `kd'
capture confirm variable KEY
ck "dropempty: KEY stays" _rc == 0
di as txt "(dropempty on the practice data dropped `kd' column(s): `dl')"

* ---------------------------------------------------------------- export()
ctoapi data household, clear export(csv json xlsx dta) exportdir(`"`tmp'/exports"') nosummary
local nx : word count `r(exported)'
ck "export: four files" `nx' == 4
local allthere 1
foreach f in `r(exported)' {
    capture confirm file `"`f'"'
    if _rc local allthere 0
}
ck "export: files exist" `allthere' == 1

ctoapi data household, clear format(longcsv) allrepeats replace xlsform(`"`hf'"') export(dta) exportdir(`"`tmp'/exports2"') nosummary
local nx : word count `r(exported)'
ck "export(dta): main data and each repeat frame" `nx' == 2
local f2 : word 2 of `r(exported)'
preserve
use `"`f2'"', clear
local l : variable label member_name
ck "export(dta): repeat frame saved with the form's labels" `"`l'"' == "Member name"
restore

* ---------------------------------------------------------------- sync with the form and the summary
capture erase `"`tmp'/hh_sync3.dta"'
ctoapi sync household using `"`tmp'/hh_sync3"', clear xlsform(`"`hf'"') export(xlsx) exportdir(`"`tmp'/exports"')
ck "sync + xlsform + export" r(N) == 3 & r(N_new) == 3 & `: word count `r(exported)'' == 1
local l : variable label age
ck "sync: labels from the form kept in the file" `"`l'"' == "Age of respondent"
ctoapi sync household using `"`tmp'/hh_sync3"', clear
ck "sync: summary counts refreshed copies" r(N_new) == 0 & r(N_refreshed) == 1
local l : variable label age
ck "sync: the form remembered from the first run labels the file again" `"`l'"' == "Age of respondent"
local ff : char _dta[ctoapi_form_file]
ck "sync: the file records its form file" strpos(`"`ff'"', "household_form.xlsx") > 0

* csv from the saved copy, with SurveyCTO's own column names in the first line
capture erase `"`tmp'/hh_sync_o.dta"'
ctoapi sync household using `"`tmp'/hh_sync_o"', clear nosummary export(csv) exportdir(`"`tmp'/exports_o"') orignames
local of : word 1 of `r(exported)'
tempname oh
file open `oh' using `"`of'"', read text
file read `oh' oline
file read `oh' oline2
file close `oh'
ck "sync export(csv) orignames: the first line has SurveyCTO's column names" strpos(`"`oline'"', "gps-Latitude") > 0 & strpos(`"`oline'"', "gps_Latitude") == 0 & strpos(`"`oline'"', "hhid") > 0
ck "sync export(csv) orignames: the data follow on the next line" strlen(`"`macval(oline2)'"') > 0
* an answer typed on several lines must stay one row of the csv (read the file back and count)
local nsub = _N
quietly count if strpos(notes, char(10)) > 0
local nmem = r(N)
capture frame drop _csvback
frame create _csvback
frame _csvback {
    capture noisily import delimited using `"`of'"', clear varnames(1) bindquote(strict) stringcols(_all) encoding("utf-8")
    local nback = _N
    capture quietly count if strpos(notes, char(10)) > 0
    local nbr = cond(_rc, -1, r(N))
}
frame drop _csvback
ck "the practice data has an answer typed on several lines" `nmem' >= 1
ck "sync export(csv) orignames: read back, one row for each submission, line breaks kept" `nback' == `nsub' & `nbr' == `nmem'
ctoapi sync household using `"`tmp'/hh_sync_o"', clear nosummary export(csv) exportdir(`"`tmp'/exports_o2"')
local of : word 1 of `r(exported)'
file open `oh' using `"`of'"', read text
file read `oh' oline
file close `oh'
ck "sync export(csv) without orignames: Stata's names, as before" strpos(`"`oline'"', "gps_latitude") > 0 | strpos(`"`oline'"', "gps_Latitude") > 0
local nsub = _N
quietly count if strpos(notes, char(10)) > 0
local nmem = r(N)
capture frame drop _csvback
frame create _csvback
frame _csvback {
    capture noisily import delimited using `"`of'"', clear varnames(1) bindquote(strict) stringcols(_all) encoding("utf-8")
    local nback = _N
    capture quietly count if strpos(notes, char(10)) > 0
    local nbr = cond(_rc, -1, r(N))
}
frame drop _csvback
ck "sync export(csv): read back, one row for each submission, line breaks kept" `nback' == `nsub' & `nbr' == `nmem'

* ---------------------------------------------------------------- the teaching form "village"
* one small survey made for the guides: 6 households, 11 members, 8 plots (inside members), 6 assets
foreach fr in rep_members rep_plots rep_assets {
    capture frame drop `fr'
}
ctoapi data village, clear nosummary xlsform(server)
ck "village, wide: 6 households, every column matched to the questionnaire" _N == 6 & r(n_unmatched) == 0
capture confirm numeric variable member_age_1 member_age_3 plot_size_2_2 asset_count_2
ck "village, wide: members, plots and assets as numbered columns" _rc == 0
* (kept in wl1 and wl2, names nothing below uses, for the comparison with the labelling do-file)
local wl1 : variable label member_age_2
local wl2 : variable label plot_size_2_1
ck "village, wide: repeat copies are labelled with their numbers" `"`wl1'"' == "Age in years [2]" & `"`wl2'"' == "Plot size (acres) [2,1]"
local v1 : value label region
local v2 : value label member_sex_1
local v3 : value label plot_crop_2_1
ck "village, wide: answers read as words (value labels)" "`v1'" == "region" & "`v2'" == "sex" & "`v3'" == "crop"
ctoapi data village, clear bylevel xlsform(server) nosummary
ck "village, bylevel: four levels" r(n_levels) == 4 & "`r(levels)'" == "`c(frame)' rep_members rep_assets rep_plots"
frame rep_members: local nm = _N
frame rep_plots: local np = _N
frame rep_assets: local na = _N
ck "village, bylevel: 11 members, 8 plots, 6 assets" `nm' == 11 & `np' == 8 & `na' == 6
frame rep_members: quietly summarize member_age
ck "village, bylevel: the average member age is over the 11 members" r(N) == 11 & abs(r(mean) - 382/11) < 1e-8
frame rep_plots: quietly count if member_name == "Amina" & hhid == 101 & region == 1 & members_no == 2 & inlist(plots_no, 1, 2)
local a1 = r(N)
frame rep_plots: quietly count if member_name == "Ruth" & hhid == 103 & region == 2 & members_no == 2 & plots_no == 2 & abs(plot_size - 0.6) < 1e-8
ck "village, bylevel: a plot carries its member and its household" `a1' == 2 & r(N) == 1
frame rep_members: local l1 : variable label member_age
frame rep_plots: local v1 : value label plot_crop
ck "village, bylevel: labels and value labels in the level datasets" `"`l1'"' == "Age in years" & "`v1'" == "crop"
quietly count if (hhid == 101 & _count_members == 3 & _count_plots == 2 & _count_assets == 2) | (hhid == 104 & _count_members == 1 & _count_plots == 0 & _count_assets == 2)
ck "village, bylevel: each household counts its members, plots and assets" r(N) == 2
frame rep_members: quietly count if member_name == "Bilal" & missing(has_plots) & _count_plots == 0
ck "village, bylevel: a child is not asked about plots and has none" r(N) == 1
foreach fr in rep_members rep_plots rep_assets {
    capture frame drop `fr'
}
* the labelling do-file must write the same labels as xlsform() does, also for a repeat inside a repeat
capture noisily ctoapi form village, dofile(`"`tmp'/village_labels.do"')
quietly ctoapi data village, clear nosummary
capture quietly do `"`tmp'/village_labels.do"'
local drc = _rc
local d1 : variable label member_age_2
local d2 : variable label plot_size_2_1
local dv : value label plot_crop_2_1
di as txt "(labelling do-file: return code `drc'; " as res `"`d1'"' as txt " | " as res `"`d2'"' as txt "; xlsform(): " as res `"`wl1'"' as txt " | " as res `"`wl2'"' as txt ")"
ck "village: the labelling do-file gives the same labels as xlsform()" `drc' == 0 & `"`d1'"' == `"`wl1'"' & `"`d2'"' == `"`wl2'"' & "`dv'" == "crop"
capture noisily ctoapi form village, review saving(`"`tmp'/village_docs"')
ck "village: the review document is written (3 repeat groups)" _rc == 0 & r(n_repeats) == 3

* ---------------------------------------------------------------- variable names
* the test server's form "longnames" has columns Stata cannot use as they are
ctoapi request POST /mock/reset, noshow
local lf `"`adodir'/../test/longnames_form.xlsx"'
ctoapi data longnames, clear nosummary
ck "names: r(renamed) and r(k_renamed)" strpos(`"`r(renamed)'"', "q.1=q_1_x2") > 0 & r(k_renamed) >= 10
foreach v in q_1 q_1_x2 section_a_q1 v2023_income str10_ Age age relationship_to_household_hea_1 ///
    relationship_to_household_hea_10 plot_area_measured_in_acre_1_2 plot_area_measured_in_acre_10_12 ///
    crops_grown_on_this_plot_last_1 crops_grown_on_this_plot_last_12 location_of_the_househ_Latitude ///
    what_is_the_main_source_of_drink what_is_the_main_source_of_dr_x2 total_monthly_household_expendit {
    capture confirm variable `v', exact
    if _rc di as err "  missing: `v'"
    ck "names: `v'" _rc == 0
}
local c : char what_is_the_main_source_of_dr_x2[ctoapi_column]
ck "names: renamed variable keeps its SurveyCTO column" `"`c'"' == "what_is_the_main_source_of_drinking_water_other"
* Unicode letters are kept (a with circumflex): compared by code points, so the do-file holds only ASCII
local uni 0
local hindi 0
local ete 0
foreach v of varlist _all {
    if ustrtohex("`v'") == "\u00e2\u0067\u0065" local uni 1
    if ustrtohex("`v'") == "\u0928\u093e\u092e" local hindi 1
    if ustrtohex("`v'") == "\u00e9\u0074\u0065" local ete 1
}
ck "names: Unicode letters kept" `uni' == 1
ck "names: Hindi vowel sign kept" `hindi' == 1
ck "names: accent typed as a separate mark joined to its letter" `ete' == 1
* reshape works on a shortened repeat family
preserve
keep KEY relationship_to_household_hea_*
capture noisily reshape long relationship_to_household_hea_, i(KEY) j(member)
ck "names: reshape long on a shortened family" _rc == 0 & _N == 12
restore

* the form decides families and gives stata_name
ctoapi form using `"`lf'"', frame(cb) replace nosummary
ck "names: codebook counts renamed fields" r(n_renamed) >= 7
frame cb: quietly levelsof stata_name if variable == "relationship_to_household_head_member", local(sn) clean
ck "names: codebook shows the repeat pattern" "`sn'" == "relationship_to_household_hea_#"
frame cb: quietly levelsof stata_name if variable == "what_is_the_main_source_of_drinking_water", local(sn) clean
ck "names: codebook shows stata_name" "`sn'" == "water_source"
ctoapi data longnames, clear xlsform(`"`lf'"') nosummary
capture confirm variable water_source, exact
ck "names: stata_name from the form" _rc == 0
local l : variable label water_source
ck "names: renamed variable labelled from the form" `"`l'"' == "Main source of drinking water"
local l : variable label relationship_to_household_hea_10
ck "names: repeat copy labelled from the form" `"`l'"' == "Relationship to the household head [10]"

* sync keeps names when a later batch no longer has a column
capture erase `"`tmp'/ln_sync.dta"'
ctoapi sync longnames using `"`tmp'/ln_sync"', clear nosummary
ctoapi request POST /mock/addsub, query("n=2") noshow
ctoapi sync longnames using `"`tmp'/ln_sync"', clear nosummary
ck "names: sync added the new submissions" r(N) == 6 & r(N_new) == 2
quietly count if !missing(what_is_the_main_source_of_dr_x2)
ck "names: sync appended the column to the same variable" r(N) == 6
quietly count if !missing(what_is_the_main_source_of_drink)
ck "names: the dropped column's variable is untouched" r(N) == 3
ctoapi request POST /mock/reset, noshow

* ---------------------------------------------------------------- practice server: built-in questionnaire
* no form file has been given to the practice server yet: household must work on its own
ctoapi data household, clear xlsform(server) nosummary
local l : variable label age
ck "practice server: xlsform(server) works for household with no setup" `"`l'"' == "Age of respondent"
ctoapi data fieldwork, clear nosummary
ctoapi paradata text_audit, form(fieldwork) frame(pdx) replace enumerator(deviceid) xlsform(server)
di as txt "(with the fieldwork questionnaire: " r(N_counted) " of " r(N) " visits counted, " r(N_rushed) " rushed)"
ck "practice server: paradata with xlsform(server) leaves the note out of the count" r(N) == 30 & r(N_counted) < 30
capture frame drop pdx

* ---------------------------------------------------------------- form definitions from the server (probe)
ctoapi request POST /mock/formfile, query(`"path=`hf'"') noshow
_ctoapi_jcall formprobe "form=household"
ck "probe: OpenRosa form list and XML" "`r(probe_formlist)'" == "ok" & "`r(probe_xml)'" == "ok"
ck "probe: console login, file list and .xlsx" "`r(probe_login)'" == "ok" & "`r(probe_files)'" == "ok" & "`r(probe_xlsx)'" == "ok"

* ---------------------------------------------------------------- form definitions from the server: codebook
ctoapi form household, clear nosummary
ck "form ID: codebook from the server" r(N) == 26 & "`r(server_version)'" == "2611281" & "`r(route)'" == "api"
ck "form ID: versions on the server" "`r(versions)'" == "2611281 2611270"
local ff : char _dta[ctoapi_form_file]
ck "form ID: the codebook records that it came from the server" "`ff'" == "server"
ctoapi form household, clear nosummary version(2611270) saveform(`"`tmp'/hh_form_old.xlsx"') replace
ck "form ID: an earlier version" "`r(server_version)'" == "2611270"
capture confirm file `"`tmp'/hh_form_old.xlsx"'
ck "form ID: saveform() keeps a copy" _rc == 0
capture noisily ctoapi form household, clear version(1)
ck "form ID: unknown version refused" _rc == 198
ctoapi data household, clear xlsform(server) nosummary
local l : variable label age
ck "xlsform(server): labels from the server's form" `"`l'"' == "Age of respondent" & "`r(form_route)'" == "api"
local ff : char _dta[ctoapi_form_file]
ck "xlsform(server): the file records the server" "`ff'" == "server"
capture erase `"`tmp'/hh_sync4.dta"'
ctoapi sync household using `"`tmp'/hh_sync4"', clear xlsform(server) nosummary
ctoapi sync household using `"`tmp'/hh_sync4"', clear nosummary
local l : variable label age
ck "sync: the server's form applied again on later runs" `"`l'"' == "Age of respondent"
* a printable copy of the questionnaire and a mail-merge template (from the server's website, not the published API)
ctoapi form household, printable saving(`"`tmp'/print"')
local pf `"`r(file)'"'
local pn = r(nfiles)
local pr `"`r(route)'"'
capture confirm file `"`pf'"'
ck "printable copy: the page is saved" _rc == 0 & `pn' == 2 & "`pr'" == "api" & strpos(`"`pf'"', "household_printable.html") > 0
capture confirm file `"`tmp'/print/images/hhlist.csv"'
ck "printable copy: the form's attached file comes with it" _rc == 0
capture noisily ctoapi form household, printable saving(`"`tmp'/print"')
ck "printable copy: nothing is overwritten without replace" _rc == 602
outck "printable copy with rules: the message says so" "with skip rules and answer checks" : ctoapi form household, printable rules saving(`"`tmp'/print"') replace
ctoapi form household, mailmerge saving(`"`tmp'/print"')
local mf `"`r(file)'"'
capture confirm file `"`mf'"'
ck "mail-merge template: a Word file is saved" _rc == 0 & strpos(`"`mf'"', "household_template.docx") > 0
outck "rules without printable: the message names printable" "rules goes with printable:" : ctoapi form household, rules
ck "rules goes with printable" $ct_orc == 198
outck "groupnames without mailmerge: the message names mailmerge" "groupnames goes with mailmerge:" : ctoapi form household, groupnames
capture noisily ctoapi form using `"`hf'"', printable
ck "printable needs a form ID, not a file" _rc == 198
capture noisily ctoapi form household, printable mailmerge
ck "printable and mailmerge: one at a time" _rc == 198
* a form with no attached files: the server sends the page alone, not a zip (seen on a real server)
capture noisily ctoapi form longnames, printable saving(`"`tmp'/print_page"')
local p1rc = _rc
local p1n = r(nfiles)
capture confirm file `"`tmp'/print_page/longnames_printable.html"'
ck "printable copy of a form with no attached files: one page, saved as it came" `p1rc' == 0 & _rc == 0 & `p1n' == 1

* ---------------------------------------------------------------- 1.5.0: more files about a form
* SurveyCTO's own import do-file
ctoapi form household, dotemplate saving(`"`tmp'/formfiles"')
local tf `"`r(file)'"'
local tn = r(nfiles)
capture confirm file `"`tf'"'
ck "import do-file: saved as it came" _rc == 0 & `tn' == 1 & strpos(`"`tf'"', "import_household.do") > 0
capture noisily ctoapi form household, dotemplate saving(`"`tmp'/formfiles"')
ck "import do-file: nothing is overwritten without replace" _rc == 602
outck "import do-file in a language: the message names the language" "with labels in French" : ctoapi form household, dotemplate language(french) saving(`"`tmp'/formfiles"') replace
* a language is checked against the server's own list
outck "language(): one the form does not have is refused, with the list" "languages there: English, French" : ctoapi form household, printable language(Klingon) saving(`"`tmp'/formfiles"')
ck "... and the return code is 198" $ct_orc == 198
outck "language(): a form with no named languages says so" "has no named languages" : ctoapi form longnames, printable language(English) saving(`"`tmp'/formfiles"')
ctoapi form household, printable language(French) saving(`"`tmp'/print_fr"')
ck "printable copy in a language" "`r(language)'" == "French" & r(nfiles) == 2
* mail-merge template: field names, question texts, or both
ctoapi form household, mailmerge fields(names) saving(`"`tmp'/mm_names"')
local mf `"`r(file)'"'
capture confirm file `"`mf'"'
ck "mail-merge template with field names only" _rc == 0
outck "mail-merge template with question texts only: the message says so" "shown by question text" : ctoapi form household, mailmerge fields(labels) saving(`"`tmp'/mm_labels"')
capture noisily ctoapi form household, mailmerge fields(some)
ck "fields() takes names, labels or both" _rc == 198
outck "fields() without mailmerge: the message names mailmerge" "fields() goes with mailmerge" : ctoapi form household, fields(names)
* the files attached to a form
ctoapi form household, attached saving(`"`tmp'/attached"')
local ad = r(downloaded)
local as = r(skipped)
capture confirm file `"`tmp'/attached/hhlist.csv"'
ck "attached files: downloaded into the folder" _rc == 0 & `ad' == 1 & `as' == 0
ctoapi form household, attached saving(`"`tmp'/attached"')
ck "attached files: a file already there is left alone" r(downloaded) == 0 & r(skipped) == 1 & r(nfiles) == 1
ctoapi form household, attached saving(`"`tmp'/attached"') replace
ck "attached files: replace downloads it again" r(downloaded) == 1
ctoapi form secure_form, attached files(villages.csv) saving(`"`tmp'/attached2"')
local ad = r(downloaded)
local al `"`r(attached)'"'
capture confirm file `"`tmp'/attached2/hhlist.csv"'
ck "attached files: files() takes only the file named" `ad' == 1 & _rc != 0 & `"`al'"' == "hhlist.csv|villages.csv"
capture noisily ctoapi form household, attached files(nosuch.csv) saving(`"`tmp'/attached"')
ck "attached files: a name the form does not have is refused" _rc == 601
outck "attached files: a form with none says so" "has no attached files" : ctoapi form longnames, attached saving(`"`tmp'/attached3"')
ck "... and that is not an error" $ct_orc == 0
capture noisily ctoapi form using `"`hf'"', attached
ck "attached needs a form ID, not a file" _rc == 198
capture noisily ctoapi form household, attached review
ck "one kind of file at a time" _rc == 198

* a Word file for reviewing the questionnaire, written by ctoapi itself
ctoapi form household, review saving(`"`tmp'/review"')
local rf `"`r(file)'"'
local rn = r(n_rows)
local rr `"`r(route)'"'
capture confirm file `"`rf'"'
ck "review document: from the form on the server" _rc == 0 & strpos(`"`rf'"', "household_review.docx") > 0 & `rn' >= 15 & "`rr'" == "api"
capture noisily ctoapi form using `"`hf'"', review saving(`"`tmp'/review"')
ck "review document: nothing is overwritten without replace" _rc == 602
outck "review document: from a file, in French, with the automatic fields" "calculations and automatic fields are shown too" : ctoapi form using `"`hf'"', review all language(French) saving(`"`tmp'/review"') replace
ctoapi form using `"`hf'"', review language(french) saving(`"`tmp'/review_fr"')
ck "review document: the language is found whatever the capital letters" "`r(language)'" == "French" & r(n_repeats) == 2
outck "review document: a language the form does not have" "its languages: English, French" : ctoapi form using `"`hf'"', review language(Klingon) saving(`"`tmp'/review_x"')
ck "... is refused (198)" $ct_orc == 198
capture noisily ctoapi form household, all
ck "all goes with review" _rc == 198
capture noisily ctoapi form household, review clear
ck "review does not load a codebook, so clear is refused" _rc == 198

* a do-file that labels data which did not come through ctoapi
ctoapi form using `"`hf'"', dofile(`"`tmp'/labels.do"')
local df `"`r(file)'"'
local dn = r(n_fields)
capture confirm file `"`df'"'
ck "labelling do-file: written" _rc == 0 & `dn' >= 15 & r(n_valuelabels) >= 2
capture noisily ctoapi form using `"`hf'"', dofile(`"`tmp'/labels.do"')
ck "labelling do-file: nothing is overwritten without replace" _rc == 602
* run it on data that has SurveyCTO's names and no labels from the form
ctoapi data household, clear nosummary
local l0 : variable label age
capture noisily do `"`tmp'/labels.do"'
local drc = _rc
local l1 : variable label age
ck "labelling do-file: runs, and labels a question" `drc' == 0 & `"`l0'"' != "Age of respondent" & `"`l1'"' == "Age of respondent"
local vl : value label main_crop
local t2 : label (main_crop) 2
ck "labelling do-file: answer labels on a numbered-choice question" "`vl'" == "crop" & "`t2'" == "Rice"
local l : variable label member_name_2
ck "labelling do-file: a repeat copy gets its number" `"`l'"' == "Member name [2]"
local l : variable label gps_Latitude
ck "labelling do-file: the parts of a location" `"`l'"' == "Location (latitude)"
local l : variable label SubmissionDate
ck "labelling do-file: SurveyCTO's own columns" `"`l'"' == "Date and time the submission reached the server"
capture program list _ctoapi_lab
ck "labelling do-file: its helper program is removed afterwards" _rc != 0
ctoapi form household, dofile(`"`tmp'/labels_fr"') language(French)
local df `"`r(file)'"'
capture confirm file `"`tmp'/labels_fr.do"'
ck "labelling do-file: from the server, in French, .do added to the name" _rc == 0 & "`r(language)'" == "French" & "`r(route)'" == "api"

* a server that wants the web-console login for form files
ctoapi request POST /mock/consoleonly, query("on=1") noshow
ctoapi form secure_form, clear nosummary
ck "form ID: console login when the API login is refused" "`r(route)'" == "console" & r(N) == 26
ctoapi form household, printable saving(`"`tmp'/print2"')
ck "printable copy: website login and its security token when the API login is refused" "`r(route)'" == "console"
ctoapi form household, dotemplate saving(`"`tmp'/formfiles2"')
ck "import do-file: through the website login too" "`r(route)'" == "console"
ctoapi form household, attached saving(`"`tmp'/attached4"')
ck "attached files: through the website login too" r(downloaded) == 1 & "`r(route)'" == "console"
ctoapi request POST /mock/consoleonly, query("on=0") noshow

* ---------------------------------------------------------------- data security
ctoapi connect, server(`srv') username(tester) password(secret) ratelimit(1000) verbose
ck "security: the local test server is reported as not encrypted" "`r(tls)'" == "none"
ck "security: connect checks for unfinished downloads" r(cleaned) < .
ck "security: TLS 1.3 and 1.2 allowed, nothing older" "`r(tls_allowed)'" == "TLSv1.3 TLSv1.2"
ctoapi request GET /api/v2/mock-redirect/home, noshow
ck "security: a redirect within the server is followed" r(http) == 200
capture noisily ctoapi request GET /api/v2/mock-redirect/away, noshow
local rc = _rc
ck "security: a redirect to another address is refused" `rc' == 672
capture noisily ctoapi request GET /api/v2/mock-redirect/loop, noshow
local rc = _rc
ck "security: endless redirects are stopped" `rc' == 672
* the server's form download link points to another address: nothing is downloaded
ctoapi request POST /mock/awaylink, query("on=1") noshow
ctoapi disconnect
ctoapi connect, server(`srv') username(tester) password(secret) ratelimit(1000)
capture noisily ctoapi form household, clear nosummary version(2611281)
local rc = _rc
ck "security: a download link on another server is refused" `rc' == 672
ctoapi request POST /mock/awaylink, query("on=0") noshow
ctoapi disconnect
ctoapi connect, server(`srv') username(tester) password(secret) ratelimit(1000)
* folders synced to cloud services get a note (the files are still written)
local od `"`tmp'/OneDrive - Test"'
capture mkdir `"`od'"'
ctoapi data household, clear export(csv) exportdir(`"`od'/exports"') nosummary
local f1 : word 1 of `r(exported)'
local syn `"`r(synced)'"'
capture confirm file `"`f1'"'
local rc = _rc
ck "security: export into a OneDrive folder is noted and still written" "`syn'" == "OneDrive" & `rc' == 0
capture erase `"`od'/hh_sync5.dta"'
ctoapi sync household using `"`od'/hh_sync5"', clear nosummary
ck "security: sync into a OneDrive folder is noted" "`r(synced)'" == "OneDrive"
ctoapi attachments photo, form(household) saving(`"`od'/media"')
ck "security: attachments into a OneDrive folder are noted" "`r(synced)'" == "OneDrive"
ctoapi data household, clear export(csv) exportdir(`"`tmp'/exports3"') nosummary
ck "security: no note for a plain folder" "`r(synced)'" == ""
ctoapi version
ck "security: version gives the jar's SHA-256 fingerprint" strlen("`r(sha256)'") == 64 & "`r(java)'" != ""
ck "security: the jar agrees with the fingerprint list that comes with the package" "`r(sha256_listed)'" == "match"

* ---------------------------------------------------------------- attachments by kind of file
ctoapi data household, clear
ctoapi attachments photo, form(household) saving(`"`tmp'/media4"')
ck "attachments: by_type matrix" rowsof(r(by_type)) == 1 & r(by_type)[1, 1] == 3

* ---------------------------------------------------------------- local times
* the test form "fieldwork": 5 submissions, 4 on 29 Nov 2026 02:5x UTC (21:5x the evening before
* in Washington) and 1 on 1 Jul 2026 (summer: Washington is UTC-4 then)
ctoapi data fieldwork, clear timezone(America/New_York)
ck "timezone(): a local copy of SubmissionDate, UTC kept" SubmissionDate_local[1] == SubmissionDate[1] - 5 * 3600000
ck "timezone(): daylight saving followed (summer)" SubmissionDate_local[5] == SubmissionDate[5] - 4 * 3600000
ck "timezone(): time-only answer on the local clock" visit_time_local[1] == "21:48:22" & visit_time[1] == "2:48:22 AM"
local tzv "`r(tzvars)'"
ck "timezone(): r(tzvars) lists the new variables" strpos("`tzv'", "starttime_local") > 0 & strpos("`tzv'", "visit_time_local") > 0
ck "timezone(): the summary says the times are local" strpos("`r(period)'", "local") > 0
local l : variable label SubmissionDate_local
ck "timezone(): the label names the zone" strpos(`"`l'"', "America/New_York") > 0
ctoapi data fieldwork, clear timezone(starttime_local_text) nosummary
ck "timezone(variable): the device's own clock gives each submission's zone" tz_offset[1] == -5 & tz_offset[5] == -4
ck "timezone(variable): rounded to a quarter-hour (2 seconds between the two clocks dropped)" starttime_local[1] == starttime[1] - 5 * 3600000
capture noisily ctoapi data fieldwork, clear timezone(Mars/Olympus) nosummary
ck "timezone(): an unknown zone is refused" _rc == 198
ctoapi data fieldwork, clear nosummary
ctoapi rezone SubmissionDate, to(Asia/Kolkata)
ck "rezone: another zone, a half-hour offset" SubmissionDate_local[1] == SubmissionDate[1] + 330 * 60000
capture noisily ctoapi rezone SubmissionDate, to(+3)
ck "rezone: refuses to overwrite without replace" _rc == 110
ctoapi rezone SubmissionDate, to(UTC) from(America/New_York)
ck "rezone: from a computer's clock to UTC (console exports)" SubmissionDate_utc[1] == SubmissionDate[1] + 5 * 3600000
capture erase `"`tmp'/fw_sync.dta"'
quietly ctoapi sync fieldwork using `"`tmp'/fw_sync"', clear timezone(America/New_York)
quietly ctoapi sync fieldwork using `"`tmp'/fw_sync"', clear
capture confirm variable SubmissionDate_local
ck "sync: the time zone is remembered on later runs" _rc == 0

* ---------------------------------------------------------------- paradata and comments
ctoapi data fieldwork, clear nosummary
ctoapi paradata text_audit, form(fieldwork) frame(pd) replace enumerator(deviceid)
ck "paradata: one row per question visit (5 text audits, 6 rows each)" r(N) == 30 & r(files) == 5
ck "paradata: rushed visits counted (under 2 seconds)" r(N_rushed) == 15 & r(N_counted) == 30
ck "paradata: the data in memory is untouched" _N == 5 & c(k) > 10
frame pd {
    ck "paradata: question and repeat number from the path" field[3] == "member_name" & repeat[3] == "1" & fieldpath[3] == "members[1]/member_name"
    ck "paradata: seconds on screen as numbers" seconds[1] == 8 & first_appeared[2] == 9
    ck "paradata: the enumerator is carried over" enumerator[1] == "collect:dev1"
}
frame drop pd
ctoapi paradata text_audit, form(fieldwork) saving(`"`tmp'/paradata.dta"') replace nosummary
capture confirm file `"`tmp'/paradata.dta"'
ck "paradata: saving() writes a file and leaves the data alone" _rc == 0 & _N == 5
capture noisily ctoapi paradata text_audit, form(fieldwork)
ck "paradata: says where the result should go" _rc == 198
ctoapi comments field_comments, form(fieldwork) frame(cm) replace
ck "comments: one row per comment (2 files, 2 comments each)" r(N) == 4
frame cm: ck "comments: quotes and commas kept" comment[1] == `"Unsure, said "about 40""' & field[1] == "age"
frame drop cm

* ---------------------------------------------------------------- sensors
* the fieldwork form's sensor files are SurveyCTO's own test files (scto package, data_1)
local sd `"`adodir'/../test/scto_sensors"'
ctoapi request POST /mock/mediadir, query(`"path=`sd'/data_1/media"') noshow
ctoapi data fieldwork, clear nosummary
ctoapi sensors stream_light stream_mov stream_sound, form(fieldwork) quiet still moving
ck "sensors: statistics added to the data in memory" r(N) == 5 & _N == 5
capture confirm variable sound_mean sound_quiet movement_still movement_moving light_median
ck "sensors: plain variable names" _rc == 0
ck "sensors: equal SurveyCTO's own figures from the phone" "`r(compare)'" == "sound_quiet:5/5 movement_still:5/5 movement_moving:5/5"
capture noisily ctoapi sensors stream_sound, form(fieldwork) quiet
ck "sensors: refuses to overwrite without replace" _rc == 110
ctoapi sensors using `"`sd'/data_2/media"', frame(sens) replace sensors(SP)
frame sens: capture confirm variable pitch_mean_p1 pitch_mean_p10
ck "sensors from a folder: two period lengths get _p1 and _p10" _rc == 0
frame drop sens
ctoapi sensors using `"`sd'/data_1/media"', frame(sens) replace ranges("LL lit[100 1000) SL loud(60 ?]") detail(sdet)
frame sens: capture confirm variable lit loud
ck "sensors: ranges() for two sensors" _rc == 0
frame sdet: ck "sensors detail(): one row per period" _N > 100
frame drop sens
frame drop sdet

* ---------------------------------------------------------------- every file and folder option, typed with ~ and \
* (A 37th, save() of ctoapi login, needs its window: see ctoapi_login_test.do.)
* Each of the 36 options that take a file or a folder is given the test folder written from the
* home folder (~) with backslashes, e.g. ~\AppData\Local\Temp\ctoapi_test_1\key.pem, and must reach
* the same file as the forward-slash path used everywhere else in this do-file.
local P `"`bs'"'
if `inhome' local P = "~" + subinstr(`"`rel'"', "/", "\", .)
di as txt "paths in this section start with " as res `"`P'"'
capture program drop pck
program define pck
    * pck "command option" expression  -- one check per path option
    gettoken label 0 : 0
    ck "path typed with ~ and \: `label'" `0'
end
quietly copy `"`hf'"' `"`tmp'/hf.xlsx"', replace
quietly file open `fh' using `"`tmp'/p_body.json"', write text replace
file write `fh' `"{"title":"Paths"}"' _n
file close `fh'
quietly file open `fh' using `"`tmp'/p_ds.csv"', write text replace
file write `fh' "hhid,region" _n "A1,North" _n
file close `fh'

* connect
capture noisily ctoapi connect, credentials(`"`P'\cred.txt"') ratelimit(1000)
pck "connect credentials()" _rc == 0

* data
capture noisily ctoapi data secure_form, clear nosummary key(`"`P'\key.pem"')
capture confirm variable age
pck "data key()" _rc == 0
capture noisily ctoapi data household, clear nosummary raw(`"`P'\p_raw.json"')
capture confirm file `"`tmp'/p_raw.json"'
pck "data raw()" _rc == 0
capture noisily ctoapi data household, clear nosummary xlsform(`"`P'\hf.xlsx"')
local l ""
capture local l : variable label age
pck "data xlsform()" `"`l'"' == "Age of respondent"
capture noisily ctoapi data household, clear nosummary export(csv) exportdir(`"`P'\p_exp"')
local xf ""
capture local xf : dir `"`tmp'/p_exp"' files "household_*.csv"
pck "data exportdir()" `: word count `xf'' == 1

* sync
capture noisily ctoapi sync household using `"`P'\p_sync"', clear nosummary
capture confirm file `"`tmp'/p_sync.dta"'
pck "sync using" _rc == 0
capture noisily ctoapi sync secure_form using `"`tmp'/p_sync_s"', clear nosummary key(`"`P'\key.pem"')
capture confirm variable age
pck "sync key()" _rc == 0
capture noisily ctoapi sync household using `"`tmp'/p_sync_x"', clear nosummary xlsform(`"`P'\hf.xlsx"')
local l ""
capture local l : variable label age
pck "sync xlsform()" `"`l'"' == "Age of respondent"
capture noisily ctoapi sync household using `"`tmp'/p_sync_e"', clear nosummary export(csv) exportdir(`"`P'\p_exp2"')
local xf ""
capture local xf : dir `"`tmp'/p_exp2"' files "household_*.csv"
pck "sync exportdir()" `: word count `xf'' == 1

* attachments
quietly ctoapi data household, clear
capture noisily quietly ctoapi attachments photo, form(household) saving(`"`P'\p_media"')
capture confirm file `"`tmp'/p_media/photo_1.jpg"'
pck "attachments saving()" _rc == 0
quietly ctoapi data secure_form, clear key(`"`tmp'/key.pem"')
capture noisily quietly ctoapi attachments photo, form(secure_form) saving(`"`tmp'/p_smedia"') key(`"`P'\key.pem"')
pck "attachments key()" r(downloaded) >= 1 & r(failed) == 0

* form
capture noisily ctoapi form using `"`P'\hf.xlsx"', frame(p_cb) replace nosummary save(`"`P'\p_codebook.xlsx"')
local n = r(N)
pck "form using" `n' == 26
capture confirm file `"`tmp'/p_codebook.xlsx"'
pck "form save()" _rc == 0
capture noisily ctoapi form household, frame(p_cb) replace nosummary saveform(`"`P'\p_form.xlsx"')
capture confirm file `"`tmp'/p_form.xlsx"'
pck "form saveform()" _rc == 0
capture frame drop p_cb

* request
capture noisily ctoapi request GET /api/v2/forms/ids, saving(`"`P'\p_reply.json"') noshow
capture confirm file `"`tmp'/p_reply.json"'
pck "request saving()" _rc == 0
capture noisily ctoapi request POST /api/v2/mock-redirect/echo, body(`"`P'\p_body.json"') noshow
pck "request body()" _rc == 0
capture noisily ctoapi request POST /api/v2/mock-redirect/echo, file(`"`P'\p_body.json"') noshow
pck "request file()" _rc == 0

* server datasets and workflow profiles
capture noisily ctoapi dataset create p_ds, type(data) group(2)
capture noisily ctoapi dataset upload p_ds using `"`P'\p_ds.csv"'
pck "dataset upload using" r(rows_added) == 1
capture noisily ctoapi dataset update p_ds, config(`"`P'\p_body.json"')
pck "dataset config()" _rc == 0
capture noisily ctoapi dataset get p_ds, clear raw(`"`P'\p_dsraw.csv"')
capture confirm file `"`tmp'/p_dsraw.csv"'
pck "dataset get raw()" _rc == 0
capture ctoapi dataset delete p_ds, confirm
capture noisily ctoapi form household, printable saving(`"`P'\p_print"')
capture confirm file `"`tmp'/p_print/household_printable.html"'
pck "form saving()" _rc == 0
capture noisily ctoapi form household, dofile(`"`P'\p_labels.do"')
capture confirm file `"`tmp'/p_labels.do"'
pck "form dofile()" _rc == 0
capture noisily ctoapi workflow create, name("Paths") config(`"`P'\profile.json"')
local wid `"`r(id)'"'
pck "workflow config()" _rc == 0 & `"`wid'"' != ""
capture ctoapi workflow delete `wid', confirm

* paradata, comments and sensors (files on the server, then the folder they were kept in)
quietly ctoapi data fieldwork, clear
capture noisily ctoapi paradata text_audit, form(fieldwork) nosummary replace key(`"`P'\key.pem"') saving(`"`P'\p_pd.dta"') keepfiles(`"`P'\p_keep"')
local n = r(N)
pck "paradata key()" `n' == 30
capture confirm file `"`tmp'/p_pd.dta"'
pck "paradata saving()" _rc == 0
local kf ""
capture local kf : dir `"`tmp'/p_keep"' files "*"
pck "paradata keepfiles()" `: word count `kf'' == 5
capture noisily ctoapi paradata using `"`P'\p_keep"', frame(p_fr) replace nosummary
local n = r(N)
pck "paradata using" `n' == 30
capture noisily ctoapi paradata using `"`tmp'/p_keep"', frame(p_fr) replace nosummary xlsform(`"`P'\hf.xlsx"')
local n = r(N)
pck "paradata xlsform()" `n' == 30
capture noisily ctoapi comments field_comments, form(fieldwork) replace key(`"`P'\key.pem"') saving(`"`P'\p_cm.dta"') keepfiles(`"`P'\p_keepc"')
local n = r(N)
pck "comments key()" `n' == 4
capture confirm file `"`tmp'/p_cm.dta"'
pck "comments saving()" _rc == 0
local kf ""
capture local kf : dir `"`tmp'/p_keepc"' files "*"
pck "comments keepfiles()" `: word count `kf'' == 2
capture noisily ctoapi comments using `"`P'\p_keepc"', frame(p_fr) replace
local n = r(N)
pck "comments using" `n' == 4
capture noisily ctoapi sensors stream_sound, form(fieldwork) quiet replace key(`"`P'\key.pem"') saving(`"`P'\p_sens.dta"') keepfiles(`"`P'\p_keeps"')
local n = r(N)
pck "sensors key()" `n' == 5
capture confirm file `"`tmp'/p_sens.dta"'
pck "sensors saving()" _rc == 0
local kf ""
capture local kf : dir `"`tmp'/p_keeps"' files "*"
pck "sensors keepfiles()" `: word count `kf'' >= 5
capture noisily ctoapi sensors using `"`P'\p_keeps"', frame(p_fr) replace
local n = r(N)
pck "sensors using" `n' == 5
capture frame drop p_fr
ctoapi connect, server(`srv') username(tester) password(secret) ratelimit(1000)

* ---------------------------------------------------------------- cases that earlier runs left out
local tmpd = subinstr(`"`c(tmpdir)'"', "\", "/", .)

* 1. the rate limit is reached in the middle of a paradata download (waits about 15 seconds)
quietly ctoapi data fieldwork, clear
ctoapi request POST /mock/ratelimit, query("n=3" "window=5000") noshow
outck "paradata: a rate-limit wait during the download is announced" "rate limit" : ctoapi paradata text_audit, form(fieldwork) frame(p_fr) replace nosummary
ck "paradata: all files still arrive after the wait" $ct_orc == 0 & $ct_oN == 30
ctoapi request POST /mock/ratelimit, query("n=100000") noshow

* 2. one of the files cannot be downloaded: a note, and the rest is still read
quietly replace text_audit = subinstr(text_audit, "TA_", "TA_no_", 1) in 1
outck "paradata: a file that cannot be downloaded is reported" "could not be downloaded" : ctoapi paradata text_audit, form(fieldwork) frame(p_fr) replace nosummary
ck "paradata: the other 4 text audits are still read (6 rows each)" $ct_orc == 0 & $ct_oN == 24
capture frame drop p_fr

* 3. an error after the download: the temporary folder of downloaded files is removed
quietly ctoapi data fieldwork, clear
local td0 : dir `"`tmpd'"' dirs "*_files"
capture noisily ctoapi paradata text_audit, form(fieldwork) frame(p_fr) replace nosummary xlsform(`"`tmp'/cred.txt"')
local rc = _rc
local td1 : dir `"`tmpd'"' dirs "*_files"
ck "paradata: after an error (a form file that is not a form) no temporary folder is left" `rc' != 0 & `: word count `td1'' == `: word count `td0''
capture frame drop p_fr

* 4. sync: the download of a later run fails; the saved copy comes back to memory and the file is untouched
capture erase `"`tmp'/p_sync_r.dta"'
quietly ctoapi sync household using `"`tmp'/p_sync_r"', clear nosummary
clear
* (3 refusals, so the run fails whichever request comes first; the count is set back to 0 right after)
ctoapi request POST /mock/failnext, query("n=3") noshow
capture noisily ctoapi sync household using `"`tmp'/p_sync_r"', clear nosummary
local rc = _rc
ck "sync: a failed download puts the saved copy back in memory" `rc' != 0 & _N == 3
ctoapi request POST /mock/failnext, query("n=0") noshow
quietly describe using `"`tmp'/p_sync_r.dta"', short
ck "sync: the saved file is untouched by the failed run" r(N) == 3

* 5. a password that holds a double quote (the test server's second user: quoter, password pa"ss)
capture noisily ctoapi connect, server(`srv') username(quoter) password(`"pa"ss"') ratelimit(1000)
ck "connect: password() with a double quote in it" _rc == 0
quietly file open `fh' using `"`tmp'/cred_q.txt"', write text replace
file write `fh' "server: `srv'" _n "username: quoter" _n `"password: pa"ss"' _n
file close `fh'
capture noisily ctoapi connect, credentials(`"`tmp'/cred_q.txt"') ratelimit(1000)
ck "connect: a credentials file whose password has a double quote" _rc == 0
ctoapi connect, server(`srv') username(tester) password(secret) ratelimit(1000)

* 6. text from the server that holds a dollar sign and a left quote must come back as it is,
*    not be read by Stata as macros (the title is written to a file with char() so that this
*    do-file holds no macro marks of its own)
global ct_name "WRONG"
local tick "WRONG"
mata:
fh = fopen(st_local("tmp") + "/p_odd.json", "w")
fput(fh, "{" + char(34) + "title" + char(34) + ":" + char(34) + "Price " + char(36) + "ct_name and " + char(96) + "tick" + char(39) + char(34) + "}")
fclose(fh)
end
capture noisily ctoapi dataset create p_odd, type(data) group(2)
capture noisily ctoapi dataset update p_odd, config(`"`tmp'/p_odd.json"')
capture noisily ctoapi dataset info p_odd
mata: st_local("okodd", strofreal(st_global("r(title)") == "Price " + char(36) + "ct_name and " + char(96) + "tick" + char(39)))
ck "server text with a dollar sign and a left quote comes back unchanged" `okodd' == 1
capture ctoapi dataset delete p_odd, confirm
macro drop ct_name

* 7. file names: a date with a time, a row of a repeat group, and a name that would be too long
quietly ctoapi data household, clear
quietly ctoapi attachments photo, form(household) saving(`"`tmp'/p_dt"') name(SubmissionDate)
capture confirm file `"`tmp'/p_dt/20260301-101500_photo_0001.jpg"'
ck "name(): a date with a time is written 20260301-101500" _rc == 0
quietly replace KEY = KEY + "/members[2]"
capture noisily quietly ctoapi attachments photo, form(household) saving(`"`tmp'/p_rep"') name(hhid)
capture confirm file `"`tmp'/p_rep/001_photo_2_0001.jpg"'
ck "name(): a repeat-group row (KEY ending /members[2]) adds its number, _2" _rc == 0
* a folder long enough that folder + file name pass 250 characters (the folder itself stays under Windows' limit)
local L = max(1, 236 - strlen(`"`tmp'"') - 1)
local longdir = "a" * `L'
capture noisily ctoapi attachments photo, form(household) saving(`"`tmp'/`longdir'"') name(hhid)
local rc = _rc
local nlong ""
capture local nlong : dir `"`tmp'/`longdir'"' files "*"
ck "name(): a name longer than 250 characters with its folder is refused, nothing downloaded" `rc' == 198 & `: word count `nlong'' == 0

* 8. a network path: \\server\share\... is read as //server/share/...
_ctoapi_path p5 "\\server\share\data\a.txt"
ck "paths: a network path typed with backslashes" "`p5'" == "//server/share/data/a.txt"
* where this computer lets you reach its own drive as a network share (\\localhost\C$), use it for real
local uncok 0
if "`c(os)'" == "Windows" & substr(`"`tmp'"', 2, 1) == ":" {
    mata: st_local("uncok", strofreal(direxists("//localhost/" + substr(st_local("tmp"), 1, 1) + char(36) + substr(st_local("tmp"), 3, .))))
}
if `uncok' {
    local unc = char(92) + char(92) + "localhost" + char(92) + substr(`"`tmp'"', 1, 1) + char(36) + subinstr(substr(`"`tmp'"', 3, .), "/", char(92), .)
    quietly ctoapi data household, clear
    capture noisily quietly ctoapi attachments photo, form(household) saving(`"`macval(unc)'\p_unc"')
    capture confirm file `"`tmp'/p_unc/photo_1.jpg"'
    ck "paths: saving() on a real network share (this computer's own drive)" _rc == 0
}
else di as txt "(this computer's drive cannot be reached as a network share from here, so only the conversion was checked)"

* 9. passwords and tokens that hold a character Stata reads as a macro: a dollar sign or a left
*    quote. Typed with a backslash before that character, the password must arrive exactly as it
*    is. The test server has one user for each case (dollar, digit, enddollar, ticker, mix).
*    The macros below are set to WRONG: if Stata fills one in, the login is refused.
global word "WRONG"
global c "WRONG"
global abc "WRONG"
global en "WRONG"
local x "WRONG"
local d "WRONG"
capture noisily ctoapi connect, server(`srv') username(dollar) password(pa\$word) ratelimit(1000)
ck "password(): a dollar sign with a backslash before it arrives as typed" _rc == 0
capture noisily ctoapi connect, server(`srv') username(dollar) password(`"pa\$word"') ratelimit(1000)
ck "password(): the same inside compound quotes" _rc == 0
* without the backslash Stata fills the macro in before ctoapi sees the line: the login must fail
capture noisily ctoapi connect, server(`srv') username(dollar) password(pa$word) ratelimit(1000)
ck "password(): without the backslash Stata changes the password first (login refused)" _rc == 672
* a dollar sign before a digit, and at the very end: tried as typed and with a backslash
capture ctoapi connect, server(`srv') username(digit) password(pa$5) ratelimit(1000)
local a = _rc == 0
capture ctoapi connect, server(`srv') username(digit) password(pa\$5) ratelimit(1000)
local b = _rc == 0
ck "password(): a dollar sign before a digit can be typed" `a' | `b'
di as txt "(dollar sign before a digit: works as typed = `a'; works with a backslash before it = `b'; 1 means yes)"
capture ctoapi connect, server(`srv') username(enddollar) password(pa$) ratelimit(1000)
local a = _rc == 0
capture ctoapi connect, server(`srv') username(enddollar) password(pa\$) ratelimit(1000)
local b = _rc == 0
ck "password(): a dollar sign at the end can be typed" `a' | `b'
di as txt "(dollar sign at the end: works as typed = `a'; works with a backslash before it = `b'; 1 means yes)"
* a left quote and an apostrophe around a name (what a local macro looks like)
capture noisily ctoapi connect, server(`srv') username(ticker) password(pa\`x'ss) ratelimit(1000)
ck "password(): a left quote with a backslash before it arrives as typed" _rc == 0
* a double quote, a dollar sign and a left quote in one password
capture noisily ctoapi connect, server(`srv') username(mix) password(`"a"b\$c\`d'e"') ratelimit(1000)
ck "password(): a double quote, a dollar sign and a left quote together" _rc == 0
capture noisily ctoapi connect, server(`srv') token(tok\$en) ratelimit(1000)
ck "token(): a dollar sign with a backslash before it arrives as typed" _rc == 0
* the same password in a credentials file, with no backslashes (written with char() so that this
* do-file holds no macro marks of its own)
mata:
fh = fopen(st_local("tmp") + "/cred_m.txt", "w")
fput(fh, "server: " + st_local("srv"))
fput(fh, "username: mix")
fput(fh, "password: a" + char(34) + "b" + char(36) + "c" + char(96) + "d" + char(39) + "e")
fclose(fh)
end
capture noisily ctoapi connect, credentials(`"`tmp'/cred_m.txt"') ratelimit(1000)
ck "credentials file: a password with a double quote, a dollar sign and a left quote" _rc == 0
* a new user's password (the test server accepts a user named pwcheck... only with one fixed password)
ctoapi connect, server(`srv') username(tester) password(secret) ratelimit(1000)
capture noisily ctoapi users create pwcheck1, role(enumerator) password(Pw\$abc-12345)
ck "users create: a password with a dollar sign arrives as typed" _rc == 0
* a refused login with password() adds a note that names the two ways that take any password
outck "connect: a refused password() login points to the credentials file and the login window" "ctoapi login" : ctoapi connect, server(`srv') username(tester) password(wrong) ratelimit(1000)
ck "connect: that login is still refused (r(672)) and the earlier connection is kept" $ct_orc == 672
capture quietly ctoapi status
ck "connect: still connected as tester after the refused login" r(connected) == 1
capture ctoapi users delete pwcheck1, confirm
macro drop word c abc en

* ---------------------------------------------------------------- clean by default
* A command leaves only what it was asked to produce: no extra frames, no leftover
* temporary variables (names starting with __) and no ctoapi files in Stata's temporary folder.
capture program drop leftcheck
program define leftcheck
    args label
    quietly frames dir
    local frl `"`r(frames)'"'
    local nfr : word count `frl'
    local tv ""
    capture quietly ds __*
    if !_rc local tv `"`r(varlist)'"'
    local tmpd = subinstr(`"`c(tmpdir)'"', "\", "/", .)
    local left : dir `"`tmpd'"' files "ctoapi*"
    local nleft : word count `left'
    mata: st_local("fdir", strofreal(direxists(`"`tmpd'/ctoapi_forms"')))
    if `nfr' != 1 | `"`tv'"' != "" | `nleft' > 0 | `fdir' {
        di as err `"  left behind: frames `frl'; variables `tv'; files `left'; ctoapi_forms folder `fdir'"'
    }
    ck "clean: `label'" `nfr' == 1 & `"`tv'"' == "" & `nleft' == 0 & `fdir' == 0
end
foreach fr in roles rep_members r_members cb {
    capture frame drop `fr'
}
* form files kept on disk by ctoapi 1.2.2 to 1.2.9 are removed at connect
local tmpd = subinstr(`"`c(tmpdir)'"', "\", "/", .)
capture mkdir `"`tmpd'/ctoapi_forms"'
quietly file open `fh' using `"`tmpd'/ctoapi_forms/old_form.xlsx"', write text replace
file write `fh' "old" _n
file close `fh'
ctoapi connect, server(`srv') username(tester) password(secret) ratelimit(1000)
leftcheck "connect removes form files kept by older versions"
quietly ctoapi data household, clear
leftcheck "data"
quietly ctoapi data household, clear format(longcsv) allrepeats
leftcheck "data with repeat groups (frames dropped)"
* a command that fails leaves things as they were: the data in memory comes back, and no
* half-made frame stays behind
quietly ctoapi data household, clear
local n0 = _N
capture ctoapi data nosuchform, clear
local rc = _rc
ck "clean: a failed download gives back the data that was in memory" `rc' == 601 & _N == `n0' & `n0' > 0
capture ctoapi data nosuchform, frame(zz)
capture frame zz: describe, short
local rc = _rc
ck "clean: a failed download leaves no empty frame" `rc' != 0
leftcheck "after failed downloads"
ctoapi request POST /mock/formfile, query(`"path=`hf'"') noshow
quietly ctoapi data household, clear xlsform(server)
leftcheck "data with the form from the server (held in memory, not on disk)"
quietly ctoapi form household, clear nosummary
leftcheck "form from the server"
capture erase `"`tmp'/hh_sync6.dta"'
quietly ctoapi sync household using `"`tmp'/hh_sync6"', clear xlsform(server)
quietly ctoapi sync household using `"`tmp'/hh_sync6"', clear
leftcheck "sync, first and later run"
quietly ctoapi data household, clear
quietly ctoapi attachments photo, form(household) saving(`"`tmp'/media5"')
leftcheck "attachments"
quietly ctoapi attachments photo, form(household) saving(`"`tmp'/media6"') name(hhid) folders(deviceid)
leftcheck "attachments with name() and folders()"
quietly ctoapi dataset get cases, clear
leftcheck "dataset get"
quietly _ctoapi_jcall formprobe "form=household"
leftcheck "form-definition probe"
quietly ctoapi data fieldwork, clear timezone(America/New_York)
leftcheck "data with timezone()"
quietly ctoapi paradata text_audit, form(fieldwork) saving(`"`tmp'/pd2.dta"') replace
leftcheck "paradata (downloaded files deleted)"
quietly ctoapi data fieldwork, clear
quietly ctoapi sensors stream_sound, form(fieldwork) quiet
leftcheck "sensors (downloaded files deleted)"
quietly ctoapi data household, clear export(csv xlsx) exportdir(`"`tmp'/exports4"')
leftcheck "export()"
local xf : dir `"`tmp'/exports4"' files "household_*.csv"
local xf : word 1 of `xf'
ck "export file name has the local date and time with seconds" ustrregexm(`"`xf'"', "^household_[0-9]{8}_[0-9]{6}\.csv$")

* ---------------------------------------------------------------- disconnect
ctoapi disconnect
capture noisily ctoapi list forms, clear
local rc = _rc
ck "commands need a connection" `rc' == 198
ctoapi_mock stop

* ---------------------------------------------------------------- tidy up
* drop the frames the checks made and delete the scratch files, so the run
* leaves nothing behind. Set  global ct_keep 1  before running to keep them.
if "$ct_keep" != "1" {
    clear
    foreach fr in roles rep_members r_members cb {
        capture frame drop `fr'
    }
    * the scratch folder holds files and at most one level of subfolders
    local subs : dir `"`tmp'"' dirs "*"
    foreach s of local subs {
        local subs2 : dir `"`tmp'/`s'"' dirs "*"
        foreach s2 of local subs2 {
            local fs : dir `"`tmp'/`s'/`s2'"' files "*"
            foreach f of local fs {
                capture erase `"`tmp'/`s'/`s2'/`f'"'
            }
            capture rmdir `"`tmp'/`s'/`s2'"'
        }
        local fs : dir `"`tmp'/`s'"' files "*"
        foreach f of local fs {
            capture erase `"`tmp'/`s'/`f'"'
        }
        capture rmdir `"`tmp'/`s'"'
    }
    local fs : dir `"`tmp'"' files "*"
    foreach f of local fs {
        capture erase `"`tmp'/`f'"'
    }
    capture rmdir `"`tmp'"'
}

* ---------------------------------------------------------------- summary
di _n as txt "{hline 60}"
di as txt "ctoapi tests: " as res $ct_pass as txt " passed, " as res $ct_fail as txt " failed"
if $ct_fail > 0 {
    di as err "Failed: $ct_failed"
    exit 9
}
di as txt "All checks passed."

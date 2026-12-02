* ============================================================================
* ctoapi_realserver_test.do  --  checks ctoapi against YOUR SurveyCTO server.
*
* Before the first run (once):
*   1. In the SurveyCTO console, Design tab: upload the form definition
*      realserver/ctoapi_test.xlsx, and attach realserver/hhlist.csv to it as
*      a media file (the form looks up the region in it).
*   2. Optional, to test encrypted forms: upload ctoapi_test_secure.xlsx (with
*      hhlist.csv too), open its web form in a browser
*         https://YOURSERVER.surveycto.com/collect/ctoapi_test_secure
*      and submit it two or three times (any answers).
*   3. Make a credentials file OUTSIDE the kit folder, e.g. Documents/cto_cred.txt:
*         server: yourservername
*         username: you@example.org
*         password: your password
*      and put its path in the settings below.
*
*   4. Optional, to test form versions: in the Design tab, upload
*      realserver/ctoapi_test_v2.xlsx to ctoapi_test as a new version (it adds
*      one question, visit_comment), then fill the form once or twice more.
*
*   5. Optional, to test clocks and comments: upload realserver/ctoapi_test_v3.xlsx
*      to ctoapi_test as a new version. It adds a time-only question (type the
*      time shown on your clock), a calculate field that records the browser's
*      own clock at the start, and a comments field (add a comment to any
*      question: Options at the top of the screen, then Add comment). Then fill
*      the form once or twice.
*
* Then: cd to the unzipped ctoapi folder and   do realserver/ctoapi_realserver_test.do
*
* What it does: if the form has fewer than 12 submissions it first sends 12
* made-up ones (with photos and text-audit files) through ctoapi_push. Then it
* downloads in every format, syncs, downloads attachments, creates a scratch
* server dataset and deletes it again, and reads users, roles and groups.
* It also checks whether the form definition can be fetched from the server.
* It does NOT create users, change server settings, or start AI runs.
* It takes a few minutes: SurveyCTO allows 30 API requests a minute, and a full
* download may be refused for a while (ctoapi then waits as the server asks).
* Results: ok/FAIL lines, and "info:" lines that answer the questions only a
* real server can (include them when you report a problem).
* ============================================================================

* ---------------------------------------------------------------- settings
local cred  ""                // full path of your credentials file (required); C:\... or C:/... both work
local push  "0"               // 1 = first send 12 made-up submissions with ctoapi_push; auto = only if the form has fewer than 12.
                              // SurveyCTO servers seen so far accept submissions only from SurveyCTO's own apps, so 0 (fill the form in the browser)
local form  "ctoapi_test"
local sform "ctoapi_test_secure"

version 17
clear all
set more off
discard

* ---------------------------------------------------------------- find the kit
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
quietly cd ../realserver
local rsdir `"`c(pwd)'"'
quietly cd `"`here'"'
adopath ++ `"`rsdir'"'
adopath ++ `"`adodir'"'
which ctoapi

* back or forward slashes both work; turn them all into forward slashes so the
* path is safe to combine with other macros later on
local credtyped `"`cred'"'
local cred = subinstr(`"`cred'"', "\", "/", .)
if `"`cred'"' == "" {
    di as err "put the path of your credentials file in local cred at the top of this do-file"
    exit 198
}
capture confirm file `"`cred'"'
if _rc {
    di as err `"credentials file not found: `cred'"'
    exit 601
}

global ct_pass 0
global ct_fail 0
global ct_failed ""
global ct_ninfo 0

capture program drop ck
program define ck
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
* try "label" : command   -- runs a command; a non-zero return code counts as a failure but does not stop the run
capture program drop try
program define try
    gettoken label 0 : 0
    gettoken colon 0 : 0
    capture noisily `0'
    global ct_rc = _rc
    if _rc {
        di as err "FAIL: `label' (r(" _rc "))"
        global ct_fail = $ct_fail + 1
        global ct_failed `"$ct_failed | `label'"'
    }
end
capture program drop info
program define info
    * info lines are kept one per global (ct_info1, ct_info2, ...) for the summary at the end
    di as res "info: `0'"
    global ct_ninfo = $ct_ninfo + 1
    global ct_info$ct_ninfo `"`0'"'
end

local tmp = subinstr(`"`c(tmpdir)'"', "\", "/", .)
if !inlist(substr(`"`tmp'"', -1, 1), "/", "\") local tmp `"`tmp'/"'
local stamp = string(clock("`c(current_date)' `c(current_time)'", "DMYhms") / 1000, "%15.0f")
local tmp `"`tmp'ctoapi_real_`stamp'"'
capture mkdir `"`tmp'"'
di as txt "Test files go to " as res `"`tmp'"'

* ---------------------------------------------------------------- connect
try "connect" : ctoapi connect, credentials(`"`cred'"')
if $ct_rc exit $ct_rc
local me `"`r(username)'"'
local web = subinstr(subinstr(`"`r(server)'"', "https://", "", 1), "http://", "", 1)
local web `"https://`web'"'
ck "connected (forms visible)" r(nforms) >= 1
* how the connection is protected
local tls   `"`r(tls)'"'
local ciph  `"`r(tls_cipher)'"'
local csub  `"`r(cert_subject)'"'
local ciss  `"`r(cert_issuer)'"'
local croot `"`r(cert_root)'"'
local cexp  `"`r(cert_expires)'"'
local insp  `"`r(inspection)'"'
local prox  `"`r(proxy)'"'
local tsto  `"`r(truststore)'"'
ck "security: encrypted with TLS 1.3 or 1.2" inlist("`tls'", "TLSv1.3", "TLSv1.2")
ck "security: the certificate is for a surveycto.com server" strpos(lower(`"`csub'"'), "surveycto.com") > 0
ck "security: the certificate has an issuer and an expiry date" `"`ciss'"' != "" & `"`cexp'"' != ""
ck "security: only TLS 1.3 and 1.2 allowed" "`r(tls_allowed)'" == "TLSv1.3 TLSv1.2"
info encryption: `tls' (`ciph'); certificate for `csub' issued by `ciss', top authority `croot', valid until `cexp'
if `"`insp'"' != "" info network inspection: the certificate names `insp', so your network decrypts this connection on its way
else info network inspection: none detected in the certificates
if `"`prox'"' == "" local prox "none (direct connection)"
if `"`tsto'"' == "" local tsto "the list that comes with Java"
info proxy: `prox'; trusted authorities: `tsto'; Java `r(java)'
ctoapi connect, credentials(`"`cred'"') verbose
ctoapi version
ck "security: version gives the jar's SHA-256 fingerprint" strlen("`r(sha256)'") == 64
info ctoapi.jar SHA-256: `r(sha256)'
ctoapi status

* file paths as people type them: with backslashes, and from the home folder (~)
capture noisily ctoapi connect, credentials(`"`credtyped'"')
ck "paths: credentials() with the path exactly as typed at the top of this do-file" _rc == 0
local home : environment HOME
if "`c(os)'" == "Windows" local home : environment USERPROFILE
local home = subinstr(`"`home'"', "\", "/", .)
local credhome = `"`home'"' != "" & lower(substr(`"`cred'"', 1, strlen(`"`home'"'))) == lower(`"`home'"')
local tmphome  = `"`home'"' != "" & lower(substr(`"`tmp'"', 1, strlen(`"`home'"'))) == lower(`"`home'"')
if `credhome' {
    local crel = "~" + subinstr(substr(`"`cred'"', strlen(`"`home'"') + 1, .), "/", "\", .)
    capture noisily ctoapi connect, credentials(`"`crel'"')
    ck "paths: credentials() typed from the home folder (~) with backslashes" _rc == 0
}
else info the credentials file is not inside the home folder, so a path starting with ~ was not checked for it

ctoapi list forms, clear
quietly count if formid == "`form'"
if r(N) == 0 {
    di as err "form `form' is not on this server: upload realserver/`form'.xlsx (with hhlist.csv) first"
    exit 601
}
quietly count if formid == "`sform'"
local has_secure = r(N) > 0
quietly count if formid == "ctoapi_test_groups"
local has_groups = r(N) > 0
quietly count if formid == "ctoapi_test_lang"
local has_lang = r(N) > 0

* ---------------------------------------------------------------- form definitions from the server (probe)
* The REST API has no endpoint for form definitions. This tries two other routes on SurveyCTO servers:
* the OpenRosa form list and form XML (what SurveyCTO Collect uses), and the web console's login,
* file list and .xlsx download. Refusals are reported as information, not failures. Nothing is kept.
capture noisily _ctoapi_jcall formprobe "form=`form'"
if _rc info form-definition probe could not run (r(`=_rc'))
else {
    foreach p in formlist xml nosession token login files xlsx design {
        info probe `p': `r(probe_`p')' - `r(probe_`p'_detail)'
    }
    ck "probe: the form's .xlsx or XML can be fetched by a script" "`r(probe_xlsx)'" == "ok" | "`r(probe_xml)'" == "ok"
}

* ---------------------------------------------------------------- test submissions
* a quick count (since a date long ago, so this is not the once-per-quiet-period full download)
ctoapi data `form', clear since(2000-01-01)
local n0 = r(N)
if "`push'" == "1" | ("`push'" == "auto" & `n0' < 12) {
    capture noisily ctoapi_push `form', credentials(`"`cred'"') n(12) hhlist(`"`rsdir'/hhlist.csv"')
    if _rc | r(sent) == 0 {
        info test submissions: the server refused them; fill the form in the browser instead (`c(rc)')
        di as txt "{p 0 4 2}The checks below use whatever submissions the form already has. For the fullest test, "
        di as txt "fill {browse `web'/collect/`form'} 3 or more times: household IDs 001 to 030, "
        di as txt "one answer with quotes and a comma, one long note with line breaks, a photo, and 2 members with plots.{p_end}"
    }
    else ck "all 12 test submissions accepted" r(sent) == 12
}
else di as txt "(the form already has `n0' submissions; not sending more)"

* ---------------------------------------------------------------- wide JSON
try "wide JSON download" : ctoapi data `form', clear since(2000-01-01) verbose
local N = r(N)
local last `r(last)'
if "`r(compressed)'" != "" info compression: SurveyCTO sends API replies gzip-compressed
else info compression: SurveyCTO did not compress the wide JSON reply
ck "the form has submissions to check" `N' >= 1
if `N' == 0 {
    di as err "{p 0 4 2}`form' has no submissions, so the download, sync and attachment checks are skipped. "
    di as err "Fill the form in the browser (`web'/collect/`form') a few times and run this again.{p_end}"
}
* made-up submissions from ctoapi_push carry deviceid "ctoapi-push" and the awkward test values
local pushed 0
capture count if deviceid == "ctoapi-push"
if !_rc local pushed = r(N) > 0
if `N' > 0 {
capture confirm string variable hhid
local rc = _rc
ck "hhid kept as text" `rc' == 0
quietly count if strlen(hhid) == 3 & substr(hhid, 1, 1) == "0"
if r(N) > 0 | `pushed' ck "leading zeros kept (e.g. 001)" r(N) > 0
else info no household ID starting with 0 entered, so leading zeros not checked
capture confirm numeric variable age
local rc = _rc
ck "age is numeric" `rc' == 0
capture confirm string variable big_id
local rc = _rc
ck "18-digit ID kept as text" `rc' == 0
foreach v in SubmissionDate starttime endtime {
    local f ""
    capture local f : format `v'
    ck "`v' is a date-time (%tc)" "`f'" == "%tc"
}
local f ""
capture local f : format visit_date
ck "visit_date is a date (%td)" "`f'" == "%td"
local t ""
capture local t : type notes
quietly count if strlen(notes) > 2045
if r(N) > 0 | `pushed' ck "long notes stored as strL" "`t'" == "strL"
else info no note longer than 2045 characters entered, so strL not checked
* answers typed in the browser (or sent by ctoapi_push): each check runs when such an answer is there.
* A part of the answer finds the submission; the whole answer must then come back exactly as typed.
if `pushed' {
    quietly count if strlen(notes) >= 3000
    ck "3000-character note kept whole" r(N) > 0
}
quietly count if strpos(resp_name, "Brien") > 0
if r(N) > 0 | `pushed' {
    quietly count if strpos(resp_name, `"O'Brien, "Pat""') > 0
    ck "quotes and commas kept exactly (O'Brien, double-quoted Pat)" r(N) > 0
}
else info no answer with O'Brien and a double-quoted Pat entered, so quotes and commas not checked
local zoe = ustrunescape("Zo\u00eb")
quietly count if strpos(resp_name, "Zo") > 0
if r(N) > 0 | `pushed' {
    quietly count if strpos(resp_name, "`zoe'") > 0
    ck "accented letters kept exactly (Zoe with diaeresis)" r(N) > 0
}
else info no answer like Zo<e-diaeresis> entered, so accented letters not checked
* the longest note, counted in characters without carriage returns, for comparison with the CSV download
quietly generate long _nlen = ustrlen(subinstr(notes, char(13), "", .))
quietly summarize _nlen
local notelen_json = r(max)
drop _nlen
if `notelen_json' > 2045 info longest note in the JSON download: `notelen_json' characters
capture confirm variable region
local rc = _rc
ck "region looked up from hhlist.csv" `rc' == 0
capture confirm variable member_name_1
local rc = _rc
if `rc' == 0 | `pushed' ck "repeat group columns in wide data (member_name_1)" `rc' == 0
else info no household members entered, so repeat columns not checked
capture confirm variable photo
local rc = _rc
ck "photo column present" `rc' == 0
capture confirm variable text_audit
local rc = _rc
ck "text audit column present" `rc' == 0
capture quietly ds gps*
info gps columns in the wide JSON: `r(varlist)'
capture quietly ds crops*
info select_multiple columns in the wide JSON: `r(varlist)'
quietly save `"`tmp'/wide.dta"', replace

try "since(r(last))" : ctoapi data `form', clear since(`last')
ck "since(r(last)) gives back at most the last one" r(N) <= 1
info since(r(last)) returned `r(N)' `=cond(r(N) == 1, "submission (the server repeats the last one; sync removes the copy)", "submissions")'

* ---------------------------------------------------------------- CSV formats
try "wide CSV download" : ctoapi data `form', clear format(widecsv)
ck "wide CSV: same number of submissions" r(N) == `N'
quietly count if strpos(notes, char(10)) > 0
if r(N) > 0 | `pushed' ck "wide CSV keeps line breaks in notes" r(N) > 0
else info no note with a line break entered, so line breaks not checked
if `notelen_json' > 2045 {
    quietly generate long _nlen = ustrlen(subinstr(notes, char(13), "", .))
    quietly summarize _nlen
    ck "the long note arrives whole in both JSON and CSV (same length)" r(max) == `notelen_json'
    drop _nlen
}
local f ""
capture local f : format SubmissionDate
ck "wide CSV dates become %tc" "`f'" == "%tc"

try "long CSV with repeat groups" : ctoapi data `form', clear format(longcsv) allrepeats replace keepframes
info repeat groups found from the export file list: `r(repeats)'
ck "long CSV main" r(N) == `N'
capture frame rep_members: count
local rc = _rc
if `pushed' ck "repeat group members in a frame" `rc' == 0 & r(N) >= `N'
else info repeat group members: frame rep_members `=cond(`rc', "missing", "has " + string(r(N)) + " rows")'
capture frame rep_members: confirm variable PARENT_KEY
local rc = _rc
if `pushed' ck "member rows link to the submission (PARENT_KEY)" `rc' == 0
capture frame rep_plots: count
if !_rc info nested repeat plots: `r(N)' rows in frame rep_plots
else info nested repeat plots: not loaded (frame rep_plots missing)

try "server exports list" : ctoapi server exports `form'
info export files listed: `r(N)', repeat groups: `r(repeats)'

* ---------------------------------------------------------------- v2 submissions and legacy JSON
try "v2 submissions" : ctoapi data `form', clear format(submissions)
ck "v2 submissions: all of them" r(N) == `N'
quietly ds
local vl : piece 1 400 of "`r(varlist)'"
info v2 submissions columns: `vl'
try "v2 submissions with filters()" : ctoapi data `form', clear format(submissions) filters("reviewStatus eq APPROVED")
info submissions with filters(reviewStatus eq APPROVED): `r(N)'
try "legacy v1 wide JSON" : ctoapi data `form', clear format(v1json)
ck "v1 JSON: all of them" r(N) == `N'

* ---------------------------------------------------------------- sync
capture erase `"`tmp'/sync.dta"'
try "sync first run (a full download; may wait if the server asks)" : ctoapi sync `form' using `"`tmp'/sync"', clear
ck "sync first run gets everything" _N == `N'
try "sync second run" : ctoapi sync `form' using `"`tmp'/sync"', clear
ck "sync second run: nothing new" r(N_new) == 0 & _N == `N'
info sync second run: `r(N_refreshed)' saved `=cond(r(N_refreshed) == 1, "submission", "submissions")' sent again by the server and refreshed
try "sync with xlsform(server)" : ctoapi sync `form' using `"`tmp'/sync"', clear xlsform(server) nosummary
local l : variable label age
ck "sync xlsform(server): labels from the server's form" `"`l'"' == "Respondent age"
local ff : char _dta[ctoapi_form_file]
ck "sync xlsform(server): the file remembers the server" "`ff'" == "server"
try "sync again without xlsform()" : ctoapi sync `form' using `"`tmp'/sync"', clear nosummary
local l : variable label age
ck "sync: the server's form applied again on a later run" `"`l'"' == "Respondent age"
* a csv written from the saved copy: an answer typed on several lines must stay one row.
* maxquotedrows(unlimited): Stata's import stops at 20 lines inside one answer unless told otherwise
foreach on in plain orignames {
    local onopt = cond("`on'" == "orignames", "orignames", "")
    try "sync export(csv) `on'" : ctoapi sync `form' using `"`tmp'/sync"', clear nosummary export(csv) exportdir(`"`tmp'/sync_csv_`on'"') `onopt'
    local of : word 1 of `r(exported)'
    local nsub = _N
    quietly count if strpos(notes, char(10)) > 0
    local nmem = r(N)
    capture frame drop _csvback
    frame create _csvback
    frame _csvback {
        capture noisily import delimited using `"`of'"', clear varnames(1) bindquote(strict) maxquotedrows(unlimited) stringcols(_all) encoding("utf-8")
        local nback = _N
        capture quietly count if strpos(notes, char(10)) > 0
        local nbr = cond(_rc, -1, r(N))
    }
    frame drop _csvback
ck "sync export(csv) `on': read back, one row for each submission, line breaks kept" `nback' == `nsub' & `nbr' == `nmem'
    info sync export(csv) `on': `nsub' submissions, `nback' rows read back, `nmem' with an answer on several lines
}

* ---------------------------------------------------------------- form definition, monitoring summary, links, export
local xf `"`rsdir'/ctoapi_test.xlsx"'
ctoapi form using `"`xf'"', frame(cb) replace
ck "form: codebook of the real test form" r(N) == 24
ck "form: no field of the test form is renamed in Stata" r(n_renamed) == 0
frame cb: capture confirm string variable stata_name
ck "form: codebook has stata_name" _rc == 0
try "data with xlsform() and the summary" : ctoapi data `form', clear since(2000-01-01) xlsform(`"`xf'"') enumerator(deviceid) respid(hhid) target(12)
* newer submissions also have the questions later versions added (v2: visit_comment; v3: visit_time,
* starttime_local_text, field_comments), which the first version's file lacks
local um `"`r(unmatched)'"'
local later visit_comment visit_time starttime_local_text field_comments
ck "xlsform: every column matched" r(n_unmatched) == 0 | `: list um in later'
info xlsform: `r(matched)' variables matched to form fields; not in the form: `r(unmatched)'
info summary: review approved `r(N_approved)' rejected `r(N_rejected)' pending `r(N_pending)'; versions `r(versions)'
info summary: duration median `=string(r(dur_median), "%9.1f")' min (shortest `=string(r(dur_min), "%9.1f")', longest `=string(r(dur_max), "%9.1f")'); enumerators `r(N_enum)'; duplicate hhid `r(N_dupid)'
local l : variable label age
ck "xlsform: question text as label" `"`l'"' == "Respondent age"
local c : char photo[ctoapi_parents]
ck "xlsform: photo's parent is consent" `"`c'"' == "consent:skip"
try "form definition from the server" : ctoapi form `form', frame(cbs) replace nosummary
local sv `"`r(server_version)'"'
local vers `"`r(versions)'"'
* version 2611271 (ctoapi_test.xlsx) has 24 items; 2611281 (ctoapi_test_v2.xlsx) adds visit_comment;
* 2611291 (ctoapi_test_v3.xlsx) adds visit_time, starttime_local_text and field_comments
ck "form from the server: codebook of the version in use now" r(N) == cond("`sv'" == "2611291", 28, cond("`sv'" == "2611281", 25, 24))
info form from the server: version `sv', login used: `r(route)' (api = the API login was enough; console = web-console login), versions on the server: `vers'
if `: word count `vers'' >= 2 {
    local old : word 2 of `vers'
    try "an earlier version from the server" : ctoapi form `form', frame(cbs) replace nosummary version(`old')
    ck "version(): the earlier version is read" "`r(server_version)'" == "`old'"
    if "`old'" == "2611271" ck "version(): the earlier version has its own items (24)" r(N) == 24
    info earlier version `old' from the server: `r(N)' items
    capture noisily ctoapi form `form', clear version(1)
    ck "version(): an unknown version is refused" _rc == 198
}
else info only one version of `form' on the server; to test version(), upload realserver/ctoapi_test_v2.xlsx to the same form (Design tab) and run this again
try "data with xlsform(server)" : ctoapi data `form', clear since(2000-01-01) xlsform(server) nosummary
ck "xlsform(server): every column matched" r(n_unmatched) == 0
local l : variable label age
ck "xlsform(server): question text as label" `"`l'"' == "Respondent age"
try "long CSV with linked repeat frames" : ctoapi data `form', clear format(longcsv) allrepeats link replace
ck "links: every member row has its submission" r(N_orphans) == 0
info links: `r(links)'
try "export(csv json xlsx)" : ctoapi data `form', clear since(2000-01-01) export(csv json xlsx) exportdir(`"`tmp'/exports"') nosummary
ck "export: three files" `: word count `r(exported)'' == 3

* ---------------------------------------------------------------- attachments
use `"`tmp'/wide.dta"', clear
quietly count if photo != ""
local nphoto = r(N)
if `nphoto' == 0 info no photos in the submissions, so photo downloads not checked
else {
try "photos" : ctoapi attachments photo if photo != "", form(`form') saving(`"`tmp'/media"') generate(file_) verbose
info photos: fetched with GET, the route for forms that are not encrypted (see the [ctoapi] lines above)
ck "all photos downloaded" r(downloaded) == `nphoto' & r(failed) == 0
quietly count if file_photo != ""
ck "local photo paths stored" r(N) == `nphoto'
* readable file names: the household and visit date in the name, one folder per region
capture confirm variable hhid visit_date region
if _rc info no hhid, visit_date and region in the data, so name() and folders() not checked
else {
    try "photos with name() and folders()" : ctoapi attachments photo if photo != "", form(`form') saving(`"`tmp'/named"') name(hhid visit_date) folders(region) generate(named_)
    ck "name(): all photos downloaded under their new names" r(downloaded) == `nphoto' & r(failed) == 0
    local okfiles 0
    forvalues i = 1/`=_N' {
        if named_photo[`i'] != "" {
            capture confirm file `"`=named_photo[`i']'"'
            if !_rc local ++okfiles
        }
    }
    ck "name(): every stored path points at a file" `okfiles' == `nphoto'
    quietly levelsof named_photo if named_photo != "", local(nms)
    info name(): first photo saved as `: word 1 of `nms''
    * folders named by a value label (answer labels from the form on the server), with the
    * saving() folder typed from the home folder with backslashes
    quietly ctoapi data `form', clear since(2000-01-01) xlsform(server) nosummary
    quietly ds, has(vallabel)
    local lv : word 1 of `r(varlist)'
    local P2 = subinstr(`"`tmp'"', "/", "\", .)
    if `tmphome' local P2 = "~" + subinstr(substr(`"`tmp'"', strlen(`"`home'"') + 1, .), "/", "\", .)
    if "`lv'" == "" info no variable with answer labels in the data, so folders() by a label not checked
    else {
        capture noisily ctoapi attachments photo if photo != "", form(`form') saving(`"`P2'\labelled"') folders(`lv') generate(lab_)
        local okd = _rc == 0 & r(downloaded) == `nphoto' & r(failed) == 0
        ck "folders() by a value label, saving() typed with ~ and backslashes" `okd'
        local okfiles 0
        capture confirm string variable lab_photo
        if !_rc {
            forvalues i = 1/`=_N' {
                if lab_photo[`i'] != "" & strpos(lower(lab_photo[`i']), lower(`"`tmp'/labelled/"')) == 1 {
                    capture confirm file `"`=lab_photo[`i']'"'
                    if !_rc local ++okfiles
                }
            }
            quietly levelsof lab_photo if lab_photo != "", local(nms)
            info folders(`lv'): first photo saved as `: word 1 of `nms''
        }
        ck "folders() by a value label: every file is where the stored path says" `okfiles' == `nphoto'
    }
    use `"`tmp'/wide.dta"', clear
}
}
quietly count if text_audit != ""
local naudit = r(N)
if `naudit' == 0 info no text audit files in the submissions, so text audit downloads not checked
else {
    try "text audits" : ctoapi attachments text_audit, form(`form') saving(`"`tmp'/audits"') generate(file_)
    ck "text audits downloaded" r(downloaded) == `naudit' & r(failed) == 0
    quietly levelsof file_text_audit if file_text_audit != "", local(tas)
    local ta : word 1 of `tas'
    preserve
    capture quietly import delimited using `"`ta'"', clear varnames(1)
    local rc = _rc
    ck "a text audit file reads as CSV" `rc' == 0 & _N > 0
    * the columns ctoapi paradata reads (they depend on the form's text audit settings)
    if !`rc' {
        quietly ds
        info text audit columns: `r(varlist)' (`=_N' `=cond(_N == 1, "row", "rows")' in the first file)
    }
    restore
}
try "types(png)" : ctoapi attachments photo, form(`form') saving(`"`tmp'/png"') types(png)
ck "types() skips other file types" r(downloaded) == 0

* ---------------------------------------------------------------- clocks and comments
* every end time must fall shortly (under an hour) before the moment the server received
* the submission: proof that the device's times and the server's times are on one clock, UTC.
* Times on another clock would be off by whole hours (5 hours for Washington in winter).
use `"`tmp'/wide.dta"', clear
quietly generate double _gap = (SubmissionDate - endtime) / 1000 if !missing(SubmissionDate, endtime)
quietly count if !missing(_gap)
local ngap = r(N)
quietly count if _gap < -5 | (_gap > 3600 & !missing(_gap))
local nbad = r(N)
quietly summarize _gap
if `ngap' > 0 {
    ck "end times are on the same clock as SubmissionDate (UTC)" `nbad' == 0
    info clocks: from end time to SubmissionDate took `=string(r(min), "%9.0f")' to `=string(r(max), "%9.0f")' seconds (`ngap' submissions)
}
drop _gap
* the browser's own clock at the start (v3 form): its gap to starttime gives the time zone,
* rounded to the nearest quarter-hour, as timezone(variable) does
capture confirm string variable starttime_local_text
if !_rc {
    quietly generate double _loc = clock(starttime_local_text, "YMDhms")
    quietly generate double _off = (_loc - starttime) / 60000 if !missing(_loc, starttime)
    quietly generate double _q = round(_off / 15) * 15
    quietly generate double _res = abs(_off - _q) * 60
    quietly count if !missing(_off)
    if r(N) == 0 info browser clock: starttime_local_text is empty (fill the v3 form to test it)
    else {
        quietly summarize _q
        local qmin = r(min)
        local qmax = r(max)
        quietly summarize _res
        local hm = strtrim(string(floor(abs(`qmax') / 60), "%9.0f")) + ":" + string(mod(abs(`qmax'), 60), "%02.0f")
        info browser clock: time zone UTC`=cond(`qmax' < 0, "-", "+")'`hm' from starttime_local_text (`=cond(`qmin' == `qmax', "the same for every submission", "differs between submissions")'); off a quarter-hour by at most `=string(r(max), "%9.0f")' seconds
        ck "browser clock gap is a real time zone (within a minute of a quarter-hour)" r(max) <= 60
    }
    drop _loc _off _q _res
}
else info browser clock: no starttime_local_text column (upload realserver/ctoapi_test_v3.xlsx to test it)
* a time-only answer: which clock is it on? The v3 question asks for the time shown on your clock.
capture confirm variable visit_time
if !_rc {
    capture confirm string variable visit_time
    local vtype = cond(_rc, "a number", "text")
    quietly count if !missing(visit_time)
    if r(N) == 0 info time-only answer: visit_time is empty (fill the v3 form to test it)
    else {
        * the newest submission that has an answer
        quietly generate byte _has = !missing(visit_time)
        gsort -_has -SubmissionDate
        drop _has
        local vt = visit_time[1]
        info time-only answer: visit_time arrives as `vtype', e.g. `vt'
        capture confirm string variable visit_time
        if !_rc & `"`vt'"' != "" {
            local vmin = mod(clock(`"`=visit_time[1]'"', "hms") / 60000, 1440)
            local umin = mod(starttime[1] / 60000, 1440)
            capture confirm string variable starttime_local_text
            local lmin .
            if !_rc local lmin = mod(clock(starttime_local_text[1], "YMDhms") / 60000, 1440)
            local du = min(abs(`vmin' - `umin'), 1440 - abs(`vmin' - `umin'))
            local dl = cond(missing(`lmin'), ., min(abs(`vmin' - `lmin'), 1440 - abs(`vmin' - `lmin')))
            if missing(`vmin') info time-only answer: could not read `vt' as a time
            else info time-only answer: `=round(`du')' minutes from the start time in UTC, `=cond(missing(`dl'), "unknown", string(round(`dl')))' minutes from the browser's own clock (the smaller one is its clock)
        }
    }
}
else info time-only answer: no visit_time column (upload realserver/ctoapi_test_v3.xlsx to test it)
* comments (v3 form): one CSV file per submission, from the comments field
capture confirm variable field_comments
if !_rc {
    * an entirely empty column may arrive as a number, so missing() rather than == ""
    quietly count if !missing(field_comments)
    if r(N) == 0 info comments: no comments entered (add one in the v3 form: Options at the top of the screen, then Add comment)
    else {
        try "comments files" : ctoapi attachments field_comments if !missing(field_comments), form(`form') saving(`"`tmp'/comments"') generate(file_)
        quietly levelsof file_field_comments if file_field_comments != "", local(cfs)
        local cf : word 1 of `cfs'
        preserve
        capture quietly import delimited using `"`cf'"', clear varnames(1) bindquote(strict)
        local rc = _rc
        ck "a comments file reads as CSV" `rc' == 0
        if !`rc' {
            quietly ds
            info comments file columns: `r(varlist)' (`=_N' `=cond(_N == 1, "row", "rows")' in the first file)
        }
        restore
    }
}
else info comments: no field_comments column (upload realserver/ctoapi_test_v3.xlsx to test it)
* ---------------------------------------------------------------- local times, paradata, comments
use `"`tmp'/wide.dta"', clear
try "rezone to Washington time" : ctoapi rezone, to(America/New_York)
capture confirm variable SubmissionDate_local
if !_rc {
    * Washington is 5 hours behind UTC in winter and 4 in summer
    quietly generate double _h = (SubmissionDate - SubmissionDate_local) / 3600000
    quietly count if !inlist(_h, 4, 5) & !missing(_h)
    ck "rezone: local copies are 4 or 5 hours behind UTC (Washington)" r(N) == 0
    drop _h
}
capture confirm variable visit_time_local
if !_rc {
    quietly levelsof visit_time_local if visit_time_local != "", local(vl) clean
    local v1 : word 1 of `vl'
    info time-only answer on the Washington clock: `v1' (24-hour clock)
}
use `"`tmp'/wide.dta"', clear
try "paradata" : ctoapi paradata text_audit, form(`form') frame(pd) replace enumerator(deviceid)
if !$ct_rc {
    ck "paradata: question visits stacked" r(N) > 0 & r(files) > 0
    info paradata: `r(N)' visits from `r(files)' text audits; `r(N_rushed)' of `r(N_counted)' under `r(rushed)' seconds
    capture frame drop pd
}
capture confirm string variable field_comments
if !_rc {
    quietly count if !missing(field_comments)
    if r(N) > 0 {
        try "comments" : ctoapi comments field_comments, form(`form') frame(cm) replace
        if !$ct_rc {
            ck "comments: one row per comment" r(N) >= 1
            frame cm: local f1 = field[1]
            info comments: `r(N)' `=cond(r(N) == 1, "comment", "comments")'; the first is on question `f1'
            capture frame drop cm
        }
    }
}
info sensors: not tested on this server (sensor streams need SurveyCTO Collect on an Android phone); checked on SurveyCTO's own test files instead
}

* ---------------------------------------------------------------- encrypted form
if `has_secure' {
    try "encrypted form, no key" : ctoapi data `sform', clear since(2000-01-01)
    local ns = r(N)
    if `ns' == 0 info encrypted form: no submissions yet; submit its web form a few times to test it
    else {
        capture confirm variable age
        local rc = _rc
        ck "encrypted form without key: metadata only" `rc' != 0
        try "encrypted form with key" : ctoapi data `sform', clear since(2000-01-01) key(`"`rsdir'/ctoapi_test_PRIVATE_key.pem"')
        capture confirm variable age
        local rc = _rc
        ck "encrypted form with key: all fields" `rc' == 0
        try "encrypted v2 submissions" : ctoapi data `sform', clear format(submissions) key(`"`rsdir'/ctoapi_test_PRIVATE_key.pem"')
        ck "encrypted v2 submissions" r(N) == `ns'
        ctoapi data `sform', clear since(2000-01-01) key(`"`rsdir'/ctoapi_test_PRIVATE_key.pem"')
        capture confirm variable photo
        if !_rc {
            quietly count if photo != ""
            if r(N) > 0 {
                try "encrypted photos" : ctoapi attachments photo if photo != "", form(`sform') saving(`"`tmp'/smedia"') key(`"`rsdir'/ctoapi_test_PRIVATE_key.pem"') verbose
                ck "encrypted photos downloaded" r(failed) == 0
            }
        }
    }
}
else info encrypted form: `sform' not uploaded, so not tested

* ---------------------------------------------------------------- server dataset (scratch, deleted at the end)
local ds = "ctoapi_scratch_" + substr("`stamp'", -6, .)
try "dataset create" : ctoapi dataset create `ds', type(data) title("ctoapi scratch (safe to delete)") uniquefield(hhid)
if $ct_rc info dataset checks skipped because the scratch dataset could not be created
else {
quietly import delimited using `"`rsdir'/hhlist.csv"', clear stringcols(_all)
replace village = village + " " + "x" * 300 in 1          // over 255 characters: SurveyCTO cuts it
try "dataset upload (append)" : ctoapi dataset upload `ds'
ck "30 rows uploaded" r(rows_added) == 30
info dataset upload: values over 255 characters cut by the server: `r(values_truncated)'
replace region = "Changed" in 2
keep in 1/3
replace hhid = "999" in 3
try "dataset upload (merge)" : ctoapi dataset upload `ds', mode(merge) joinfield(hhid)
ck "merge: 1 added" r(rows_added) == 1
info merge reported `r(rows_updated)' updated (expected 2; SurveyCTO may count unchanged rows too)
try "dataset info" : ctoapi dataset info `ds'
ck "dataset has 31 records" r(totalrecords) == 31
try "dataset get" : ctoapi dataset get `ds', clear
ck "dataset get: 31 rows" r(N) == 31
capture confirm string variable hhid
local rc = _rc
ck "dataset hhid kept as text" `rc' == 0
try "record add" : ctoapi record add `ds', values("hhid=500" "region=Test")
try "record get" : ctoapi record get `ds', recordid(500)
ck "record get" strpos(`"`r(json)'"', "Test") > 0
try "record update" : ctoapi record update `ds', recordid(500) values("region=Updated")
try "record upsert" : ctoapi record upsert `ds', recordid(501) values("region=New")
try "record list" : ctoapi record list `ds', clear
ck "record list: 33 records" r(N) == 33
try "record search" : ctoapi record search `ds', clear filters("region eq Updated")
ck "record search finds the updated record" r(N) == 1
try "record delete" : ctoapi record delete `ds', recordid(501) confirm
try "dataset purge" : ctoapi dataset purge `ds', confirm
capture noisily ctoapi dataset info `ds'
ck "purge empties the dataset" r(totalrecords) == 0
try "dataset delete" : ctoapi dataset delete `ds', confirm
capture ctoapi dataset info `ds'
local rc = _rc
ck "scratch dataset is gone" inlist(`rc', 601, 672)
info a deleted or missing dataset gives r(`rc') (601 = the server said 404 not found, 672 = it said 403 access denied)
}

* ---------------------------------------------------------------- users, roles, groups (read only)
try "users list" : ctoapi users list, clear
ck "at least one user" r(N) >= 1
capture confirm variable username
if !_rc {
    local myrole ""
    capture quietly levelsof roleId if username == `"`me'"', local(myrole) clean
    if `"`myrole'"' != "" {
        try "role permissions" : ctoapi role `myrole'
        info your role is `myrole'
    }
}
try "users get" : ctoapi users get `me'
foreach what in roles groups teams datasets workflows {
    capture noisily ctoapi list `what', clear
    if _rc info list `what' refused with r(`=_rc') (the plan or your role may not allow it)
    else info list `what': `r(N)'
}

* ---------------------------------------------------------------- workflow profiles (SurveyCTO 2.86 and later)
* Makes one test profile and removes it. Nothing is attached to a role that has users: the attach test runs only
* when a role with the ID ctoapi_test_role exists (make it on the Configure tab and give it to nobody).
capture noisily ctoapi workflow list, clear
if _rc {
    info workflow profiles could not be listed, r(`=_rc') (an older server, the plan or your role); their tests were skipped
}
else {
    local wf0 = r(N)
    local wname "ctoapi test `stamp'"
    capture noisily ctoapi workflow create, name("`wname'") description("made by the ctoapi test; safe to delete")
    local wrc = _rc
    local wid `"`r(id)'"'
    ck "workflow: create a profile" `wrc' == 0 & `"`wid'"' != ""
    if `wrc' {
        info creating a workflow profile was refused with r(`wrc') (see the server's sentence above; a server that still uses default device configurations gives 677)
    }
    else {
        capture noisily ctoapi workflow get `wid'
        ck "workflow: get returns id, name and version" "`r(id)'" == "`wid'" & `"`r(name)'"' == "`wname'" & "`r(version)'" == "1"
        info workflow get: editable = `r(editable)' (1 = you may change it)
        capture noisily ctoapi workflow update `wid', description("changed by the test") expectedversion(1)
        ck "workflow: update based on the current version" _rc == 0 & "`r(version)'" == "2"
        capture noisily ctoapi workflow update `wid', description("should be refused") expectedversion(1)
        local erc = _rc
        ck "workflow: update based on an old version is refused" `erc' == 677
        * the phone setup: SurveyCTO says this part works on every plan
        tempname wfh
        quietly file open `wfh' using `"`tmp'/wf_setup.json"', write text replace
        file write `wfh' `"{"mobile":{"setup":{"form_ids":["`form'"],"include_cases_dataset":false,"extra_instructions":"ctoapi test"}}}"' _n
        file close `wfh'
        capture noisily ctoapi workflow update `wid', config(`"`tmp'/wf_setup.json"')
        local src = _rc
        if `src' info setting the phone setup (mobile.setup) was refused with r(`src')
        else {
            capture noisily ctoapi workflow get `wid'
            ck "workflow: the phone setup is stored" strpos(`"`r(config)'"', "extra_instructions") > 0
        }
        * a web setting: needs a plan that includes workflow profiles
        quietly file open `wfh' using `"`tmp'/wf_web.json"', write text replace
        file write `wfh' `"{"ui_messages":{"empty_cases_message":"ctoapi test"}}"' _n
        file close `wfh'
        capture noisily ctoapi workflow update `wid', config(`"`tmp'/wf_web.json"')
        local prc = _rc
        if `prc' == 672 info web settings of a workflow profile are not enabled on this server (r(672)); phone setup and device settings work on every plan
        else if `prc' == 0 info web settings of a workflow profile are enabled on this server
        else info changing a web setting of a workflow profile gave r(`prc')
        * attach, look up and detach, only on a role made for the test
        capture noisily ctoapi list roles, clear
        local hasrole = 0
        capture confirm variable id
        if !_rc {
            quietly count if id == "ctoapi_test_role"
            local hasrole = r(N) > 0
        }
        if !`hasrole' info no role with the ID ctoapi_test_role: attach, detach and role were not tested (make that role, with no users, to test them)
        else {
            capture noisily ctoapi workflow attach `wid', role(ctoapi_test_role)
            ck "workflow: attach to the test role" _rc == 0
            capture noisily ctoapi workflow role ctoapi_test_role
            ck "workflow: the role reports its profile" "`r(id)'" == "`wid'"
            capture noisily ctoapi workflow delete `wid', confirm
            local drc = _rc
            ck "workflow: a profile in use cannot be deleted" `drc' == 677
            capture noisily ctoapi workflow detach, role(ctoapi_test_role)
            ck "workflow: detach" _rc == 0
            capture noisily ctoapi role ctoapi_test_role
        }
        capture noisily ctoapi workflow delete `wid', confirm
        capture noisily ctoapi workflow list, clear
        ck "workflow: the test profile is removed" r(N) == `wf0'
    }
}

* ---------------------------------------------------------------- printable copy and mail-merge template
* These two files come from the server's website, not from its published API.
capture noisily ctoapi form `form', printable rules saving(`"`tmp'/print"')
local prc = _rc
local pfile `"`r(file)'"'
local proute `"`r(route)'"'
local pn `"`r(nfiles)'"'
capture confirm file `"`pfile'"'
ck "printable copy of `form' saved" `prc' == 0 & _rc == 0
if `prc' == 0 info printable copy: `pn' file(s), login used: `proute' (api = the API login was enough, console = the website login was needed)
else info printable copy refused with r(`prc')
capture noisily ctoapi form `form', mailmerge saving(`"`tmp'/print"')
local mrc = _rc
local mfile `"`r(file)'"'
local mroute `"`r(route)'"'
capture confirm file `"`mfile'"'
ck "mail-merge template of `form' saved" `mrc' == 0 & _rc == 0
if `mrc' == 0 info mail-merge template: login used: `mroute'
else info mail-merge template refused with r(`mrc')
* Optional: the form ctoapi_test_groups (in this folder) has no attached files, so the server sends its
* printable copy as one web page, not as a zip file. It also has groups of its own, for groupnames.
if !`has_groups' info no form ctoapi_test_groups on the server: the printable copy of a form without attached files was not tested (upload ctoapi_test_groups.xlsx to test it)
else {
    capture noisily ctoapi form ctoapi_test_groups, mailmerge groupnames saving(`"`tmp'/print"')
    local grc = _rc
    capture confirm file `"`r(file)'"'
    ck "form with groups: mail-merge template with group names saved" `grc' == 0 & _rc == 0
    capture noisily ctoapi form ctoapi_test_groups, printable rules saving(`"`tmp'/print"')
    local grc = _rc
    local gfile `"`r(file)'"'
    local gn `"`r(nfiles)'"'
    capture confirm file `"`gfile'"'
    ck "form without attached files: printable copy saved" `grc' == 0 & _rc == 0
    if `grc' == 0 info printable copy of a form without attached files: `gn' file(s), saved as `gfile'
}

* ---------------------------------------------------------------- 1.5.0: more files about a form
* SurveyCTO's own import do-file, the two other mail-merge templates, and the form's attached files
capture noisily ctoapi form `form', dotemplate saving(`"`tmp'/files150"')
local trc = _rc
local tfile `"`r(file)'"'
capture confirm file `"`tfile'"'
ck "SurveyCTO's import do-file of `form' saved" `trc' == 0 & _rc == 0 & strpos(`"`tfile'"', "import_`form'.do") > 0
foreach k in names labels {
    capture noisily ctoapi form `form', mailmerge fields(`k') saving(`"`tmp'/files150/mm_`k'"')
    local mrc = _rc
    capture confirm file `"`r(file)'"'
    ck "mail-merge template of `form' with fields(`k') saved" `mrc' == 0 & _rc == 0
}
capture noisily ctoapi form `form', attached saving(`"`tmp'/files150/attached"')
local arc = _rc
local adl = r(downloaded)
local aat `"`r(attached)'"'
capture confirm file `"`tmp'/files150/attached/hhlist.csv"'
ck "attached file of `form' (hhlist.csv) downloaded" `arc' == 0 & _rc == 0 & `adl' >= 1
if `arc' == 0 info files attached to `form': `aat'; login used: `r(route)'
capture noisily ctoapi form `form', attached saving(`"`tmp'/files150/attached"')
ck "attached file already there is left alone" _rc == 0 & r(downloaded) == 0 & r(skipped) >= 1
capture noisily ctoapi form `form', printable language(Klingon) saving(`"`tmp'/files150"')
ck "language() on a form with no named languages, or with another language, is refused" _rc == 198

* the two documents ctoapi writes itself
capture noisily ctoapi form `form', review saving(`"`tmp'/files150"')
local rrc = _rc
local rrows = r(n_rows)
capture confirm file `"`r(file)'"'
ck "review document of `form' written" `rrc' == 0 & _rc == 0 & `rrows' > 5
capture noisily ctoapi form `form', dofile(`"`tmp'/files150/labels.do"')
local drc = _rc
ck "labelling do-file of `form' written" `drc' == 0
* run it on data downloaded without the form: the questions must get their labels
ctoapi data `form', clear nosummary
capture noisily do `"`tmp'/files150/labels.do"'
local drc = _rc
local l : variable label hhid
ck "labelling do-file runs on the downloaded data and labels hhid" `drc' == 0 & `"`l'"' != "" & `"`l'"' != "hhid"
info after the labelling do-file, hhid is labelled: `l'

* one dataset for each level, on the form with a repeat group inside a repeat group
foreach fr in rep_members rep_plots rep_assets {
    capture frame drop `fr'
}
capture noisily ctoapi data `form', clear bylevel nosummary
local brc = _rc
local blv `"`r(levels)'"'
local nlev = r(n_levels)
ck "bylevel on `form' runs" `brc' == 0 & `nlev' >= 2
if `brc' == 0 {
    info bylevel on `form': levels `blv'
    capture frame rep_members: isid submission_key members_no
    ck "bylevel: submission_key and members_no identify a member row" _rc == 0
    capture frame rep_members: confirm variable hhid
    ck "bylevel: a member row carries hhid from its submission" _rc == 0
    capture frame rep_plots: describe, short
    if !_rc {
        frame rep_plots: local np = _N
        if `np' > 0 {
            capture frame rep_plots: isid submission_key members_no plots_no
            ck "bylevel: submission, member number and plot number identify a plot row" _rc == 0
            capture frame rep_plots: confirm variable hhid member_name
            ck "bylevel: a plot row carries its member's name and its submission's hhid" _rc == 0
        }
        else info the plots repeat group of `form' has no rows yet, so its level was not checked
    }
}
foreach fr in rep_members rep_plots rep_assets {
    capture frame drop `fr'
}
capture noisily ctoapi data `form', clear since(2000-01-01) nosummary dropempty
local erc = _rc
local ekd `"`r(k_dropped)'"'
local edl `"`r(dropped)'"'
ck "dropempty runs" `erc' == 0
if `erc' == 0 info dropempty on `form' dropped `ekd' column(s): `edl'

* Optional: the form ctoapi_test_lang (in this folder): six languages, a repeat group inside a repeat
* group (plots inside members) and one beside them (assets). Enter the two submissions described in
* this folder's README (households 501 and 502) for the last checks.
if !`has_lang' info no form ctoapi_test_lang on the server: languages and side-by-side repeat groups were not tested (upload ctoapi_test_lang.xlsx to test them)
else {
    local li 0
    foreach lg in "English" "Français" "Hindi" "Urdu" "العربية" "中文" {
        local ++li
        capture noisily ctoapi form ctoapi_test_lang, printable rules language("`lg'") saving(`"`tmp'/files150/print_`li'"')
        local lrc = _rc
        local lgot `"`r(language)'"'
        capture confirm file `"`r(file)'"'
        ck "printable copy in `lg'" `lrc' == 0 & _rc == 0 & `"`lgot'"' == "`lg'"
    }
    capture noisily ctoapi form ctoapi_test_lang, printable language(urdu) saving(`"`tmp'/files150/print_lower"')
    ck "language(): capital letters do not matter" _rc == 0 & "`r(language)'" == "Urdu"
    capture noisily ctoapi form ctoapi_test_lang, printable language(Klingon) saving(`"`tmp'/files150"')
    ck "language(): one the form does not have is refused" _rc == 198
    capture noisily ctoapi form ctoapi_test_lang, dotemplate language("Français") saving(`"`tmp'/files150/tmpl_fr"')
    ck "import do-file in French" _rc == 0 & "`r(language)'" == "Français"
    foreach lg in "English" "Urdu" "中文" {
        local ++li
        capture noisily ctoapi form ctoapi_test_lang, review language("`lg'") saving(`"`tmp'/files150/review_`li'"')
        local lrc = _rc
        capture confirm file `"`r(file)'"'
        ck "review document in `lg'" `lrc' == 0 & _rc == 0 & r(n_repeats) == 3
    }
    capture noisily ctoapi form ctoapi_test_lang, attached saving(`"`tmp'/files150/att_none"')
    ck "a form with no attached files: nothing to download, no error" _rc == 0 & r(nfiles) == 0

    foreach fr in rep_members rep_plots rep_assets {
        capture frame drop `fr'
    }
    capture noisily ctoapi data ctoapi_test_lang, clear bylevel xlsform(server) language("Français") nosummary
    local brc = _rc
    local nlev = r(n_levels)
    local nsub = _N
    if `brc' != 0 | `nsub' == 0 info ctoapi_test_lang has no submissions yet (or bylevel failed with r(`brc')), so its level datasets were not checked
    else {
        ck "bylevel on the six-language form: four levels" `nlev' == 4
        local mt : char meta_instanceID[ctoapi_type]
        ck "long format: meta-instanceID is known as a column SurveyCTO adds" "`mt'" == "surveycto column"
        * a household ID made of digits only may arrive as a number: compare it as text everywhere
        foreach fr in `c(frame)' rep_members rep_plots rep_assets {
            capture frame `fr': confirm numeric variable hhid
            if !_rc frame `fr': quietly tostring hhid, replace
        }
        local l : variable label region
        ck "labels in the language asked for (French)" `"`l'"' == "Région"
        capture frame rep_plots: isid submission_key members_no plots_no
        ck "bylevel: a plot row is identified by submission, member number and plot number" _rc == 0
        capture frame rep_assets: confirm variable members_no
        ck "bylevel: assets, beside members, has no member number" _rc != 0
        * the two submissions the README asks for: households 501 and 502
        quietly count if inlist(hhid, "501", "502")
        if r(N) == 2 & `nsub' == 2 {
            frame rep_members: local nm = _N
            frame rep_plots: local np = _N
            frame rep_assets: local na = _N
            ck "bylevel: 3 members, 3 plots and 2 assets from the two submissions" `nm' == 3 & `np' == 3 & `na' == 2
            frame rep_plots: quietly count if member_name == "Amina" & hhid == "501" & members_no == 2 & inlist(plots_no, 1, 2)
            local a1 = r(N)
            frame rep_plots: quietly count if member_name == "Grace" & hhid == "502" & members_no == 1 & plots_no == 1 & abs(plot_size - 0.8) < 0.0001
            ck "bylevel: Amina's two plots and Grace's one carry the right member and household" `a1' == 2 & r(N) == 1
            frame rep_assets: quietly count if hhid == "501" & inlist(asset_name, "Bicycle", "Radio")
            ck "bylevel: both assets belong to household 501" r(N) == 2
            quietly count if (hhid == "501" & _count_members == 2 & _count_plots == 2 & _count_assets == 2) | (hhid == "502" & _count_members == 1 & _count_plots == 1 & _count_assets == 0)
            ck "bylevel: each submission counts its members, plots and assets" r(N) == 2
            frame rep_members: quietly count if member_name == "Yusuf" & _count_plots == 0
            ck "bylevel: a member with no plots has a count of 0 and no plot rows" r(N) == 1
        }
        else info ctoapi_test_lang does not hold exactly the two submissions 501 and 502 (it has `nsub'), so their values were not checked
    }
    foreach fr in rep_members rep_plots rep_assets {
        capture frame drop `fr'
    }
}

* ---------------------------------------------------------------- tidy up
ctoapi disconnect
clear
foreach fr in rep_members rep_plots rep_assets cb cbs {
    capture frame drop `fr'
}
local subs : dir `"`tmp'"' dirs "*"
foreach s of local subs {
    * photos sorted into folders sit one level further down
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

* ---------------------------------------------------------------- summary
di _n as txt "{hline 70}"
di as txt "ctoapi real-server tests: " as res $ct_pass as txt " passed, " as res $ct_fail as txt " failed"
if $ct_fail > 0 di as err "Failed: $ct_failed"
di _n as txt "What the server told us (please send these lines back):"
forvalues i = 1/$ct_ninfo {
    di as res `"  - ${ct_info`i'}"'
}

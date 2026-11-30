* daily_monitoring.do
* Run this each morning while the survey is in the field. Each run adds only the new
* submissions to one file and prints a summary of fieldwork so far.
* Edit the four lines under "settings", then run the whole file.

version 17

* ---------------------------------------------------------------- settings
local credentials "C:/Users/me/secrets/scto.txt"   // your credentials file (see docs/01-connect.md)
local form        "household_survey"               // the form ID, from SurveyCTO's Design tab
local enumerator  "enum_id"                        // the variable that identifies the interviewer
local respondent  "hhid"                           // your own respondent or household ID
local target      1200                             // planned number of interviews

* ---------------------------------------------------------------- update the file
ctoapi connect, credentials("`credentials'")

ctoapi sync `form' using "data/`form'.dta", clear ///
    xlsform(server) enumerator(`enumerator') respid(`respondent') target(`target') ///
    export(xlsx) exportdir("exports")

* ---------------------------------------------------------------- things to follow up
* 1. respondent IDs that occur more than once
if r(N_dupid) > 0 {
    display as error "Duplicate `respondent': `r(dupids)'"
    duplicates tag `respondent', generate(_dup)
    list `respondent' `enumerator' SubmissionDate if _dup > 0, sepby(`respondent')
    drop _dup
}

* 2. very short interviews (starttime and endtime are in thousandths of a second)
capture confirm variable starttime endtime
if !_rc {
    tempvar minutes
    generate double `minutes' = (endtime - starttime) / 60000
    format `minutes' %6.1f
    list `respondent' `enumerator' `minutes' if `minutes' < 15, noobs
}

ctoapi disconnect

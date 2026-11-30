* interview_quality.do
* Time spent on each question, from the text audits. The form needs a "text audit" field.

version 17

local credentials "C:/Users/me/secrets/scto.txt"
local form        "household_survey"
local audit       "text_audit"     // the variable holding the text-audit file names
local enumerator  "enum_id"

ctoapi connect, credentials("`credentials'")
ctoapi data `form', clear nosummary

* one row per time a question was on screen, in the frame "visits"
ctoapi paradata `audit', form(`form') frame(visits) replace ///
    enumerator(`enumerator') xlsform(server)

* share of very quick visits (under 2 seconds) by enumerator
frame visits {
    generate byte quick = seconds < 2 if !missing(seconds)
    table enumerator, statistic(mean quick) statistic(median seconds) nformat(%5.2f)
}

ctoapi disconnect

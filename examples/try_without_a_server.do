* try_without_a_server.do
* A tour of ctoapi on the built-in practice server. Needs no SurveyCTO account,
* and nothing leaves your computer. Run it line by line.

version 17

ctoapi_mock start
ctoapi connect, server(http://localhost:8765) username(tester) password(secret)

ctoapi list forms, clear
list

* submissions, with the monitoring summary
ctoapi data household, clear enumerator(deviceid) respid(hhid) target(10)

* household members in their own table, linked to their households
ctoapi data household, clear format(longcsv) allrepeats link replace
frame rep_members: list in 1/5

* photos with readable names
ctoapi data household, clear nosummary
ctoapi attachments photo, form(household) saving("practice_photos") name(hhid visit_date) folders(deviceid)

* time spent on each question
ctoapi data fieldwork, clear nosummary
ctoapi paradata text_audit, form(fieldwork) frame(visits) replace enumerator(deviceid)

ctoapi disconnect
ctoapi_mock stop

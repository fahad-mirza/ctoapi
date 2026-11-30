* download_and_label.do
* Download a form once, label it from the questionnaire, and save copies.

version 17

local credentials "C:/Users/me/secrets/scto.txt"
local form        "household_survey"

ctoapi connect, credentials("`credentials'")

* the data, labelled from the questionnaire on the server, with a note in the file
* saying when and how it was downloaded
ctoapi data `form', clear xlsform(server) notes ///
    export(xlsx dta) exportdir("exports")

* a codebook of the questionnaire as an Excel file for the team
ctoapi form `form', frame(codebook) replace save("docs/`form'_codebook.xlsx")

describe
ctoapi disconnect

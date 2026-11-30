* photos_by_region.do
* Download the photos of a form with readable names, sorted into one folder per region.
* A second run downloads only photos that are not there yet.

version 17

local credentials "C:/Users/me/secrets/scto.txt"
local form        "household_survey"
local photovar    "photo"          // the variable(s) holding the photo file names

ctoapi connect, credentials("`credentials'")
ctoapi data `form', clear xlsform(server) nosummary

* saved as  photos/<region>/<hhid>_<visit date>_photo_<start of the submission ID>.jpg
ctoapi attachments `photovar', form(`form') saving("photos") ///
    name(hhid visit_date) folders(region) generate(file_)

* photos that could not be downloaded
display "downloaded " r(downloaded) ", already there " r(skipped) ", failed " r(failed)

ctoapi disconnect

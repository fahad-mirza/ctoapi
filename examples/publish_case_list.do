* publish_case_list.do
* Publish a list of households from Stata as a server dataset that forms can read,
* and keep it up to date. Run it again whenever the list changes.

version 17

local credentials "C:/Users/me/secrets/scto.txt"
local dataset     "hh_list"

ctoapi connect, credentials("`credentials'")

* make the dataset the first time only
capture ctoapi dataset info `dataset'
if _rc {
    ctoapi dataset create `dataset', type(data) title("Households to visit") uniquefield(hhid)
}

* add new households and update the ones already there
use "data/sample.dta", clear
keep hhid region village
ctoapi dataset upload `dataset', mode(merge) joinfield(hhid)

ctoapi dataset info `dataset'
ctoapi disconnect

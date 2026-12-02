# 11. Save copies and share

*New to a word on this page? See [Words you will meet](00-words.md).*

Not everyone on a survey team uses Stata. `export()` saves the download in other formats in the same step.

```stata
ctoapi data household, clear export(csv xlsx dta) exportdir("exports")
```

```
Saved 3 files:
  C:/Users/me/project/exports/household_20261129_213201.csv
  C:/Users/me/project/exports/household_20261129_213201.xlsx
  C:/Users/me/project/exports/household_20261129_213201.dta
```

**What the output means**

- Each file is named after the form, with the date and time of the download on your computer's clock (here 29 November 2026, 21:32:01). Yesterday's file is never overwritten, so you keep a history.
- `r(exported)` holds the file names, so a do-file can attach or copy them.

| Format | What is in it |
|---|---|
| `csv` | The data exactly as SurveyCTO sends it |
| `json` | The same, in JSON, for programmers |
| `xlsx` | An Excel workbook: the data, a sheet describing the variables, and a sheet per repeat group |
| `dta` | A Stata file with labels (and one file per repeat group with `format(longcsv)`) |

## With labels from the questionnaire

```stata
ctoapi data household, clear xlsform(server) export(xlsx dta) exportdir("exports")
```

The Excel and Stata files then carry the question text.

## With the daily update

```stata
ctoapi sync household using "data/household.dta", clear export(xlsx) exportdir("exports")
```

Every morning the team gets a fresh Excel file of everything collected so far.

## The raw answer from the server

For an audit trail you can keep exactly what the server sent, untouched:

```stata
ctoapi data household, clear raw("archive/household_raw.json")
```

## Record how the data was obtained

```stata
ctoapi data household, clear notes
notes
```

`notes` writes into the dataset when it was downloaded, from which server, and with which settings. Months later, the file itself tells you where it came from.

## Where you save matters

Survey data usually contains personal information. If you export into a folder that a cloud service copies (OneDrive, Dropbox, Google Drive, iCloud), `ctoapi` prints a note so that you can decide whether that is allowed under your data protection plan. `ctoapi` does not encrypt the files it saves; your computer's disk encryption (BitLocker on Windows, FileVault on Mac) is what protects them.

Next: [When something goes wrong](12-troubleshooting.md)

## Reading a csv file back into Stata

An interviewer's note can run over several lines. In the csv file such a note sits inside double quotes and still belongs to one row. Excel, R and Python read that correctly on their own. Stata needs to be told:

```stata
import delimited using "exports/household_20261129_213201.csv", clear ///
    varnames(1) bindquote(strict) maxquotedrows(unlimited) encoding("utf-8")
```

- `bindquote(strict)` keeps a quoted note with line breaks in one row.
- `maxquotedrows(unlimited)` is needed when one note has 20 lines or more; without it Stata stops with "Unmatched quote exceeded 20 lines".

The `.dta` file needs none of this, so prefer it when the reader uses Stata.

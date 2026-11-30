# 3. Monitor a survey in the field

*New to a word on this page? See [Words you will meet](00-words.md).*

The pictures on this page come from the practice server. To follow along, start it and log in first: `ctoapi_mock start`, then `ctoapi connect, server(http://localhost:8765) username(tester) password(secret)`.

Typed in Stata to get the picture below:

```stata
ctoapi sync household using hh.dta, clear ///
    xlsform(server) enumerator(deviceid) respid(hhid) target(5) short(15)
```

![The daily fieldwork check, from one command](images/03-monitoring.png)

*The daily fieldwork check, from one command. Real output from the practice server.*

While a survey is running you want one file that is always up to date, and a quick picture each morning of how fieldwork is going.

## One command a day

```stata
ctoapi connect, credentials("C:/Users/me/secrets/scto.txt")

ctoapi sync household using "data/household.dta", clear ///
    xlsform(server) enumerator(deviceid) respid(hhid) target(1200)
```

- **`sync`** downloads everything the first time. On every later run it downloads only what is new and adds it to `data/household.dta`.
- **`xlsform(server)`** labels the variables from the questionnaire on the server ([guide 4](04-labels-and-forms.md)).
- **`enumerator(deviceid)`** adds a table by enumerator (the person who conducts the interviews). Use the variable that identifies the interviewer in your form.
- **`respid(hhid)`** also checks your own respondent ID (here the household number, `hhid`) for duplicates, meaning the same household interviewed twice.
- **`target(1200)`** shows progress toward the planned sample.

On a later run the first line says what changed:

```
(2 new submissions; 1 saved submission refreshed; 5 in data/household.dta)
```

"Refreshed" is a saved submission that the server sent again; the copy in your file was replaced. It is how `sync` makes sure nothing is missed.

## Reading the summary

The same summary is printed by `ctoapi sync` and `ctoapi data`. This one is from a test on a real SurveyCTO server: 7 interviews, filled in a web browser (so the enumerator shows as "(web)"), with a target of 12.

```
------------------------------------------------------------------------------
 ctoapi data  ctoapi_test                            29 Nov 2026 23:33:10 UTC
------------------------------------------------------------------------------
 Submissions         7   (received after 01 Jan 2000 00:00:00 UTC   target 12: 58.3%)
 Period              28 Nov 2026 03:54:24  to  29 Nov 2026 03:03:32 UTC
 Review status       approved 7   rejected 0
 Form version        2611291: 3   older: 4   <- older version: check these devices
 Duplicates          KEY 0   hhid 1   <- see r(dupids)
 Length (minutes)    median 2.0   shortest 1.6   longest 16.6   under 15 min: 6
                     <- 6 shorter than 15 minutes: check these interviews
------------------------------------------------------------------------------
 Last 7 days (UTC)    Mon 23  Tue 24  Wed 25  Thu 26  Fri 27  Sat 28  Sun 29
                           0       0       0       0       0       4       3
------------------------------------------------------------------------------
 By enumerator                       last day       total  median minutes
   (web)                                    3           7             2.0  <-
   <- at least half of this enumerator's interviews were under 15 minutes
------------------------------------------------------------------------------
 Variables           41   numeric 15   text 21   dates 5   entirely empty 3
 Download            18 KB, compressed, 0.3 s
------------------------------------------------------------------------------
```

A line with `<-` is something to look at.

| Line | What it means | What a survey team does next |
|---|---|---|
| `target 12: 58.3%` | Progress toward `target()` | Compare with the planned pace |
| `Form version ... older: 4` | Four submissions were made with an earlier version of the questionnaire | Ask those enumerators to update the form on their devices |
| `Duplicates ... hhid 1` | One household ID occurs more than once | List them: see below |
| `under 15 min: 6` | Six interviews were shorter than 15 minutes | Review them; change the limit with `short(#)` |
| `Last 7 days` | Submissions per day | A sudden drop can mean a team is stuck or a device is not sending |
| `By enumerator` | For each enumerator: submissions on the last day, in total, and the median interview length | A `<-` marks an enumerator whose typical interview is very short |
| `entirely empty 3` | Three columns have no answer at all | Often a question that is always skipped: check the skip rule |

"Median" is the middle value: half of the interviews were shorter, half longer.

## Act on what you see

Everything in the table is also in `r()`, so your do-file can use it.

```stata
* which household IDs occur twice?
display "`r(dupids)'"
duplicates tag hhid, generate(dup)
list hhid deviceid SubmissionDate if dup > 0

* stop a nightly do-file when duplicates appear
if r(N_dupid) > 0 {
    display as error "duplicate household IDs: `r(dupids)'"
}

* the short interviews
generate minutes = (endtime - starttime) / 60000
list hhid deviceid minutes if minutes < 15
```

`r(by_enum)` and `r(by_day)` are matrices, ready to put in a report:

```stata
matrix list r(by_enum)
```

## Settings worth knowing

| Option | What it does |
|---|---|
| `short(20)` | Count interviews under 20 minutes as short (default 15) |
| `days(14)` | Show the last 14 days (default 7) |
| `review(approved rejected)` | Include rejected submissions |
| `notes` | Write a note into the dataset saying when and how it was downloaded |
| `full` | Download everything again and rebuild the file |
| `export(xlsx)` | Also save a copy for people who do not use Stata; see [guide 11](11-export.md) |

## How sync remembers

The file itself records the time of the last submission, the questionnaire used for labels and the time zone you asked for. So a later run needs only:

```stata
ctoapi sync household using "data/household.dta", clear
```

If a download fails halfway, your saved file is left exactly as it was.

A ready-to-edit version of this page is in [`examples/daily_monitoring.do`](../examples/daily_monitoring.do).

Next: [Labels and the questionnaire](04-labels-and-forms.md)

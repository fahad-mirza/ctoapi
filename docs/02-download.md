# 2. Download submissions

*New to a word on this page? See [Words you will meet](00-words.md).*

The pictures on this page come from the practice server. To follow along, start it and log in first: `ctoapi_mock start`, then `ctoapi connect, server(http://localhost:8765) username(tester) password(secret)`.

Typed in Stata to get the picture below:

```stata
ctoapi data household, clear
```

![One command downloads a form and prints this summary](images/02-download.png)

*One command downloads a form and prints this summary. Real output from the practice server.*

A submission is one completed questionnaire: one row of your data.

```stata
ctoapi data household, clear
```

`household` is the form ID, the short name you see in SurveyCTO's Design tab. (The examples in these guides use the forms of the practice server, so you can run them as they are: see the README.) `clear` replaces the data in memory, as with Stata's `use`.

## What Stata prints

```
------------------------------------------------------------------------------
 ctoapi data  household                              30 Nov 2026 03:09:21 UTC
------------------------------------------------------------------------------
 Submissions         3
 Period              01 Mar 2026 10:15:00  to  04 Mar 2026 13:15:00 UTC
 Review status       approved 3   rejected 0
 Duplicates          KEY 0
 Length (minutes)    median 35.0   shortest 35.0   longest 35.0   under 15 min: 0
------------------------------------------------------------------------------
 Last 7 days (UTC)    Thu 26  Fri 27  Sat 28  Sun 01  Mon 02  Tue 03  Wed 04
                           0       0       0       1       1       0       1
------------------------------------------------------------------------------
 Variables           21   numeric 6   text 11   dates 4
 Download            5 KB, compressed, under 0.1 s
------------------------------------------------------------------------------
```

| Line | What it tells you | What to do with it |
|---|---|---|
| Submissions | How many rows arrived | Compare with what the field team reports |
| Period | The first and the last time a submission reached the server | Check that the dates match the fieldwork |
| Review status | How many are approved and rejected | By default only approved submissions are downloaded; see below |
| Duplicates | Submission IDs (`KEY`) that occur more than once | Should be 0. Anything else needs a look |
| Length (minutes) | How long interviews took, and how many were very short | Very short interviews are a warning sign |
| Last 7 days | Submissions per day, ending on the day of the latest one | A day with 0 in the middle of fieldwork is worth a question |
| Variables | How many columns, by kind | A quick check that numbers arrived as numbers |
| Download | Size and time | For your information |

All times are in UTC, the time standard servers use. [Guide 8](08-time-zones.md) shows how to get local times. Add `nosummary` to skip the table; the numbers are still left in `r()` (stored results, which later commands can use; type `return list` to see them).

## What ctoapi does to the data on the way in

- **Numbers become numbers**, but an ID such as `001` or an 18-digit number stays text, so nothing is lost.
- **Dates become Stata dates** you can calculate with.
- **Long answers are kept whole**, however long.
- **A column name Stata cannot use** (too long, or starting with a digit) gets a usable name, and the original name is kept as the variable's label. `r(renamed)` lists them.

## Choose which submissions

```stata
* also the rejected ones
ctoapi data household, clear review(approved rejected)

* only what arrived after a date and time (UTC)
ctoapi data household, clear since(2026-03-02 11:15:00)
```

SurveyCTO lets you download *all* submissions of a form only once every few minutes. If you ask again too soon, `ctoapi` waits as long as the server says and tells you. For frequent updates use `since()` or, better, `ctoapi sync` ([guide 3](03-monitoring.md)), which never needs the full download twice.

## Encrypted forms

An encrypted form is one whose answers are scrambled on the phone, for sensitive data. Only the private key, a secret file your team made when setting up the form, can unscramble them. If your form is encrypted, give the private key file. Without it you get only the columns SurveyCTO adds itself.

```stata
ctoapi data secure_form, clear key("C:/Users/me/secrets/secure_form_PRIVATE_key.pem")
```

To decrypt (unscramble), SurveyCTO's server needs the key for each request, so `ctoapi` sends it over the encrypted connection. This is how SurveyCTO's API works. "Data security" in `help ctoapi` says more.

## Other layouts

`format()` picks the layout SurveyCTO sends. The default suits most work.

| `format()` | What you get |
|---|---|
| `json` (default) | One row per submission; repeated questions as numbered columns (the "wide" layout) |
| `widecsv` | The same, from SurveyCTO's CSV export |
| `longcsv` | Repeated questions in their own tables, one row per repeat (the "long" layout); see [guide 5](05-repeat-groups.md) |
| `submissions` | The newer layout, where the server can filter and pick columns |

```stata
* let the server send only two columns of the approved submissions
ctoapi data household, clear format(submissions) ///
    filters("reviewStatus eq APPROVED") fields(submissionId age)
```

Read the filter as "review status equals approved" (`eq` is short for "equals"). `fields()` lists the columns you want.

## Keep the data in memory and load into a frame

```stata
ctoapi data household, frame(hh) replace
```

A frame is a second dataset that Stata holds next to the one you are working on.

Next: [Monitor a survey in the field](03-monitoring.md)

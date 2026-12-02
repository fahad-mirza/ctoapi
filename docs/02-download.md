# 2. Download submissions

*New to a word on this page? See [Words you will meet](00-words.md).*

**At the end of this guide you will be able to:** download a form's answers into Stata, read the summary `ctoapi` prints, save the data, and keep one file up to date day after day.

**Before you start:** finish [guide 1](01-connect.md), so that the practice server is running and you are connected. Stata should be working in your project folder.

A *submission* is one completed questionnaire: one row of your data. The practice form `village` has six of them, one for each household interviewed.

## Step 1. Download the form

```stata
ctoapi data village, clear
```

```
------------------------------------------------------------------------------
 ctoapi data  village                                02 Dec 2026 02:29:37 UTC
------------------------------------------------------------------------------
 Submissions         6
 Period              02 Mar 2026 09:32:00  to  06 Mar 2026 14:32:00 UTC
 Review status       approved 6   rejected 0
 Duplicates          KEY 0
 Length (minutes)    median 35.0   shortest 12.0   longest 48.0   under 15 min: 1
                     <- 1 shorter than 15 minutes: check these interviews
------------------------------------------------------------------------------
 Last 7 days (UTC)    Sat 28  Sun 01  Mon 02  Tue 03  Wed 04  Thu 05  Fri 06
                           0       0       2       1       1       1       1
------------------------------------------------------------------------------
 Variables           42   numeric 20   text 18   dates 4   entirely empty 7
 Download            5 KB, compressed, 0.1 s
------------------------------------------------------------------------------
```

`village` is the form ID from guide 1. `clear` replaces the data in memory.

**What to look at**

| Line | What it tells you | What to do with it |
|---|---|---|
| Submissions | How many rows arrived: 6 | Compare with what the field team reports |
| Period | The first and the last time a submission reached the server | Check that the dates match the fieldwork |
| Review status | How many are approved and rejected | By default only approved submissions are downloaded (step 6) |
| Duplicates | Submission IDs (`KEY`) that occur more than once | Should be 0. Anything else needs a look |
| Length (minutes) | How long interviews took. One took 12 minutes | A very short interview is a warning sign; the arrow points it out |
| Last 7 days | Submissions per day, ending on the day of the latest one | A day with 0 in the middle of fieldwork is worth a question |
| Variables | How many columns, by kind; 7 hold nothing at all | A quick check that numbers arrived as numbers |
| Download | Size and time | For your information |

All times are in UTC, the time standard servers use. [Guide 8](08-time-zones.md) shows how to get local times.

## Step 2. Look at the variables that arrived

```stata
describe
```

```
Contains data
 Observations:             6                  SurveyCTO village (json), downloaded 02 Dec 2026 02:29:37 UTC
    Variables:            42
------------------------------------------------------------------------------------------------------------------------
Variable      Storage   Display    Value
    name         type    format    label      Variable label
------------------------------------------------------------------------------------------------------------------------
SubmissionDate  double  %tc
starttime       double  %tc
endtime         double  %tc
deviceid        str15   %15s
enum_id         str3    %9s
hhid            int     %10.0g
village         byte    %10.0g
region          byte    %10.0g
visit_date      int     %td
consent         byte    %10.0g
member_name_1   str6    %9s
member_age_1    byte    %10.0g
member_sex_1    byte    %10.0g
has_plots_1     byte    %10.0g
plot_size_1_1   double  %10.0g
plot_crop_1_1   byte    %10.0g
plot_size_1_2   str1    %9s
plot_crop_1_2   str1    %9s
member_name_2   str5    %9s
member_age_2    byte    %10.0g
  (20 more variables: the rest of members 2 and 3, the household's belongings, notes and the submission ID)
KEY             str9    %9s
review_status   str8    %9s
------------------------------------------------------------------------------------------------------------------------
```

**What to look at**

- **Dates are real dates.** `SubmissionDate` has the format `%tc` (a date with a time) and `visit_date` has `%td` (a date), so you can calculate with them.
- **Numbers are numbers.** `hhid`, `member_age_1` and `plot_size_1_1` are numeric.
- **There are no labels yet.** The last column is empty, and `village` and `region` are plain numbers. [Guide 4](04-labels-and-forms.md) fixes that with one option.
- **Some questions come several times**, with numbers at the end: `member_name_1`, `member_name_2`, `plot_size_1_1`. These are *repeat groups*, the subject of [guide 5](05-repeat-groups.md).
- **A column with nothing in it** (here `plot_size_1_2`: nobody's first member has a second plot) arrives as empty text. The option `dropempty` leaves such columns out.

## Step 3. Look at some rows

```stata
list hhid village region enum_id visit_date SubmissionDate, noobs
```

```
  +---------------------------------------------------------------------+
  | hhid   village   region   enum_id   visit_date       SubmissionDate |
  |---------------------------------------------------------------------|
  |  101         1        1       E01    02mar2026   02mar2026 09:32:00 |
  |  102         1        1       E01    02mar2026   02mar2026 10:32:00 |
  |  103         2        2       E02    03mar2026   03mar2026 11:32:00 |
  |  104         2        2       E02    04mar2026   04mar2026 12:32:00 |
  |  105         1        1       E02    05mar2026   05mar2026 13:32:00 |
  |---------------------------------------------------------------------|
  |  106         2        2       E01    06mar2026   06mar2026 14:32:00 |
  +---------------------------------------------------------------------+
```

**What to look at:** one row for each household. `enum_id` is the interviewer (an *enumerator* is the person who conducts the interviews).

## Step 4. Use the results in a do-file

Every `ctoapi` command leaves its numbers behind as *stored results*. Ask for them straight after the command:

```stata
ctoapi data village, clear nosummary
return list
```

```
(6 submissions from village)

scalars:
            r(k_empty) =  7
            r(N_short) =  1
            r(dur_max) =  48
            r(dur_min) =  12
         r(dur_median) =  35
           r(N_dupkey) =  0
         r(N_rejected) =  0
         r(N_approved) =  6
                  r(k) =  42
                  r(N) =  6
  (and more)

macros:
             r(period) : "02 Mar 2026 09:32:00 to 06 Mar 2026 14:32:00 UTC"
               r(form) : "village"
               r(last) : "1772807520"
  (and more)
```

**What to look at:** `nosummary` skips the table, but the numbers are all still there. A do-file can act on them, for example:

```stata
if r(N_dupkey) > 0 {
    display as error "The same submission arrived twice: check before going on"
}
```

## Step 5. Download only what is new

```stata
ctoapi data village, clear since(2026-03-04 00:00:00) nosummary
list hhid SubmissionDate, noobs
```

```
(3 submissions from village)

  +---------------------------+
  | hhid       SubmissionDate |
  |---------------------------|
  |  104   04mar2026 12:32:00 |
  |  105   05mar2026 13:32:00 |
  |  106   06mar2026 14:32:00 |
  +---------------------------+
```

**What to look at:** `since()` takes a date and time in UTC and gives only the submissions the server received after it.

## Step 6. Include rejected submissions

On SurveyCTO a reviewer can approve or reject each submission. By default you get the approved ones only. The practice form `household` has one that was rejected:

```stata
ctoapi data household, clear review(approved rejected) nosummary
tabulate review_status
```

```
(4 submissions from household)

review_stat |
         us |      Freq.     Percent        Cum.
------------+-----------------------------------
   approved |          3       75.00       75.00
   rejected |          1       25.00      100.00
------------+-----------------------------------
      Total |          4      100.00
```

## Step 7. Download and save in one step

```stata
ctoapi data village, clear nosummary export(dta xlsx) exportdir("data")
```

```
(6 submissions from village)
Saved 2 files:
  C:/Users/you/village_project/data/village_20261201_212937.dta
  C:/Users/you/village_project/data/village_20261201_212937.xlsx
```

**What to look at:** each file is named after the form, with the date and time of the download on your computer's clock (here 1 December 2026, 21:29:37). Yesterday's file is never overwritten, so you keep a history. [Guide 11](11-export.md) has more on saving and sharing.

## Step 8. Keep one file up to date

During fieldwork you want the same file every morning, with the new interviews added. That is what `ctoapi sync` does:

```stata
ctoapi sync village using "data/village.dta", clear nosummary
```

```
(6 submissions saved to C:/Users/you/village_project/data/village.dta)
```

Run exactly the same line again, as you would the next day:

```stata
ctoapi sync village using "data/village.dta", clear nosummary
```

```
(no new submissions since the last run; 1 saved submission refreshed; 6 in C:/Users/you/village_project/data/village.dta)
```

**What to look at:** the first run downloads everything and saves it. Every later run asks the server only for what arrived since the last one, adds it to the file and loads the whole file. ("1 saved submission refreshed" is the latest submission, which the server sends once more; `ctoapi` replaces it, so it is never counted twice.)

Add a few options and the same line also checks the fieldwork:

```stata
ctoapi sync village using "data/village.dta", clear enumerator(enum_id) respid(hhid) target(10) short(15)
```

```
------------------------------------------------------------------------------
 ctoapi sync  village                                02 Dec 2026 02:29:38 UTC
------------------------------------------------------------------------------
 Submissions         6   (0 new, 1 refreshed; target 10: 60.0%)
 Period              02 Mar 2026 09:32:00  to  06 Mar 2026 14:32:00 UTC
 Review status       approved 6   rejected 0
 Duplicates          KEY 0   hhid 0
 Length (minutes)    median 35.0   shortest 12.0   longest 48.0   under 15 min: 1
                     <- 1 shorter than 15 minutes: check these interviews
------------------------------------------------------------------------------
 Last 7 days (UTC)    Sat 28  Sun 01  Mon 02  Tue 03  Wed 04  Thu 05  Fri 06
                           0       0       2       1       1       1       1
------------------------------------------------------------------------------
 By enumerator                       last day       total  median minutes
   E01                                      1           3            31.0
   E02                                      0           3            39.0
------------------------------------------------------------------------------
 Variables           42   numeric 20   text 18   dates 4   entirely empty 7
 Saved to            C:/Users/you/village_project/data/village.dta
------------------------------------------------------------------------------
```

**What to look at:** progress against a target of 10 households (60%), whether any household ID occurs twice (`hhid 0`), and each interviewer's work on its own line. [Guide 3](03-monitoring.md) is about this daily check.

## Check yourself

After step 1, type `count`. The answer should be `6`. Then type `summarize member_age_1`: it should report 6 observations with a mean of 40.67 (rounded).

## Common mistakes

- **"no; dataset in memory has changed since last saved":** you left out `clear`. `ctoapi` will not replace data you have not saved unless you say so.
- **"not found (error 404): Form not found":** the form ID is misspelt. `ctoapi list forms, clear` shows the exact IDs.
- **A wait before a download:** SurveyCTO lets you download *all* submissions of a form only once every few minutes. If you ask again too soon, `ctoapi` waits as long as the server says and tells you. `ctoapi sync` and `since()` avoid this, because they do not ask for everything.
- **Fewer submissions than expected:** rejected ones are left out unless you add `review(approved rejected)`.

## Next

The data are in Stata, but `village` is still 1 and 2 and nothing has a label. Go on to [guide 4: Labels and the questionnaire](04-labels-and-forms.md). ([Guide 3](03-monitoring.md) covers the daily fieldwork check and can be read at any time.)

## More detail

### What ctoapi does to the data on the way in

- **Numbers become numbers**, but an ID such as `001` or an 18-digit number stays text, so nothing is lost.
- **Dates become Stata dates** you can calculate with.
- **Long answers are kept whole**, however long.
- **A column name Stata cannot use** (too long, or starting with a digit) gets a usable name, and the original name is kept as the variable's label. `r(renamed)` lists them.

### Encrypted forms

An encrypted form is one whose answers are scrambled on the phone, for sensitive data. Only the private key, a secret file your team made when setting up the form, can unscramble them. If your form is encrypted, give the private key file. Without it you get only the columns SurveyCTO adds itself.

```stata
ctoapi data secure_form, clear key("C:/Users/me/secrets/secure_form_PRIVATE_key.pem")
```

To decrypt (unscramble), SurveyCTO's server needs the key for each request, so `ctoapi` sends it over the encrypted connection. This is how SurveyCTO's API works. "Data security" in `help ctoapi` says more.

### Other layouts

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

### Keep the data in memory and load into a frame

```stata
ctoapi data village, frame(hh) replace
```

A frame is a second dataset that Stata holds next to the one you are working on.

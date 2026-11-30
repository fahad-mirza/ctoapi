# 7. Interview quality

*New to a word on this page? See [Words you will meet](00-words.md).*

The pictures on this page come from the practice server. To follow along, start it and log in first: `ctoapi_mock start`, then `ctoapi connect, server(http://localhost:8765) username(tester) password(secret)`.

Typed in Stata to get the picture below:

```stata
quietly ctoapi data fieldwork, clear
ctoapi paradata text_audit, form(fieldwork) frame(visits) replace ///
    enumerator(deviceid) xlsform(server)
```

![Which questions were answered in under two seconds](images/07-paradata.png)

*Which questions were answered in under two seconds. Real output from the practice server.*

Beyond the answers themselves, SurveyCTO can record how an interview went: how long each question was on screen, comments the enumerator (interviewer) typed, and what the phone's sensors picked up. This kind of information is called paradata. `ctoapi` turns each of these into data you can analyse.

Your questionnaire has to collect them: a `text audit` field for time per question, a `comments` field for comments, and `sensor_stream` fields for sensors.

## Time spent on each question

```stata
ctoapi data fieldwork, clear
ctoapi paradata text_audit, form(fieldwork) frame(visits) replace enumerator(deviceid)
```

`text_audit` is the variable that holds the text-audit file names. The result, one row for each time a question was on screen, goes into a frame called `visits`; your survey data stays as it is.

This is from a test on a real server (7 interviews):

```
(126 question visits from 7 text audit files)

------------------------------------------------------------------------------
 ctoapi paradata  ctoapi_test                                     126 visits
------------------------------------------------------------------------------
 Submissions         7   (18 questions visited)
 Rushed              4 of 126 visits under 2 seconds (3.2%)  <- check these questions
                     (notes and calculations are counted too; add xlsform() to leave them out)
------------------------------------------------------------------------------
 Most rushed questions                 visits    median seconds    rushed
   region_note                              7               2.0       43%
   visit_date                               7               3.0       14%
------------------------------------------------------------------------------
 By enumerator                         visits    median seconds    rushed
   (web)                                  126               5.0        3%
------------------------------------------------------------------------------
```

**What the output means**

- **Rushed:** a visit under 2 seconds. Nobody can read a question aloud and record an answer in that time. A few are normal (a screen that only shows a note); many on a real question suggest answers typed without asking. Change the limit with `rushed(#)`.
- **Most rushed questions:** where it happens. A question that is rushed by everyone may be badly placed or seem pointless to enumerators; a question rushed by one person is about that person.
- **By enumerator:** who it happens to. Compare the "rushed" share between enumerators doing the same work.

"Under 2 seconds" is `ctoapi`'s own rule of thumb, not a SurveyCTO measure. Add `xlsform(server)` so that notes and calculations, which are meant to pass quickly, are left out of the count.

Use the data directly:

```stata
frame change visits
* average seconds on each question
collapse (median) seconds, by(field)
gsort -seconds
list in 1/10
frame change default
```

## Comments from enumerators

```stata
ctoapi comments field_comments, form(fieldwork) frame(notes) replace
```

```
(4 comments from 2 comments files)
```

One row per comment, with the question it was made on. Reading them is one of the cheapest ways to find questions that confuse respondents.

```stata
frame notes: list field comment, noobs
```

## Sensor readings

Phones can record sound level, light and movement during an interview.

```stata
ctoapi sensors stream_light stream_mov stream_sound, form(fieldwork) quiet still moving
```

```
(sensor statistics of 5 submissions: 27 variables added, e.g. light_mean; see describe light_mean-sound_quiet)
  sound_quiet and SurveyCTO's pct_quiet agree on 5 of 5 submissions
  movement_still and SurveyCTO's pct_still agree on 5 of 5 submissions
  movement_moving and SurveyCTO's pct_moving agree on 5 of 5 submissions
```

**What the output means**

- New variables are added to your survey data, one row per interview as before: `sound_mean` (average sound level), `sound_quiet` (share of the interview that was quiet), `movement_still`, `movement_moving`, `light_mean` and others.
- **agree on 5 of 5:** if your form also stores SurveyCTO's own summary figures, `ctoapi` compares its numbers with them and tells you. Agreement means you can trust either.

How to read them: an interview that was almost entirely quiet and still, with the phone in the dark, may not have been an interview with a person at all. One reading proves nothing; a pattern for one enumerator is worth a visit.

The exact rules (what counts as quiet, still and moving) are in `help ctoapi`, in the section "How ctoapi's numbers compare with SurveyCTO's".

## Files already on your computer

If the text audits, comments or sensor files were downloaded earlier, read them from the folder:

```stata
ctoapi paradata using "media", frame(visits) replace
ctoapi comments using "media", frame(notes) replace
ctoapi sensors  using "media", frame(sens) replace
```

Next: [Dates, times and time zones](08-time-zones.md)

# 8. Dates, times and time zones

*New to a word on this page? See [Words you will meet](00-words.md).*

The pictures on this page come from the practice server. To follow along, start it and log in first: `ctoapi_mock start`, then `ctoapi connect, server(http://localhost:8765) username(tester) password(secret)`.

Typed in Stata to get the picture below:

```stata
ctoapi data fieldwork, clear timezone(America/New_York)
list SubmissionDate SubmissionDate_local in 1/5, noobs clean
```

![Server time and local time side by side](images/08-time-zones.png)

*Server time and local time side by side. Real output from the practice server.*

SurveyCTO's server stores every time in UTC, the world's reference clock. An interview that ended at 9:48 in the evening in Washington is stored as 2:48 the next morning. For daily counts and for checking working hours you want local time.

## Local times as the data is downloaded

```stata
ctoapi data fieldwork, clear timezone(America/New_York)
```

```
(4 variables added in local time, America/New_York: SubmissionDate_local starttime_local endtime_local
 visit_time_local; the UTC originals are kept)
note: 4 time-only answers moved to the day before on the local clock (a time-only answer has no date of its own)
```

**What the output means**

- For each date-and-time variable there is now a copy ending in `_local`. The original is untouched, so nothing is lost and you can always check.
- **time-only answers:** a question that asks only for a time ("what time did you leave?") is converted too. The note tells you when the local time falls on a different day than the UTC time.

The summary then counts days on the local calendar:

```
 Period              01 Jul 2026 08:00:00  to  28 Nov 2026 21:53:22 local
 Times               America/New_York (local; UTC originals kept, local copies end in _local)
 ...
 Last 7 days (local)  Sun 22  Mon 23  Tue 24  Wed 25  Thu 26  Fri 27  Sat 28
```

## Naming the zone

| You write | Meaning |
|---|---|
| `timezone(Africa/Nairobi)` | A zone by name. Summer and winter time are followed automatically where they exist |
| `timezone(+3)` or `timezone(-4:30)` | A fixed difference from UTC |
| `timezone(starttime_local_text)` | A variable in which the phone recorded its own clock; each interview gets its own zone |

Zone names are the standard ones (search for "list of tz database time zones"). An unknown name is refused with a hint.

The third way suits surveys that cross time zones. It works for interviews done on a phone or tablet. Forms filled in a web browser record UTC on the server tested, so for those give the zone by name.

## With sync

```stata
ctoapi sync fieldwork using "data/fieldwork.dta", clear timezone(Africa/Nairobi)
```

The file remembers the zone, so later runs add the local copies without being asked.

## Data you already have

```stata
* add local copies to data in memory
ctoapi rezone SubmissionDate starttime endtime, to(Asia/Kolkata)

* a file exported from SurveyCTO's website on a computer set to Washington time: back to UTC
ctoapi rezone SubmissionDate, to(UTC) from(America/New_York)
```

`ctoapi rezone` does not overwrite a variable that is already there unless you add `replace`.

## Examples of use

```stata
* interviews per local day
generate day = dofc(SubmissionDate_local)
format day %td
tabulate day

* interviews that started outside working hours
generate hour = hh(starttime_local)
list hhid deviceid starttime_local if hour < 7 | hour >= 20
```

Next: [Server datasets](09-server-datasets.md)

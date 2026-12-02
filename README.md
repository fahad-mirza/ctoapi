# ctoapi: SurveyCTO in Stata

[![Latest release](https://img.shields.io/github/v/release/fahad-mirza/ctoapi?label=version)](https://github.com/fahad-mirza/ctoapi/releases)
[![Licence: MIT](https://img.shields.io/badge/licence-MIT-green)](LICENSE)
![Stata 17 or newer](https://img.shields.io/badge/Stata-17%20or%20newer-1a5f91)
![Covers all 53 API operations](https://img.shields.io/badge/SurveyCTO%20API-all%2053%20operations-orange)

**In one sentence:** `ctoapi` lets you fetch and manage your survey data from inside Stata, with one short command per job.

- **SurveyCTO** is a service that research and survey teams use to collect answers on phones and tablets. The answers are stored on SurveyCTO's computers (your "server").
- **Stata** is the statistics program in which many of those teams analyse their data.
- **ctoapi** connects the two. Without it, you download files from a website by hand, every day, and then clean them up. With it, Stata does that for you, the same way every time.

You do not need to know any programming beyond basic Stata.

```stata
ctoapi sync household using hh.dta, clear ///
    xlsform(server) enumerator(deviceid) respid(hhid) target(5) short(15)
```

![The daily fieldwork check](docs/images/03-monitoring.png)

*One command each morning: new interviews added to your file, variables labelled, and a summary of the fieldwork.*

<table>
<tr>
<td width="33%"><a href="docs/06-attachments.md"><img src="docs/images/06-attachments.png" alt="Photos with readable names"></a></td>
<td width="33%"><a href="docs/07-quality.md"><img src="docs/images/07-paradata.png" alt="Time spent on each question"></a></td>
<td width="33%"><a href="docs/04-labels-and-forms.md"><img src="docs/images/04-labels-describe.png" alt="Labelled variables"></a></td>
</tr>
<tr>
<td align="center"><b>Photos you can find</b><br>saved in folders, named by household and date</td>
<td align="center"><b>Rushed questions</b><br>seconds spent on each question, by interviewer</td>
<td align="center"><b>Labelled data</b><br>question text on every variable, answers as words</td>
</tr>
</table>

## Contents

1. [Install](#install)
2. [Your first five minutes](#your-first-five-minutes)
3. [With your own survey](#with-your-own-survey)
4. [What is new in 1.5.0](#what-is-new-in-150)
5. [Step-by-step guides](#step-by-step-guides)
6. [The commands at a glance](#the-commands-at-a-glance)
7. [Long format in brief](#long-format-in-brief)
8. [It covers the whole of SurveyCTO's API](#it-covers-the-whole-of-surveyctos-api)
9. [How it compares with other packages](#how-it-compares-with-other-packages)
10. [How it treats your data](#how-it-treats-your-data)
11. [For careful users and developers](#for-careful-users-and-developers)
12. [About](#about)
13. [Versions](#versions)

## Install

Type this in Stata's Command window. It needs Stata 17 or newer and an internet connection.

```stata
net install ctoapi, from("https://raw.githubusercontent.com/fahad-mirza/ctoapi/main/ado") replace
```

To check that it worked, type `ctoapi version`. To update later, run the same line again. For the full reference inside Stata, type `help ctoapi`.

## Your first five minutes

You do not need a SurveyCTO account to try `ctoapi`. It comes with a small practice server that runs on your own computer, with made-up interviews. Nothing leaves your machine.

```stata
ctoapi_mock start
ctoapi connect, server(http://localhost:8765) username(tester) password(secret)
ctoapi list forms, clear
ctoapi data household, clear
ctoapi_mock stop
```

| Line | What it does |
|---|---|
| 1 | Starts the practice server |
| 2 | Logs in to it |
| 3 | Lists the forms (questionnaires) on the server |
| 4 | Downloads three made-up household interviews and prints a short summary of them |
| 5 | Stops the practice server |

Every example in the guides runs on this practice server, so you can follow along before touching real data. Guides 1, 2, 4 and 5 are step-by-step lessons on its form `village`: a small survey of 6 households, their 11 members, the plots those members farm and the things the households own.

## With your own survey

The shortest version is two lines:

```stata
ctoapi connect, credentials("C:/Users/me/secrets/scto.txt")
ctoapi sync household_survey using hh.dta, clear
```

- **Line 1** logs in, using a small text file that holds your login (so your password is not written in your code).
- **Line 2** downloads the answers of the form called `household_survey` into the file `hh.dta`. Run it again tomorrow and it adds only the new answers.

Add two options and the same line also labels the data and checks the fieldwork:

```stata
ctoapi sync household_survey using hh.dta, clear xlsform(server) enumerator(enum_id)
```

- `xlsform(server)` reads the questionnaire from the server and puts each question's text on its variable, so you see "Age of household head" instead of `q12`.
- `enumerator(enum_id)` says which variable holds the interviewer's ID (an enumerator is the person who conducts the interviews). The summary then shows each interviewer's work separately.

## What is new in 1.5.0

Since 1.4.14:

- **One dataset for each level of a form (long format).** `ctoapi data formid, clear bylevel` gives one dataset of submissions, one of household members, one of plots and so on, each row carrying its ID numbers and the variables of the rows above it. See [Long format in brief](#long-format-in-brief).
- **A Word file for reviewing a questionnaire**, with every question, its answer choices and its rules, rows shaded by the kind of question: `ctoapi form formid, review`.
- **More files about a form:** the files attached to it (`attached`), SurveyCTO's own import do-file (`dotemplate`), the printable copy in a chosen language (`language()`), and the mail-merge template with field names or question texts only (`fields()`).
- **A do-file that labels data** which did not come through `ctoapi`, such as a csv exported from the server's website: `ctoapi form formid, dofile(file.do)`.
- **A practice survey made for learning.** The practice server has a new form, `village`, with households, their members, the members' plots and the households' belongings, and a matching questionnaire. Guides 1, 2, 4 and 5 are step-by-step lessons on it; the other guides will follow in the same style.
- **Small helpers:** `dropempty` drops columns with nothing in them, and `orignames` puts SurveyCTO's own column names in a csv export.

The full list of what was added, changed, fixed and tested is in the [changelog](CHANGELOG.md#150).

## Step-by-step guides

Each guide is one short lesson about one job. Follow them in order the first time: together, guides 1 to 5 take a survey from logging in to data that is ready to analyse. Each one shows the commands, what Stata prints, what each line of that output means, and what you would do next.

| # | Guide | What you will be able to do |
|---|---|---|
| 0 | [Words you will meet](docs/00-words.md) | Look up any term used on these pages |
| 1 | [Connect](docs/01-connect.md) | Log in to your server |
| 2 | [Download submissions](docs/02-download.md) | Get a form's answers into Stata and read the summary |
| 3 | [Monitor a survey in the field](docs/03-monitoring.md) | A daily update: progress, duplicates, short interviews, each interviewer |
| 4 | [Labels and the questionnaire](docs/04-labels-and-forms.md) | Show the question text on each variable; make a codebook |
| 5 | [Repeat groups](docs/05-repeat-groups.md) | Get one dataset for each level (households, members, plots) and merge levels yourself |
| 6 | [Photos and other files](docs/06-attachments.md) | Download photos with readable names, sorted into folders |
| 7 | [Interview quality](docs/07-quality.md) | See how long each question took, and read interviewers' comments |
| 8 | [Dates, times and time zones](docs/08-time-zones.md) | Turn the server's clock into your local time |
| 9 | [Server datasets](docs/09-server-datasets.md) | Publish and update lists that your forms read |
| 10 | [Users and server settings](docs/10-users-and-admin.md) | List, create and change users |
| 11 | [Save copies and share](docs/11-export.md) | Save the data as Excel, CSV or Stata files |
| 12 | [When something goes wrong](docs/12-troubleshooting.md) | What each error message means and what to do |

Do-files you can copy and edit are in [`examples/`](examples).

## The commands at a glance

**The ones most people need**

| Command | What it does |
|---|---|
| `ctoapi connect` or `ctoapi login` | Log in |
| `ctoapi data` | Download a form's answers |
| `ctoapi sync` | Keep one data file up to date; each run adds only what is new |
| `ctoapi attachments` | Download photos and other files |
| `ctoapi form` | Read the questionnaire, to label data or make a codebook; fetch a printable copy or a mail-merge template |

**The rest**

| Command | What it does |
|---|---|
| `ctoapi paradata`, `comments`, `sensors` | Time per question, interviewers' comments, sound, light and movement readings |
| `ctoapi rezone` | Local-time copies of date and time variables |
| `ctoapi list` | Lists of forms, datasets, groups, teams, roles and users |
| `ctoapi dataset`, `ctoapi record` | Create, fill, update and read server datasets |
| `ctoapi users`, `role`, `workflow` | Manage users, roles and workflow profiles |
| `ctoapi ai` | Start and follow AI transcription and translation |
| `ctoapi server`, `ctoapi request` | A server setting, and any other request the API accepts |

## Long format in brief

A household survey has answers at more than one level: one per household ("Which region?"), one per member ("How old are you?"), one per plot of a member ("How big is it?"). By default the members and plots arrive as numbered columns in the household's row (`member_name_1`, `plot_size_2_1`), which is called wide format. One option gives one dataset for each level:

```stata
ctoapi data household, clear bylevel xlsform(server) export(dta) exportdir("data")
```

- The submissions stay in memory; members, plots and so on each get a dataset of their own, with one row per member or plot.
- Every such row carries `submission_key`, its row numbers (`members_no`, `plots_no`) and the answers of the household and member it belongs to, so most questions need no merging at all.
- `export(dta)` saves one file for each level.

[Guide 5](docs/05-repeat-groups.md) walks through it step by step, with a real example, the files that are saved and how to merge two levels yourself.

## It covers the whole of SurveyCTO's API

An API is the official "side door" through which programs, not people, talk to a service. SurveyCTO's API has 53 operations (7 in version 1 and 46 in version 2, counted again on 1 December 2026 after SurveyCTO 2.86). `ctoapi` gives you **all 53** through Stata commands, and adds the things survey teams do next with the results.

| What SurveyCTO's API offers | Operations | In ctoapi |
|---|---|---|
| Survey answers (submissions), in every layout, also from encrypted forms | 9 | `ctoapi data`, `ctoapi sync` |
| Photos, audio and other attached files | 1 | `ctoapi attachments` |
| Lists of forms, groups, teams and roles | 5 | `ctoapi list`, `ctoapi role` |
| Server datasets (lookup tables and case lists) and their single records | 15 | `ctoapi dataset`, `ctoapi record` |
| Users, one at a time or many at once | 10 | `ctoapi users` |
| Workflow profiles (what each role's users see, on the web and in the phone app, and what a phone downloads at setup) | 8 | `ctoapi workflow` |
| AI transcription and translation | 3 | `ctoapi ai` |
| A server setting for line breaks in downloads | 2 | `ctoapi server` |
| **Total** | **53** | |

On top of the API, `ctoapi` also: keeps one file up to date day after day, labels your data from the questionnaire, prints a monitoring summary of fieldwork, gives photos readable names, measures the time spent on each question, converts times to your local clock, and fetches a printable copy of a questionnaire and a Word mail-merge template. It also does everything SurveyCTO's own Stata package `scto` does.

## How it compares with other packages

There are good packages for other languages, and SurveyCTO publishes its own for Stata. The right one is usually the one for the program you already work in. This table shows what each does, from its public documentation as read on 1 December 2026. "No" means the documentation does not describe it; please open an issue if something here is out of date.

| | **ctoapi** (Stata) | [scto](https://github.com/surveycto/scto) (Stata, by SurveyCTO) | [rsurveycto](https://github.com/agency-fund/rsurveycto) (R) | [ctoclient](https://github.com/GutUrago/ctoclient) (R) | [pysurveycto](https://github.com/IDinsight/surveycto-python) (Python) |
|---|---|---|---|---|---|
| Download a form's answers | Yes | Yes | Yes | Yes | Yes |
| Encrypted forms | Yes | Yes | Yes | Yes | Yes |
| Only answers after a date you give | Yes | Yes | Yes | Yes | Yes |
| Keep a saved file up to date by itself (works out what is new and adds it) | Yes | No | No | No | No |
| Photos and other attached files | Yes | Yes | Yes | Yes | Yes |
| Readable names for those files | Yes, while downloading | Yes, as copies afterwards | No | No | No |
| Read the questionnaire | Yes | No | Yes | Yes | Yes |
| Label the data from the questionnaire | Yes | No (SurveyCTO offers a separate do-file for this) | Joins question text to the answers, in long layout | Writes a Stata do-file that labels | No |
| Monitoring summary of fieldwork | Yes | No | No | No | No |
| Time spent on each question | Yes | No | No | No | No |
| Sensor readings | Yes | Yes | No | No | No |
| Local times | Yes | Yes | No | No | No |
| Download a server dataset | Yes | No | Yes | Yes | Yes |
| Create and delete server datasets | Yes | No | No | Yes | No |
| Upload rows to a server dataset | Yes | No | Yes (marked experimental) | Yes | No |
| Read, add or change one record of a dataset | Yes | No | No | No | No |
| List users, roles, groups and teams | Yes | No | Forms, datasets and groups | Yes | Forms only |
| Create, change and delete users | Yes | No | No | No | No |
| Workflow profiles | Yes | No | No | No | No |
| Printable copy of a form and mail-merge template | Yes | No | No | Yes | No |
| Word document of the questionnaire for review | Yes | No | No | Yes | No |
| The files attached to a form, and SurveyCTO's import do-file | Yes | No | No | Yes | No |
| A do-file that labels a website export | Yes | No | No | Yes | No |
| One dataset for each level of repeat groups, parents' variables carried down | Yes | No | No | No | No |
| AI transcription and translation | Yes | No | No | No | No |

Versions read: rsurveycto 0.2.6 (the newest in its changelog), ctoclient 0.2.3, pysurveycto 0.0.15, and the `scto` page, each function by function.

Things the others do that `ctoapi` does not: `rsurveycto` can reshape the answers into one row per answer with the question text beside it; SurveyCTO's `sctoapi` has a dialog box for the download; `pysurveycto` can hand you the questionnaire as JSON (a text format for programs). And of course `rsurveycto` and `ctoclient` put the data straight into R, and `pysurveycto` into Python. If you work in R or Python, use those.

## How it treats your data

- **The connection is always encrypted** (scrambled so that nobody in between can read it), and `ctoapi` checks the server's identity before sending your login. Your login is sent only to your own server.
- **Your password can stay out of sight.** With a credentials file or the login window it never appears in your code, in a log, or on screen.
- **It leaves no mess.** A command leaves behind only what you asked for.
- **You can check its numbers.** The help file says how each figure in the summaries is worked out.
- **It is careful with what arrives.** An ID such as `001` stays `001`, dates become real dates, and long answers are kept whole.

`help ctoapi` has a section called "Data security" with the details, including what `ctoapi` cannot protect for you.

## For careful users and developers

The pictures on these pages show real output from the practice server. They are drawn from a Stata log, so the text is exactly what Stata printed; only the colours and the frame are added.

### What has been tested

- **Tested:** Windows with StataNow 19.5 and Java 21: 456 automatic checks against the built-in practice server, 135 checks on a real SurveyCTO server (a trial account, SurveyCTO 2.86) including all eight workflow profile operations, the login window by hand, and installing from GitHub with `net install`. The Java part is also tested on Linux with every release.
- **Not yet tested, expected to work:** Stata on Mac or Linux; Stata 17 and 18; on a real server: creating, changing and deleting users, AI runs, the line-break setting, logging in with an access token, and the parts of workflow profiles that need a plan which includes them; sensor files from a real phone; local times taken from a phone's own clock; reading the questionnaire for accounts that sign in through another service.
- **Known limits:** listed under "What has been tested" in `help ctoapi`.

If you try one of the untested items, please [open an issue](https://github.com/fahad-mirza/ctoapi/issues) and say what happened, whether it worked or not.

### What is in this repository

```
ado/         the package itself (what net install fetches)
docs/        the guides
examples/    do-files to copy and edit
test/        the automatic tests; they run against the practice server
realserver/  test forms and a do-file for testing on your own SurveyCTO server
java/        source code of the part written in Java, and its build script
release.sh   rebuilds the package from the source, with the same fingerprints
CHANGELOG.md what changed in each version
```

To run the tests yourself: download the repository, then in Stata `cd` to its folder and type `do test/ctoapi_test.do`. Nothing needs installing, and it takes about two minutes.

### Checking that your copy is the published one

Type `ctoapi version`. It shows a fingerprint of the program file (a long code that changes completely if the file changes at all) and tells you whether it matches the list that came with the package. The same fingerprint is printed on the [release page](https://github.com/fahad-mirza/ctoapi/releases). Anyone can also rebuild the program from the source code here and get the same fingerprint.

## About

Written by Fahad Mirza. Built from SurveyCTO's published API descriptions. Not connected with or endorsed by Dobility, Inc. (SurveyCTO).

Licence: MIT (see [LICENSE](LICENSE)). The sensor test files come from SurveyCTO's `scto` package and keep their Apache 2.0 licence.

## Versions

| Version | Date | In one line |
|---|---|---|
| [1.5.0](CHANGELOG.md#150) | 1 December 2026 | One dataset for each level (long format), a Word review document, a labelling do-file, more files about a form; csv export fixed |
| [1.4.14](CHANGELOG.md#1414) | 1 December 2026 | Workflow profiles as in SurveyCTO 2.86, printable copy of a form, mail-merge template |
| [1.4.13](CHANGELOG.md#1413) | 30 November 2026 | The base release: all 53 API operations, sync, labels, monitoring, photos, paradata, time zones |

The [changelog](CHANGELOG.md) has the full record for every version: what was added, changed, fixed and removed, and what was tested.

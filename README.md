# ctoapi: SurveyCTO in Stata

`ctoapi` brings your SurveyCTO server into Stata. You download submissions, keep a file up to date while a survey is in the field, label the data from the questionnaire, fetch photos, check interview quality, and manage server datasets and users, all with Stata commands.

It works on Stata 17 or newer, on its own: no curl, no Python, no other packages.

```stata
ctoapi connect, credentials("C:/Users/me/secrets/scto.txt")
ctoapi sync household_survey using hh.dta, clear xlsform(server) enumerator(enum_id)
```

Those two lines connect, download only what is new since the last run, label every variable with its question text, and print a monitoring summary of the fieldwork so far.

## Install

```stata
net install ctoapi, from("https://raw.githubusercontent.com/fahad-mirza/ctoapi/main/ado") replace
help ctoapi
```

To check that your copy is complete and unchanged, type `ctoapi version`.

## Try it now, without a SurveyCTO account

`ctoapi` comes with a small practice server that runs on your own computer. Nothing leaves your machine.

```stata
ctoapi_mock start
ctoapi connect, server(http://localhost:8765) username(tester) password(secret)
ctoapi list forms, clear
ctoapi data household, clear
ctoapi_mock stop
```

The guides use the forms of this practice server (`household`, `fieldwork`, `secure_form`), so you can run most of their examples as they are.

## Guides

Each guide is a short page built around one job. It shows the commands, what Stata prints, what each line of the output means, and what you would do with it.

| # | Guide | What you will be able to do |
|---|---|---|
| 1 | [Connect](docs/01-connect.md) | Log in with a credentials file, the login window, or a password |
| 2 | [Download submissions](docs/02-download.md) | Get a form's data, choose a layout, read the summary |
| 3 | [Monitor a survey in the field](docs/03-monitoring.md) | Daily update, progress to target, duplicates, short interviews, enumerators |
| 4 | [Labels and the questionnaire](docs/04-labels-and-forms.md) | Label data from the form, make a codebook, see which questions depend on which |
| 5 | [Repeat groups](docs/05-repeat-groups.md) | Household members, plots and other repeated questions, linked to their parents |
| 6 | [Photos and other files](docs/06-attachments.md) | Download attachments with readable names, sorted into folders |
| 7 | [Interview quality](docs/07-quality.md) | Time spent per question, enumerator comments, sensor readings |
| 8 | [Dates, times and time zones](docs/08-time-zones.md) | Turn server times (UTC) into local times |
| 9 | [Server datasets](docs/09-server-datasets.md) | Publish and update case lists and other lookup data from Stata |
| 10 | [Users and server settings](docs/10-users-and-admin.md) | List, create and change users, roles and settings |
| 11 | [Save copies and share](docs/11-export.md) | Export to CSV, Excel, JSON and Stata files |
| 12 | [When something goes wrong](docs/12-troubleshooting.md) | What each error means and what to do |

Ready-to-edit do-files are in [`examples/`](examples).

## What it covers

| Command | What it does |
|---|---|
| `ctoapi connect`, `ctoapi login` | Log in from a credentials file, a login window, or a username and password |
| `ctoapi data` | Download submissions in any of SurveyCTO's layouts, also from encrypted forms |
| `ctoapi sync` | Keep a `.dta` file up to date: each run adds only what is new |
| `ctoapi form` | Read a questionnaire into a codebook; label data from it |
| `ctoapi attachments` | Download photos, audio and other files, named and sorted the way you choose |
| `ctoapi paradata`, `comments`, `sensors` | Time per question, enumerator comments, sound, light and movement readings |
| `ctoapi rezone` | Local-time copies of date and time variables |
| `ctoapi list` | Forms, datasets, groups, teams, roles, users, workflow profiles |
| `ctoapi dataset`, `ctoapi record` | Create, fill, update and read server datasets and single records |
| `ctoapi users`, `role`, `workflow` | Manage users, roles and workflow profiles |
| `ctoapi ai` | Start and follow AI transcription and translation runs |
| `ctoapi server`, `ctoapi request` | Server settings, and any other API request |

It covers every operation in SurveyCTO's published REST API (Server API version 1: 7 operations; version 2: 46 operations, as of November 2026), plus what SurveyCTO's own `scto` Stata package does.

## How it treats your data

- **Encrypted connection, always.** TLS 1.2 or newer, with the server's certificate checked. Your login is sent only to your own server.
- **Your password stays out of sight.** With a credentials file or the login window it never appears in a do-file, a log or the Results window.
- **Clean by default.** A command leaves only what you asked for: no stray variables, frames or temporary files.
- **Numbers you can check.** The help file says exactly how each figure in the summaries is calculated and how it compares with SurveyCTO's own.
- **Careful with types.** IDs with leading zeros stay text, dates become Stata dates, long answers are kept whole.

See "Data security" in `help ctoapi` for the details and for what `ctoapi` cannot control.

## What has been tested

- **Tested:** Windows with StataNow 19.5 and Java 21: 346 automatic checks against the built-in practice server, 81 checks on a real SurveyCTO server (a trial account), the login window by hand, and installing from GitHub with `net install`. The Java part is also tested on Linux with every release.
- **Not yet tested, expected to work:** Stata on Mac or Linux; Stata 17 and 18; on a real server: creating, changing and deleting users, workflow profiles, AI runs, the line-break setting, access-token login; sensor files from a real phone; device-clock time zones on phones; form definitions for accounts that use single sign-on.
- **Known limits:** listed under "What has been tested" in `help ctoapi`.

If you try one of the untested items, please [open an issue](https://github.com/fahad-mirza/ctoapi/issues) and say what happened, whether it worked or not.

## In this repository

```
ado/         the package itself (what net install fetches)
docs/        the guides
examples/    do-files to copy and edit
test/        the automatic tests; they run against the practice server
realserver/  test forms and a do-file for testing on your own SurveyCTO server
java/        source code of the Java part, and its build script
release.sh   rebuilds the package from the source, with the same fingerprints
CHANGELOG.md what changed in each version
```

To run the tests yourself: download the repository, then in Stata `cd` to its folder and type `do test/ctoapi_test.do`. Nothing needs installing, and it takes about two minutes.

## About

Written by Fahad Mirza. Built from SurveyCTO's published API descriptions. Not connected with or endorsed by Dobility, Inc. (SurveyCTO).

Licence: MIT (see [LICENSE](LICENSE)). The sensor test files come from SurveyCTO's `scto` package and keep their Apache 2.0 licence.

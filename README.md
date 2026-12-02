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

## What is new in 1.5.0

Since 1.4.14:

- **One dataset for each level of a form (long format).** `ctoapi data formid, clear bylevel` gives one dataset of submissions, one of household members, one of plots and so on, each row carrying its ID numbers and the variables of the rows above it. See [Long format: one dataset for each level](#long-format-one-dataset-for-each-level).
- **A Word file for reviewing a questionnaire**, with every question, its answer choices and its rules, rows shaded by the kind of question: `ctoapi form formid, review`.
- **More files about a form:** the files attached to it (`attached`), SurveyCTO's own import do-file (`dotemplate`), the printable copy in a chosen language (`language()`), and the mail-merge template with field names or question texts only (`fields()`).
- **A do-file that labels data** which did not come through `ctoapi`, such as a csv exported from the server's website: `ctoapi form formid, dofile(file.do)`.
- **Small helpers:** `dropempty` drops columns with nothing in them, and `orignames` puts SurveyCTO's own column names in a csv export.

The full list of what was added, changed and fixed is in [Version history](#version-history) at the end of this page.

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

## Start here

**1. Install** (type this in Stata's Command window):

```stata
net install ctoapi, from("https://raw.githubusercontent.com/fahad-mirza/ctoapi/main/ado") replace
```

**2. Try it without a SurveyCTO account.** `ctoapi` comes with a small practice server that runs on your own computer. Nothing leaves your machine.

```stata
ctoapi_mock start
ctoapi connect, server(http://localhost:8765) username(tester) password(secret)
ctoapi list forms, clear
ctoapi data household, clear
ctoapi_mock stop
```

The fourth line downloads three made-up household interviews and prints a short summary of them.

**3. Read guides 1 to 3 below.** They take you from logging in to a daily fieldwork check.

For the full reference, type `help ctoapi` in Stata.

## What it looks like with your own survey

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

## Long format: one dataset for each level

A household survey has data at more than one level. There is one answer per household to "Which region?", one answer per **member** to "How old are you?", and one answer per **plot** of each member to "How big is it?". In SurveyCTO, members and plots are *repeat groups*: blocks of questions asked several times.

**Wide format** keeps one row per household and puts the repeats into numbered columns, such as `member_name_1`, `member_name_2` and `plot_size_2_1` (member 2, plot 1). This is what `ctoapi data formid, clear` gives. It is fine for household questions, but awkward for anything about members or plots.

**Long format** gives one dataset for each level, with one row per unit. One option does it:

```stata
ctoapi data ctoapi_test_lang, clear bylevel xlsform(server) export(dta) exportdir("data")
```

The example is a real run on a small test form with two household interviews. Household 501 has two members, Yusuf and Amina; Amina farms two plots; the household owns two assets. Household 502 has one member, Grace, with one plot, and no assets. `ctoapi` printed:

```
------------------------------------------------------------------------------
 ctoapi bylevel  one dataset for each level                       4 levels
------------------------------------------------------------------------------
 Frame                          rows   One row for each    Taken from above
   default                         2   submission
   rep_members                     3   members row         9 variables of default
   rep_assets                      2   assets row          9 variables of default
   rep_plots                       3   plots row           12 variables of rep_members
------------------------------------------------------------------------------
```

and saved one file for each level (the numbers in the names are the date and time of the download):

| Dataset | In Stata | Saved as | One row for each |
|---|---|---|---|
| Submissions | the data in memory (`default`) | `ctoapi_test_lang_20261201_174316.dta` | household interview |
| Members | frame `rep_members` | `ctoapi_test_lang_20261201_174316_rep_members.dta` | household member |
| Plots | frame `rep_plots` | `ctoapi_test_lang_20261201_174316_rep_plots.dta` | plot of a member |
| Assets | frame `rep_assets` | `ctoapi_test_lang_20261201_174316_rep_assets.dta` | asset of a household |

(A *frame* is a second dataset Stata holds in memory next to the main one.)

The plots dataset from that run, with the columns that matter here:

| submission_key | members_no | plots_no | plot_size | plot_crop | member_name | member_age | hhid | region |
|---|---|---|---|---|---|---|---|---|
| uuid:c2c706d0... | 2 | 1 | .5 | Maize | Amina | 34 | 501 | North |
| uuid:c2c706d0... | 2 | 2 | 1.2 | Rice | Amina | 34 | 501 | North |
| uuid:46ff76de... | 1 | 1 | .8 | Beans | Grace | 29 | 502 | South |

What `ctoapi` adds to every repeat-group row:

- **`submission_key`**: which interview the row belongs to.
- **A row number for each level**, named after the repeat group: `members_no` is the member's number in the household, `plots_no` the plot's number for that member. Together with `submission_key` they identify a row, so any two of the datasets can be merged on them.
- **The variables of the rows above it.** A plot row carries its member's answers and its household's answers, labels included. `carry(hhid region)` brings down only the variables you name.

And to every submission: `_count_members`, `_count_plots`, `_count_assets`: how many rows it has at each level. In the run above, household 501 has 2, 2 and 2; household 502 has 1, 1 and 0.

Three things that keep the numbers right:

- **Each dataset has exactly its own rows.** Three members give three rows in the members dataset, so `summarize member_age` is the average over members. Nobody is counted twice because they have two plots.
- **A member with no plots is simply not in the plots dataset.** Yusuf is in the members dataset with `_count_plots` equal to 0, and has no row among the plots.
- **Repeat groups that sit side by side stay apart.** Assets are a dataset of their own. Members are never paired with assets row by row.

Typical uses:

```stata
* average plot size by region: the plots dataset already has region on every row
frame rep_plots: tabulate region, summarize(plot_size)

* households by number of members
tabulate _count_members

* merge two of the saved files (here members onto plots, for a variable carry() left behind)
use "data/ctoapi_test_lang_20261201_174316_rep_plots.dta", clear
merge m:1 submission_key members_no using "data/ctoapi_test_lang_20261201_174316_rep_members.dta"
```

[Guide 5](docs/05-repeat-groups.md) has the details, including `link`, which ties the frames together without copying variables.

## Guides

Each guide is one short page about one job. It shows the commands, what Stata prints, what each line of that output means, and what you would do next.

| # | Guide | What you will be able to do |
|---|---|---|
| 0 | [Words you will meet](docs/00-words.md) | Look up any term used on these pages |
| 1 | [Connect](docs/01-connect.md) | Log in to your server |
| 2 | [Download submissions](docs/02-download.md) | Get a form's answers into Stata and read the summary |
| 3 | [Monitor a survey in the field](docs/03-monitoring.md) | A daily update: progress, duplicates, short interviews, each interviewer |
| 4 | [Labels and the questionnaire](docs/04-labels-and-forms.md) | Show the question text on each variable; make a codebook |
| 5 | [Repeat groups](docs/05-repeat-groups.md) | Work with questions asked several times, such as one set per household member |
| 6 | [Photos and other files](docs/06-attachments.md) | Download photos with readable names, sorted into folders |
| 7 | [Interview quality](docs/07-quality.md) | See how long each question took, and read interviewers' comments |
| 8 | [Dates, times and time zones](docs/08-time-zones.md) | Turn the server's clock into your local time |
| 9 | [Server datasets](docs/09-server-datasets.md) | Publish and update lists that your forms read |
| 10 | [Users and server settings](docs/10-users-and-admin.md) | List, create and change users |
| 11 | [Save copies and share](docs/11-export.md) | Save the data as Excel, CSV or Stata files |
| 12 | [When something goes wrong](docs/12-troubleshooting.md) | What each error message means and what to do |

Do-files you can copy and edit are in [`examples/`](examples).

## The commands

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

- **Tested:** Windows with StataNow 19.5 and Java 21: 443 automatic checks against the built-in practice server, 135 checks on a real SurveyCTO server (a trial account, SurveyCTO 2.86) including all eight workflow profile operations, the login window by hand, and installing from GitHub with `net install`. The Java part is also tested on Linux with every release.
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

## Version history

Each version says what was added, changed, fixed and removed since the one before it, and what was tested. 1.4.13 is the base release that this history starts from. The steps before it are in [CHANGELOG.md](CHANGELOG.md).

### 1.5.0 (1 December 2026)

**Added**

- `ctoapi data formid, bylevel`: one dataset for each level of a form (the submissions, and each repeat group in its own frame). Every repeat-group row gets `submission_key`, a row number for each level (`members_no`, `plots_no`, ...) and the variables of the rows above it; the submissions get `_count_`*repeat* for every repeat group. `carry(varlist)` brings down only the variables named. Works with a repeat group inside a repeat group and with repeat groups side by side. With `export(dta)` there is one .dta per level.
- `ctoapi form ..., review`: a Word file of the questionnaire for review, written by `ctoapi` from the form definition (a form ID or `using form.xlsx`). Rows shaded by the kind of question, bands for groups and repeat groups, a colour legend, skip rules and answer checks, `language()`, right-to-left scripts set right to left, `all` to include calculations and automatic fields.
- `ctoapi form ..., dofile(file.do)`: a do-file that puts variable labels and value labels on data carrying SurveyCTO's column names (a website export, for example).
- `ctoapi form formid, attached [files()]`: downloads the files attached to the form itself.
- `ctoapi form formid, dotemplate [language()]`: SurveyCTO's own import do-file.
- `ctoapi form formid, printable language()`: the printable copy in one of the form's languages.
- `ctoapi form formid, mailmerge fields(names|labels|both)`: what each field of the template shows.
- `ctoapi data ..., dropempty`: drops the columns that hold nothing in any row.
- `ctoapi sync ..., export(csv) orignames`: SurveyCTO's own column names in the first line of the csv.
- `export(xlsx)`: the sheet that lists the variables also gives the SurveyCTO column each came from.
- A third real-server test form, `realserver/ctoapi_test_lang.xlsx`: six languages (English, French, Hindi, Arabic, Urdu, Chinese), a repeat group inside a repeat group and one beside them.
- The practice server knows the new website addresses, and its `fieldwork` form has a repeat group inside a repeat group (`plots` in `members`) and one beside them (`assets`).

**Changed**

- `language()` on `printable` and `dotemplate` is checked against the server's own list of the form's languages; a name that is not there is refused with that list.
- The comparison with other packages was read again function by function on 1 December 2026.

**Fixed**

- A self-test check for `ctoapi role` could not fail, because the practice server's role had no time field. It has one now, and the check looks for the formatted time.
- `ctoapi sync ..., export(csv)`: an answer typed on several lines (a long note with line breaks) and holding no comma was written without quotation marks, so the row broke into two lines of the csv file. This was also so in 1.4.14. Every text is now written inside double quotes, so each submission stays one row. Found by opening a csv saved from the real server: it had 14 rows for 7 submissions. The `.dta` and `.xlsx` files were never affected.
- `ctoapi form ..., save(file.csv)` (the list of a form's fields) writes its texts inside double quotes for the same reason.
- In long format (which `bylevel` uses), SurveyCTO sends the submission's ID in a column called `meta-instanceID`. `ctoapi` listed it as "not in the form"; it is now known as a column SurveyCTO adds itself.
- Two comments in the source and one sentence here said a download link works only once. A browser test on a real server showed a link can be fetched twice in one session; the wording now says what was seen. Why the first 1.4.14 build got error 404 is still not known.

**Removed**

- Nothing.

**Tested**

- 443 of 443 automatic checks on the practice server (66 more than in 1.4.14), Windows, StataNow 19.5, Java 21.
- 135 of 135 checks on a real SurveyCTO server (SurveyCTO 2.86; 40 more than in 1.4.14), on three test forms. On the six-language form: the printable copy in each of the six languages, SurveyCTO's import do-file in French, the review document in English, Urdu and Chinese, and `bylevel` checked value by value against two interviews entered for the purpose (3 members, 3 plots, 2 assets; each plot with the right member and household; a member with no plots counted as 0).
- A third run on the real server saved one of each new file (36 files), and every file was opened and read: the printable copy in six languages against the form, SurveyCTO's import do-file in English and French (they differ only in the 19 lines that hold labels), the three mail-merge templates, the attached file (the same, byte for byte, as the one uploaded), each level dataset as `.dta`, as a sheet of the `.xlsx` and as `.csv` against the two interviews, and the csv with original column names. The nine review documents and both labelling do-files hold exactly what the same forms give on Linux. The csv fault under Fixed was found this way. The csv written after the fix was opened too: 7 rows for 7 submissions, 41 columns in each, and every text value the same as in the `.dta` file, including two notes of 20 lines.
- The Java self-test: 458 checks, including the review document in six languages (each file checked to be well-formed) and the do-file writer.
- Seen on the real server before building, from a browser: the addresses for a form's languages, its attached files, SurveyCTO's import do-file, both other kinds of mail-merge template, and the printable copy in each of six languages.

### 1.4.14 (1 December 2026)

Made for SurveyCTO 2.86, which changed workflow profiles. SurveyCTO's API still has 53 operations: none was added and none was removed.

**Added**

- `ctoapi form formid, printable [rules] [saving(folder) replace]`: a printable copy of the questionnaire, saved as a web page with the form's attached files beside it. With `rules`, each question also shows its skip rule and its answer check.
- `ctoapi form formid, mailmerge [groupnames] [saving(folder) replace]`: a Word template with one fill-in field for each column of the data.
- `expectedversion(#)` on `ctoapi workflow update`: the server refuses the update if someone else changed the profile after the version you read.
- `ctoapi workflow get`, `create`, `update` and `role` now return the profile's number, name and version (`r(id)`, `r(name)`, `r(version)`); `get` and `role` also return `r(editable)`, which is 0 when the profile is read-only for you.
- `ctoapi workflow get` shows the phone setup of a profile (how many forms a phone downloads, whether the case list comes with them) and who sent its device settings.
- Guide 4 has a section on the printable copy and the mail-merge template; guide 10 has a section on workflow profiles; the glossary explains "mail merge".

**Changed**

- The sentence in front of the server's own words for error 409 now reads "the server refused because of how things stand there now". Before, it said "this clashes with something already there", which did not fit a workflow profile that is still in use.
- The note of `ctoapi workflow update` with `config()` now says that the web settings were replaced and the phone settings kept unless the file has a `mobile` part, and it is shown only after the server has accepted the change.
- Help, README and guides: workflow profiles are described as they are from SurveyCTO 2.86 (a web part and a phone part; the phone setup and device settings on every plan; the other parts on plans that include them; a role that can edit users is enough).
- The comparison with other packages was read again against `ctoclient` 0.2.3 and has a new row for the printable copy and the mail-merge template.
- The practice server knows the phone part of a profile, the version check and the server's two refusals, and hands out a small printable copy and template: a zip file for the form with an attached file, the page alone for the others. On the practice server each download link can be used once; this is stricter than the real server tested, so that the tests catch a needless second download.

**Fixed**

- The printable copy of a form with no attached files could not be saved; `ctoapi` stopped with "the server did not send the printable copy" (error 404). For such a form the server sends the page alone, not a zip file (a compressed folder), and `ctoapi` as first built for 1.4.14 knew the zip file only. It now saves that page as `formid_printable.html` (1 file). This was found on a real server before 1.4.14 was published, so no published version had the fault.
- `ctoapi role` showed "Created on" in the server's raw format (2026-12-01T15:20:03.000Z). It now reads "01 Dec 2026 15:20:03 UTC", like every other time.

**Removed**

- Nothing.

**Tested**

- 377 of 377 automatic checks on the practice server (27 more than in 1.4.13), Windows, StataNow 19.5, Java 21.
- 95 of 95 checks on a real SurveyCTO server (14 more than before; two of them need the small form `ctoapi_test_groups`, which is in the `realserver` folder), a trial account updated to SurveyCTO 2.86. Everything that passed before the update still passes after it.
- New on the real server: all eight workflow profile operations, the version check, the phone setup, the server's refusals (a profile still in use; a part the plan does not include), and both new downloads. For the downloads the server wanted its website login; the API login alone was not enough.
- Two messages were corrected after a first round of both tests (the wording when `rules` is given without `printable`, and when the note of `workflow update` appears). Both tests were then run again on the corrected files, with the results above.
- The files `ctoapi` saved from the real server were opened and checked. The printable copy, without and with `rules`, is the same file, byte for byte, as the one SurveyCTO's website hands to a browser; the `rules` version has the skip rule and the answer checks. The Word template has one field for each of the 31 columns of the main data; with `groupnames`, the one field that sits in a group (`instanceID`, in SurveyCTO's own group `meta`) became `meta-instanceID`.
- `groupnames` was then tried on a second form with groups of its own (`ctoapi_test_groups`, in the `realserver` folder), and the two templates were compared field by field. Each has 14 fields. With `groupnames`, five carry the group in front, joined by hyphens, the outer group first: `household-head_name`, `household-hh_size`, `household-dwelling-owns_home`, `household-dwelling-wall_material` and `meta-instanceID`. The two questions inside the repeat group are in neither template.
- That second form has no attached files, and its printable copy failed in 1.4.14 as first built ("the server did not send the printable copy", error 404). See "Fixed" above. The corrected files were run again on both servers.
- Not checked on the real server: the parts of workflow profiles that the trial plan does not include.

### 1.4.13 (30 November 2026): the base release

What the package does at this point:

- **All 53 operations of SurveyCTO's API** (7 in version 1, 46 in version 2): answers in every layout, also from encrypted forms; attached files; lists of forms, groups, teams and roles; server datasets and their single records; users, one at a time or many at once; workflow profiles; AI transcription and translation; the line-break setting; and `ctoapi request` for any other request.
- **On top of the API:** `ctoapi sync` (one file kept up to date); variable labels and value labels from the questionnaire, and a codebook; a monitoring summary of fieldwork; repeat groups linked to their parents; photos and other files with readable names, sorted into folders; time spent on each question, interviewers' comments and sensor readings; local times; saving as Stata, Excel, CSV or JSON.
- **Logging in:** a credentials file, a login window, or a password typed in the command.
- **A practice server** that runs on your own computer, with questionnaires built in, so every example can be tried without a SurveyCTO account.
- **Safety:** encrypted connections only, the login sent to your server only, nothing deleted without `confirm`, a fingerprint check of the package (`ctoapi version`).
- **Tested:** 350 automatic checks on the practice server and 81 on a real SurveyCTO server, on Windows with StataNow 19.5.

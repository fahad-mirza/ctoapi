# Changes in each version

This file is the full record: for every version, what was added, changed, fixed and removed, and what was tested. The newest version is first. Nothing is ever taken out of it. The [README](README.md#versions) has a one-line summary of the latest versions.

Versions up to 1.4.12 were steps on the way to the first stable release and are written as short lists. From 1.4.13 on, each version uses the same five headings.

## 1.5.0

1 December 2026. Everything other packages for SurveyCTO offered that `ctoapi` did not, found by reading them function by function, and long format: one dataset for each level of a form.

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
- The practice server has a new form, `village`, made for teaching: 6 household interviews, 11 members (name, age, sex), 8 plots farmed by those members (a repeat group inside a repeat group) and 6 household belongings (a repeat group beside them). The same answers come in wide and in long format, and its questionnaire (`test/village_form.xlsx`) is built in, so `xlsform(server)` works. `ctoapi list forms` on the practice server now shows 3 forms.
- A third real-server test form, `realserver/ctoapi_test_lang.xlsx`: six languages (English, French, Hindi, Arabic, Urdu, Chinese), a repeat group inside a repeat group and one beside them.
- The practice server knows the new website addresses, and its `fieldwork` form has a repeat group inside a repeat group (`plots` in `members`) and one beside them (`assets`).

- Guides 1 (connect), 2 (download), 4 (labels and the questionnaire) and 5 (repeat groups) are rewritten as step-by-step lessons on `village`: a goal, numbered steps each with one command, Stata's real output and what to look at, then "Check yourself", "Common mistakes" and "Next". Reference material is kept under "More detail". Guide 5 shows repeat groups in wide format, one dataset for each level, and how to merge two levels by hand.

**Changed**

- `language()` on `printable` and `dotemplate` is checked against the server's own list of the form's languages; a name that is not there is refused with that list.
- The comparison with other packages was read again function by function on 1 December 2026.

**Fixed**

- A self-test check for `ctoapi role` could not fail, because the practice server's role had no time field. It has one now, and the check looks for the formatted time.
- `ctoapi sync ..., export(csv)`: an answer typed on several lines (a long note with line breaks) and holding no comma was written without quotation marks, so the row broke into two lines of the csv file. This was also so in 1.4.14. Every text is now written inside double quotes, so each submission stays one row. Found by opening a csv saved from the real server: it had 14 rows for 7 submissions. The `.dta` and `.xlsx` files were never affected.
- `ctoapi form ..., save(file.csv)` (the list of a form's fields) writes its texts inside double quotes for the same reason.
- In long format (which `bylevel` uses), SurveyCTO sends the submission's ID in a column called `meta-instanceID`. `ctoapi` listed it as "not in the form"; it is now known as a column SurveyCTO adds itself.
- Two comments in the source and one sentence in the README said a download link works only once. A browser test on a real server showed a link can be fetched twice in one session; the wording now says what was seen. Why the first 1.4.14 build got error 404 is still not known.

- Found by a test run and fixed before release, so no published version had it: the labelling do-file numbered a copy inside two repeat groups as `[1, 2]`, while `xlsform()` writes `[1,2]`. Both now write `[1,2]`.
- Found by the first Stata run and fixed before release, so no published version had it: the list of saved attached files was first returned as `r(files)`, a name `ctoapi paradata`, `comments` and `sensors` already use for a number, which stopped those three with "type mismatch". It is `r(filelist)`.

**Removed**

- Nothing.

**Tested**

- 456 of 456 automatic checks on the practice server (79 more than in 1.4.14), Windows, StataNow 19.5, Java 21.
- 135 of 135 checks on a real SurveyCTO server (SurveyCTO 2.86; 40 more than in 1.4.14), on three test forms. On the six-language form: the printable copy in each of the six languages, SurveyCTO's import do-file in French, the review document in English, Urdu and Chinese, and `bylevel` checked value by value against two interviews entered for the purpose (3 members, 3 plots, 2 assets; each plot with the right member and household; a member with no plots counted as 0).
- A third run on the real server saved one of each new file (36 files), and every file was opened and read: the printable copy in six languages against the form, SurveyCTO's import do-file in English and French (they differ only in the 19 lines that hold labels), the three mail-merge templates, the attached file (the same, byte for byte, as the one uploaded), each level dataset as `.dta`, as a sheet of the `.xlsx` and as `.csv` against the two interviews, and the csv with original column names. The nine review documents and both labelling do-files hold exactly what the same forms give on Linux. The csv fault under Fixed was found this way. The csv written after the fix was opened too: 7 rows for 7 submissions, 41 columns in each, and every text value the same as in the `.dta` file, including two notes of 20 lines.
- The Java self-test: 466 checks, including the review document in six languages (each file checked to be well-formed) and the do-file writer.
- Seen on the real server before building, from a browser: the addresses for a form's languages, its attached files, SurveyCTO's import do-file, both other kinds of mail-merge template, and the printable copy in each of six languages.

## 1.4.14

1 December 2026. Made for SurveyCTO 2.86, which changed workflow profiles. SurveyCTO's API still has 53 operations: none was added and none was removed.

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

**Notes**

- From this version on, the README carries a short "What is new" section. (From 1.5.0 the full history lives in this file, and the README ends with a short table of versions.)

## 1.4.13

30 November 2026. The base release that the five-heading history starts from.

**Changed since 1.4.12**

- **The practice data now has two questions with numbered answer choices**, `consent` (1 = Yes, 0 = No) and `main_crop` (1 = Maize, 2 = Rice, 3 = Wheat). With `xlsform(server)` the practice `household` form now shows value labels (answers that read as words) as well as variable labels. Only the practice server changed; nothing changes on a real server.
- Pictures of real output added to the README and guides, with the commands that produce each one, and a walkthrough in guide 4 of how variable names, variable labels and value labels are applied.

**What the package does at this point**

- **All 53 operations of SurveyCTO's API** (7 in version 1, 46 in version 2): answers in every layout, also from encrypted forms; attached files; lists of forms, groups, teams and roles; server datasets and their single records; users, one at a time or many at once; workflow profiles; AI transcription and translation; the line-break setting; and `ctoapi request` for any other request.
- **On top of the API:** `ctoapi sync` (one file kept up to date); variable labels and value labels from the questionnaire, and a codebook; a monitoring summary of fieldwork; repeat groups linked to their parents; photos and other files with readable names, sorted into folders; time spent on each question, interviewers' comments and sensor readings; local times; saving as Stata, Excel, CSV or JSON.
- **Logging in:** a credentials file, a login window, or a password typed in the command.
- **A practice server** that runs on your own computer, with questionnaires built in, so every example can be tried without a SurveyCTO account.
- **Safety:** encrypted connections only, the login sent to your server only, nothing deleted without `confirm`, a fingerprint check of the package (`ctoapi version`).
- **Tested:** 350 automatic checks on the practice server and 81 on a real SurveyCTO server, on Windows with StataNow 19.5.

## 1.4.12

- **The practice server now has the questionnaires of its `household` and `fieldwork` forms built in.** `xlsform(server)` and `ctoapi form` work on it with no setup, so the guide examples that label data, and the tip in guide 7 that leaves notes out of the "rushed" count, run as written after `net install`. Before, they stopped with "the server did not send the .xlsx" unless you had the kit's `test` folder. Only the practice server changed; nothing changes on a real server.
- The first line of the fieldwork summary now reads "3 new; target 5: 60.0%" (the two parts used to run together).
- 1.4.11 was an unpublished step towards this (household only).

## 1.4.10 (first public release)

- `ctoapi version` now finds the fingerprint list after `net install`. Stata keeps jar files in a folder of their own, away from the list, so 1.4.9 looked in the wrong place and only said "compare with the release page". Nothing else changed.
- **Documentation only, 29 November 2026 (the package files are unchanged):** the README is rewritten for readers new to survey work and to Stata. It now opens with what SurveyCTO's API offers and how `ctoapi` covers all 53 operations, and compares `ctoapi` with SurveyCTO's `scto`, the R packages `rsurveycto` and `ctoclient`, and the Python package `pysurveycto`. A new page, `docs/00-words.md`, explains every term the guides use.

## 1.4.9 (ready for release)

- **A reproducible build.** The jars are now built the same way every time: files in alphabetical order, one fixed date, no manifest. The same source and the same Java version give jars with the same SHA-256 fingerprint as the released ones, so anyone can check that the released jar really comes from this source (`sh release.sh /path/to/sfi-api.jar`).
- **The fingerprint list is installed with the package** (`ctoapi_sha256.txt`), and `ctoapi version` compares the jar with it and says whether they agree (`r(sha256_listed)`).
- **Help checked against the code:** every option of every command is in the help; results that were stored but not listed are now listed (`r(connected)`, `r(dir)`, `r(http)`, `r(urls)`, `r(config)`, `r(n_unmatched)`, `r(form_route)` and others); the "What has been tested" section now includes the login window's Cancel and a password with a `$`.
- No change to how any command works.

## 1.4.8 (the login window after its first run on Windows)

- While the login window is open, Stata keeps looking after its own windows, so Windows should no longer mark Stata "(Not Responding)". Break in Stata closes the window like Cancel.
- The window is wider, so a long file name is not cut at the start.
- `ctoapi login, note(text)` shows one line of your own at the top of the window. The by-hand test uses it to say what to type, because the Results window can be hidden behind the Do-file Editor.
- The help has a new section, "What has been tested": what was run and seen to work, what has not been run yet, and what cannot be done. A short version is below.

## 1.4.7 (a login window, and passwords with any character)

- **`ctoapi login`** opens a small window that asks for the server, the username and the password (typed hidden) and connects. The password never sits on a Stata command line, so it does not show on screen, in a log or in a do-file, and every character works. Tick the box in the window and it also writes a credentials file, so from then on a do-file can connect on its own with `ctoapi connect, credentials()`.
- **Three ways to connect, in this order:** a credentials file (recommended: reproducible, any password), the login window (by hand, or to make the file), and `password()` in the command (quick; works as typed for most passwords).
- **Why the order matters:** Stata changes a `$` followed by a letter, and a left quote, in anything typed on a command line, before any command receives it (`display "pa$word"` shows `pa`). A password like that cannot be typed in `password()` as it is. When a login with `password()` is refused, ctoapi now adds a note that says so and points to the other two ways.
- `password()` and `token()` are kept exactly as received from Stata all the way to the server (before, ctoapi's own code could change a protected `$` again). This also covers `ctoapi users create` and `update`.
- The note about a backslash before a global macro (`$name`) now says what really happens: Stata fills the macro in a moment later and joins it to the text before it.
- Tests: 13 more checks in the mock test, and a short second do-file, `test/ctoapi_login_test.do`, that you run by hand because a window waits for typing.
- Tidying: one unused piece of code removed, one unused setting dropped, and two descriptions corrected (see the design notes).
- (1.4.6 was built but never run on its own; everything in it is in 1.4.7.)

## 1.4.5 (a fault in the test do-file fixed)

No change to the package. In 1.4.4 the mock test stopped at its first new check: the helper that reads a command's output back used a Mata function (`transposeonly()`) that takes numbers only, not text. It now uses Mata's transpose operator. The check of `ctoapi sync` after a failed download now makes the test server refuse three requests instead of one, so it does not depend on which request comes first.

## 1.4.4 (the test covers what earlier runs left out)

No new features. The test do-files now check the cases that earlier runs did not reach:

- the rate limit being hit in the middle of a download (a real "too many requests" reply, and one inside `ctoapi paradata`), with the note read back from the output;
- a file that cannot be downloaded inside `ctoapi paradata` (a note, and the rest is still read);
- an error after the download (the temporary folder is removed);
- `ctoapi sync` when a later download fails (the saved copy comes back to memory, the file is untouched);
- a password with a double quote, typed in `password()` and in a credentials file;
- text from the server that holds a dollar sign and a left quote (it must come back unchanged);
- file names from a date with a time, from a row of a repeat group, and a name longer than 250 characters;
- a network path (`\\server\share`), and a real one where the computer allows it;
- a backslash before a global macro, with the note and the folder used shown in the log;
- on the real server: the credentials path exactly as typed and from the home folder (`~`), and photos sorted into folders by a value label with `saving()` typed as `~\...`.

Also: the `<-` mark in the "By enumerator" table now sits inside the table; the test server has `/mock/failnext` and a second user (`quoter`, password `pa"ss`).

## 1.4.3 (every path option checked)

- Every backslash in a path is now turned into a forward slash, on every system, with no exceptions: a network path typed `\\server\share\file` is used as `//server/share/file`.
- The test do-file now checks each of the 34 file and folder options one by one, with the path typed from the home folder (`~`) and with backslashes: `credentials()`; `key()`, `raw()`, `xlsform()`, `exportdir()` and `using` of `data` and `sync`; `saving()` and `key()` of `attachments`; `using`, `key()`, `saving()`, `keepfiles()` (and `xlsform()`) of `paradata`, `comments` and `sensors`; `using`, `save()`, `saveform()` of `form`; `body()`, `file()`, `saving()` of `request`; `using`, `config()`, `raw()` of `dataset`; `config()` of `workflow`.
- A backslash just before a macro (`"C:\data\`name'"`) is now caught: Stata leaves that macro unfilled before ctoapi sees the line, so ctoapi stops, names the macro, and shows the two ways to write it. The same before a global macro (`\$name`) gets a note.

## 1.4.2

- The help's "File and folder names" paragraph now shows, with a small table, what Stata does with a backslash just before a macro (`"C:\data\`name'"` is passed on as ``C:\data`name'``), and the two fixes: a forward slash or a doubled backslash there. Confirmed on Stata 19.5.
- A doubled slash inside a path (`C:/data//photos`) counts as one. Two new checks in the test do-file.

## 1.4.1 (file paths written any way)

- Every option that takes a file or a folder (`credentials()`, `key()`, `saving()`, `xlsform()`, `exportdir()`, `raw()`, `using` and the rest) accepts forward slashes, backslashes, and `~` for your home folder, on Windows, Mac and Linux. `~/secrets/scto.txt` and `C:\Users\you\secrets\scto.txt` name the same file on Windows.
- Paths that ctoapi stores or shows use forward slashes, including the variables made by `attachments, generate()` (they held backslashes on Windows before).
- Display: the "File names" row of the attachments table is wrapped to fit; the row for `folders()` is now called "Folders" (it was "Subfolders", the name of a different option); the note under the enumerator table says "at least half".

## 1.4.0 (readable names for photos and other files)

- `ctoapi attachments ..., name(varlist) folders(varlist)` names each file from your data as it is saved, for example `name(hhid visit_date) folders(region)` gives `North/001_20261128_photo_a1b2c3d4.jpg`. This covers what SurveyCTO's older `sctomedia` command did.
- The name always ends with the question name, any repeat numbers, and the first 8 characters of KEY (the submission ID), so two files cannot quietly overwrite each other. Value labels are used; dates are written `20261128`; empty values become `missing`.
- Checked before anything is downloaded: two files that would get one name (error 459), or a name longer than Windows allows (250 characters with its folder), stop the command with the rows named.
- Without the two options nothing changes. `subfolders` stays, but cannot be combined with `folders()`. Files downloaded earlier are not renamed.
- Small fixes: the `<-` mark in the "By enumerator" table of the summary now has a line saying what it means; the test server's start message says which forms it lists (2) and which answer only by name (2).

## 1.3.2 (full code review: security, speed, nothing stale)

Security
- The server address is read the way the connection reads it, so an address that only *looks* like this computer (`http://localhost:80@elsewhere`) is refused; a login inside the address is refused too.
- A proxy login (Stata's `set httpproxyauth`) is given to the proxy only, never to a server that asks for one.
- Text from the server is always shown as plain text (never as a clickable Stata link or command) in every message; results passed back to Stata are no longer read as Stata macros (a title such as "Cost in $US" arrives whole).
- Form definitions (.xlsx): only the sheets are unpacked, with a size limit; XML that points at other files is refused. JSON nested absurdly deep is refused.
- File names from the server: Windows device names (CON, NUL, ...) and trailing dots are made safe.
- `paradata`, `comments` and `sensors` delete their temporary folder of downloaded files also when they stop with an error or Break.
- A note when the credentials file sits in a OneDrive/Dropbox-style folder. Passwords and tokens with a double quote now work in `password()`/`token()`.
- `ctoapi connect` checks every option before it touches the current session, and puts all of it back if the new login fails.

Behaviour
- A failed `ctoapi data ..., clear` gives back the data that was in memory; a failed `frame()` leaves no empty frame; `attachments, generate()` leaves no empty variables.
- Codes such as `12E3` stay text (before, a column of them became numbers); `1.0E-4` is still a number.
- `paradata`, `comments`, `sensors`: progress, rate-limit pauses and failed-file notes are shown again (1.3.1 hid them along with the table).

Speed
- Reading numbers and dates no longer builds a pattern for every cell (large downloads load faster); text widths are counted without copying each value.
- `sync` writes its file once after labels and local times, not once for each.

Tidying
- Removed code nothing used (6 methods, 9 imports, a fallback for jars older than 1.2.0); stale comments updated; the build now names the source encoding (UTF-8), so it gives the same jar on Windows.

## 1.3.1 (fixes from the first 1.3.0 runs)

- `paradata`, `comments` and `sensors` no longer show the download table, whose folder is temporary and deleted afterwards. A note appears only if a file fails to download.
- `saving()` shows one line instead of Stata's three.
- The paradata summary lists only questions that have rushed visits, and the share is written without a stray space ("3.2%").
- `ctoapi rezone, to(UTC) from(...)` now says the copies are in UTC and converted from the given zone, instead of "local time".
- `ctoapi sensors` refuses to overwrite variables before downloading anything, and says where the statistics went (for example "in frame sens").
- The attachments table label fits its column: "csv (audits/comments/sensors)".

## 1.3.0: everything SurveyCTO's scto package does

- **Local times:** `timezone(Africa/Nairobi)` on `data` and `sync` (or a fixed offset such as `+3`, or a variable with the device's own clock) adds `_local` copies of every time, UTC originals kept; daylight saving followed; time-only answers too. `ctoapi rezone` does the same for any data, including console exports. Replaces `sctorezone`.
- **Time per question:** `ctoapi paradata` stacks the text audits into one dataset (one row per question visit) and shows the most rushed questions and enumerators.
- **Comments:** `ctoapi comments` stacks the comments enumerators add to questions.
- **Sensor streams:** `ctoapi sensors` adds light, sound, pitch and movement statistics per submission, with quiet, still and moving shares and your own ranges. On SurveyCTO's own test data, all 41 shares equal the figures SurveyCTO's phones recorded. Replaces `sctostreamsum` and `sctostreamcsv`.
- **Transparency:** a new help section, "How ctoapi's numbers compare with SurveyCTO's", explains every calculation that can differ from SurveyCTO or scto.
- Decimals with many digits (such as SurveyCTO's sensor shares) are now read as numbers; long whole numbers (IDs) still stay text.
- Display fixes: the comments file is listed under "csv (audits/comments/sensors)"; the test kit says where the Add comment option is.
- SurveyCTO's sensor test files are included in `test/scto_sensors` (Apache License 2.0, credited).

## 1.2.10

- **Times in UTC, with seconds, everywhere.** Every time ctoapi shows is world time (UTC) and says so, written as `01 Mar 2026 03:20:05 UTC`: the summary's header, its period and its daily counts, the "received after" line (which used to show a raw number), dataset, user and workflow times, and the data label. File names from `export()` use your computer's own clock, with seconds (`household_20261128_191605.csv`).
- **Nothing left behind.** Form definitions fetched from the server are held in memory, never on disk (`saveform()` keeps a copy when you want one), and `connect` removes those older versions kept in `ctoapi_forms`. The test now checks that every command leaves no extra frames, variables or temporary files.
- **Plain words:** role permissions read "view form data in aggregate" instead of `viewFormDataInAggregate`, "Role ID" on every server, and very short interviews get their own line: "<- 4 shorter than 15 minutes: check these interviews".
- **Real-server test:** checks that end times are on the same clock as the server's times; a new test form version (`ctoapi_test_v3.xlsx`) adds a time-only question, the browser's own clock at the start, and a comments field.

## 1.2.9

- From the line-by-line review of the 1.2.8 runs: a 403 refusal no longer blames your role when the cause can be your SurveyCTO plan ("not allowed (error 403; your role or your SurveyCTO plan may not permit this)"); form messages say "the version in use now" instead of "the deployed version"; the progress count of a download always ends on the final number ("4 of 4 files"); pauses say what the limit is ("pausing 41 s to stay under SurveyCTO's limit of 30 requests a minute"); the http:// refusal is in plain words.

## 1.2.8: plain language

- The help file is rewritten so that someone new to surveys and programming can follow it. Each idea is first said in plain words, with the technical term in brackets ("skip rule (relevance)", "repeat-protection key (also called an idempotency key)").
- New help sections: "Quick start" (connect, download, keep a file up to date, in three steps) and "Words used in this help" (submission, form definition, repeat group, frame, role, API, encryption, private key, r(), UTC, ...).
- Messages in the Results window use the same plain wording: error codes explained ("login failed (error 401)", "not allowed (error 403): your role on the server does not permit this"), waits explained ("SurveyCTO allows downloading all submissions at once only every few minutes"), the form summary in everyday words ("Own skip rule (relevance)", "Asked only sometimes", "Automatic fields (meta)"), the data summary ("Length (minutes)", "Repeat groups ... own frames"), and `role` and bulk results with readable field names.
- Fixes from the line-by-line review of the 1.2.7 runs: `dataset upload, mode(replace)` now reports "(replace)"; `role` shows "Role ID", "System permissions", "Group 1", "Shared group" instead of the API's raw names; `workflow detach` says "Role ... no longer has a workflow profile".

## 1.2.7: tidier output

- Dates from the server read as "28 Nov 2026 22:54:48 UTC" (`dataset info`, `users get`, `workflow get`).
- Empty fields are left out of `dataset info` and `users get`; `record get` shows "(empty)"; field lists have spaces.
- `users get` and `role` use readable field names ("Role ID", "shared group: yes/no"); bulk user results list failures as "name: reason".
- `connect` with a token says "with an access token"; `dataset upload` reports the mode you typed (replace); `ai submit` counts forms properly and `ai cancel` no longer repeats the server's warning.
- `attachments` shows small sizes in bytes and the folder with forward slashes, like other paths.
- `sync` no longer prints a download count just before its own "no new submissions" line, and its summary names the file with .dta.
- Test do-files: no Stata "(file … not found)" lines, plain-language info lines, rounded durations.

## 1.2.6

- Fixes from the 1.2.5 test runs: the real-server test stopped at its first encryption "info" line (a quoting mistake in the do-file), and the synced-folder note was not shown for an attachments folder that did not exist yet.

## 1.2.5: data security

- **Encryption:** only TLS 1.3 and 1.2 are allowed, on every connection. Java's certificate checks are always on, and ctoapi refuses to run if Java has been set to skip the server-name check. A refused certificate gives a plain reason (wrong server name, unknown authority, expired).
- **Your login goes only to your server:** a redirect to another address, or a form download link on another address, is refused (r(672)). Same-server redirects are still followed, at most 5.
- **Connection report:** `ctoapi connect` adds a line showing the TLS version and who issued the certificate. `verbose` shows the full details (cipher, expiry, proxy, trusted list, Java), and they are stored in r(). A note appears when the certificate names a network inspection product (Zscaler and others).
- **Disconnect:** `ctoapi disconnect` (and each new `connect`) wipes the web-console session and the cached lists of form files as well as the login.
- **Unfinished downloads:** pieces left in the temporary folder by an interrupted session are removed at connect (`r(cleaned)`), and a failed download no longer leaves a half-written file next to the target.
- **Synced folders:** a note appears when `sync`, `export()`, `attachments` or `raw()` write respondent data into a folder that OneDrive, Dropbox, Google Drive, iCloud or Box copies to the cloud (`r(synced)`).
- **Checking your copy:** `ctoapi version` shows the SHA-256 fingerprint of `ctoapi.jar`, compares it with the list installed with the package (`ctoapi_sha256.txt`), and says whether they agree. To be fully sure, compare it with the fingerprint on the release page. The jar can be rebuilt from the source with the same fingerprint (`sh release.sh`).
- New help section, "Data security".
- Form-definition downloads now use Stata's proxy settings too.

## 1.2.4

- The real-server test checks answers typed in the browser (quotes and commas, accented letters, a long note arriving whole in both JSON and CSV), not only made-up submissions.
- `ctoapi role`: aligned layout, empty fields left out. Shorter startup message for the test server.

## 1.2.3

- Tidier output: download times with a leading zero (0.3 s) and without the time spent waiting for the server (shown apart, and in `r(waited)`); `ctoapi role` lists permissions by group as allowed / not allowed instead of raw JSON; clearer messages when reading an earlier form version.
- `realserver/ctoapi_test_v2.xlsx`: a second version of the test form, to test `version()` on a real server.

## 1.2.2

- Form definitions from the server: `ctoapi form <formid>` reads the deployed .xlsx (or `version()` for an earlier one) and `xlsform(server)` on `ctoapi data` / `ctoapi sync` labels data with it. The API login is tried first and the web-console login as a fallback. A local .xlsx still works.

## 1.2.1

- Variable names: columns are classified first (repeat copies, select-multiple options, GPS parts, other fields), then named. Valid names never change; long families keep their repeat number or option code and share one shortened field part, so `reshape` works; clashes get `_x2` at the very end; Unicode letters are kept; `str#` names are treated as reserved. Each renamed variable keeps its SurveyCTO column in `char ctoapi_column`, and `ctoapi sync` reuses the saved names. A `stata_name` column in the form sets names yourself; `ctoapi form` shows which fields will be renamed.
- `realserver/ctoapi_realserver_test.do` checks whether form definitions can be fetched from the server (OpenRosa form list and XML; console login, file list and .xlsx download).

## 1.2.0

- `ctoapi form using form.xlsx`: a codebook of a SurveyCTO form definition, one row per item, marking each field's parents and children (up to 9 generations) and how they are linked: **skip** logic (relevance, including relevance inherited from enclosing groups), **repeat** (the field that sets how many times a repeat runs), **both**, and optionally **calc** (calculations) and **filter** (choice filters). Like `suso_qnr` for Survey Solutions.
- `xlsform(form.xlsx)` on `ctoapi data` / `ctoapi sync`: question text as variable labels, value labels from the choices sheet, and each variable's parents, children, link type and relevance as characteristics (`char list income[]`). Repeat copies (`member_name_2`), select-multiple options (`crops_2`) and GPS parts are matched to their field.
- `link` with `format(longcsv) allrepeats`: repeat-group frames linked to their parent with `frlink` (`frget` brings parent variables in), with child counts in the parent.
- A monitoring summary after every download: submissions and new ones, period, target progress, review status, form versions, duplicate keys and respondent IDs, interview length, recent days, a table by enumerator (`enumerator()`), variables, repeat groups, download size and time. All of it is in `r()`.
- `export(csv json xlsx dta)`: save the download in several formats at once.
- Attachments: a table of files by kind (photos, audio, text audits, ...) and `r(by_type)`.

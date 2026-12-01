# Words you will meet

The guides use a few words from survey work, from SurveyCTO and from Stata. Each is explained here in one or two lines. You do not need to learn them first; come back when you meet one.

## Survey work

| Word | What it means |
|---|---|
| Questionnaire | The list of questions asked in an interview |
| Respondent | The person who answers the questions |
| Enumerator | The person who conducts the interviews and types the answers into a phone or tablet. Also called an interviewer |
| Fieldwork | The period when enumerators are out doing interviews |
| Monitoring | Checking, while fieldwork is running, that interviews are arriving and look right |
| Duplicate | The same interview or the same respondent appearing twice in the data |
| Codebook | A list of every variable in a dataset with its question and its answer choices |
| Paradata | Data about how an interview went, as opposed to the answers: for example how many seconds each question was on screen |

## SurveyCTO

| Word | What it means |
|---|---|
| Server | The computer, run by SurveyCTO, where your team's forms and answers are stored. It has a name, as in `myserver.surveycto.com` |
| Form | A questionnaire as it exists on the server. Each form has a short name with no spaces, the form ID, such as `household` |
| Form definition (also known as XLSForm) | The spreadsheet in which a form is written: one row per question |
| Submission | One completed questionnaire sent to the server. In your data it is one row |
| `KEY` | A column SurveyCTO adds to every submission: a long code that is different for each one. Useful for matching and for finding duplicates |
| `SubmissionDate` | A column SurveyCTO adds: when the submission reached the server |
| Review status | Whether someone on your team has approved or rejected a submission. Not every team uses this |
| Repeat group | A set of questions asked several times in one interview, such as once for each household member |
| Attachment | A file that belongs to a submission: a photo, a sound recording, a signature |
| Text audit | A file SurveyCTO can record for each interview, listing how long each question was on screen |
| Sensor stream | Readings from the phone's sensors during an interview, such as sound level, light and movement |
| Server dataset | A table kept on the server that forms can read, such as the list of households to visit |
| Case | One row of a special server dataset that tells enumerators whom to interview |
| Encrypted form | A form whose answers are scrambled on the phone and can be read only with a secret file, the private key, that your team keeps. Used for sensitive data |
| Role | A set of permissions on the server. Your role decides what you may see and change |
| Workflow profile | Settings attached to a role that decide what its users see when they collect data, in a web browser and in the phone app, and what a phone downloads when it is set up |
| Mail merge | A feature of Word that fills one template with each row of a data file, like a form letter. A mail-merge template for a form gives one readable page per interview |
| API (application programming interface) | The official way for a program, instead of a person with a web browser, to ask the server for something. `ctoapi` talks to the server through it |
| Rate limit | The server's cap on how many requests it accepts per minute. `ctoapi` waits by itself when the cap is reached |
| UTC (Coordinated Universal Time) | The world's reference clock, with no time zone and no summer time. The server stores all times this way |

## Stata

| Word | What it means |
|---|---|
| Command window | The box in Stata where you type a command and press Enter |
| Results window | The large area where Stata prints what a command did |
| Do-file | A text file with Stata commands, one per line, that Stata runs from top to bottom. It is how you make work repeatable |
| Option | Anything after the comma in a command, such as `clear` in `ctoapi data household, clear` |
| Variable | A column of your data |
| Label | Readable text attached to a variable (its question) or to its values (1 = "Yes") |
| `.dta` file | Stata's own file type for data |
| Frame | A second dataset that Stata holds in memory next to the one you are working on |
| Macro | Stata's word for a named piece of text. `$name` and `` `name' `` are replaced by their contents before a command runs. This is why a `$` in a password needs care; see [guide 12](12-troubleshooting.md) |
| `r()` (stored results) | Numbers and text a command leaves behind for the next command to use. Type `return list` to see them |
| Wide and long | Two ways to lay out repeated answers. Wide: one row per interview, with columns `name_1`, `name_2`, ... Long: one row per household member |
| `merge` and `reshape` | Stata commands. `merge` joins two datasets on a shared ID. `reshape` switches between wide and long |
| CSV, JSON, XLSX | File types. CSV is plain text with commas between values. JSON is a text format programs use to exchange data. XLSX is an Excel workbook |
| Credentials file | A small text file holding your server name, username and password, kept away from your code; see [guide 1](01-connect.md) |
| Fingerprint (also known as SHA-256 hash) | A long code calculated from a file. If the file changes at all, the code changes, so it shows whether your copy is the published one |

# 4. Labels and the questionnaire

*New to a word on this page? See [Words you will meet](00-words.md).*

The pictures on this page come from the practice server. To follow along, start it and log in first: `ctoapi_mock start`, then `ctoapi connect, server(http://localhost:8765) username(tester) password(secret)`.

Typed in Stata to get the picture below:

```stata
ctoapi sync household using hh.dta, clear xlsform(server)
describe
```

![Variables labelled with their question text](images/04-labels-describe.png)

*Variables labelled with their question text. The "Value label" column shows that `consent` and `main_crop` also carry answer labels. Real output from the practice server.*

A value label is the text Stata shows in place of a number. The practice questionnaire says that for `main_crop` 1 means Maize, 2 Rice and 3 Wheat, and that for `consent` 1 means Yes and 0 No. `ctoapi` reads that from the questionnaire and attaches it, so tables and graphs show words:

```stata
label list
tabulate main_crop
tabulate consent
```

![Value labels: answers read as words](images/04-value-labels.png)

*`label list` shows the two sets of answer labels that were added, each named after its list of choices in the questionnaire. The tables print Rice, Wheat, Yes and No where the data holds 2, 3, 1 and 0. Real output from the practice server.*

Typed in Stata to get the picture below:

```stata
ctoapi form household, clear
```

![The questionnaire, summarised](images/04-form-summary.png)

*The questionnaire, summarised. Real output from the practice server.*

Typed in Stata to get the picture below:

```stata
ctoapi form household, clear
browse variable field_type var_label relevance parentvar
```

![The codebook in Stata's Data Browser](images/04-codebook-browse.png)

*The codebook in the Data Browser, after `ctoapi form household, clear`: each question with its type, its text, its skip rule and the questions it depends on.*

SurveyCTO data arrives with variable names such as `age` and `main_crop`, but without the question text. `ctoapi` can read the questionnaire (the form definition, an Excel file in SurveyCTO's format) and use it to label your data.

## Label the data as it is downloaded

```stata
ctoapi data household, clear xlsform(server)
```

```
Form household (version 2611281): 17 variables matched to questions in the form, 4 added by SurveyCTO itself; 2 sets of answer labels added (value labels)
```

- **matched to questions:** these variables now carry their question text as a label, and choice questions carry their answer labels (value labels).
- **added by SurveyCTO itself:** columns such as `SubmissionDate` and `KEY`. They get a plain description too.
- If the line also says **not in the form**, some columns have no question in this version of the questionnaire. Usually the form was changed while fieldwork was running. `r(unmatched)` lists them.

`xlsform(server)` fetches the questionnaire from your server. You can also point to the Excel file on your computer:

```stata
ctoapi data household, clear xlsform("forms/household_form.xlsx")
```

What you get, for example:

| Variable | Label |
|---|---|
| `age` | Age of respondent |
| `member_name_2` | Member name [2] |
| `gps_Latitude` | Location (latitude) |
| `SubmissionDate` | Date and time the submission reached the server |

The `[2]` marks the second copy of a repeated question (the second household member).

## A codebook of the questionnaire

```stata
ctoapi form household, clear
```

This loads one row per item of the questionnaire into Stata: its name, type, label, choices, skip rule, and more. From a file on your computer the command is `ctoapi form using "forms/household_form.xlsx", clear`.

```
------------------------------------------------------------------------------
 ctoapi form  Household test form (household)                 version 2611281
------------------------------------------------------------------------------
 Languages           English, French   (labels in English)
 Items               26
------------------------------------------------------------------------------
 What the form holds                     How fields depend on each other
   Questions                      17       Own skip rule (relevance)        6
     select one / multiple         4       Skip rule from a group           6
     required                      3       Asked only sometimes            12
     with an answer check          2       Deepest group nesting            2
   Groups                          1       Deepest repeat nesting           2
   Repeats                         2       Depend on another field:
   Calculations                    2         by a skip rule only            5
   Notes                           1         by a repeat count only         0
   Automatic fields (meta)         3         by both                        6
                                           Depend on / feed into       11 / 6
------------------------------------------------------------------------------
 1 note on the form
   row 30 (bad_ref) refers to ${no_such_field}, which is not in the form
------------------------------------------------------------------------------
```

**What the output means**

- **Left column:** what the questionnaire consists of. "Required" questions cannot be left empty; an "answer check" is a rule that refuses impossible answers (in SurveyCTO: a constraint).
- **Right column:** how questions depend on each other. A skip rule decides whether a question is asked (in SurveyCTO: relevance). "Asked only sometimes" counts every question that can be skipped, through its own rule or through the group it sits in.
- **Notes on the form:** things that look like mistakes, here a rule that refers to a question that does not exist. Worth fixing before fieldwork.

## Why "asked only sometimes" matters for analysis

A missing value means different things. If `income` is asked only of adults who agreed to the interview, an empty `income` for a child is not a refusal. The codebook tells you which questions each one depends on:

```stata
ctoapi form household, clear nosummary
list variable parentvar link_type if variable == "income"
```

`parentvar` holds the questions that decide whether this one is asked (here `age` and `consent`). The same information is attached to each variable when you use `xlsform()`:

```stata
ctoapi data household, clear xlsform(server) nosummary
char list income[]
```

So before computing an average you can restrict to the people who were actually asked.

## Other things the codebook can do

```stata
* labels in another language of the questionnaire
ctoapi form household, clear language(French)

* save the codebook as an Excel file for the team
ctoapi form household, clear save("docs/codebook.xlsx") replace

* an earlier version of the questionnaire, and keep a copy of it
ctoapi form household, clear version(2611270) saveform("forms/household_old.xlsx") replace
```

`r(versions)` lists the versions on the server, the one in use first.

## Long or awkward question names

Stata names can be at most 32 characters, cannot start with a digit and cannot contain a dot. SurveyCTO allows all of these. When a name does not fit, `ctoapi` changes it as little as it can, and keeps the original name with the variable so nothing is lost.

The practice server has a form called `longnames`, made of such names, so you can see what happens.

### Without the questionnaire

```stata
ctoapi data longnames, clear nosummary
describe q_1 q_1_x2 v2023_income str10_ relationship_to_household_hea_1 ///
    plot_area_measured_in_acre_1_2 what_is_the_main_source_of_drink ///
    what_is_the_main_source_of_dr_x2, fullnames
```

![Renamed variables keep their SurveyCTO name as the label](images/04-names.png)

*The right-hand column shows the name SurveyCTO sent; the left-hand column is the name in Stata. Real output from the practice server.*

What to read from it:

| SurveyCTO sent | Stata name | Why |
|---|---|---|
| `q.1` | `q_1_x2` | A dot is not allowed. `q_1` was already taken by another column, so `_x2` marks the second one |
| `2023_income` | `v2023_income` | A name cannot start with a digit, so a `v` goes in front |
| `str10` | `str10_` | `str10` is a word Stata keeps for itself |
| `relationship_to_household_head_member_1` | `relationship_to_household_hea_1` | Too long. The question part is shortened and the repeat number `_1` is kept whole, so `reshape` still works |
| `what_is_the_main_source_of_drinking_water_other` | `what_is_the_main_source_of_dr_x2` | Shortened, and it would have clashed with the question before it, so `_x2` is added |

A variable that already had a valid name, such as `q_1`, is never changed.

### With the questionnaire

Give the questionnaire and two more things happen: the question text becomes the label, and a name you chose yourself is used. To choose a name, add a column called `stata_name` to the survey sheet of your questionnaire. In the practice questionnaire the drinking-water question has `water_source` there.

```stata
copy "https://raw.githubusercontent.com/fahad-mirza/ctoapi/main/test/longnames_form.xlsx" ///
    "longnames_form.xlsx", replace
ctoapi data longnames, clear nosummary xlsform("longnames_form.xlsx")
describe water_source relationship_to_household_hea_1 ///
    relationship_to_household_hea_10 plot_area_measured_in_acre_1_2, fullnames
```

![With the questionnaire: your own names, and question text as labels](images/04-names-with-form.png)

*The 46-character question is now `water_source`, and each copy of a repeated question says which copy it is: [1], [10], [1,2]. Real output from the practice server.*

### Questions where several answers can be ticked

The practice form has a question where several crops can be ticked. SurveyCTO sends such a question as one column per crop, holding 1 if it was ticked and 0 if not. With the questionnaire, each column says which crop it stands for and reads Yes or No.

```stata
describe crops_grown_on_this_plot_last_1 crops_grown_on_this_plot_last_12, fullnames
tabulate crops_grown_on_this_plot_last_1
```

![One column per answer choice, labelled with the choice and reading Yes or No](images/04-yesno-columns.png)

*Each column names its crop ("Crops grown last season: Maize") and carries a Yes/No label. Real output from the practice server.*

Answers that arrive as text, such as `piped` for the drinking-water question, are left as text: a value label can only be attached to a number.

### What is remembered about each variable

```stata
char list water_source[]
```

![What ctoapi records on a variable](images/04-characteristics.png)

*Stata calls these notes "characteristics". They hold the question text, the question type, and the name the question and the column had in SurveyCTO. Real output from the practice server.*

## A copy of the questionnaire for paper, and a Word template

SurveyCTO's website can prepare two files for any form, and `ctoapi` can fetch them, so they too can be a line in a do-file.

```stata
* the questionnaire laid out for paper, with skip rules and answer checks
ctoapi form household, printable rules saving("docs")

* a Word template that turns each interview into one readable page
ctoapi form household, mailmerge saving("docs")
```

```
Printable copy of household saved, with skip rules and answer checks: C:/project/docs/household_printable.html
(2 files; open the page in a web browser to print it, or in Word to edit it first)
Mail-merge template of household saved: C:/project/docs/household_template.docx
(a Word file with one fill-in field for each column of the data)
```

- **The printable copy** is one web page listing every question, its name and its answer choices. Teams send it to an ethics board, train enumerators with it, or keep it with the data. With `rules`, each question also shows when it is asked ("Question relevant when: ...") and which answers are accepted ("Response constrained to: ..."). The files attached to the form are saved next to the page.
- **The mail-merge template** has one fill-in field per column of the data, labelled with the question. In Word, connect it to an exported data file (Mailings, Select Recipients) and Word makes one page per interview, which a supervisor can read or print without opening Stata.
- With `groupnames`, a field that sits inside a group carries the group's name in front, joined by a hyphen, the outer group first. On a test form, `head_name` in the group `household` became `household-head_name`; `owns_home` in the group `dwelling`, which is itself inside `household`, became `household-dwelling-owns_home`; and `instanceID`, which SurveyCTO keeps in a group of its own called `meta`, became `meta-instanceID`. Use it when your exported data has group names in its column headings.
- On the forms tested, the template had the columns of the main data only; questions inside repeat groups (such as each household member's name) were not in it, with or without `groupnames`.
- A form with no attached files gets its printable copy as the page alone (1 file); a form with attached files gets the page and those files.
- Nothing is overwritten unless you add `replace`. Without `saving()`, the files go to the current folder.

These two files come from the server's website, not from one of the 53 operations of the published API. That means SurveyCTO could change them without notice, and they need a username and password (an access token or a single sign-on account cannot fetch them).

Next: [Repeat groups](05-repeat-groups.md)

## More files about a form (new in 1.5.0)

All of these save into `saving(folder)` and overwrite nothing unless you add `replace`.

| You want | Command | What you get |
|---|---|---|
| A document for colleagues to review the questionnaire | `ctoapi form household, review saving("docs")` | `household_review.docx` |
| The same from a file on your computer, no server needed | `ctoapi form using household.xlsx, review` | `household_review.docx` |
| The lists and pictures attached to the form | `ctoapi form household, attached saving("docs/attached")` | each attached file |
| SurveyCTO's own do-file for a website export | `ctoapi form household, dotemplate saving("docs")` | `import_household.do` |
| A do-file that labels data you already have | `ctoapi form household, dofile("label_household.do")` | `label_household.do` |

**The review document** is written by `ctoapi` itself. It is one table with a row for each question: its name (a * means an answer is required), its kind, the question and its hint, the answer choices, when it is asked and which answers are accepted. Rows are shaded by the kind of question, groups and repeat groups are bands with their questions indented, and a legend at the top explains the colours. Calculations and automatic fields are left out unless you add `all`.

**Languages.** For a form with several languages, add `language()` to `review`, `dofile()`, `printable` or `dotemplate`:

```stata
ctoapi form household, review language(Français) saving("docs")
ctoapi form household, printable rules language(中文) saving("docs")
```

Capital letters do not matter. A name the form does not have is refused, and the message lists the languages it does have. Text in a right-to-left script (Arabic, Urdu and others) is set right to left in the review document.

**The mail-merge template** can show field names only, question texts only, or both: `fields(names)`, `fields(labels)`, `fields(both)`.

**Attached files** are the form's own files, such as a csv list the form looks answers up in. `files(villages.csv)` takes only the one named. A file already in the folder is left alone unless you add `replace`. (Photos and recordings from interviews are a different thing: see [guide 6](06-attachments.md).)

**Which do-file?** `dotemplate` is SurveyCTO's: it imports the csv you export from the website, and you set two folders at its top. `dofile()` is `ctoapi`'s: it only labels, and works on whatever data is in memory. Neither is needed for data you download with `ctoapi data ..., xlsform(server)`, which is labelled as it arrives.

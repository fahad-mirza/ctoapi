# 4. Labels and the questionnaire

*New to a word on this page? See [Words you will meet](00-words.md).*

![Variables labelled with their question text](images/04-labels-describe.png)

*Variables labelled with their question text. Real output from the practice server.*

![The questionnaire, summarised](images/04-form-summary.png)

*The questionnaire, summarised. Real output from the practice server.*

![The codebook in Stata's Data Browser](images/04-codebook-browse.png)

*The codebook in the Data Browser, after `ctoapi form household, clear`: each question with its type, its text, its skip rule and the questions it depends on.*

SurveyCTO data arrives with variable names such as `age` and `main_crop`, but without the question text. `ctoapi` can read the questionnaire (the form definition, an Excel file in SurveyCTO's format) and use it to label your data.

## Label the data as it is downloaded

```stata
ctoapi data household, clear xlsform(server)
```

```
Form household (version 2611281): 15 variables matched to questions in the form, 4 added by SurveyCTO itself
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

Stata names can be at most 32 characters and cannot start with a digit. When a SurveyCTO name does not fit, `ctoapi` shortens it in a way that keeps families of repeated questions together (so `reshape` still works), and keeps the original name with the variable. To choose the Stata name yourself, add a column called `stata_name` to the survey sheet of your questionnaire.

Next: [Repeat groups](05-repeat-groups.md)

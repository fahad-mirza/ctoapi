# 4. Labels and the questionnaire

*New to a word on this page? See [Words you will meet](00-words.md).*

**At the end of this guide you will be able to:** put the question text on every variable, make coded answers read as words, turn the questionnaire into a codebook, and save a Word file for reviewing the questionnaire.

**Before you start:** finish guides [1](01-connect.md) and [2](02-download.md). The practice server is running, you are connected, and Stata is working in your project folder.

SurveyCTO sends your data with variable names such as `region` and `member_age_1`, but without the question text, and with answers as codes: 1 and 2 where the questionnaire says North and South. The questionnaire itself (the *form definition*, an Excel file in SurveyCTO's format) knows both. `ctoapi` can read it and label your data.

## Step 1. See the data without labels

```stata
ctoapi data village, clear nosummary
describe hhid village region consent member_age_1 member_sex_1 plot_crop_2_1
tabulate region
```

```
(6 submissions from village)

Variable      Storage   Display    Value
    name         type    format    label      Variable label
------------------------------------------------------------------------------------------------------------------------
hhid            int     %10.0g
village         byte    %10.0g
region          byte    %10.0g
consent         byte    %10.0g
member_age_1    byte    %10.0g
member_sex_1    byte    %10.0g
plot_crop_2_1   byte    %10.0g

     region |      Freq.     Percent        Cum.
------------+-----------------------------------
          1 |          3       50.00       50.00
          2 |          3       50.00      100.00
------------+-----------------------------------
      Total |          6      100.00
```

**What to look at:** the two columns on the right of `describe` are empty, and the table says region 1 and region 2. Which one is North? You would have to look it up in the questionnaire.

## Step 2. Download again, with the questionnaire

One option does it: `xlsform(server)` fetches the questionnaire from the server and applies it.

```stata
ctoapi data village, clear nosummary xlsform(server)
describe hhid village region consent member_age_1 member_sex_1 plot_crop_2_1
```

```
Form village (version 2611281): 38 variables matched to questions in the form, 4 added by SurveyCTO itself; 5 sets of answer labels added (value labels)
(6 submissions from village)

Variable      Storage   Display    Value
    name         type    format    label      Variable label
------------------------------------------------------------------------------------------------------------------------
hhid            int     %10.0g                Household ID
village         byte    %10.0g     village    Village
region          byte    %10.0g     region     Region
consent         byte    %10.0g     yesno      Does the household agree to be interviewed?
member_age_1    byte    %10.0g                Age in years [1]
member_sex_1    byte    %10.0g     sex        Sex [1]
plot_crop_2_1   byte    %10.0g     crop       Main crop on this plot [2,1]
```

**What to look at**

- **The first line of output** is the receipt: 38 variables were matched to questions, 4 more are columns SurveyCTO adds itself (such as `SubmissionDate`), and nothing was left unmatched. If a column were not in the questionnaire, it would be listed here.
- **Variable label:** each variable now carries its question text.
- **Numbers in square brackets** say which copy of a repeated question this is. `member_age_1` is the age of member 1. `plot_crop_2_1` is the crop on plot 1 of member 2.
- **Value label:** `village`, `region`, `consent`, `member_sex_1` and `plot_crop_2_1` now have a set of *value labels* attached: the words that stand for their numbers.

## Step 3. See the answers as words

```stata
label list
tabulate region
```

```
crop:
           1 Maize
           2 Rice
           3 Beans
sex:
           1 Female
           2 Male
yesno:
           0 No
           1 Yes
region:
           1 North
           2 South
village:
           1 Riverside
           2 Hilltop

     Region |      Freq.     Percent        Cum.
------------+-----------------------------------
      North |          3       50.00       50.00
      South |          3       50.00      100.00
------------+-----------------------------------
      Total |          6      100.00
```

**What to look at:** `label list` shows the five sets that were added, each named after its list of choices in the questionnaire. The table now reads North and South, and its heading is the question text.

## Step 4. Remember that the numbers are still there

```stata
list hhid village region member_sex_1, noobs
list hhid village region member_sex_1, noobs nolabel
```

```
  +------------------------------------------+
  | hhid     village   region   member_sex_1 |
  |------------------------------------------|
  |  101   Riverside    North           Male |
  |  102   Riverside    North         Female |
  |  103     Hilltop    South           Male |
  |  104     Hilltop    South         Female |
  |  105   Riverside    North           Male |
  |------------------------------------------|
  |  106     Hilltop    South         Female |
  +------------------------------------------+

  +----------------------------------------+
  | hhid   village   region   member_sex_1 |
  |----------------------------------------|
  |  101         1        1              2 |
  |  102         1        1              1 |
  |  103         2        2              2 |
  |  104         2        2              1 |
  |  105         1        1              2 |
  |----------------------------------------|
  |  106         2        2              1 |
  +----------------------------------------+
```

**What to look at:** the same data twice. A value label changes what Stata *shows*, not what is stored. So a condition uses the number, or the word together with the name of its label set:

```stata
count if region == 1
count if region == "North":region
```

Both lines answer `3`.

## Step 5. Turn the questionnaire into a codebook

A *codebook* is a list of every question with what it means. `ctoapi form` loads the questionnaire as a dataset, one row for each question.

```stata
ctoapi form village, clear
```

```
(form definition village version 2611281 from the server, the version in use now; 2 versions on the server)

------------------------------------------------------------------------------
 ctoapi form  Village survey (practice) (village)             version 2611281
------------------------------------------------------------------------------
 Items               21
------------------------------------------------------------------------------
 What the form holds                     How fields depend on each other
   Questions                      15       Own skip rule (relevance)        4
     select one / multiple         6       Skip rule from a group           7
     required                     14       Asked only sometimes            11
     with an answer check          4       Deepest group nesting            2
   Groups                          0       Deepest repeat nesting           2
   Repeats                         3       Depend on another field:
   Calculations                    0         by a skip rule only           11
   Notes                           0         by a repeat count only         0
   Automatic fields (meta)         3         by both                        0
                                           Depend on / feed into       11 / 3
------------------------------------------------------------------------------
(21 form items)
```

**What to look at**

- **Left side:** what the form holds: 15 questions, 3 repeat groups, and 3 fields the device fills in by itself (the start time, the end time and the device's ID).
- **Right side:** how questions depend on one another. "Asked only sometimes: 11" matters for analysis: eleven questions are skipped for some respondents, so an empty answer there may mean "not asked", not "refused". The section "Why asked only sometimes matters" below shows how to tell the two apart.

Now look at the rows:

```stata
list variable field_type var_label, noobs string(45)
```

```
  +--------------------------------------------------------------------------+
  |    variable     field_type                                     var_label |
  |--------------------------------------------------------------------------|
  |   starttime          start                                               |
  |     endtime            end                                               |
  |    deviceid       deviceid                                               |
  |     enum_id           text                                Interviewer ID |
  |        hhid        integer                                  Household ID |
  |--------------------------------------------------------------------------|
  |     village     select_one                                       Village |
  |      region     select_one                                        Region |
  |  visit_date           date                                 Date of visit |
  |     consent     select_one   Does the household agree to be interviewed? |
  |     members   begin repeat                             Household members |
  |--------------------------------------------------------------------------|
  | member_name           text                      Name of household member |
  |  member_age        integer                                  Age in years |
  |  member_sex     select_one                                           Sex |
  |   has_plots     select_one              Does this person farm any plots? |
  |       plots   begin repeat                   Plots farmed by this person |
  |--------------------------------------------------------------------------|
  |   plot_size        decimal                             Plot size (acres) |
  |   plot_crop     select_one                        Main crop on this plot |
  |      assets   begin repeat                     Things the household owns |
  |  asset_name           text                                   What is it? |
  | asset_count        integer                                     How many? |
  |--------------------------------------------------------------------------|
  |       notes           text                             Interviewer notes |
  +--------------------------------------------------------------------------+
```

**What to look at:** you can read the shape of the survey from this list. `members` begins a repeat group, `plots` begins another one inside it, and `assets` begins a third beside them. The codebook has 52 columns in all; `describe` shows them. In Stata's Data Browser (type `browse`) it looks like this for the practice form `household`:

![The codebook in Stata's Data Browser](images/04-codebook-browse.png)

## Step 6. Save the codebook for colleagues

```stata
ctoapi form village, clear nosummary save("data/village_codebook.xlsx") replace
```

```
(form definition village version 2611281 from the server, the version in use now; 2 versions on the server)
(codebook saved to C:/Users/you/village_project/data/village_codebook.xlsx)
(21 form items)
```

## Step 7. Make a Word file for reviewing the questionnaire

```stata
ctoapi form village, review saving("data") replace
```

```
Review document of village saved: C:/Users/you/village_project/data/village_review.docx
(a Word file: 15 rows, shaded by the kind of question, 0 groups and 3 repeat groups; add all to show calculations and automatic fields too)
```

**What to look at:** open `village_review.docx`. It lists every question with its answer choices, its skip rule ("asked only when") and its answer check ("answer must be"), with rows shaded by the kind of question and a band for each repeat group. It is made for reading a questionnaire with a team before fieldwork.

## Step 8. Keep the labels in your daily file

`ctoapi sync` (guide 2, step 8) takes the same option:

```stata
ctoapi sync village using "data/village.dta", clear nosummary xlsform(server)
describe hhid village region
```

```
Form village (version 2611281): 38 variables matched to questions in the form, 4 added by SurveyCTO itself; 5 sets of answer labels added (value labels)
(no new submissions since the last run; 1 saved submission refreshed; 6 in C:/Users/you/village_project/data/village.dta)

Variable      Storage   Display    Value
    name         type    format    label      Variable label
------------------------------------------------------------------------------------------------------------------------
hhid            int     %10.0g                Household ID
village         byte    %10.0g     village    Village
region          byte    %10.0g     region     Region
```

**What to look at:** the saved file now has the labels, and `ctoapi sync` remembers the option: on later runs you can leave `xlsform(server)` out and the labels are applied again from the server's current questionnaire.

## Check yourself

After step 2, `tabulate member_sex_1` should show 3 Female and 3 Male, under the heading `Sex [1]`.

## Common mistakes

- **Comparing with the word alone:** `count if region == "North"` gives "type mismatch", because `region` holds numbers. Write `region == 1` or `region == "North":region`.
- **Expecting words for a text answer:** value labels are only for answers stored as numbers. A choice list whose codes are words (`piped`, `well`) arrives as text and stays text.
- **The server will not hand over the questionnaire:** fetching it has not been tested for accounts that sign in through another service (single sign-on). If it fails, download the form's `.xlsx` from SurveyCTO's Design tab and use `xlsform("forms/village.xlsx")`.

## Next

The data are labelled, but members and plots are still spread over numbered columns. Go on to [guide 5: Repeat groups](05-repeat-groups.md).

## More detail

The sections below use the practice forms `household` and `longnames`.

### Label the data as it is downloaded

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

### A codebook of the questionnaire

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

### Why "asked only sometimes" matters for analysis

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

### Other things the codebook can do

```stata
* labels in another language of the questionnaire
ctoapi form household, clear language(French)

* save the codebook as an Excel file for the team
ctoapi form household, clear save("docs/codebook.xlsx") replace

* an earlier version of the questionnaire, and keep a copy of it
ctoapi form household, clear version(2611270) saveform("forms/household_old.xlsx") replace
```

`r(versions)` lists the versions on the server, the one in use first.

### Long or awkward question names

Stata names can be at most 32 characters, cannot start with a digit and cannot contain a dot. SurveyCTO allows all of these. When a name does not fit, `ctoapi` changes it as little as it can, and keeps the original name with the variable so nothing is lost.

The practice server has a form called `longnames`, made of such names, so you can see what happens.

#### Without the questionnaire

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

#### With the questionnaire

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

#### Questions where several answers can be ticked

The practice form has a question where several crops can be ticked. SurveyCTO sends such a question as one column per crop, holding 1 if it was ticked and 0 if not. With the questionnaire, each column says which crop it stands for and reads Yes or No.

```stata
describe crops_grown_on_this_plot_last_1 crops_grown_on_this_plot_last_12, fullnames
tabulate crops_grown_on_this_plot_last_1
```

![One column per answer choice, labelled with the choice and reading Yes or No](images/04-yesno-columns.png)

*Each column names its crop ("Crops grown last season: Maize") and carries a Yes/No label. Real output from the practice server.*

Answers that arrive as text, such as `piped` for the drinking-water question, are left as text: a value label can only be attached to a number.

#### What is remembered about each variable

```stata
char list water_source[]
```

![What ctoapi records on a variable](images/04-characteristics.png)

*Stata calls these notes "characteristics". They hold the question text, the question type, and the name the question and the column had in SurveyCTO. Real output from the practice server.*

### A copy of the questionnaire for paper, and a Word template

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

### More files about a form (new in 1.5.0)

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

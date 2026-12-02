# 5. Repeat groups

*New to a word on this page? See [Words you will meet](00-words.md).*

**At the end of this guide you will be able to:** recognise repeat groups in wide format, get one dataset for each level of a survey (long format), answer questions about members and plots in one line, save one file for each level, and merge two levels yourself.

**Before you start:** finish guides [1](01-connect.md), [2](02-download.md) and [4](04-labels-and-forms.md). The practice server is running, you are connected, and Stata is working in your project folder.

A *repeat group* is a block of questions asked several times. The village survey has three:

- **members**: name, age and sex, once for every person in the household;
- **plots**: size and crop, once for every plot a member farms. This group sits *inside* members;
- **assets**: what the household owns, once for every kind of thing. This group sits *beside* members.

So the survey has data at four levels: the household, its members, the members' plots, and the household's belongings.

## Step 1. See repeat groups in wide format

A plain download gives *wide format*: one row for each household, and every repeated question as a numbered column.

```stata
ctoapi data village, clear nosummary xlsform(server)
list hhid member_name_1 member_age_1 member_name_2 member_age_2 member_name_3 member_age_3, noobs
```

```
  +---------------------------------------------------------------------------------------------------+
  | hhid   member_name_1   member_age_1   member_name_2   member_age_2   member_name_3   member_age_3 |
  |---------------------------------------------------------------------------------------------------|
  |  101           Yusuf             41           Amina             34           Bilal             12 |
  |  102           Grace             29                              .                              . |
  |  103          Daniel             52            Ruth             47                              . |
  |  104            Hana             23                              .                              . |
  |  105            Omar             38           Leila             36            Sami              9 |
  |---------------------------------------------------------------------------------------------------|
  |  106           Maria             61                              .                              . |
  +---------------------------------------------------------------------------------------------------+
```

**What to look at:** the number at the end of a name is the member's number. Household 101 has three members, household 102 has one, and the unused columns are empty. Plots carry two numbers: `plot_size_2_1` is plot 1 of member 2. `describe member_* has_plots_* plot_* asset_*` lists all 28 such columns.

## Step 2. See why wide format is awkward

Question: what is the average age of the people in these households?

```stata
summarize member_age_1
```

```
    Variable |        Obs        Mean    Std. dev.       Min        Max
-------------+---------------------------------------------------------
member_age_1 |          6    40.66667    14.12327         23         61
```

**What to look at:** 6 observations. This is the average age of each household's *first* member only. The other five people are in other columns.

To count everybody, the columns have to be put under each other first. Stata's `reshape` does that:

```stata
preserve
keep hhid KEY member_name_* member_age_*
reshape long member_name_ member_age_, i(KEY) j(member_no)
drop if missing(member_age_)
summarize member_age_
restore
```

```
(j = 1 2 3)

Data                               Wide   ->   Long
-----------------------------------------------------------------------------
Number of observations                6   ->   18
Number of variables                   8   ->   5
j variable (3 values)                     ->   member_no
xij variables:
member_name_1 member_name_2 member_name_3 ->   member_name_
 member_age_1 member_age_2 member_age_3   ->   member_age_
-----------------------------------------------------------------------------
(7 observations deleted)

    Variable |        Obs        Mean    Std. dev.       Min        Max
-------------+---------------------------------------------------------
 member_age_ |         11    34.72727    15.93795          9         61
```

**What to look at:** the right answer is 34.7 years, over 11 people. It took five lines, you had to know which columns belong together, and the plots (with their two numbers) would need a second, harder reshape. Long format does this work for you.

## Step 3. Get one dataset for each level

```stata
ctoapi data village, clear bylevel xlsform(server) nosummary
```

```
  repeat group members: 11 rows in frame rep_members
  repeat group plots: 8 rows in frame rep_plots
  repeat group assets: 6 rows in frame rep_assets
Form village (version 2611281): 10 variables matched to questions in the form, 6 added by SurveyCTO itself; 3 sets of answer labels added (value labels)

------------------------------------------------------------------------------
 ctoapi bylevel  one dataset for each level                       4 levels
------------------------------------------------------------------------------
 Frame                          rows   One row for each    Taken from above
   default                         6   submission
   rep_members                    11   members row         13 variables of default
   rep_assets                      6   assets row          13 variables of default
   rep_plots                       8   plots row           17 variables of rep_members
------------------------------------------------------------------------------
 Every repeat-group row has submission_key (which submission it belongs to) and a
 row number for each level (such as members_no), and carries the variables of the
 rows above it. The submissions have _count_repeat: how many rows each has.
 Save them with export(dta); the frames stay in memory until you drop them.
------------------------------------------------------------------------------
(6 submissions from village)
```

**What to look at:** the table is the map of your data.

| Frame | Rows | One row for each |
|---|---|---|
| `default` (the data in memory) | 6 | household interview |
| `rep_members` | 11 | household member |
| `rep_plots` | 8 | plot of a member |
| `rep_assets` | 6 | thing a household owns |

A *frame* is a second dataset that Stata holds in memory next to the main one. You run a command in a frame by writing `frame name:` in front of it. The last column of the table says that every row has been given the answers of the rows above it: a plot row carries its member's 17 variables, which include the household's.

## Step 4. Look at the households

```stata
list hhid village region _count_members _count_plots _count_assets, noobs
```

```
  +---------------------------------------------------------------------------+
  | hhid     village   region   _count_members   _count_plots   _count_assets |
  |---------------------------------------------------------------------------|
  |  101   Riverside    North                3              2               2 |
  |  102   Riverside    North                1              1               0 |
  |  103     Hilltop    South                2              3               1 |
  |  104     Hilltop    South                1              0               2 |
  |  105   Riverside    North                3              1               1 |
  |---------------------------------------------------------------------------|
  |  106     Hilltop    South                1              1               0 |
  +---------------------------------------------------------------------------+
```

**What to look at:** the numbered columns are gone, and each household has a count for every level instead. Household 104 has one member, no plots and two belongings.

## Step 5. Look at the members

```stata
frame rep_members: list hhid members_no member_name member_age member_sex has_plots _count_plots region, noobs sepby(hhid)
```

```
  +-----------------------------------------------------------------------------------------------+
  | hhid   members_no   member_name   member_age   member_sex   has_plots   _count_plots   region |
  |-----------------------------------------------------------------------------------------------|
  |  101            1         Yusuf           41         Male          No              0    North |
  |  101            2         Amina           34       Female         Yes              2    North |
  |  101            3         Bilal           12         Male           .              0    North |
  |-----------------------------------------------------------------------------------------------|
  |  102            1         Grace           29       Female         Yes              1    North |
  |-----------------------------------------------------------------------------------------------|
  |  103            1        Daniel           52         Male         Yes              1    South |
  |  103            2          Ruth           47       Female         Yes              2    South |
  |-----------------------------------------------------------------------------------------------|
  |  104            1          Hana           23       Female          No              0    South |
  |-----------------------------------------------------------------------------------------------|
  |  105            1          Omar           38         Male         Yes              1    North |
  |  105            2         Leila           36       Female          No              0    North |
  |  105            3          Sami            9         Male           .              0    North |
  |-----------------------------------------------------------------------------------------------|
  |  106            1         Maria           61       Female         Yes              1    South |
  +-----------------------------------------------------------------------------------------------+
```

**What to look at**

- **One row for each person**, 11 in all.
- **`members_no`** is the person's number within the household: the same number that was at the end of `member_age_2` in wide format.
- **`hhid` and `region` are on every row**, although they were asked once per household. `ctoapi` brought them down.
- **`has_plots` is empty for Bilal and Sami.** They are children, and the questionnaire asks about plots only from age 15. Empty here means "not asked", which is not the same as "No".

`frame rep_members: describe` shows all 26 variables. Three of them are worth knowing: `submission_key` (which interview the row belongs to), `KEY` (the row's own ID) and `PARENT_KEY` (the ID of the row above it).

## Step 6. Ask the question from step 2 again

```stata
frame rep_members: summarize member_age
frame rep_members: tabulate region, summarize(member_age)
```

```
    Variable |        Obs        Mean    Std. dev.       Min        Max
-------------+---------------------------------------------------------
  member_age |         11    34.72727    15.93795          9         61

            |       Summary of Age in years
     Region |        Mean   Std. dev.       Freq.
------------+------------------------------------
      North |   28.428571   12.817399           7
      South |       45.75    16.23525           4
------------+------------------------------------
      Total |   34.727273   15.937948          11
```

**What to look at:** the same 34.7 as in step 2, in one line. And because `region` is already on every member's row, the average by region needs no merging.

## Step 7. Look at the plots: a repeat group inside a repeat group

```stata
frame rep_plots: list hhid members_no plots_no member_name plot_size plot_crop region, noobs sepby(hhid)
frame rep_plots: tabulate plot_crop, summarize(plot_size)
```

```
  +-----------------------------------------------------------------------------+
  | hhid   members_no   plots_no   member_name   plot_size   plot_crop   region |
  |-----------------------------------------------------------------------------|
  |  101            2          1         Amina          .5       Maize    North |
  |  101            2          2         Amina         1.2        Rice    North |
  |-----------------------------------------------------------------------------|
  |  102            1          1         Grace          .8       Beans    North |
  |-----------------------------------------------------------------------------|
  |  103            1          1        Daniel           2       Maize    South |
  |  103            2          1          Ruth          .3       Beans    South |
  |  103            2          2          Ruth          .6        Rice    South |
  |-----------------------------------------------------------------------------|
  |  105            1          1          Omar         1.5        Rice    North |
  |-----------------------------------------------------------------------------|
  |  106            1          1         Maria          .9       Maize    South |
  +-----------------------------------------------------------------------------+

  Main crop |
    on this |    Summary of Plot size (acres)
       plot |        Mean   Std. dev.       Freq.
------------+------------------------------------
      Maize |   1.1333333   .77674535           3
       Rice |         1.1   .45825757           3
      Beans |         .55   .35355339           2
------------+------------------------------------
      Total |        .975   .56505373           8
```

**What to look at**

- **A plot has two numbers:** `members_no` says whose plot it is, `plots_no` which of that person's plots. Together with the household they identify the row.
- **Each plot carries its farmer's name and its household's region.** So "plot size by the farmer's sex" is one line too: `frame rep_plots: tabulate member_sex, summarize(plot_size)`.
- **People without plots are simply not here.** Yusuf, Hana and Leila farm none; the children were not asked. Household 104 does not appear at all.

## Step 8. Look at the belongings: a repeat group beside the members

```stata
frame rep_assets: list hhid assets_no asset_name asset_count village, noobs sepby(hhid)
```

```
  +---------------------------------------------------------+
  | hhid   assets_no   asset_name   asset_count     village |
  |---------------------------------------------------------|
  |  101           1      Bicycle             2   Riverside |
  |  101           2        Radio             1   Riverside |
  |---------------------------------------------------------|
  |  103           1       Plough             1     Hilltop |
  |---------------------------------------------------------|
  |  104           1        Radio             1     Hilltop |
  |  104           2        Phone             2     Hilltop |
  |---------------------------------------------------------|
  |  105           1      Bicycle             1   Riverside |
  +---------------------------------------------------------+
```

**What to look at:** belongings are a dataset of their own, with the household's answers on each row and no member number. A bicycle belongs to the household, not to member 1, so `ctoapi` never pairs belongings with members.

## Step 9. Bring down only the variables you name

By default every row gets all the variables of the rows above it. For a long questionnaire that is a lot of columns. `carry()` names the ones you want:

```stata
ctoapi data village, clear bylevel carry(hhid) xlsform(server) nosummary
frame rep_plots: describe, simple
```

```
(the same table as in step 3, now saying "1 variable" in its last column)

submission~y  plots_no      plot_crop     KEY           _parent       hhid
members_no    plot_size     PARENT_KEY    SET_OF_plots  _level
```

**What to look at:** the plots now carry `hhid` and nothing else from above. The ID columns are always there. (Before running `bylevel` a second time, drop the frames of the first run: `frame drop rep_members rep_plots rep_assets`.)

## Step 10. Save one file for each level

```stata
ctoapi data village, clear bylevel carry(hhid) xlsform(server) nosummary export(dta) exportdir("data/levels")
```

```
(the same table again, and then:)

Saved 4 files:
  C:/Users/you/village_project/data/levels/village_20261201_212942.dta
  C:/Users/you/village_project/data/levels/village_20261201_212942_rep_members.dta
  C:/Users/you/village_project/data/levels/village_20261201_212942_rep_plots.dta
  C:/Users/you/village_project/data/levels/village_20261201_212942_rep_assets.dta
```

**What to look at:** the first file holds the households; the others are named after their frame. The numbers are the date and time of the download. Each file opens on its own with `use`, labels included.

## Step 11. Merge two levels yourself

Sometimes you want a variable that was not brought down. Here the members file has `hhid` only, and you want each member's village and region. They are in the households file.

The one thing to know: the households file calls the interview's ID `KEY`; every repeat-group file calls the same thing `submission_key`.

```stata
use "data/levels/village_20261201_212942.dta", clear
keep KEY village region
rename KEY submission_key
tempfile hh
save `hh'

use "data/levels/village_20261201_212942_rep_members.dta", clear
merge m:1 submission_key using `hh'
```

```
    Result                      Number of obs
    -----------------------------------------
    Not matched                             0
    Matched                                11  (_merge==3)
    -----------------------------------------
```

**What to look at:** all 11 members found their household. `m:1` means "many members, one household".

Between two repeat groups, use the row numbers as well. To put each farmer's age on the plots, the keys are the interview *and* the member's number:

```stata
use "data/levels/village_20261201_212942_rep_members.dta", clear
keep submission_key members_no member_name member_age member_sex
tempfile mem
save `mem'

use "data/levels/village_20261201_212942_rep_plots.dta", clear
merge m:1 submission_key members_no using `mem'
list hhid members_no plots_no member_name member_age plot_size _merge, noobs sepby(hhid)
```

```
    Result                      Number of obs
    -----------------------------------------
    Not matched                             5
        from master                         0  (_merge==1)
        from using                          5  (_merge==2)

    Matched                                 8  (_merge==3)
    -----------------------------------------

  +--------------------------------------------------------------------------------------+
  | hhid   members_no   plots_no   member_name   member_age   plot_size           _merge |
  |--------------------------------------------------------------------------------------|
  |  101            2          1         Amina           34          .5      Matched (3) |
  |  101            2          2         Amina           34         1.2      Matched (3) |
  |--------------------------------------------------------------------------------------|
  |  102            1          1         Grace           29          .8      Matched (3) |
  |--------------------------------------------------------------------------------------|
  |  103            1          1        Daniel           52           2      Matched (3) |
  |  103            2          1          Ruth           47          .3      Matched (3) |
  |  103            2          2          Ruth           47          .6      Matched (3) |
  |--------------------------------------------------------------------------------------|
  |  105            1          1          Omar           38         1.5      Matched (3) |
  |--------------------------------------------------------------------------------------|
  |  106            1          1         Maria           61          .9      Matched (3) |
  |--------------------------------------------------------------------------------------|
  |    .            1          .         Yusuf           41           .   Using only (2) |
  |    .            3          .         Bilal           12           .   Using only (2) |
  |    .            1          .          Hana           23           .   Using only (2) |
  |    .            2          .         Leila           36           .   Using only (2) |
  |    .            3          .          Sami            9           .   Using only (2) |
  +--------------------------------------------------------------------------------------+
```

**What to look at:** all 8 plots found their farmer. The 5 rows marked "Using only" are the people who farm no plot: they are in the members file but have no row among the plots. Whether to keep them depends on your question. For "average plot size" drop them (`drop if _merge == 2`); for "how many adults farm nothing" they are exactly the rows you want.

## Check yourself

After step 3:

- `frame rep_members: count` gives 11, `frame rep_plots: count` gives 8, `frame rep_assets: count` gives 6.
- `frame rep_plots: summarize plot_size` gives a mean of .975.
- `tabulate _count_members` shows three households with 1 member, one with 2 and two with 3.

## Common mistakes

- **Averaging a numbered column in wide format** (`summarize member_age_1`) and reading it as the average over everybody. It covers first members only (step 2).
- **Merging on the wrong key.** Households use `KEY`, repeat groups use `submission_key`. Rename one before merging (step 11). Between two repeat groups, add the row number (`members_no`).
- **Treating "Using only" or empty rows as errors.** A member with no plots, or a household with no belongings, is not missing data. The counts (`_count_plots`, `_count_assets`) say 0 for them.
- **"frame rep_members already exists":** the frames of an earlier run are still in memory. Drop them first, or add `replace`.
- **Expecting `bylevel` with another layout.** It reads SurveyCTO's long format, so it cannot be combined with `format(widecsv)` and the like.

## Next

You have labelled data at every level, saved as files. From here:

- [Guide 6: Photos and other files](06-attachments.md)
- [Guide 7: Interview quality](07-quality.md)
- [Guide 11: Save copies and share](11-export.md)

## More detail

### What bylevel adds, in one place

| Added to | Variable | What it is |
|---|---|---|
| every repeat-group row | `submission_key` | the `KEY` of the interview the row belongs to |
| every repeat-group row | `members_no`, `plots_no`, `assets_no` | the row's number at each level, named after the repeat group |
| every repeat-group row | the variables of the rows above it | all of them, or those named in `carry()` |
| every household, and every row that has a repeat group inside it | `_count_members`, `_count_plots`, `_count_assets` | how many rows it has in that repeat group |

`dropempty` can be added to leave out columns with nothing in them. With `export(xlsx)` you get one workbook with a sheet for each level, and with `export(csv)` one csv file for each level.

The sections below describe the building blocks `bylevel` is made of. They use the practice form `household`, which has one repeat group.

### The long layout, linked

```stata
ctoapi data household, clear format(longcsv) allrepeats link replace
```

```
  repeat group members: 5 rows in frame rep_members

------------------------------------------------------------------------------
 ctoapi link  repeat groups                                       1 linked
------------------------------------------------------------------------------
 Frame                       Level              rows   Parent frame  no parent
   default                   main                  3
   rep_members               members               5   default              0
------------------------------------------------------------------------------
 Each row of a repeat group (child) has _parent, which points to its row in the
 frame above it (parent). Copy variables down from the parent with frget, e.g.
   frame rep_members: frget SubmissionDate, from(_parent)
 The repeat-group frames stay in memory; remove them with frame drop when done.
------------------------------------------------------------------------------
```

**What the output means**

- The 3 households are in the main data. The 5 household members are in a second dataset held in memory, a frame, called `rep_members`.
- **Parent frame:** each member row knows which household it belongs to.
- **no parent:** member rows whose household is missing from the download. It should be 0. If it is not, the household was probably rejected in review while its members were exported.

With a repeat inside a repeat (plots of each member), the table shows the chain: plots point to members, members point to households.

### Working with the linked data

```stata
* bring household information down to each member
frame rep_members: frget hhid deviceid, from(_parent)

* work in the members data
frame change rep_members
tabulate deviceid
frame change default

* how many members did each household report?
summarize _count_members
```

`_count_members` is added to the household data: the number of member rows of each household.

### Without linking

```stata
* each repeat group in its own frame, kept in memory
ctoapi data household, clear format(longcsv) allrepeats replace keepframes

* only some repeat groups, with your own prefix for the frame names
ctoapi data household, clear format(longcsv) repeats(members) rprefix(r_) replace keepframes
```

Without `keepframes` or `link`, the repeat frames are removed again once the command has used them (for example to export them); `ctoapi` leaves in memory only what you asked for.

### The wide layout and reshape

In the default layout the members are columns. To turn them into rows yourself:

```stata
ctoapi data household, clear
keep KEY member_name_*
reshape long member_name_, i(KEY) j(member)
```

`ctoapi` names the numbered columns so that this works even when it had to shorten a long question name.

### Save everything as files

```stata
ctoapi data household, clear format(longcsv) allrepeats replace ///
    xlsform(server) export(dta) exportdir("data")
```

This saves the main data and one `.dta` file per repeat group, each with labels from the questionnaire.

Next: [Photos and other files](06-attachments.md)

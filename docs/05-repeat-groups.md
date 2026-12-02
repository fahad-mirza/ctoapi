# 5. Repeat groups

*New to a word on this page? See [Words you will meet](00-words.md).*

The pictures on this page come from the practice server. To follow along, start it and log in first: `ctoapi_mock start`, then `ctoapi connect, server(http://localhost:8765) username(tester) password(secret)`.

Typed in Stata to get the picture below:

```stata
ctoapi data household, clear format(longcsv) allrepeats link replace nosummary
frame rep_members: frget hhid, from(_parent)
frame rep_members: list hhid member_name in 1/5, noobs clean
```

![Household members linked to their household](images/05-repeat-groups.png)

*Household members linked to their household. Real output from the practice server.*

A repeat group is a set of questions asked several times in one interview: once for each household member, each plot, each child. One household then has several rows of answers.

SurveyCTO can deliver these in two ways.

| Layout | How repeats arrive | Good for |
|---|---|---|
| Wide (the default) | Numbered columns in the main data: `member_name_1`, `member_name_2`, ... | A quick look; one row per household |
| Long (`format(longcsv)`) | A separate table per repeat group, one row per member | Analysis of members, plots, children |

## The long layout, linked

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

## Working with the linked data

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

## Without linking

```stata
* each repeat group in its own frame, kept in memory
ctoapi data household, clear format(longcsv) allrepeats replace keepframes

* only some repeat groups, with your own prefix for the frame names
ctoapi data household, clear format(longcsv) repeats(members) rprefix(r_) replace keepframes
```

Without `keepframes` or `link`, the repeat frames are removed again once the command has used them (for example to export them); `ctoapi` leaves in memory only what you asked for.

## The wide layout and reshape

In the default layout the members are columns. To turn them into rows yourself:

```stata
ctoapi data household, clear
keep KEY member_name_*
reshape long member_name_, i(KEY) j(member)
```

`ctoapi` names the numbered columns so that this works even when it had to shorten a long question name.

## Save everything as files

```stata
ctoapi data household, clear format(longcsv) allrepeats replace ///
    xlsform(server) export(dta) exportdir("data")
```

This saves the main data and one `.dta` file per repeat group, each with labels from the questionnaire.

Next: [Photos and other files](06-attachments.md)

## One dataset for each level, with everything a row needs

`link` ties the frames together and leaves it to you to copy variables down. `bylevel` does the copying for you, and adds plain ID numbers:

```stata
ctoapi data household, clear bylevel xlsform(server)
```

You do not need `format(longcsv)` or `allrepeats` with it; `bylevel` asks for both itself.

What each repeat-group frame gets:

| Variable | What it is |
|---|---|
| `submission_key` | The `KEY` of the interview the row belongs to |
| `members_no`, `plots_no`, ... | The row's number in its repeat group, and in every repeat group above it. A plot of member 2 has `members_no` 2 and its own `plots_no` |
| the variables of the rows above | A member row carries the household's variables; a plot row its member's and its household's, labels included |

The submissions get `_count_members`, `_count_plots` and so on: how many rows each has, 0 when it has none.

Good to know:

- **Choosing what comes down.** A long household questionnaire would put hundreds of columns on every plot row. `carry(hhid region)` brings down only what you name.
- **A repeat group inside a repeat group** works at any depth. The inner frame gets one row number per level.
- **Repeat groups side by side** (say `members` and `assets`) each get their own frame. They are never paired row by row.
- **Nobody is invented.** A member with no plots has no row in the plots frame; in the members frame their `_count_plots` is 0.
- **A question of yours with the same name** as a row number (a form field really called `members_no`) is left alone; the row number is then called `_members_no`.
- **Saving.** Add `export(dta) exportdir("data")` for one `.dta` per level, or `export(xlsx)` for one workbook with a sheet for each.
- **The frames stay in memory** after the command, as with `link`. Remove them with `frame drop rep_members` when you are done.

```stata
* average age of members, by region of their household
frame rep_members: tabulate region, summarize(member_age)

* every plot with its farmer's name and household
frame rep_plots: list submission_key members_no plots_no member_name plot_size, sepby(submission_key)
```

To leave out columns that hold nothing in any row, add `dropempty`.

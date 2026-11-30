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

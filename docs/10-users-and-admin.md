# 10. Users and server settings

*New to a word on this page? See [Words you will meet](00-words.md).*

The pictures on this page come from the practice server. To follow along, start it and log in first: `ctoapi_mock start`, then `ctoapi connect, server(http://localhost:8765) username(tester) password(secret)`.

Typed in Stata to get the picture below:

```stata
ctoapi users list, clear
list, noobs clean
ctoapi role enumerator
```

![Users, and what a role is allowed to do](images/10-users-and-roles.png)

*Users, and what a role is allowed to do. Real output from the practice server.*

These commands need a role on the server that is allowed to manage users. Some features (workflow profiles, AI) need a SurveyCTO plan that includes them; if yours does not, the server says so and `ctoapi` passes the message on.

## Look around

```stata
ctoapi list forms, clear
ctoapi list users, clear
ctoapi list roles, clear
ctoapi list groups, clear
ctoapi list teams, clear
```

Each fills Stata with one row per item. Add `frame(name)` to keep your data in memory.

```stata
ctoapi users get me@example.org
ctoapi role enumerator
```

```
Permissions of role enumerator
  Role ID: enumerator
  System permissions:
    User management: add, edit; not allowed: delete
  Group permissions:
    Group 1: The root or home group (outside all groups)
      Shared group: no
      Permissions:
        Forms: see forms, download data; not allowed: delete forms
        Datasets: see server datasets; not allowed: delete server datasets
```

This answers the common question "why can this person not see that form?": the role lists what is allowed and what is not.

## Create and change users

```stata
* an enumerator with a password
ctoapi users create enum12, role(enumerator) password(Field-2026-x7)

* a supervisor who gets an invitation by email and sets their own password
ctoapi users create ana@example.org, role(supervisor) invite

ctoapi users update enum12, role(supervisor)
ctoapi users delete enum12, confirm
```

## Many users at once

Put the users in a dataset, one row each, and create them in one go. This is how a team of 60 enumerators is set up in a minute.

```stata
import excel "team/enumerators.xlsx", firstrow clear
ctoapi users bulkcreate, username(user) role(role) password(pw)
```

```
Bulk create result:
  Created:         1
  Failures:        1
    bad: The username must be an email address for this role.
```

Each row that failed is listed with the server's reason, so you can fix just those. `bulkupdate` and `bulkdelete` work the same way.

## Server settings

```stata
* in CSV downloads, replace line breaks inside answers with a space
ctoapi server linebreak, value(" ")
ctoapi server linebreak, clear          // back to keeping them
```

## AI transcription and translation

If your plan includes SurveyCTO's AI features, you can start a run for audio recordings and follow it:

```stata
ctoapi ai submit, forms(household) transcribe audiofields(all)
ctoapi ai status `r(runid)'
```

The results are added to the submissions as comments. Runs use your server's paid AI allowance.

## Anything else

`ctoapi request` sends any request the SurveyCTO API accepts, for the day SurveyCTO adds something new:

```stata
ctoapi request GET /api/v2/forms/ids, load clear
```

## Tested on

The read commands on this page were tested on a real server. Creating and changing users, workflow profiles, AI runs and the line-break setting were tested on the built-in practice server only. If you use them on a real server, a short report of how it went is very welcome.

Next: [Save copies and share](11-export.md)

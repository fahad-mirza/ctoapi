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

These commands need a role on the server that is allowed to manage users. Some features (AI, and most parts of workflow profiles) need a SurveyCTO plan that includes them; if yours does not, the server says so and `ctoapi` passes the message on.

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

## Workflow profiles

A workflow profile is a set of rules attached to a role. It decides what the users of that role see when they collect data, in a web browser and (from SurveyCTO 2.86) in the phone app, and what a phone downloads when it is set up. It changes what people see, not what they are allowed to do.

```stata
* make a profile, look at it, attach it to a role
ctoapi workflow create, name("Field enumerator") description("For field staff")
ctoapi workflow get `r(id)'
ctoapi workflow attach 1, role(enumerator)
ctoapi workflow role enumerator
```

```
Created workflow profile Field enumerator (ID 1)
Workflow profile 1: Field enumerator
  For field staff
  version 1, updated 01 Dec 2026 15:15:48 UTC
Workflow profile 1 now applies to role enumerator
Workflow profile 1: Field enumerator
  For field staff
  version 1, updated 01 Dec 2026 15:15:48 UTC
```

The last three lines are the answer to `ctoapi workflow role enumerator`: the profile that role now has.

**What every plan can do: the phone setup.** Put the forms a new phone should download into a small settings file, and give it with `config()`:

```json
{"mobile": {"setup": {"form_ids": ["household", "follow_up"],
                      "include_cases_dataset": true,
                      "extra_instructions": "Call your supervisor if a form is missing."}}}
```

```stata
ctoapi workflow update 1, config("setup.json")
```

**What needs a plan that includes workflow profiles:** everything that changes the screens (the home screen, where the app opens, greetings, colours, labels and messages, form rules). On a server without it, the server refuses and names the parts:

```
not allowed (error 403; your role or your SurveyCTO plan may not permit this): Workflow profiles are not
    enabled on this server, so these sections cannot be changed: menu_config, ui_messages.
```

A few things to know:

- **Updating keeps what you leave out.** Without `config()` all settings stay. With `config()`, the file replaces the stored web settings; the phone settings stay unless the file has a `mobile` part.
- **Two people changing one profile.** Add `expectedversion(#)` with the version you read (`r(version)` after `workflow get`). If someone changed the profile in the meantime, the server refuses, and nothing is overwritten.
- **Deleting.** A profile that a role still uses cannot be deleted; detach it first with `ctoapi workflow detach, role(enumerator)`. Deleting needs `confirm`.
- **Device settings** (which menus a phone shows, its admin password and so on) are sent from a phone on the server's website. The API shows who sent them, but cannot set them.
- **Older servers.** A server that still uses "default device configurations" lets you read profiles but refuses changes until a full administrator switches it on the website's Collect tab. That switch cannot be undone.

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

The read commands on this page were tested on a real server, and so were all the workflow profile commands (on SurveyCTO 2.86, on a plan without the screen-changing parts, so those were seen being refused, not working). Creating and changing users, AI runs and the line-break setting were tested on the built-in practice server only. If you use them on a real server, a short report of how it went is very welcome.

Next: [Save copies and share](11-export.md)

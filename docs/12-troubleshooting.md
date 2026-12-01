# 12. When something goes wrong

*New to a word on this page? See [Words you will meet](00-words.md).*

Typed in Stata to get the picture below:

```stata
ctoapi version
```

![Checking that your copy is the published one](images/12-version.png)

*Checking that your copy is the published one. Real output, after installing from GitHub.*

`ctoapi` shows SurveyCTO's own message whenever the server refuses something, with a plain explanation in front. This page lists what you are most likely to meet.

## Messages while it works (nothing is wrong)

| Message | What is happening |
|---|---|
| `... pausing 41 s to stay under SurveyCTO's limit of 30 requests a minute` | SurveyCTO answers 30 requests a minute. `ctoapi` waits its turn |
| `note: SurveyCTO allows downloading all submissions at once only every few minutes; waiting ...` | You asked for a full download twice in a short time. `ctoapi` waits as long as the server says. Use `ctoapi sync` or `since()` to avoid it |
| `note: the server is still busy with another request ...; trying again in 5 seconds` | The server handles one request at a time. Someone else, or another program, is using it |
| `note: SurveyCTO's limit of 30 requests a minute was reached (rate limit); waiting 15 seconds` | Another program is using the same server at the same time |

Press Break in Stata to stop waiting.

## Errors

| Message starts with | Stata's code | What it means | What to do |
|---|---|---|---|
| `login failed (error 401)` | r(672) | Wrong username or password | Check both. See the note on `$` below |
| `not allowed (error 403)` | r(672) | Your role on the server, or your SurveyCTO plan, does not permit this | Ask the server's administrator; `ctoapi role yourrole` shows what your role allows |
| `not found (error 404)` | r(601) | No form or dataset with that name | Check the spelling: `ctoapi list forms, clear` |
| `the server could not accept the request (error 400)` | r(198) | Something in the request is not valid; the server's message says what | Read the rest of the line |
| `the server refused because of how things stand there now (error 409)` | r(677) | The request does not fit the present state: a user with that name already exists, a workflow profile is still attached to a role, or someone else changed the profile after you read it | Read the server's own sentence after the colon; it says what to do first |
| `not connected to a SurveyCTO server` | r(198) | No connection yet, or Stata was restarted | Run `ctoapi connect` again |
| a message about a certificate, or that the server could not be reached | r(631) | No internet, a wrong server name, or your network blocks the connection | Check the server name; try a browser; ask your IT team whether the office network sends internet traffic through a proxy (a gatekeeper computer) |

After any refused request, `r(http)` holds the server's code (401, 404 and so on).

## A password that is right but refused

```
login failed (error 401): check the username and password ...
note: if the password has a $ followed by a letter, or a left quote (`), Stata changed it before ctoapi
      received it (Stata reads those as its own symbols). Use a credentials file, or type the password
      in the window of ctoapi login; see help ctoapi
```

Stata treats `$name` and `` `name' `` in any command as its own shorthand (macros) and replaces them before the command runs. `display "pa$word"` shows `pa`. So a password with a `$` followed by a letter cannot be typed in `password()` as it is. The credentials file and `ctoapi login` take every character unchanged.

## A folder name that Stata did not fill in

```
the command still contains the macro `sub', which Stata did not fill in. This happens when a backslash
comes just before a macro, as in C:\data\`sub' ...
```

This is a Stata rule: a backslash right before a macro switches the macro off. Write a forward slash there, `"C:/data/`sub'"`, which works on every system.

## Data that looks wrong

| What you see | Why | What to do |
|---|---|---|
| Fewer rows than on the website | Only approved submissions are downloaded by default | `review(approved rejected)` |
| Only a handful of columns | The form is encrypted | Add `key(yourkeyfile.pem)` |
| Times are several hours off | Server times are in UTC | `timezone()`; see [guide 8](08-time-zones.md) |
| A variable name is different from the form | The form's name does not fit Stata's rules | The label holds the original; `r(renamed)` lists them; see [guide 4](04-labels-and-forms.md) |
| `since()` gives back the last submission again | The server keeps fractions of a second | Harmless; `ctoapi sync` removes the repeat |
| A number arrived as text | It has leading zeros or more than 15 digits, so turning it into a number would damage it | `destring` it yourself if you are sure |

## Is my copy of ctoapi complete?

```stata
ctoapi version
```

```
ctoapi version 1.4.14 (01dec2026)
  ctoapi.jar  C:/ado/PLUS/jar/ctoapi.jar
  SHA-256     170592b6f11a9188a8e2bb2f6fed1366e6780e1bf56b70863a62cfa933c328b4
  (the same as in ctoapi_sha256.txt, the list that came with the package; to be
   fully sure, compare it with the fingerprint on the release page as well)
  Java        21.0.13 (allows TLSv1.3, TLSv1.2)
```

The SHA-256 line is a fingerprint of the program file. If it matches the one on the [release page](https://github.com/fahad-mirza/ctoapi/releases), your copy is exactly the published one.

## Still stuck?

[Open an issue](https://github.com/fahad-mirza/ctoapi/issues) and include:

1. what you typed (without your password),
2. the full message Stata printed,
3. the output of `ctoapi version`.

Adding `verbose` to `ctoapi connect` makes later commands show each request they send, which often shows where things stop.

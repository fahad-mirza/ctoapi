# 1. Connect

*New to a word on this page? See [Words you will meet](00-words.md).*

This is the first of the step-by-step guides. Together they follow one small project from start to finish: a village survey of six households, their members, the plots those members farm and the things the households own. You can run every step yourself, on the practice server that comes with `ctoapi`, without a SurveyCTO account.

**At the end of this guide you will be able to:** log in to a server, see which forms are on it, and keep your password out of your do-files.

**Before you start:** install `ctoapi` (see the [README](../README.md#install)). Make a folder for the project and tell Stata to work there, for example:

```stata
cd "C:/Users/you/village_project"
```

The output on these pages is what Stata really printed for these commands. Only the folder names have been shortened to `C:/Users/you/village_project`.

## Step 1. Start the practice server

```stata
ctoapi_mock start
```

```
Test SurveyCTO server running at http://localhost:8765
Connect with:
  ctoapi connect, server(http://localhost:8765) username(tester) password(secret)
Forms the server lists (3): household; secure_form (encrypted: key file text
       must contain TESTKEY); village (the small survey the guides use: households,
       their members, the members' plots, and what the household owns).
Forms that answer by name but are not listed (2): longnames (awkward column
       names); fieldwork (text audits, comments, sensor files, a time-only
       question). Dataset: cases.
The questionnaires of household, village and fieldwork are built in, so xlsform(server)
       works with them.
```

**What to look at:** the practice server runs on your own computer (`localhost` means "this computer"). Nothing leaves your machine. It even tells you the command for the next step.

With a real SurveyCTO server you skip this step.

## Step 2. Log in

```stata
ctoapi connect, server(http://localhost:8765) username(tester) password(secret)
```

```
Connected to localhost:8765 as tester (3 forms visible)
(not encrypted: local test server on this computer)
```

**What to look at**

- **First line:** the login worked, and your user may see 3 forms. If that number is lower than you expect on a real server, your role there does not include the missing forms.
- **Second line:** how the connection is protected. The practice server needs no protection, because it is on your own computer. A real server shows something like `encrypted with TLSv1.3; server identity checked`: the connection is scrambled so that nobody in between can read it, and the server has proved that it really is SurveyCTO's.

## Step 3. Check where you are connected

```stata
ctoapi status
```

```
Server:     http://localhost:8765
User:       tester
Requests:   30 a minute at most (rate limit)
ctoapi:     1.5.0 (01dec2026)
Encryption: none (local test server)
```

**What to look at:** `Requests`. SurveyCTO answers at most 30 requests a minute. `ctoapi` spaces its requests to stay under that, so a long job (many photos, for example) pauses now and then and says so. That is normal.

## Step 4. See which forms are on the server

```stata
ctoapi list forms, clear
list, noobs
```

```
(3 forms)

  +-------------+
  |      formid |
  |-------------|
  |   household |
  | secure_form |
  |     village |
  +-------------+
```

**What to look at:** the list is now a small dataset in memory, with one row for each form. The name in `formid` is the form ID: the short name every later command uses. These guides use `village`.

`clear` means "replace whatever data is in memory", as with Stata's own `use ..., clear`.

## Step 5. Move your login into a credentials file

In step 2 the password was typed in the command. That is fine for trying things, but in a do-file it means the password is saved in your code and printed in every log. A credentials file fixes that. It is a small text file with three lines:

```
server: http://localhost:8765
username: tester
password: secret
```

Make it in any text editor (Notepad will do) and save it as `practice_login.txt`. For a real server the first line is your server's name, the part before `.surveycto.com`, and the other two are your own login.

Now log out and log in again, this time with the file:

```stata
ctoapi disconnect
ctoapi connect, credentials("practice_login.txt")
```

```
Disconnected from localhost:8765
Connected to localhost:8765 as tester (3 forms visible)
(not encrypted: local test server on this computer)
```

**What to look at:** the same connection as in step 2, and no password anywhere in the command.

With a real login, keep the file **outside** your project folder (for example in `C:/Users/you/secrets/`), so that it is never shared along with your code. Each member of a team has their own file, and the do-file is the same for everyone.

## Check yourself

Run `return list` straight after `ctoapi connect`. Among the results you should see:

```
             r(nforms) =  3
           r(username) : "tester"
             r(server) : "localhost:8765"
```

These are *stored results*: values a command leaves behind so that later lines of a do-file can use them. A do-file can, for example, stop early when `r(nforms)` is 0.

## Common mistakes

- **"login failed (error 401)":** the username or password is wrong. On the practice server they are `tester` and `secret`.
- **"not connected to a SurveyCTO server":** the connection is kept only while Stata is open. After restarting Stata, or after the Stata command `discard`, connect again.
- **A password with a `$` in it is refused:** Stata changes a `$` followed by a letter (and a left quote) in everything typed in a command, before `ctoapi` sees it. Use a credentials file or the login window (below); both take any password.
- **"server() must start with https://":** a real server is always reached over an encrypted connection. Type just the server's name, such as `server(myserver)`.

## Next

You are connected and know the form's ID. Go on to [guide 2: Download submissions](02-download.md).

When you are done for the day, `ctoapi disconnect` logs out and `ctoapi_mock stop` stops the practice server.

## More detail

### Three ways to log in

| Way | Use it when | Any password works? |
|---|---|---|
| A credentials file | Your do-file should run on its own (recommended) | Yes |
| The login window | You are working by hand, or making the credentials file for the first time | Yes |
| The password in the command | You are quickly trying something | Most; see the exception below |

All three end in the same connection.

### The login window

```stata
ctoapi login
```

![The login window on Windows](images/01-login-window.png)

*The login window on Windows. The folder shown in the File box has been replaced with a made-up one.*

Type the server, your username and your password (shown as dots), and press OK. Tick the box to save a credentials file: after a successful login `ctoapi` writes the file for you and prints the command to use from then on.

```
Connected to myserver.surveycto.com as me@example.org (2 forms visible)
(encrypted with TLSv1.3; server identity checked: certificate for surveycto.com issued by Amazon RSA 2048 M01)
(login details saved to C:/Users/me/secrets/scto.txt; the password in it is plain text, so keep the file private)
From now on a do-file can connect with: ctoapi connect, credentials("C:/Users/me/secrets/scto.txt")
```

You can fill boxes in advance, so that only the password is left to type:

```stata
ctoapi login, server(myserver) username(me@example.org)
```

If the server refuses the login, the window opens again and says so. Cancel leaves an earlier connection as it was.

### The password in the command, and its one exception

```stata
ctoapi connect, server(myserver) username(me@example.org) password(MyPassword1)
```

This is quick, but the password is now in your do-file and in any log. Also, Stata changes a `$` followed by a letter, and a left quote, in everything typed in a command, before the command sees it. A password such as `pa$word` therefore arrives as a different password and the login is refused. `ctoapi` prints a note when that may be the cause. A credentials file and the login window do not have this problem.

### Good to know

- File names can be typed with `/` or `\`, and `~` stands for your home folder: `credentials("~/secrets/scto.txt")`.
- If your organisation signs in to SurveyCTO through another service, connect with an access token: `ctoapi connect, server(myserver) token(...)`.
- `ctoapi connect, credentials(...) verbose` shows more about how the connection is protected.
- On a real server, `ctoapi status` shows the encryption in use, for example `Encryption: TLSv1.3, certificate issued by Amazon RSA 2048 M01`.

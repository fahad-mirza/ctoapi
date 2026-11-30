# 1. Connect

*New to a word on this page? See [Words you will meet](00-words.md).*

Typed in Stata to get the picture below:

```stata
ctoapi connect, server(http://localhost:8765) username(tester) password(secret)
```

![Logging in to the practice server](images/01-connect.png)

*Logging in to the practice server. Real output from the practice server.*

Before any other command, tell `ctoapi` which server to use and who you are. There are three ways. All three end in the same connection.

| Way | Use it when | Any password works? |
|---|---|---|
| A credentials file | Your do-file should run on its own (recommended) | Yes |
| The login window | You are working by hand, or making the credentials file for the first time | Yes |
| The password in the command | You are quickly trying something | Most; see the exception at the end |

## The recommended way: a credentials file

A credentials file is a small text file with your login. Keep it outside your project folder, so it is never shared with your code.

```
server: myserver
username: me@example.org
password: your password here
```

`server` is the name before `.surveycto.com` in your server's address.

```stata
ctoapi connect, credentials("C:/Users/me/secrets/scto.txt")
```

```
Connected to myserver.surveycto.com as me@example.org (2 forms visible)
(encrypted with TLSv1.3; server identity checked: certificate for surveycto.com issued by Amazon RSA 2048 M01)
```

**What the output means**

- **First line:** the login worked, and how many forms your user is allowed to see. If that number is lower than you expect, your role on the server does not include the missing forms.
- **Second line:** the connection is encrypted (scrambled so nobody in between can read it; TLS is the name of the method), and the server proved it is really SurveyCTO's (a certificate is its proof of identity). You do not have to do anything; it is there so you can see it.

**Why this way is recommended:** your do-file (a text file of Stata commands) runs with nobody typing, your password is not in the do-file, and each team member uses their own file with the same code.

## The login window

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

You can fill boxes in advance, so only the password is left to type:

```stata
ctoapi login, server(myserver) username(me@example.org)
```

If the server refuses the login, the window opens again and says so. Cancel leaves an earlier connection as it was.

(The picture shows the window on Linux. On Windows and Mac it has the usual look of your system.)

## The password in the command

```stata
ctoapi connect, server(myserver) username(me@example.org) password(MyPassword1)
```

This is quick, but the password is now in your do-file and in any log. One more thing to know: Stata changes a `$` followed by a letter, and a left quote, in everything typed in a command, before the command sees it. A password such as `pa$word` therefore arrives as a different password and the login is refused. `ctoapi` prints a note when that may be the cause. Use a credentials file or the login window for such a password; they take every character as it is.

## Check, and disconnect

```stata
ctoapi status
```

```
Server:     https://myserver.surveycto.com
User:       me@example.org
Requests:   30 a minute at most (rate limit)
ctoapi:     1.4.13 (30nov2026)
Encryption: TLSv1.3, certificate issued by Amazon RSA 2048 M01
```

- **Requests:** SurveyCTO answers at most 30 requests a minute. `ctoapi` spaces its requests to stay under that, so a download of many photos pauses now and then. That is normal.

The connection lasts until you close Stata or type `ctoapi disconnect`.

## Good to know

- File names can be typed with `/` or `\`, and `~` stands for your home folder: `credentials("~/secrets/scto.txt")`.
- If your organisation signs in to SurveyCTO through another service, connect with an access token: `ctoapi connect, server(myserver) token(...)`.
- `ctoapi connect, credentials(...) verbose` shows more about how the connection is protected.

Next: [Download submissions](02-download.md)

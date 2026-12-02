{smcl}
{* *! version 1.5.0  01dec2026}{...}
{vieweralsosee "javacall" "help javacall"}{...}
{vieweralsosee "set httpproxy" "help netio"}{...}
{viewerjumpto "Syntax" "ctoapi##syntax"}{...}
{viewerjumpto "Description" "ctoapi##description"}{...}
{viewerjumpto "Quick start" "ctoapi##quickstart"}{...}
{viewerjumpto "Words used in this help" "ctoapi##words"}{...}
{viewerjumpto "Connecting" "ctoapi##connect"}{...}
{viewerjumpto "Data security" "ctoapi##security"}{...}
{viewerjumpto "Downloading submissions" "ctoapi##data"}{...}
{viewerjumpto "Variable names" "ctoapi##names"}{...}
{viewerjumpto "Monitoring summary" "ctoapi##summary"}{...}
{viewerjumpto "Form definitions and how fields depend on each other" "ctoapi##form"}{...}
{viewerjumpto "Saving copies (export)" "ctoapi##export"}{...}
{viewerjumpto "Keeping a local copy up to date" "ctoapi##sync"}{...}
{viewerjumpto "Attachments" "ctoapi##attachments"}{...}
{viewerjumpto "Lists" "ctoapi##list"}{...}
{viewerjumpto "Server datasets" "ctoapi##dataset"}{...}
{viewerjumpto "Dataset records" "ctoapi##record"}{...}
{viewerjumpto "Users" "ctoapi##users"}{...}
{viewerjumpto "Workflow profiles" "ctoapi##workflow"}{...}
{viewerjumpto "AI transcription and translation" "ctoapi##ai"}{...}
{viewerjumpto "Server settings" "ctoapi##server"}{...}
{viewerjumpto "Any other request" "ctoapi##request"}{...}
{viewerjumpto "Limits and errors" "ctoapi##limits"}{...}
{viewerjumpto "What has been tested" "ctoapi##tested"}{...}
{viewerjumpto "Test server" "ctoapi##mock"}{...}
{viewerjumpto "Stored results" "ctoapi##results"}{...}
{viewerjumpto "Examples" "ctoapi##examples"}{...}
{viewerjumpto "Author" "ctoapi##author"}{...}
{title:Title}

{phang}
{bf:ctoapi} {hline 2} Work with your SurveyCTO server from Stata: download survey data, photos and other
files, read the questionnaire, and manage server datasets, users and more


{marker syntax}{...}
{title:Syntax}

{p 8 16 2}{cmd:ctoapi connect}{cmd:,} {opt s:erver(name)} {{opt user:name(text)} {opt pass:word(text)} | {opt tok:en(text)} | {opt cred:entials(file)}} [{it:connect_options}]{p_end}
{p 8 16 2}{cmd:ctoapi login} [{cmd:,} {opt s:erver(name)} {opt user:name(text)} {opt save(file)} {it:connect_options}]{p_end}
{p 8 16 2}{cmd:ctoapi data} {it:formid} [{cmd:,} {opt form:at(type)} {opt since(datetime)} {opt rev:iew(statuses)} {opt key(file)} {it:load_options} ...]{p_end}
{p 8 16 2}{cmd:ctoapi sync} {it:formid} {cmd:using} {it:file.dta} [{cmd:,} {opt rev:iew()} {opt key(file)} {opt id(varname)} {opt full} {opt clear} {it:form_options} {it:summary_options} {opt exp:ort()}]{p_end}
{p 8 16 2}{cmd:ctoapi form} {cmd:using} {it:form.xlsx} [{cmd:,} {opt clear} {opt fr:ame(name)} {opt save(file)} {opt replace} {opt links()} {opt lev:els(#)} {opt lang:uage()} {opt nosum:mary}]{p_end}
{p 8 16 2}{cmd:ctoapi form} {it:formid} [{cmd:,} {opt ver:sion(version)} {opt savef:orm(file.xlsx)} {it:options as above}]{p_end}
{p 8 16 2}{cmd:ctoapi form} {it:formid}{cmd:,} {{opt print:able} [{opt rules} {opt lang:uage()}] | {opt mailm:erge} [{opt groupn:ames} {opt fields()}] | {opt dot:emplate} [{opt lang:uage()}] | {opt att:ached} [{opt files()}]} [{opt savi:ng(folder)} {opt replace}]{p_end}
{p 8 16 2}{cmd:ctoapi form} {c -(}{it:formid}|{cmd:using} {it:form.xlsx}{c )-}{cmd:,} {{opt rev:iew} [{opt all}] [{opt savi:ng(folder)}] | {opt dof:ile(file.do)}} [{opt lang:uage()} {opt replace}]{p_end}
{p 8 16 2}{cmd:ctoapi attachments} {it:mediavars} {ifin}{cmd:,} {opt form(formid)} {opt sav:ing(folder)} [{it:options}]{p_end}
{p 8 16 2}{cmd:ctoapi rezone} [{varlist}]{cmd:,} {opt to(zone)} [{opt from(zone)} {opt suf:fix(text)} {opt replace}]{p_end}
{p 8 16 2}{cmd:ctoapi paradata} {it:textauditvar} {ifin}{cmd:,} {opt form(formid)} {c -(}{opt clear}|{opt fr:ame(name)}|{opt sav:ing(file)}{c )-} [{it:options}]{p_end}
{p 8 16 2}{cmd:ctoapi comments} {it:commentsvar} {ifin}{cmd:,} {opt form(formid)} {c -(}{opt clear}|{opt fr:ame(name)}|{opt sav:ing(file)}{c )-} [{it:options}]{p_end}
{p 8 16 2}{cmd:ctoapi sensors} {it:streamvars} {ifin}{cmd:,} {opt form(formid)} [{opt quiet} {opt still} {opt moving} {opt ranges()} {it:options}]{p_end}
{p 8 16 2}{cmd:ctoapi} {c -(}{cmd:paradata}|{cmd:comments}|{cmd:sensors}{c )-} {cmd:using} {it:folder}{cmd:,} {c -(}{opt clear}|{opt fr:ame(name)}|{opt sav:ing(file)}{c )-} [{it:options}]{p_end}
{p 8 16 2}{cmd:ctoapi list} {{cmd:forms}|{cmd:datasets}|{cmd:groups}|{cmd:teams}|{cmd:roles}|{cmd:users}|{cmd:workflows}} [{cmd:,} {it:options}]{p_end}
{p 8 16 2}{cmd:ctoapi dataset} {{cmd:info}|{cmd:get}|{cmd:create}|{cmd:update}|{cmd:upload}|{cmd:purge}|{cmd:delete}} {it:datasetid} [{cmd:,} {it:options}]{p_end}
{p 8 16 2}{cmd:ctoapi record} {{cmd:get}|{cmd:add}|{cmd:update}|{cmd:upsert}|{cmd:delete}|{cmd:list}|{cmd:search}} {it:datasetid} [{cmd:,} {it:options}]{p_end}
{p 8 16 2}{cmd:ctoapi users} {{cmd:list}|{cmd:get}|{cmd:create}|{cmd:update}|{cmd:delete}|{cmd:bulkcreate}|{cmd:bulkupdate}|{cmd:bulkdelete}} ...{p_end}
{p 8 16 2}{cmd:ctoapi role} {it:roleid} [{cmd:,} {opt group(#)}]{p_end}
{p 8 16 2}{cmd:ctoapi workflow} {{cmd:list}|{cmd:get}|{cmd:create}|{cmd:update}|{cmd:delete}|{cmd:attach}|{cmd:detach}|{cmd:role}} ...{p_end}
{p 8 16 2}{cmd:ctoapi ai} {{cmd:submit}|{cmd:status}|{cmd:cancel}} ...{p_end}
{p 8 16 2}{cmd:ctoapi server} {{cmd:linebreak}|{cmd:exports}} ...{p_end}
{p 8 16 2}{cmd:ctoapi request} {it:METHOD} {it:/api/path} [{cmd:,} {it:options}]{p_end}
{p 8 16 2}{cmd:ctoapi} {{cmd:status}|{cmd:disconnect}|{cmd:version}}{p_end}

{pstd}
{it:load_options} work with every command that brings data into Stata:

{synoptset 22}{...}
{synopt:{opt clear}}replace the data already in memory{p_end}
{synopt:{opt frame(name)}}put the new data in a separate frame (a second dataset held in memory) and leave the current data alone{p_end}
{synopt:{opt replace}}with {opt frame()}: overwrite that frame if it already exists{p_end}
{synopt:{opt allstr:ing}}keep every column as text (no numbers or dates){p_end}
{synopt:{opt nodates}}keep date and time columns as text{p_end}
{synoptline}


{marker description}{...}
{title:Description}

{pstd}
SurveyCTO keeps your survey forms and the answers people send in (the {it:submissions}) on its server.
{cmd:ctoapi} lets Stata talk to that server directly, so you can download data, photos and audio, read
the questionnaire, and manage the server, all from a do-file. It does this through SurveyCTO's
{it:API} (Application Programming Interface: the set of addresses a program uses to ask the server for
things). {cmd:ctoapi} covers all of it: the 7 operations of version 1 and the 46 of version 2, as
SurveyCTO published them in November 2026. {cmd:ctoapi request} reaches anything else.

{pstd}
Everything runs inside Stata through Java, a programming language that comes with Stata ({help javacall}).
You do not need to install anything else, and your password never appears on a command line.
If your office network uses a proxy (a computer that relays internet traffic), Stata's own proxy
settings ({cmd:set httpproxy ...}) are used. Connections are always encrypted, and your login goes only to
your server; see {help ctoapi##security:Data security}.

{pstd}
SurveyCTO answers at most {bf:30 requests a minute} per server, and {bf:one at a time}. {cmd:ctoapi}
spaces its requests to stay within that, tries again when the server says it is busy, and waits when the
server asks it to; see {help ctoapi##limits:Limits and errors}.

{pstd}
Needs Stata 17 or newer. Your role on the server must have {it:Allow server API access} turned on
(in the SurveyCTO console: Users, Roles). Some features depend on your SurveyCTO plan.


{pstd}
{bf:Nothing is left behind.} A {cmd:ctoapi} command leaves only what you asked it to produce: the
submissions in memory, the file it saved, the files it downloaded. Extra frames (separate datasets in
memory), extra variables and temporary files are cleared when the command ends. Options such as
{opt keepframes}, {opt generate()} and {opt saveform()} keep more, when you want it. Your login stays in
memory until {cmd:ctoapi disconnect}, so later commands do not ask again.

{pstd}
{bf:File and folder names.} Wherever a command takes a file or a folder ({opt credentials()}, {opt key()},
{opt saving()}, {opt xlsform()}, {opt exportdir()}, {cmd:using} and the others), you can write the path with
forward slashes ({cmd:C:/data/media}) or backslashes ({cmd:C:\data\media}), on any computer. A path that starts
with {cmd:~} begins in your home folder: {cmd:~/secrets/scto.txt} is {cmd:C:/Users/you/secrets/scto.txt} on
Windows and {cmd:/Users/you/secrets/scto.txt} on a Mac. A path without a folder is taken from Stata's working
folder ({help cd}). Paths that {cmd:ctoapi} shows or stores, such as the variables made by {opt generate()}, use
forward slashes.

{pstd}
{bf:One thing to know about Stata itself.} A backslash just before a macro stops Stata from filling the macro in.
This happens while Stata reads the line, before {cmd:ctoapi} sees the path. With {cmd:local name "photos"}:

{p2colset 9 36 38 2}{...}
{p2col:You type}Stata passes on{p_end}
{p2col:{cmd:"C:\data\`name'"}}{cmd:C:\data`name'}{space 3}(wrong: the macro is not filled in){p_end}
{p2col:{cmd:"C:/data/`name'"}}{cmd:C:/data/photos}{p_end}
{p2col:{cmd:"C:\data\\`name'"}}{cmd:C:\data\photos}{p_end}
{p2colreset}{...}

{pstd}
So just before a macro (a local such as {cmd:`name'} or a global such as {cmd:$name}), write a forward slash or
two backslashes. Backslashes anywhere else in a path are fine. If a macro does reach {cmd:ctoapi} unfilled,
the command stops and tells you which macro it was and how to write the path. A doubled slash inside a path
({cmd:C:/data//photos}) counts as one.

{pstd}
{bf:Times.} Every time {cmd:ctoapi} shows is in UTC (world time; see {help ctoapi##words:Words used in this help}),
written as {cmd:01 Mar 2026 03:20:05 UTC}: day, month, year, then hours, minutes and seconds on the 24-hour clock.
SurveyCTO's API gives times in UTC, so these are the times in your data too. The only exception is the date and
time in the names of files saved by {opt export()}, which use your computer's own clock, so they sort in the
order you made them. For the field team's own clock, add {opt timezone()}: see {help ctoapi##localtime:Local times}.

{marker quickstart}{...}
{title:Quick start}

{pstd}1. Make a text file with your login, somewhere outside your project folder:{p_end}

        {cmd:server: myserver}
        {cmd:username: me@example.org}
        {cmd:password: ...}

{pstd}
(Or let {cmd:ctoapi} make the file: type {cmd:ctoapi login}, fill in the window and tick the box to save.){p_end}

{pstd}2. Connect, see your forms, and download one:{p_end}

{phang2}{cmd:. ctoapi connect, credentials("C:/Users/me/secrets/scto.txt")}{p_end}
{phang2}{cmd:. ctoapi list forms, clear}{p_end}
{phang2}{cmd:. ctoapi data household_survey, clear}{p_end}

{pstd}3. For a survey in the field, keep one file up to date. Each run adds only what is new:{p_end}

{phang2}{cmd:. ctoapi sync household_survey using hh.dta, clear xlsform(server)}{p_end}

{pstd}
{opt xlsform(server)} also reads the questionnaire from the server, so every variable gets its question
text as a label. After each download a short summary shows what arrived; see
{help ctoapi##summary:Monitoring summary}.

{pstd}No SurveyCTO account yet? Try everything on a pretend server: {help ctoapi##mock:Test server}.{p_end}


{marker words}{...}
{title:Words used in this help}

{p2colset 5 26 28 2}{...}
{p2col:{bf:submission}}one completed questionnaire sent to the server: one row of your data{p_end}
{p2col:{bf:form ID}}the short name SurveyCTO gives a form, e.g. {cmd:household_survey} (in the Design tab){p_end}
{p2col:{bf:form definition}}the questionnaire itself, kept as an Excel file (.xlsx) in SurveyCTO's
format (also known as an XLSForm){p_end}
{p2col:{bf:field}}one question or calculation in the form; it becomes one variable (or a few) in Stata{p_end}
{p2col:{bf:repeat group}}a set of questions asked several times, e.g. once for each household member{p_end}
{p2col:{bf:skip rule}}a condition that decides whether a question is asked (in SurveyCTO: {it:relevance}){p_end}
{p2col:{bf:frame}}a second (third, ...) dataset that Stata holds in memory next to the main one ({help frames}){p_end}
{p2col:{bf:review status}}whether a submission has been approved, rejected or is waiting for review in SurveyCTO{p_end}
{p2col:{bf:server dataset}}a table stored on the server that forms can read, e.g. a list of households to visit{p_end}
{p2col:{bf:role}}a set of permissions given to users on the server (what they may see and do){p_end}
{p2col:{bf:API}}the addresses a program uses to ask the server for things (Application Programming Interface){p_end}
{p2col:{bf:JSON, CSV}}two text formats for tables and data; CSV is comma-separated values, JSON is the format
programs use to exchange structured data{p_end}
{p2col:{bf:encryption}}scrambling data so only the intended reader can unscramble it{p_end}
{p2col:{bf:private key}}the file that unlocks an encrypted form's answers (a .pem file you keep safe){p_end}
{p2col:{bf:r()}}results a command leaves behind for your do-file to use; type {cmd:return list} to see them{p_end}
{p2col:{bf:UTC}}world time without time zones or daylight saving (Coordinated Universal Time); SurveyCTO stores times in UTC{p_end}
{p2col:{bf:time zone}}the clock of a place, written as a name such as {cmd:Africa/Nairobi} or as hours ahead of or behind UTC (an offset, e.g. +3 or -4:30){p_end}
{p2col:{bf:daylight saving}}moving the clock an hour forward in summer; a time zone name follows these changes, a fixed offset does not{p_end}
{p2col:{bf:text audit}}a file SurveyCTO records for each submission listing how long each question was on screen (also known as paradata: data about how the data was collected){p_end}
{p2col:{bf:sensor stream}}a file the phone records during the interview with readings from its light, sound and movement sensors (the {it:sensor_stream} field){p_end}
{p2col:{bf:median}}the middle value: half the values are smaller and half are larger{p_end}
{p2colreset}{...}


{marker connect}{...}
{title:Connecting}

{p 8 16 2}{cmd:ctoapi connect}{cmd:,} {opt cred:entials(file)} [{it:options}]{p_end}
{p 8 16 2}{cmd:ctoapi login} [{cmd:,} {opt s:erver(name)} {opt user:name(text)} {opt save(file)} {it:options}]{p_end}
{p 8 16 2}{cmd:ctoapi connect}{cmd:,} {opt s:erver(name)} {opt user:name(text)} {opt pass:word(text)} [{it:options}]{p_end}

{pstd}There are three ways to connect. All three end in the same connection.{p_end}

{phang2}1. {bf:A credentials file} ({cmd:ctoapi connect, credentials()}): the recommended way. Your do-file runs
without anyone typing, the password stays out of the do-file, and any password works.{p_end}
{phang2}2. {bf:A login window} ({cmd:ctoapi login}): a small window asks for the server, the username and the
password, which is typed hidden. Use it to connect by hand, or to make the credentials file the first time
(tick the box in the window). Any password works.{p_end}
{phang2}3. {bf:The password in the command} ({cmd:ctoapi connect, password()}): quick for trying things out.
It works as typed for most passwords; see the exception below.{p_end}

{synoptset 22}{...}
{synopt:{opt s:erver()}}the server's name ({cmd:myserver}), its address ({cmd:myserver.surveycto.com}) or a full web address starting with https://{p_end}
{synopt:{opt user:name()}, {opt pass:word()}}your SurveyCTO login{p_end}
{synopt:{opt tok:en()}}an access token instead of a password, for servers where people sign in through another service
(OpenID sign-in); it is sent as the {cmd:oauth-access-token} header{p_end}
{synopt:{opt cred:entials(file)}}read the server, username and password (or token) from a file{p_end}
{synopt:{opt save(file)}}{cmd:ctoapi login} only: tick the window's "save" box and fill in this file name in advance{p_end}
{synopt:{opt note(text)}}{cmd:ctoapi login} only: show one line of your own at the top of the window{p_end}
{synopt:{opt rate:limit(#)}}most requests to send in a minute; default 30, SurveyCTO's limit (rate limit). Raise it only if SurveyCTO has raised yours{p_end}
{synopt:{opt time:out(#)}}seconds to wait for an answer; default 300{p_end}
{synopt:{opt nowait}}when the server says "please wait N seconds", stop with an error instead of waiting{p_end}
{synopt:{opt notest}}do not check the login now (checking uses one request){p_end}
{synopt:{opt verbose}}show how the connection is protected (see {help ctoapi##security:Data security}), and every request sent{p_end}
{synoptline}

{pstd}
{bf:Keep the password out of your do-file.} Put it in a small text file outside the project folder
(and out of shared or version-controlled folders such as git), one {it:name}: {it:value} per line:

        {cmd:server: myserver}
        {cmd:username: me@example.org}
        {cmd:password: ...}

{pstd}
A file with just three lines, the server, username and password in that order, also works (the
layout used by the R package rsurveycto).

{pstd}
{bf:The login window.} {cmd:ctoapi login} opens a window with three boxes: server, username and password.
{opt server()} and {opt username()} fill those boxes in advance, so only the password is left to type. The
password goes from the window straight to {cmd:ctoapi}: it is not shown on screen, in a log file or in a
do-file, and every character is kept as typed. Tick "Save these details to a credentials file" and the
window writes the file above for you after a successful login; {cmd:r(file)} holds its name. If the server
refuses the login, the window opens again (three times at most). Cancel leaves an earlier connection as it
was. A window needs a screen and someone to type, so in a do-file that must run on its own use
{opt credentials()}; where Stata has no screen (batch mode, some servers) {cmd:ctoapi login} stops and says so.

{pstd}
{bf:The exception for password().} Stata reads a {cmd:$} followed by a letter, and the left quote {cmd:`}, as
its own symbols (macros) and changes them before any command receives the line. This is true of every Stata
command: {cmd:display "pa$word"} shows {cmd:pa}. So a password such as {cmd:pa$word} typed in {opt password()}
arrives as a different password and the login is refused; {cmd:ctoapi} then prints a note pointing here. A
{cmd:$} before a digit or a symbol, or at the end of the password, is not affected. For such a password use
the credentials file or the login window, where nothing needs to be changed. (If you must use
{opt password()}, a backslash before the {cmd:$} or the left quote protects it: {cmd:password(pa{c 92}$word)}.)

{pstd}
The connection is kept only in memory while Stata runs. It is lost when Stata closes or after
{cmd:discard}; run {cmd:ctoapi connect} again. {cmd:ctoapi status} shows the connection;
{cmd:ctoapi disconnect} forgets it.

{pstd}
After connecting, a second line shows how the connection is protected, for example
{cmd:(encrypted with TLSv1.3; server identity checked: certificate for surveycto.com issued by ...)}.
TLS is the encryption method, and the certificate is the server's digital ID card; see
{help ctoapi##security:Data security}.


{marker security}{...}
{title:Data security}

{pstd}
Survey data usually holds personal information about the people interviewed. This is what {cmd:ctoapi}
does to protect it, and what is left to you.

{pstd}{bf:On the way from SurveyCTO to your computer}{p_end}

{phang2}o  Every connection is encrypted (HTTPS, the same protection as online banking). Unencrypted
connections ({cmd:http://}) are refused, except to your own computer, which only the test server uses.{p_end}
{phang2}o  The encryption method used is {bf:TLS 1.3 or TLS 1.2} (Transport Layer Security), the current
versions. Your computer and the server agree on the newest version both know, usually 1.3. The old
versions 1.0 and 1.1 have known weaknesses and are never used, so nobody can push the connection back
onto them. Every Java that runs {cmd:ctoapi} has both 1.3 and 1.2.{p_end}
{phang2}o  Before anything is sent, Java checks the server's {it:certificate} (its digital ID card): it must be
signed by an authority Java trusts, issued for exactly the server you named, and not expired. This stops
a fake server from pretending to be SurveyCTO. {cmd:ctoapi} never turns these checks off, and it refuses
to run if Java has been set to skip the server-name check. If a check fails, it stops with error r(631)
and says why; nothing is sent.{p_end}
{phang2}o  Encryption also catches changes made on the way: altered data fails the check, and the
connection is dropped instead of giving you the altered data.{p_end}
{phang2}o  Your login is sent only to the server you connected to. If the server tells {cmd:ctoapi} to send a
request somewhere else (a {it:redirect}), or gives a download link on another address, {cmd:ctoapi}
stops with r(672) instead.{p_end}

{pstd}
{cmd:ctoapi connect, ... verbose} shows the details: the TLS version and encryption method (cipher), who
the certificate is for and who issued it, when it expires, whether a proxy is used, which list of trusted
authorities Java uses, and the Java version. They are also stored in r(); see
{help ctoapi##results:Stored results}.

{pstd}
{bf:Network inspection.} Some organisations unscramble and re-scramble encrypted traffic at their network's
gateway to scan it for threats (products such as Zscaler, Netskope or Palo Alto). This only works if the
organisation has added its own authority to Java's trusted list, and the gateway can then read the data.
{cmd:ctoapi} cannot stop this. When the certificate names such a product, it prints a note so you know.
A certificate issued by a public authority (for example Amazon, DigiCert or Let's Encrypt) means no
inspection was seen. The check works by name, so a product that does not name itself in the certificate
is not caught.

{pstd}{bf:Your login}{p_end}

{phang2}o  The password or token is kept only in memory while Stata runs. {cmd:ctoapi} never writes it to a
log, never prints it, and never leaves it in r(). It writes it to a file only when you ask for that in the
window of {cmd:ctoapi login} (the credentials file; see below). {cmd:ctoapi disconnect} wipes it, together with
any website login used to fetch form definitions.{p_end}
{phang2}o  With a credentials file, the password goes straight from the file to Java and never passes through
Stata. Keep that file out of folders that are copied to the cloud or shared through git: it is plain text, so
anyone who can open the file can read the password. {cmd:ctoapi connect} prints a note when the file is in a
folder synced by OneDrive, Dropbox and the like.{p_end}
{phang2}o  {cmd:ctoapi users create ..., password()} and {cmd:ctoapi connect, password()} put a password on the
Stata command line, so it shows in a log file if one is open, and on screen while {cmd:set trace on} is in
use. A credentials file or the window of {cmd:ctoapi login} (and {opt invite} for new users) keeps the password
off the command line. Stata also changes a {cmd:$} followed by a letter, and a left quote, in anything typed
on a command line; see {help ctoapi##connect:Connecting} for what that means for a password.{p_end}
{phang2}o  If Stata uses a proxy that needs its own login ({cmd:set httpproxyauth on}), that login is given to
the proxy only, never to another server that asks for one.{p_end}

{pstd}{bf:Encrypted forms}{p_end}

{phang2}o  An encrypted form keeps answers scrambled on SurveyCTO's server. To download them, SurveyCTO's API
needs your private key with each request: it unscrambles the answers on its server and sends them back over
the encrypted connection. {cmd:ctoapi} reads the key file each time and never stores or copies it. Keep the
key file where only you can open it, and out of cloud-synced folders.{p_end}

{pstd}{bf:On your computer}{p_end}

{phang2}o  Large downloads are written to temporary files while they arrive, and these are deleted afterwards.
If Stata closes in the middle of a download, a piece can be left behind. {cmd:ctoapi connect} deletes such
pieces from the temporary folder once they are more than six hours old, and says how many ({cmd:r(cleaned)}).{p_end}
{phang2}o  When {cmd:sync}, {opt export()}, {cmd:attachments} or {opt raw()} would save into a folder that
OneDrive, Dropbox, Google Drive, iCloud or Box copies to the cloud, {cmd:ctoapi} prints a note (once per folder
in a session) and stores the service in {cmd:r(synced)}. The files are still saved, because many
organisations allow OneDrive; check your data protection plan. Folders that OneDrive copies from SharePoint
under your organisation's name are not always recognised.{p_end}
{phang2}o  {cmd:ctoapi paradata}, {cmd:comments} and {cmd:sensors} download their files to a temporary folder
and delete it when they finish, also when they stop with an error or you press Break (unless you ask to keep
the files with {opt keepfiles()}).{p_end}
{phang2}o  A command that fails leaves things as they were: {cmd:ctoapi data ..., clear} gives back the data
that was in memory if the download does not succeed, and no half-made frame or variable stays behind.{p_end}
{phang2}o  Files are read with care. A form definition (.xlsx) is a zip file of XML: {cmd:ctoapi} reads only
its sheets, refuses XML that points to other files on your computer or the internet, and refuses a file that
would unpack to hundreds of megabytes. File names from the server are cleaned before anything is saved, so
a name cannot place a file outside the folder you chose. Text from the server is shown as plain text and is
never run as a Stata command or clickable link.{p_end}
{phang2}o  {cmd:ctoapi} does not encrypt the files it saves. Keep downloaded data, copies and media files on an
encrypted drive (such as BitLocker on Windows or FileVault on a Mac), as your data protection plan asks.{p_end}
{phang2}o  Form definitions fetched from the server are held in memory only, for the rest of the Stata session
or until {cmd:ctoapi disconnect}; nothing is written to disk unless you ask with {opt saveform()}. (Versions
1.2.2 to 1.2.9 kept them in the temporary folder, {cmd:ctoapi_forms}; {cmd:ctoapi connect} removes those.){p_end}

{pstd}{bf:Checking your copy of ctoapi}{p_end}

{pstd}
{cmd:ctoapi version} shows the SHA-256 fingerprint of the installed {cmd:ctoapi.jar}: a 64-character code
worked out from every byte of the file. Any change to the file gives a completely different code.
{cmd:ctoapi version} compares it with {cmd:ctoapi_sha256.txt}, the list of fingerprints that is installed
with the package, and says whether the two agree ({cmd:r(sha256_listed)} is {cmd:match} or {cmd:differs}).
That catches a damaged or half-updated installation. Someone who changed the jar on purpose could change
the list too, so to be fully sure compare the code with the one published on the release page. The
released jar can also be rebuilt from the source code ({cmd:java/build.sh} in the source kit): the same
source and the same Java version give exactly the same fingerprint (a reproducible build). {cmd:ctoapi}
uses no outside libraries, so {cmd:ctoapi.jar} is the only program file to check.

{pstd}{bf:What ctoapi cannot control}{p_end}

{pstd}
How SurveyCTO stores data, who can get into your server, the security of your computer and of the devices
used for interviews, and what happens to the data once it is downloaded. Encrypted forms keep answers
scrambled on SurveyCTO's servers; they are the strongest protection SurveyCTO offers for sensitive questions.


{marker data}{...}
{title:Downloading submissions}

{p 8 16 2}{cmd:ctoapi data} {it:formid} [{cmd:,} {it:options}]{p_end}

{synoptset 24}{...}
{synopt:{opt form:at(type)}}the layout to download: {cmd:json} (default), {cmd:widecsv}, {cmd:longcsv}, {cmd:submissions} or {cmd:v1json}; see below{p_end}
{synopt:{opt since(datetime)}}only submissions that reached the server after this time (in UTC); works with {cmd:json}, {cmd:submissions} and {cmd:v1json}.
Write the time as {cmd:2026-03-01}, {cmd:"2026-03-01 14:30"}, {cmd:01mar2026}, as seconds since 1 January 1970 (Unix time),
or {cmd:0} for everything (the default). Use {cmd:r(last)} from the previous download to get only newer submissions.
SurveyCTO keeps times to the thousandth of a second but shows whole seconds, so the last submission of the
previous download usually comes back once more; {cmd:ctoapi sync} removes such repeats for you{p_end}
{synopt:{opt rev:iew(statuses)}}which review statuses to include, e.g. {cmd:review(approved rejected)}.
Without it, only {bf:approved} submissions come (SurveyCTO's default){p_end}
{synopt:{opt key(file)}}the private key (.pem file, at most 50 KB) of an encrypted form{p_end}
{synopt:{opt raw(file)}}also save the server's answer exactly as it came{p_end}
{synopt:{opt rep:eats(names)}}with {cmd:longcsv}: the repeat groups to load, each into its own frame{p_end}
{synopt:{opt allrep:eats}}with {cmd:longcsv}: find and load every repeat group{p_end}
{synopt:{opt rpre:fix(text)}}start of the frame names for repeat groups; default {cmd:rep_}{p_end}
{synopt:{opt filt:ers("field op value" ...)}}with {cmd:submissions}: let the server pick submissions, by submissionId, reviewStatus,
formDefinitionVersion, submissionDate or completionDate. {it:op} is one of: eq (equals), contains, gt (greater than),
gte (greater or equal), lt (less than), lte (less or equal), in (one of a list){p_end}
{synopt:{opt fields(names)}}with {cmd:submissions}: only these fields{p_end}
{synopt:{opt order:by(field)}}, {opt dir:ection(ASC|DESC)}: sort order for {cmd:submissions} (ASC = smallest first, DESC = largest first){p_end}
{synopt:{it:load_options}}{opt clear}, {opt frame()}, {opt replace}, {opt allstring}, {opt nodates}{p_end}
{synopt:{opt link}}with {cmd:longcsv} and repeat groups: connect each repeat group's rows to the row they belong to; see {help ctoapi##form:Form definitions}{p_end}
{synopt:{opt keepframes}}with {cmd:longcsv}: keep the repeat-group frames after the command (by default they are removed){p_end}
{synopt:{opt bylev:el}}one dataset for each level of the form: the submissions, and each repeat group with the variables of the rows above it; see {help ctoapi##bylevel:One dataset for each level}{p_end}
{synopt:{opt carry(varlist)}}with {opt bylevel}: bring down only these variables, not all of them{p_end}
{synopt:{opt dropemp:ty}}drop the columns that hold nothing in any row{p_end}
{synopt:{it:form_options}}{opt xls:form(file.xlsx)} or {opt xlsform(server)}, {opt lang:uage()}, {opt formlinks()}, {opt nolab:els}, {opt noval:uelabels}; see {help ctoapi##form:Form definitions}{p_end}
{synopt:{opt timez:one(zone)}}add local-time copies of the times; see {help ctoapi##localtime:Local times}{p_end}
{synopt:{it:summary_options}}{opt enum:erator(var)}, {opt resp:id(var)}, {opt tar:get(#)}, {opt short(#)}, {opt days(#)}, {opt notes}, {opt nosum:mary}; see {help ctoapi##summary:Monitoring summary}{p_end}
{synopt:{opt exp:ort(formats)}}also save a copy as {cmd:csv}, {cmd:json}, {cmd:xlsx} and/or {cmd:dta}; with {opt exportdir(folder)}; see {help ctoapi##export:Saving copies}{p_end}
{synoptline}

{pstd}The layouts:{p_end}
{p2colset 9 24 26 2}{...}
{p2col:{cmd:json}}one row per submission with every field in its own column ({it:wide} layout), from version 2 of
the API. Recommended.{p_end}
{p2col:{cmd:widecsv}}the same layout as a CSV file (version 1). The server cuts text longer than 16,384 characters.{p_end}
{p2col:{cmd:longcsv}}a main table plus one table for each repeat group, joined by the column {cmd:PARENT_KEY}
({it:long} layout, version 1). No length limit.{p_end}
{p2col:{cmd:submissions}}version 2's list of submissions, page by page, where the server can filter rows and pick
fields for you.{p_end}
{p2col:{cmd:v1json}}the older version-1 wide JSON, for servers without version 2. Cannot unlock encrypted forms.{p_end}
{p2colreset}{...}

{pstd}
Columns that hold only numbers become numeric. Numbers with leading zeros (IDs such as {cmd:007}) and whole
numbers longer than 15 digits stay text, so nothing is lost. So do codes that only look like scientific
notation, such as {cmd:12E3} (it stays the text 12E3, not the number 12000); numbers written the way computers
write very small or large values, with a decimal point ({cmd:1.0E-4}), are read as numbers. SurveyCTO dates and times
({cmd:Mar 1, 2026 10:15:00 AM}, or ISO 8601 such as {cmd:2026-03-01T10:15:00Z}) become Stata dates
({cmd:%td}) and date-times ({cmd:%tc}). Very long text is stored as {cmd:strL} (Stata's type for long text).
Variables are made as small as possible after loading ({help compress}). Column names Stata cannot use
are changed; see {help ctoapi##names:Variable names}.

{pstd}
Large answers from the server come compressed (gzip, which makes them 5 to 10 times smaller) and are read
one submission at a time as they arrive, so memory holds only the data being built.

{pstd}
SurveyCTO allows downloading {it:all} submissions of a form ({cmd:since(0)}) only once every few minutes. If you
repeat it too soon, the server answers "please wait N seconds"; {cmd:ctoapi} waits that long and tries again,
unless you connected with {opt nowait}. For frequent updates, use {opt since()} or {cmd:ctoapi sync}.


{marker names}{...}
{title:Variable names}

{pstd}
Stata variable names have at most 32 characters, start with a letter or an underscore, and contain only
letters, digits and underscores. Some words are reserved by Stata ({cmd:if}, {cmd:in}, {cmd:long}, {cmd:str10},
{cmd:_n}, ...). SurveyCTO column names can be longer and can contain dots and hyphens, so some columns get a
new name:

{p2colset 9 50 52 2}{...}
{p2col:{it:SurveyCTO column}}{it:Stata name}{p_end}
{p2col:{cmd:section.a.q1}, {cmd:gps-Latitude}}{cmd:section_a_q1}, {cmd:gps_Latitude}{p_end}
{p2col:{cmd:2023_income}}{cmd:v2023_income} (a name cannot start with a digit){p_end}
{p2col:{cmd:if}, {cmd:str10}}{cmd:if_}, {cmd:str10_}{p_end}
{p2col:{cmd:total_monthly_household_expenditure_on_food}}{cmd:total_monthly_household_expendit}{p_end}
{p2col:{cmd:q_1} and {cmd:q.1}}{cmd:q_1} and {cmd:q_1_x2}{p_end}
{p2colreset}{...}

{pstd}
{bf:Names that are already fine never change.} Letters of any alphabet are kept with their accents and marks
(for example Hindi and Bengali vowel signs, Arabic short vowels, Thai marks), and so are digits of any
alphabet. An accent typed as a separate mark is joined to its letter, as it would be if you typed the name in
Stata. The 32-character limit counts characters, not bytes. When two columns would end up with the same name,
the one that had to be changed gets {cmd:_x2} ({cmd:_x3}, ...) at the very end, which cannot be mistaken
for a repeat number.

{pstd}
{bf:Families of columns} are named together: the copies of a field in a repeat group ({cmd:member_name_1},
{cmd:member_name_2}, ...; {cmd:plot_size_1_2} inside a repeat inside a repeat), the 0/1 columns of a
multiple-choice field ({cmd:crops_1}, {cmd:crops_12}; in SurveyCTO a {it:select_multiple} field) and the parts of
a GPS location ({cmd:location-Latitude}). When the names are too long, the field part is shortened and the
ending (the repeat number, answer code or GPS part) is kept whole. Every copy gets the same shortened field
part, so {cmd:reshape} still works:

{p2colset 9 52 54 2}{...}
{p2col:{cmd:relationship_to_household_head_member_1}}{cmd:relationship_to_household_hea_1}{p_end}
{p2col:{cmd:relationship_to_household_head_member_10}}{cmd:relationship_to_household_hea_10}{p_end}
{p2colreset}{...}

{phang2}{cmd:. reshape long relationship_to_household_hea_, i(KEY) j(member)}{p_end}

{pstd}
A family keeps its numbered names: no other column can take one of them. With {opt xlsform()}, the form says
which columns are repeat copies, answer options or GPS parts. Without it, two or more columns that differ only
in a final {cmd:_}{it:number} are treated as a family, and a single {cmd:q_1} or {cmd:income_2023} as an
ordinary column.

{pstd}
{bf:Choosing names yourself:} add a column {cmd:stata_name} to the form's survey sheet. With {opt xlsform()},
a field with a {cmd:stata_name} gets that name (for a repeat or multiple-choice field it replaces the field
part: {cmd:rel_head_1}, {cmd:rel_head_2}, ...). {cmd:ctoapi form} shows, before any data is collected, which
fields will get another name, in the codebook variable {cmd:stata_name} ({cmd:_#} stands for a repeat number).

{pstd}
Every renamed variable remembers its SurveyCTO column name in the characteristic {cmd:ctoapi_column} (a note
stored with the variable; see it with {cmd:char list} {it:varname}{cmd:[]}) and, until labels from a form
replace it, in its variable label. {cmd:r(renamed)} lists the {it:column}{cmd:=}{it:name} pairs. {cmd:ctoapi sync}
reuses the names saved in its file, so a column always goes into the same variable, even when a new form
version adds or drops columns. (Files saved by {cmd:ctoapi} 1.2.0 or earlier have no saved names: run
{cmd:ctoapi sync} with {opt full} once.)


{marker summary}{...}
{title:Monitoring summary}

{pstd}
After {cmd:ctoapi data} and {cmd:ctoapi sync}, a short summary of what arrived is shown, for the daily look
before the detailed quality checks (often called high-frequency checks). It shows:

{phang2}o  how many submissions there are, how many are new, and progress toward a target{p_end}
{phang2}o  the period they cover, and how many came on each of the last days (days in UTC){p_end}
{phang2}o  review status (approved, rejected, waiting){p_end}
{phang2}o  the form versions in use: submissions made with an older version usually mean a device was not
updated, so they are flagged{p_end}
{phang2}o  duplicates: the same submission ID ({cmd:KEY}) twice, or the same respondent ID{p_end}
{phang2}o  interview length (median, shortest, longest, and how many were very short){p_end}
{phang2}o  a table by enumerator (interviewer){p_end}
{phang2}o  how many variables are numbers, text or dates, and which are entirely empty{p_end}
{phang2}o  repeat groups, and the size and time of the download{p_end}

{pstd}The same figures are stored in {cmd:r()}.{p_end}

{synoptset 24}{...}
{synopt:{opt enum:erator(varname)}}add the table by enumerator: submissions on the last day, in total, and the median interview length{p_end}
{synopt:{opt resp:id(varname)}}also check this respondent ID (e.g. {cmd:hhid}) for duplicates; the repeated IDs are in {cmd:r(dupids)}{p_end}
{synopt:{opt tar:get(#)}}show progress toward # submissions{p_end}
{synopt:{opt short(#)}}count interviews shorter than # minutes; default 15. Enumerators whose median is below it are flagged{p_end}
{synopt:{opt days(#)}}how many recent days to show; default 7, ending on the day of the latest submission{p_end}
{synopt:{opt notes}}record the download (server, time, filters, review setting, key file, form file) in the dataset's {help notes}{p_end}
{synopt:{opt nosum:mary}}do not show the summary ({cmd:r()} is still filled); {cmd:quietly} hides it too{p_end}
{synoptline}

{pstd}
Interview length comes from SurveyCTO's {cmd:duration} column when the data has one, otherwise from
{cmd:endtime} minus {cmd:starttime}. Review status comes from {cmd:review_status} (or {cmd:reviewStatus}).
By default the server sends approved submissions only.

{pstd}
A {err:<-} in the summary marks something worth a look, with a few words on what to check: very short
interviews, an old form version, repeated submissions. All times in the summary are in UTC, including the
time of the run at the top right.


{marker form}{...}
{title:Form definitions and how fields depend on each other}

{p 8 16 2}{cmd:ctoapi form} {cmd:using} {it:form.xlsx} [{cmd:,} {it:options}]{p_end}
{p 8 16 2}{cmd:ctoapi form} {it:formid} [{cmd:,} {opt ver:sion(version)} {opt savef:orm(file.xlsx)} {it:options}]{p_end}
{p 8 16 2}{cmd:ctoapi form} {it:formid}{cmd:,} {opt print:able} [{opt rules} {opt savi:ng(folder)} {opt replace}]{p_end}
{p 8 16 2}{cmd:ctoapi form} {it:formid}{cmd:,} {opt mailm:erge} [{opt groupn:ames} {opt savi:ng(folder)} {opt replace}]{p_end}

{pstd}
{cmd:ctoapi form} reads a form definition (the questionnaire's Excel file) into a {it:codebook}: a dataset with
one row per item of the form. It also works out how fields depend on each other. Give a form ID to read the
definition from the server, or {cmd:using} an .xlsx file you have.

{pstd}
A field's {bf:parents} are the fields it depends on; its {bf:children} are the fields that depend on it. For
example, if "Age of spouse" is asked only when "Married?" is yes, then "Married?" is a parent of "Age of
spouse". The kinds of dependence (links) are:

{p2colset 9 22 24 2}{...}
{p2col:{bf:skip}}the item is asked only depending on the parent's answer: the parent appears in the item's
skip rule ({cmd:relevance}), or in the skip rule of a group or repeat group the item sits in{p_end}
{p2col:{bf:repeat}}the parent says how many times a repeat group the item sits in is asked (its {cmd:repeat_count}){p_end}
{p2col:{bf:both}}a skip rule and a repeat count together{p_end}
{p2col:{bf:calc}}(with {cmd:links(... calc)}) the item is a calculation ({cmd:calculate} field) that uses the parent{p_end}
{p2col:{bf:filter}}(with {cmd:links(... filter)}) the item's answer options depend on the parent ({cmd:choice_filter}){p_end}
{p2colreset}{...}

{synoptset 24}{...}
{synopt:{opt clear}, {opt fr:ame(name)}, {opt replace}}where the codebook goes{p_end}
{synopt:{opt save(file)}}also save the codebook; the file ending decides the format: {cmd:.dta}, {cmd:.xlsx} or {cmd:.csv}{p_end}
{synopt:{opt links(kinds)}}which links to follow: {cmd:skip}, {cmd:repeat}, {cmd:calc}, {cmd:filter} or {cmd:all}; default {cmd:skip repeat}{p_end}
{synopt:{opt lev:els(#)}}how many generations of parents and children to follow (parents of parents, ...); default 9 ({cmd:g1parentvar} ... {cmd:g9parentvar}){p_end}
{synopt:{opt lang:uage(name)}}which language to take labels from, for forms with {cmd:label:English}, {cmd:label:French}, ...; default the form's default language{p_end}
{synopt:{opt nosum:mary}}do not show the summary of the form{p_end}
{synopt:{opt ver:sion(version)}}(with a form ID) an earlier version of the form, e.g. {cmd:version(2611270)}; default the version in use now{p_end}
{synopt:{opt savef:orm(file.xlsx)}}(with a form ID) keep a copy of the form definition as a file (otherwise it is held in memory only); add {opt replace} to overwrite{p_end}
{synoptline}

{pstd}
{bf:Form definitions from the server.} The documented API has no way to fetch a form definition, so
{cmd:ctoapi} uses the list of form files that the server's own Design tab uses
({cmd:/forms/}{it:formid}{cmd:/files}). It tries your API login first. If the server refuses, it logs in the
way the SurveyCTO website does (web-console login, with the same username and password) and tries again.
{cmd:r(route)} says which way worked ({cmd:api} or {cmd:console}). Accounts that sign in through another
service or with a second step (single sign-on, two-step login), and connections made with an access token,
can only use the first way; if that is refused, download the .xlsx from the Design tab and give the file
instead. Your role needs permission to see the form's design. Each version is downloaded once per session and
held in memory, not on disk ({opt saveform()} keeps a copy as a file, and its name is in {cmd:r(file)}). {cmd:r(versions)} lists the versions on the server, the one in
use first; {cmd:r(server_version)} is the one read. These addresses are not part of SurveyCTO's documented API,
so SurveyCTO could change them.

{pstd}
{bf:A printable copy and a mail-merge template.} SurveyCTO's website can prepare two files for a form (on the
Design tab, under Download), and {cmd:ctoapi} can fetch both. They are not a codebook: nothing is loaded into
Stata, the files are saved in {opt saving(folder)} (the current folder if you leave it out), and nothing is
overwritten unless you add {opt replace}.{p_end}
{phang2}o  {opt printable} saves the questionnaire laid out for paper: one web page
({it:formid}{cmd:_printable.html}) with every question, its name and its answer choices, and next to it the
files attached to the form, if it has any. Open the page in a web browser to print it, or in Word to edit it first. With
{opt rules}, each question also shows when it is asked (its skip rule, also known as relevance) and which
answers are accepted (its answer check, also known as constraint).{p_end}
{phang2}o  {opt mailmerge} saves a Word file ({it:formid}{cmd:_template.docx}) with one fill-in field for
each column of the data. Word's mail merge then turns each interview of an exported data file into one
readable page. With {opt groupnames}, a field inside a group carries the group's name in front, joined by a
hyphen, the outer group first: {cmd:owns_home} in the group {cmd:dwelling}, itself inside the group
{cmd:household}, becomes {cmd:household-dwelling-owns_home}, and {cmd:instanceID} becomes
{cmd:meta-instanceID}. Use it for data exported with group names in the column headings. On the forms
tested, questions inside repeat groups were not in the template, with or without {opt groupnames}.{p_end}
{phang2}o  {opt printable} and {opt dotemplate} take {opt language(name)} for a form with more than one
language, for example {cmd:language(Français)} or {cmd:language(中文)}. The name is checked against the
server's own list (capital letters do not matter), and a name that is not there is refused with that list.{p_end}
{phang2}o  {opt mailmerge} takes {opt fields()} to choose what each field shows: {cmd:fields(names)} for the
field names, {cmd:fields(labels)} for the question texts, {cmd:fields(both)} for both (the default).{p_end}
{phang2}o  {opt dotemplate} saves SurveyCTO's own import do-file ({cmd:import_}{it:formid}{cmd:.do}). It is
written by SurveyCTO, not by {cmd:ctoapi}: it reads the csv file you export from the server's website,
labels it and saves a .dta. Open it and set the two folders at its top before you run it. You do not need it
for data downloaded with {cmd:ctoapi data}, which {opt xlsform()} labels directly.{p_end}
{phang2}o  {opt attached} downloads the files attached to the form itself, such as a list of villages the
form looks answers up in, or pictures it shows. {opt files(names)} takes only the files named (a name with a
space goes in double quotes). A file that is already in the folder is left alone unless you add
{opt replace}. These are the form's own files; the photos and recordings of interviews are downloaded with
{help ctoapi##attachments:ctoapi attachments}.{p_end}
{pstd}
{cmd:r(file)} is the saved page or Word file, {cmd:r(dir)} the folder, {cmd:r(nfiles)} the number of files
saved and {cmd:r(route)} the login that worked. Like the form definition, these come from the server's
website and not from one of the documented API operations, so SurveyCTO could change them, and they need a
username and password: the website asks for its own login and a security code (token) that {cmd:ctoapi}
gets for you, which an access token or a single sign-on account cannot do.{p_end}

{pstd}
The codebook has one row per item, with these variables: {cmd:row} (row in the survey sheet), {cmd:item_type}
(question, group, repeat, note, calculate, metadata, paradata), {cmd:field_type}, {cmd:list_name}, {cmd:variable},
{cmd:var_label}, {cmd:hint}, {cmd:group_path}, {cmd:parent_group}, {cmd:depth} (how many groups deep),
{cmd:repeat_depth}, {cmd:repeat_name}, {cmd:relevance} (the item's own skip rule),
{cmd:effective_relevance} (its own skip rule joined with those of every group and repeat around it),
{cmd:inherited_relevance} (1 = it has a skip rule only through a group around it), {cmd:constraint} (the answer
check) and {cmd:constraint_msg}, {cmd:required}, {cmd:read_only}, {cmd:appearance}, {cmd:default},
{cmd:calculation}, {cmd:repeat_count}, {cmd:choice_filter}, {cmd:n_options}, {cmd:options_values},
{cmd:options_text}, {cmd:link_type}, {cmd:parent_links} (e.g. {cmd:consent:skip#n_members:repeat}),
{cmd:parentvar} and {cmd:g1parentvar} ..., {cmd:childvar} and {cmd:g1childvar} ..., {cmd:child_links} and
{cmd:child_link_type}, and {cmd:stata_name}. Names in these lists are separated by {cmd:#}. ({it:Metadata}
fields record facts about the interview, such as the start time; {it:paradata} such as text audits record how the
interview went.)

{pstd}
{bf:Using the form on downloaded data.} With {opt xlsform(form.xlsx)}, or {opt xlsform(server)} for the form in
use on the server, {cmd:ctoapi data} and {cmd:ctoapi sync} apply the form to the data just downloaded:

{phang2}o  the question text becomes the variable label{p_end}
{phang2}o  answer choices become value labels (names shown for answer codes), for numeric single-choice fields
({it:select_one}); the 0/1 columns of multiple-choice fields ({it:select_multiple}) get No/Yes{p_end}
{phang2}o  each variable gets characteristics (notes stored with it; {help char}) with its field, type, full
skip rule, link type, parents, children, group, repeat group and repeat number. {cmd:char list income[]} shows them{p_end}
{phang2}o  columns that SurveyCTO makes from one field are matched to it: repeat copies ({cmd:member_name_2},
{cmd:plot_size_1_2}), multiple-choice options ({cmd:crops_2}) and GPS parts ({cmd:gps-Latitude}). Columns SurveyCTO
adds itself ({cmd:SubmissionDate}, {cmd:KEY}, {cmd:review_status}, ...) are labelled too{p_end}

{pstd}
Options: {opt lang:uage()}, {opt formlinks()} (like {opt links()} above), {opt nolab:els}, {opt noval:uelabels}.
{cmd:r(matched)} and {cmd:r(unmatched)} report how the columns were matched.

{pstd}
{bf:Linking repeat groups.} With {cmd:format(longcsv) allrepeats link}, the rows of each repeat group are
connected to the row they belong to: members to their household, plots to their member (with {help frlink}).
Each row of a repeat group (a {it:child} row) gets {cmd:_parent}, pointing to its row in the frame above it,
and {cmd:_level}; each row above (a {it:parent} row) gets {cmd:_count_}{it:repeat}, the number of rows below it.
Copy variables down from the parent with {help frget}, e.g. {cmd:frame rep_members: frget hhid, from(_parent)}.

{pstd}
{bf:A Word file for reviewing the questionnaire.} {cmd:ctoapi form} {it:formid}{cmd:, review} (or
{cmd:ctoapi form using} {it:form.xlsx}{cmd:, review}) writes {it:formid}{cmd:_review.docx} into
{opt saving(folder)}. {cmd:ctoapi} writes this file itself from the form definition, so it also works without
a server. It is one table, a row for each question: its name (with a * when an answer is required), its kind,
the question text and hint, the answer choices, when it is asked (skip rule, also known as relevance) and
which answers are accepted (answer check, also known as constraint). Each row is shaded by the kind of
question (text, number, choose one, choose several, date, location, picture or file, note), groups and repeat
groups are bands across the table with the questions inside them indented, and a legend at the top explains
the colours. Calculations and the fields SurveyCTO fills in by itself are left out; {opt all} adds them.
{opt language(name)} picks one of the form's languages; text in a right-to-left script (Arabic, Urdu and the
like) is set right to left. {cmd:r(n_rows)}, {cmd:r(n_groups)} and {cmd:r(n_repeats)} count what was written.

{pstd}
{bf:A do-file that labels the data.} {cmd:ctoapi form} ...{cmd:, dofile(}{it:file.do}{cmd:)} writes a Stata
do-file with a variable label for every question and a set of answer labels (value labels) for every list of
numbered choices. Use it for data that did not come through {cmd:ctoapi}, such as a csv file exported from
the server's website and read with {cmd:import delimited}: load the data, then {cmd:do} the file. It labels
the variables it finds under SurveyCTO's column names and passes over the rest, so the same file works on the
main data and on the data of a repeat group; numbered copies from repeat groups ({cmd:member_name_1},
{cmd:member_name_2}) are labelled "Member name [1]", "Member name [2]". Names Stata cannot use are listed at
the end of the file. Data downloaded with {cmd:ctoapi data} and {opt xlsform()} is labelled already and
does not need it.

{marker bylevel}{...}
{pstd}
{bf:One dataset for each level (long format).} A form with repeat groups has data at more than one level:
one row for each submission, one row for each household member, one row for each plot of a member, and so on.
{cmd:ctoapi data} {it:formid}{cmd:, clear bylevel} gives one dataset for each level: the submissions in
memory, and each repeat group in its own frame ({cmd:rep_}{it:name}). It reads SurveyCTO's long format
itself, so {cmd:format()} and {cmd:allrepeats} are not needed. Every repeat-group row gets{p_end}
{phang2}o  {cmd:submission_key}: the {cmd:KEY} of the submission it belongs to;{p_end}
{phang2}o  a row number for each level, named after the repeat group: {cmd:members_no} is the member's number
within the submission, and a plot inside {cmd:members} has both {cmd:members_no} and {cmd:plots_no}. Together
with {cmd:submission_key} they identify a row and let you merge any two of the datasets;{p_end}
{phang2}o  the variables of the rows above it: a member row carries the submission's variables, a plot row
its member's and its submission's. {opt carry(varlist)} brings down only the variables you name.{p_end}
{pstd}
The submissions get {cmd:_count_}{it:repeat} for every repeat group: how many rows each submission has, 0
when it has none. Repeat groups that sit side by side (say {cmd:members} and {cmd:assets}) stay in separate
datasets; they are never paired row by row, which would multiply the rows. A member with no plots is simply
absent from the plots dataset. Add {opt export(dta)} to save one .dta for each level
({it:formid}_{it:date}_{it:time}{cmd:.dta} and {it:formid}_{it:date}_{it:time}{cmd:_rep_}{it:name}{cmd:.dta}),
or {opt export(xlsx)} for one workbook with a sheet for each. The frames stay in memory, as with {opt link}.
{cmd:r(levels)} lists the datasets and {cmd:r(n_levels)} counts them.

{pstd}
{bf:Columns with nothing in them.} {opt dropempty} drops every column that has no value in any row, in the
main data and in the repeat-group frames, and says which. The columns that tie rows together ({cmd:KEY} and
the like) always stay. {cmd:r(dropped)} lists the columns dropped from the main data and {cmd:r(k_dropped)}
counts them. Do not use it for data you will add to later, since a column that is empty today may have
answers tomorrow; {cmd:ctoapi sync} does not offer it for that reason.

{pstd}
{bf:Repeat-group frames are removed unless you keep them.} Repeat groups loaded with {cmd:format(longcsv)} go
into their own frames ({cmd:rep_}{it:name} by default). They are used for the summary, {opt link} and
{opt export()}, and then removed when the command ends, so memory holds only the main data. Add
{opt keepframes} to keep them (downloading again with {opt replace} overwrites them; {cmd:frame drop} removes
them). {opt link} and {opt bylevel} keep them, because they are only useful while the frames exist. {opt export(xlsx)}
writes each repeat group as its own sheet before the frames are removed. {cmd:r(frames_dropped)} lists the
frames that were removed. Frames {cmd:ctoapi} makes for its own work are always removed.


{marker export}{...}
{title:Saving copies (export)}

{pstd}
{opt export(csv json xlsx dta)} saves the download in any of these formats in one go, in
{opt exportdir(folder)} (default: Stata's current folder), named {it:formid}_{it:yyyymmdd_hhmm} (the date and time
of the download).

{phang2}o  {cmd:csv} and {cmd:json} are SurveyCTO's own files, exactly as the server sent them (the wide CSV and
the wide JSON). Each needs one extra request, except JSON when the download itself was JSON.{p_end}
{phang2}o  {cmd:xlsx} is written from the data in memory, with a second sheet listing each variable's name,
label, type and the SurveyCTO column it came from, and one sheet for each repeat-group frame. Values longer than an Excel cell can hold (32,767
characters) are reported.{p_end}
{phang2}o  {cmd:dta} saves the data in memory with its variable labels, value labels and characteristics (so with
{opt xlsform()} the question labels and links are in the file), and each repeat-group frame as its own
{it:formid}_{it:yyyymmdd_hhmm}_{it:frame}.dta.{p_end}

{pstd}
With {cmd:ctoapi sync}, {cmd:csv}, {cmd:xlsx} and {cmd:dta} are written from the updated local copy.
{cmd:r(exported)} lists the files saved.


{marker sync}{...}
{title:Keeping a local copy up to date}

{p 8 16 2}{cmd:ctoapi sync} {it:formid} {cmd:using} {it:file.dta} [{cmd:,} {it:options}]{p_end}

{pstd}
The first run downloads every submission and saves {it:file.dta}. Each later run downloads only the submissions
that arrived since the previous run, adds them to the file and saves it again. A daily update is then one small
request instead of a full download. The updated data is left in memory.

{synoptset 22}{...}
{synopt:{opt rev:iew(statuses)}}which review statuses to include, as in {cmd:ctoapi data}{p_end}
{synopt:{opt key(file)}}the private key of an encrypted form{p_end}
{synopt:{opt id(varname)}}the submission ID used to replace an earlier copy of the same submission; default {cmd:KEY}{p_end}
{synopt:{opt full}}download everything again and overwrite the file{p_end}
{synopt:{opt orig:names}}with {cmd:export(csv)}: write SurveyCTO's own column names in the first line of the csv file, not Stata's variable names{p_end}
{synopt:{opt clear}}replace the data in memory{p_end}
{synoptline}

{pstd}
The file remembers the form, the review setting and the time of the latest submission (in characteristics named
{cmd:_dta[ctoapi_*]}). Variable types are lined up between the saved data and the new batch (for example, when a
column is empty in the new batch). With {opt xlsform()}, the form's labels are applied to the whole updated file,
and the file remembers which form it used ({cmd:_dta[ctoapi_form_file]}; {cmd:server} for {opt xlsform(server)},
which fetches the form in use at the time of each run). Later runs apply it again even without {opt xlsform()},
so new submissions and new variables are labelled too.

{pstd}
If the server sends a submission that is already in the file (it usually sends the last one of the previous run
again), the new copy replaces the saved one and is not counted as new. Other submissions already in the file are
not downloaded again, so later changes to them (such as a new review status) are picked up only with {opt full}.

{pstd}{cmd:ctoapi sync} stores {cmd:r(N)} (submissions in the file), {cmd:r(N_new)} (new ones added),
{cmd:r(N_refreshed)} (saved ones replaced by a copy sent again), {cmd:r(last)} and {cmd:r(file)}.


{marker attachments}{...}
{title:Attachments (photos, audio and other files)}

{p 8 16 2}{cmd:ctoapi attachments} {it:mediavars} {ifin}{cmd:,} {opt form(formid)} {opt sav:ing(folder)} [{it:options}]{p_end}

{pstd}
Downloads the photos, audio recordings, signatures and other files named in the variables {it:mediavars}, for
the submissions in memory. Each value may be a file name or the web address that SurveyCTO puts in the data.

{synoptset 22}{...}
{synopt:{opt id(varname)}}the variable with the submission ID ({cmd:uuid:...}); default {cmd:KEY}{p_end}
{synopt:{opt key(file)}}the private key of an encrypted form; the server unlocks the files{p_end}
{synopt:{opt replace}}download again files that are already in the folder{p_end}
{synopt:{opt nam:e(varlist)}}start each file's name with the values of these variables, e.g. {cmd:name(hhid visit_date)}{p_end}
{synopt:{opt fold:ers(varlist)}}sort the files into folders by the values of these variables, e.g. {cmd:folders(region)}{p_end}
{synopt:{opt sub:folders}}one folder per submission, so files with the same name do not clash; not with {opt folders()}{p_end}
{synopt:{opt gen:erate(prefix)}}store each file's location on your computer in new variables {it:prefix}{it:mediavar}{p_end}
{synopt:{opt typ:es(extensions)}}only files of these kinds, e.g. {cmd:types(jpg png)}; useful to skip large audio files{p_end}
{synoptline}

{pstd}
Each file is a separate request, so 600 files take at least 20 minutes at 30 requests a minute. Files already in
the folder are skipped, so if a run is interrupted you can simply run it again.

{pstd}
{bf:Readable file names.} SurveyCTO names a photo something like {cmd:1700000000000.jpg}, which says nothing about
whose photo it is. With {opt name()} and {opt folders()}, {cmd:ctoapi} gives each file a name built from your data
as it is saved (this is what the older {cmd:sctomedia} command did after the download). The name has these parts,
joined by underscores:

{p 8 12 2}[{it:folder values}{cmd:/}]{it:name values}{cmd:_}{it:question}[{cmd:_}{it:repeat numbers}]{cmd:_}{it:first 8 characters of KEY}{cmd:.}{it:ext}{p_end}

{pstd}
For example, {cmd:name(hhid visit_date) folders(region)} saves the photo of household 001 in the North region as
{cmd:North/001_20261128_photo_a1b2c3d4.jpg}. The rules:

{phang2}o  {bf:The question name and part of KEY are always included.} KEY is the submission ID ({cmd:uuid:...}); its
first 8 characters keep two files apart when your variables have the same values, for example two visits to one
household.{p_end}
{phang2}o  {bf:Value labels are used.} A region stored as 1 with the label "North" gives {cmd:North}, not {cmd:1}.{p_end}
{phang2}o  {bf:Dates} are written as {cmd:20261128}, and dates with a time as {cmd:20261128-220310}, so files sort in
time order.{p_end}
{phang2}o  {bf:Empty values} become {cmd:missing} in a name and a folder called {cmd:_missing}.{p_end}
{phang2}o  {bf:Characters that a file name cannot hold} (such as {cmd:/ : * ?}) are replaced by an underscore, spaces
become underscores, and each value is cut to 40 characters.{p_end}
{phang2}o  {bf:Repeat groups.} In a frame of repeated rows (say, household members), the row's own numbers are added:
the photo of member 2 is {cmd:..._member_photo_2_a1b2c3d4.jpg}. In the main data, the variable name already carries
the number ({cmd:member_photo_2}).{p_end}
{phang2}o  {bf:Checked before anything is downloaded.} If two files would get the same name, or a name with its
folder would be longer than 250 characters (Windows refuses longer ones), {cmd:ctoapi} stops with a message naming
the rows, and downloads nothing.{p_end}
{phang2}o  {bf:Files downloaded earlier are not renamed.} A file saved under SurveyCTO's name by an earlier run stays
as it is; with {opt name()} the file is downloaded again under its new name. To avoid two copies, use a new folder.{p_end}
{phang2}o  {opt generate()} stores the new location, so your data links to the renamed file.{p_end}

{pstd}
Without {opt name()} and {opt folders()}, files keep SurveyCTO's names, as before.


{marker localtime}{...}
{title:Local times}

{p 8 16 2}{cmd:ctoapi data} {it:formid}{cmd:,} {opt timezone(zone)} ...{space 4}(also {cmd:ctoapi sync}){p_end}
{p 8 16 2}{cmd:ctoapi rezone} [{varlist}]{cmd:,} {opt to(zone)} [{opt from(zone)} {opt suf:fix(text)} {opt replace}]{p_end}

{pstd}
SurveyCTO's API gives every time in UTC. With {opt timezone()}, {cmd:ctoapi} adds a copy of each time on the
field team's clock, next to the original: {cmd:SubmissionDate_local}, {cmd:starttime_local}, {cmd:endtime_local}
and so on. The UTC originals are never changed, so nothing is lost. The zone is given in one of three ways:

{phang2}o  a {bf:time zone name}, such as {cmd:timezone(Africa/Nairobi)}, {cmd:Asia/Kolkata} or {cmd:America/New_York}.
It follows daylight saving: each time gets the offset that applied at that moment. The names are listed at
{browse "https://en.wikipedia.org/wiki/List_of_tz_database_time_zones"}.{p_end}
{phang2}o  a {bf:fixed offset} from UTC, such as {cmd:timezone(+3)} or {cmd:timezone(-4:30)}. It ignores daylight saving.{p_end}
{phang2}o  a {bf:variable} holding the device's own clock at the start, from a calculate field
{cmd:format-date-time(${c -(}starttime{c )-}, '%Y-%b-%e %H:%M:%S')}. For each submission, {cmd:ctoapi} compares it with
{cmd:starttime} and rounds the difference to the nearest quarter-hour, because every real time zone is a whole
number of quarter-hours from UTC and the two clocks are read a few seconds apart. The offset is kept in
{cmd:tz_offset} (hours ahead of UTC). A difference that is more than a minute away from a real zone means the
device's clock was set wrong; those submissions are listed. {bf:Note:} in SurveyCTO's web forms this field
records UTC (checked on 28 Nov 2026), so this way only works for submissions from phones; for web forms use a
zone name.{p_end}

{pstd}
Time-only answers (a {it:time} question, such as {cmd:2:50:15 AM}) are stored in UTC by SurveyCTO too. They get a
local copy written as {cmd:21:50:15} (24-hour clock). Because such an answer has no date of its own, the date of
{cmd:SubmissionDate} is used to find the offset, and answers that move to the day before or after on the local
clock are counted and reported. Dates without a time (a {it:date} question) are not changed.

{pstd}
With {opt timezone()}, the monitoring summary shows the period and counts the days on the local clock. {cmd:ctoapi sync}
remembers the zone and adds the local copies again on later runs.

{pstd}
{cmd:ctoapi rezone} does the same for any data in memory. {opt to()} is the zone wanted; {opt from()} is the clock the
data is on now (default UTC). Files exported from the SurveyCTO console are on the exporting computer's clock,
so for those give that computer's zone in {opt from()} and {cmd:to(UTC)}; the new variables then end in {cmd:_utc}.
{opt suffix()} changes the ending (default {cmd:_local}); {opt replace} overwrites copies made before.


{marker paradata}{...}
{title:Time spent on each question (paradata)}

{p 8 16 2}{cmd:ctoapi paradata} {it:textauditvar} {ifin}{cmd:,} {opt form(formid)} {c -(}{opt clear}|{opt fr:ame(name)}|{opt sav:ing(file)}{c )-} [{it:options}]{p_end}
{p 8 16 2}{cmd:ctoapi paradata} {cmd:using} {it:folder}{cmd:,} {c -(}{opt clear}|{opt fr:ame(name)}|{opt sav:ing(file)}{c )-} [{it:options}]{p_end}

{pstd}
Downloads the text audit of each submission in memory (the variable {it:textauditvar}, usually {cmd:text_audit})
and stacks them into one dataset with one row per question visit: {cmd:KEY}, {cmd:order} (the order on screen),
{cmd:field} (the question), {cmd:fieldpath} (with its group and repeat path), {cmd:repeat} (the repeat instance,
e.g. {cmd:2}, or {cmd:2,1} for a repeat inside a repeat), {cmd:seconds} (time on screen) and {cmd:first_appeared}
(seconds into the interview). Going back to a question shows up as another row. Other columns that a form's text
audit settings add are kept. With {cmd:using} {it:folder}, the files already on your computer are read instead,
and the {cmd:KEY} is taken from each file's name ({cmd:TA_}{it:uuid}{cmd:.csv}).

{pstd}
The result is a new dataset, so say where it goes: {opt clear} (replace the data in memory), {opt frame(name)} or
{opt saving(file.dta)} (leaves the data in memory alone). The downloaded files are deleted afterwards unless you
give {opt keepfiles(folder)}.

{synoptset 24}{...}
{synopt:{opt enum:erator(varname)}}carry the enumerator over from the data in memory, for the table by enumerator{p_end}
{synopt:{opt xls:form(file.xlsx)}}or {cmd:xlsform(server)}: add each question's type, so notes, calculations and groups are left out of the rushed count{p_end}
{synopt:{opt rush:ed(#)}}a visit is "rushed" when it is shorter than # seconds; default 2{p_end}
{synopt:{opt keepf:iles(folder)}}keep the downloaded files in this folder{p_end}
{synopt:{opt id(varname)}}, {opt key(file)}: as for {cmd:attachments}{p_end}
{synopt:{opt replace}}overwrite the frame or file{p_end}
{synopt:{opt nosum:mary}}do not show the summary{p_end}
{synoptline}

{pstd}
The summary shows how many visits were rushed, the 10 most rushed questions (visits, median seconds, share rushed)
and, with {opt enumerator()}, the enumerators with the most rushed visits.


{marker comments}{...}
{title:Comments on questions}

{p 8 16 2}{cmd:ctoapi comments} {it:commentsvar} {ifin}{cmd:,} {opt form(formid)} {c -(}{opt clear}|{opt fr:ame(name)}|{opt sav:ing(file)}{c )-} [{opt enum:erator()} {opt keepf:iles()} {opt id()} {opt key()} {opt replace}]{p_end}
{p 8 16 2}{cmd:ctoapi comments} {cmd:using} {it:folder}{cmd:,} {c -(}{opt clear}|{opt fr:ame(name)}|{opt sav:ing(file)}{c )-}{p_end}

{pstd}
A form with a {it:comments} field lets the enumerator add a note to any question while filling the form (on a phone:
the three-dot menu or the pencil button; in a web form: {bf:Options} at the top, then {bf:Add comment}). Each
submission then has a file of comments. {cmd:ctoapi comments} stacks them into one dataset with one row per comment:
{cmd:KEY}, {cmd:field}, {cmd:fieldpath}, {cmd:repeat} and {cmd:comment}. Where it goes works as for {cmd:paradata}.


{marker sensors}{...}
{title:Sensor streams}

{p 8 16 2}{cmd:ctoapi sensors} {it:streamvars} {ifin}{cmd:,} {opt form(formid)} [{it:options}]{p_end}
{p 8 16 2}{cmd:ctoapi sensors} {cmd:using} {it:folder}{cmd:,} {c -(}{opt clear}|{opt fr:ame(name)}|{opt sav:ing(file)}{c )-} [{it:options}]{p_end}

{pstd}
A {it:sensor_stream} field makes SurveyCTO Collect (on Android phones) record the phone's sensors during the
interview: light (LL, in lux), sound level (SL, in decibels), sound pitch (SP, in hertz) and movement (MV, in
metres per second squared). Each sensor gives one file per submission, with one row per period (1 second unless the
form says otherwise). {cmd:ctoapi sensors} downloads the files named in {it:streamvars} and, by default, adds one
set of statistics per sensor to the data in memory, matched by {cmd:KEY}:

{p2colset 9 32 34 2}{...}
{p2col:{it:sensor}{cmd:_mean}, {cmd:_median}, {cmd:_sd}}average, middle value and spread (standard deviation) of the rows' averages{p_end}
{p2col:{it:sensor}{cmd:_min}, {cmd:_max}}the lowest and the highest single reading{p_end}
{p2col:{it:sensor}{cmd:_rows}, {cmd:_readings}}rows with readings; raw readings in all{p_end}
{p2col:{it:sensor}{cmd:_period}}seconds per row{p_end}
{p2col:{cmd:sound_quiet}}({opt quiet}) share of the interview that was quiet: sound under 25 dB{p_end}
{p2col:{cmd:movement_still}}({opt still}) share with the phone still: movement under 0.15 m/s2{p_end}
{p2col:{cmd:movement_moving}}({opt moving}) share with the phone moving: movement over 1.5 m/s2{p_end}
{p2colreset}{...}

{pstd}
where {it:sensor} is {cmd:light}, {cmd:sound}, {cmd:pitch} or {cmd:movement}. Shares are between 0 and 1.

{synoptset 24}{...}
{synopt:{opt ranges(spec)}}your own shares: a sensor, then names with limits, e.g.
{cmd:ranges(LL lit[100 750] SL loud(60 ?))}. {cmd:[} and {cmd:]} include the limit, {cmd:(} and {cmd:)} leave it out,
and {cmd:?} means no limit. When the brackets are mixed, such as {cmd:lit[100 750)}, put the whole option in
quotes: {cmd:ranges("LL lit[100 750)")}, because Stata reads a {cmd:)} as the end of the option{p_end}
{synopt:{opt sens:ors(codes)}}only these sensors, e.g. {cmd:sensors(SL MV)}; default every sensor found{p_end}
{synopt:{opt det:ail(name)}}also put every row of every file in frame {it:name}, with yes/no columns for {opt quiet}, {opt still}, {opt moving} and {opt ranges()}{p_end}
{synopt:{opt clear}, {opt fr:ame()}, {opt sav:ing()}}put the statistics in a dataset of their own instead of adding them{p_end}
{synopt:{opt replace}}overwrite sensor variables already in the data (or the frame or file){p_end}
{synopt:{opt keepf:iles(folder)}}keep the downloaded files{p_end}
{synopt:{opt nocomp:are}}do not compare with SurveyCTO's own figures (see below){p_end}
{synopt:{opt id(varname)}}, {opt key(file)}: as for {cmd:attachments}{p_end}
{synoptline}

{pstd}
When a submission has files with two different period lengths for one sensor, each gets its own variables, ending
in {cmd:_p}{it:seconds} (for example {cmd:pitch_mean_p1} and {cmd:pitch_mean_p10}). If the form also has a
{it:sensor_statistics} field with SurveyCTO's own shares named {cmd:pct_quiet}, {cmd:pct_still} and
{cmd:pct_moving}, {cmd:ctoapi} compares its figures with them and says on how many submissions they agree.
Conversation detection (CV files) is not summarised.


{marker compare}{...}
{title:How ctoapi's numbers compare with SurveyCTO's}

{pstd}
Wherever {cmd:ctoapi} works something out, this section says how, and where the result can differ from what
SurveyCTO (its console, its phones, or its own {cmd:scto} Stata package) shows.

{pstd}{bf:Times and days}{p_end}
{phang2}o  {cmd:ctoapi} shows times in UTC, as the API gives them. The SurveyCTO console shows times on your
computer's clock, and console exports are on the exporting computer's clock, so the same submission can show a
different hour, and around midnight a different day, in the console. {opt timezone()} gives local copies.{p_end}
{phang2}o  The monitoring summary counts days in UTC, or in the zone given in {opt timezone()}.{p_end}
{phang2}o  Compared with {cmd:scto}'s {cmd:sctorezone}: {cmd:ctoapi} adds new variables instead of overwriting the
originals; follows daylight saving when given a zone name ({cmd:sctorezone} takes a fixed number of hours); rounds
the gap between the device's clock and {cmd:starttime} to a quarter-hour ({cmd:sctorezone} uses the gap as it is,
seconds included, so its local times can be a few seconds off); reports device clocks that look wrong; and counts
time-only answers that move to another day.{p_end}

{pstd}{bf:Interview length}{p_end}
{phang2}o  The summary uses SurveyCTO's {cmd:duration} column when the data has one. Otherwise it uses
{cmd:endtime} minus {cmd:starttime}, which also counts any time the form was closed and opened again, so it can be
longer than SurveyCTO's own duration.{p_end}

{pstd}{bf:Downloads}{p_end}
{phang2}o  Without {opt review()}, only approved submissions come, as SurveyCTO's API does by default.{p_end}
{phang2}o  SurveyCTO keeps times to the thousandth of a second but shows whole seconds, so {opt since(r(last))}
usually gives the last submission once more; {cmd:sync} removes the copy.{p_end}
{phang2}o  Whole numbers with more than 15 digits (long IDs) are kept as text, because Stata's numbers would lose
digits. Decimals are read as numbers (from 1.3.0; before, a decimal with more than 15 digits stayed text).
A code such as {cmd:12E3} stays text (from 1.3.2; before, a column of such codes became the numbers 12000 and
so on); {cmd:1.0E-4}, with a decimal point, is a number.{p_end}

{pstd}{bf:Sensor streams} (checked against SurveyCTO's own figures){p_end}
{phang2}o  {opt quiet}, {opt still} and {opt moving} use 25 dB, 0.15 m/s2 and 1.5 m/s2. These are the limits in
{cmd:scto}'s code ({cmd:sctofunctions.do}) and the ones SurveyCTO's phones use: on {cmd:scto}'s own test data, all 41
of these shares computed by {cmd:ctoapi} equal the {it:sensor_statistics} figures that SurveyCTO Collect recorded.
{cmd:scto}'s help files say 0.25 and 2 m/s2 for still and moving, which do not match its code or the phones.{p_end}
{phang2}o  A row (period) with no reading counts as not quiet, not still and not moving, as SurveyCTO's own
figures count it.{p_end}
{phang2}o  {it:sensor}{cmd:_min} and {it:sensor}{cmd:_max} are the lowest and the highest single reading, which is
what {cmd:scto}'s code computes ({cmd:scto}'s help describes them as the lowest and highest row average).
{it:sensor}{cmd:_mean}, {cmd:_median} and {cmd:_sd} are of the rows' averages, as in {cmd:scto}; the standard
deviation divides by n-1, as Stata's {cmd:collapse (sd)} does.{p_end}
{phang2}o  Variable names are plain words ({cmd:sound_mean}) instead of {cmd:scto}'s sensor codes ({cmd:SL_mean}),
and {cmd:scto}'s {cmd:quiet}, {cmd:still} and {cmd:moving} become {cmd:sound_quiet}, {cmd:movement_still} and
{cmd:movement_moving}.{p_end}

{pstd}{bf:Time per question}{p_end}
{phang2}o  The seconds are SurveyCTO's own "Total duration" for each visit to a question. "Rushed" (under 2
seconds, or {opt rushed()}) is {cmd:ctoapi}'s own rule of thumb, not a SurveyCTO measure; notes, calculations and
groups are left out of it only when the form is given with {opt xlsform()}.{p_end}

{marker list}{...}
{title:Lists}

{p 8 16 2}{cmd:ctoapi list} {{cmd:forms}|{cmd:datasets}|{cmd:groups}|{cmd:teams}|{cmd:roles}|{cmd:users}|{cmd:workflows}} [{cmd:,} {it:options} {it:load_options}]{p_end}

{pstd}Loads a list of what is on the server into Stata, one row per item.{p_end}

{synoptset 22}{...}
{synopt:{opt team(id)}}forms or datasets of one team{p_end}
{synopt:{opt parent(#)}}groups (folders) inside one group{p_end}
{synopt:{opt role(id)}}users with one role{p_end}
{synopt:{opt paused}}, {opt active}: only paused or only active teams{p_end}
{synopt:{opt order:by(field)}}sort order for datasets and groups{p_end}
{synoptline}

{pstd}
Long lists arrive page by page (1,000 rows a page). {cmd:ctoapi users list} and {cmd:ctoapi workflow list} are
the same as {cmd:ctoapi list users} and {cmd:ctoapi list workflows}. Workflow profiles keep their full settings as
JSON text in the variable {cmd:config}.


{marker dataset}{...}
{title:Server datasets}

{pstd}
Server datasets are tables kept on the server that forms can read: cases (for example households to visit),
enumerators, or any other data a form needs.{p_end}

{p 8 16 2}{cmd:ctoapi dataset info} {it:id}{p_end}
{p 8 16 2}{cmd:ctoapi dataset get} {it:id} [{cmd:,} {opt raw(file)} {it:load_options}]{p_end}
{p 8 16 2}{cmd:ctoapi dataset create} {it:id}{cmd:,} {opt type(cases|enumerators|data)} [{opt title()} {opt unique:field(field)} {opt group(#)} {opt offline} {opt config(file)}]{p_end}
{p 8 16 2}{cmd:ctoapi dataset update} {it:id} [{cmd:,} {opt title()} {opt unique:field()} {opt group(#)} {opt offline}|{opt nooffline} {opt config(file)}]{p_end}
{p 8 16 2}{cmd:ctoapi dataset upload} {it:id} [{cmd:using} {it:file.csv}] {ifin} [{cmd:,} {opt mode(append|merge|replace)} {opt join:field(field)} {opt var:iables(varlist)} {opt nol:abel}]{p_end}
{p 8 16 2}{cmd:ctoapi dataset purge} {it:id}{cmd:, confirm}{p_end}
{p 8 16 2}{cmd:ctoapi dataset delete} {it:id}{cmd:, confirm}{p_end}

{pstd}
{cmd:upload} sends the data in memory (or a CSV file, with {cmd:using}).

{phang2}o  {opt mode(append)} adds the rows (the default){p_end}
{phang2}o  {opt mode(merge)} updates rows that match on {opt joinfield()} and adds the rest{p_end}
{phang2}o  {opt mode(replace)} replaces all rows (SurveyCTO calls this {it:clear}; {cmd:mode(clear)} works too){p_end}

{pstd}
The server cuts values longer than 255 characters; {cmd:ctoapi} reports how many were cut.

{pstd}
{cmd:create} puts the dataset in group {opt group(#)} (a folder on the server). SurveyCTO needs a group. Without
{opt group()}, {cmd:ctoapi} uses the server's top-level group when there is only one, and otherwise lists the
groups to choose from ({cmd:ctoapi list groups} shows them too).

{pstd}
{opt uniquefield()} is the column that tells rows apart (for example a household ID). SurveyCTO accepts it only
once the dataset has that column, so {cmd:ctoapi} creates the dataset without it and sets it right after the first
{cmd:ctoapi dataset upload} in the same Stata session. You can also set it later with
{cmd:ctoapi dataset update} {it:id}{cmd:, uniquefield(}{it:field}{cmd:)}.

{pstd}
{cmd:update} starts from the dataset's current settings, so only the options you give change. A dataset's type
cannot be changed. {opt config(file)} takes a JSON file with any further settings SurveyCTO allows (its
{it:DatasetInput} description, for example {cmd:casesManagementOptions} or {cmd:idFormatOptions}). {cmd:purge}
removes all rows but keeps the dataset; {cmd:delete} removes the dataset itself.


{marker record}{...}
{title:Dataset records (single rows)}

{p 8 16 2}{cmd:ctoapi record get} {it:id}{cmd:,} {opt rec:ordid(text)}{p_end}
{p 8 16 2}{cmd:ctoapi record add} {it:id}{cmd:,} {opt val:ues("field=value" ...)}{p_end}
{p 8 16 2}{cmd:ctoapi record update} {it:id}{cmd:,} {opt rec:ordid(text)} {opt val:ues(...)}{space 3}(the row must exist){p_end}
{p 8 16 2}{cmd:ctoapi record upsert} {it:id}{cmd:,} {opt rec:ordid(text)} {opt val:ues(...)}{space 3}(update, or add if it does not exist){p_end}
{p 8 16 2}{cmd:ctoapi record delete} {it:id}{cmd:,} {opt rec:ordid(text)} {cmd:confirm}{p_end}
{p 8 16 2}{cmd:ctoapi record list} {it:id} [{cmd:,} {opt modafter()} {opt modfrom()} {opt modbefore()} {opt modto()} {opt order:by()} {opt dir:ection()} {it:load_options}]{p_end}
{p 8 16 2}{cmd:ctoapi record search} {it:id} [{cmd:,} {opt filt:ers("field op value" ...)} {opt fields(names)} {it:load_options}]{p_end}

{pstd}
A {it:record} is one row of a server dataset. {cmd:list} picks rows by the time they were last changed
({opt modafter()} = after, {opt modfrom()} = at or after, {opt modbefore()} = before, {opt modto()} = at or before).
{cmd:search} picks rows by their values: {cmd:eq} (equals) or {cmd:contains} for dataset columns, and gt, gte, lt,
lte (greater than, greater or equal, less than, less or equal) for {cmd:modifiedAt}. Each column you search on uses
one of the dataset's search slots (filter indexes; 10 by default). Loaded rows carry {cmd:_recordid} and
{cmd:_modifiedat}.


{marker users}{...}
{title:Users}

{p 8 16 2}{cmd:ctoapi users get} {it:username}{p_end}
{p 8 16 2}{cmd:ctoapi users create} {it:username}{cmd:,} {opt role(roleid)} [{opt pass:word(text)} | {opt inv:ite}] [{opt email:password}]{p_end}
{p 8 16 2}{cmd:ctoapi users update} {it:username}{cmd:,} [{opt role(roleid)} {opt pass:word(text)}]{p_end}
{p 8 16 2}{cmd:ctoapi users delete} {it:username}{cmd:, confirm}{p_end}
{p 8 16 2}{cmd:ctoapi users bulkcreate} {ifin}{cmd:,} {opt user:name(var)} {opt role(var)} [{opt pass:word(var)} {opt inv:ite} {opt email:password} {opt via(file|json)}]{p_end}
{p 8 16 2}{cmd:ctoapi users bulkupdate} {ifin}{cmd:,} {opt user:name(var)} [{opt role(var)} {opt pass:word(var)} {opt upsert} {opt via(file|json)}]{p_end}
{p 8 16 2}{cmd:ctoapi users bulkdelete} [{it:usernames}] {ifin} [{cmd:,} {opt user:name(var)}] {cmd:confirm}{p_end}

{pstd}
Usernames must be email addresses, except for data-collector roles. You cannot give anyone a role higher than
your own. {opt invite} emails the person so they choose their own password.

{pstd}
The {it:bulk} commands work on many users at once, one row of the data in memory per user. The server checks each
row on its own and reports which worked and which failed (and why); {cmd:ctoapi} shows this and returns the
server's full answer in {cmd:r(json)}. {opt upsert} lets a bulk update also create users who do not exist yet.
{opt via()} picks how the rows are sent: {cmd:file} (the default) sends a CSV file, {cmd:json} sends the same rows
as JSON; the result is the same.

{pstd}
{cmd:ctoapi role} {it:roleid} shows what a role is allowed to do, optionally in one group ({opt group(#)}).
{cmd:ctoapi list roles} lists the roles.

{pstd}
{bf:Note:} SurveyCTO's description of its API does not say exactly what the bulk-delete request should contain.
{cmd:ctoapi} sends a JSON list of usernames, and a {cmd:{c -(}"usernames":[...]{c )-}} object if that is refused.


{marker workflow}{...}
{title:Workflow profiles}

{pstd}
A workflow profile sets what the users of a role see when they collect data, without changing what they are
allowed to do. From SurveyCTO 2.86 a profile has two parts: a {it:web part} for forms filled in a browser
(menus, labels, colours, how form-filling behaves) and a {it:phone part} (in the settings file: {cmd:mobile})
for the SurveyCTO Collect app on Android and iOS, which also holds the {it:setup}: the forms and the case list a
phone downloads when it is set up.{p_end}

{pstd}
{bf:What your server allows.} Two things work on every plan: the phone setup ({cmd:mobile.setup}) and the
device settings, which are sent from a phone on the server's website and cannot be set through the API. All the
other parts (the whole web part and the rest of the phone part) need a SurveyCTO plan that includes workflow
profiles; without it the server refuses with error 403 and names the parts it will not change. Your role must
be allowed to edit users (before 2.86: a full administrator), and you can change a profile only if you manage
every role that uses it; {cmd:r(editable)} is 0 when you cannot. A server that still uses the older
"default device configurations" lets you read profiles but refuses every change (error 409) until a full
administrator switches it on the website's Collect tab; that switch cannot be undone.{p_end}

{p 8 16 2}{cmd:ctoapi workflow get} {it:#}{p_end}
{p 8 16 2}{cmd:ctoapi workflow create}{cmd:,} {opt name(text)} [{opt des:cription(text)} {opt config(file.json)}]{p_end}
{p 8 16 2}{cmd:ctoapi workflow update} {it:#} [{cmd:,} {opt name()} {opt des:cription()} {opt config(file.json)} {opt expected:version(#)}]{p_end}
{p 8 16 2}{cmd:ctoapi workflow delete} {it:#}{cmd:, confirm}{p_end}
{p 8 16 2}{cmd:ctoapi workflow attach} {it:#}{cmd:,} {opt role(roleid)}{space 3}(use this profile for a role){p_end}
{p 8 16 2}{cmd:ctoapi workflow detach}{cmd:,} {opt role(roleid)}{space 6}(stop using a profile for a role){p_end}
{p 8 16 2}{cmd:ctoapi workflow role} {it:roleid}{space 6}(which profile a role has){p_end}

{pstd}
{opt config()} is a JSON file with the profile's settings (or a whole profile with a {cmd:config} part); SurveyCTO's
Workflow profiles guide lists the settings. A file for the phone setup alone, which every plan accepts, looks like
this:{p_end}

{phang2}{cmd:{c -(}"mobile": {c -(}"setup": {c -(}"form_ids": ["household", "follow_up"], "include_cases_dataset": true{c )-}{c )-}{c )-}}{p_end}

{pstd}
On {cmd:update}, what you leave out is kept: without {opt name()} the name stays, without {opt description()}
the description stays, and without {opt config()} all settings stay. With {opt config()}, the new file replaces
the stored web settings completely, so include every web setting you want to keep; the phone part is kept
unless the file has a {cmd:mobile} part, and the device settings are always kept. {opt expectedversion(#)}
protects against overwriting someone else's change: give the version you read ({cmd:r(version)} after
{cmd:workflow get}), and the server refuses the update (error 409) if the profile has been changed since.
A profile must be detached from all roles before it can be deleted. {cmd:workflow get}, {cmd:create},
{cmd:update} and {cmd:role} return {cmd:r(id)}, {cmd:r(name)} and {cmd:r(version)}; {cmd:get} and {cmd:role}
also return {cmd:r(editable)} and {cmd:r(config)}.{p_end}


{marker ai}{...}
{title:AI transcription and translation}

{p 8 16 2}{cmd:ctoapi ai submit}{cmd:,} {opt form:s(formids)} [{opt trans:cribe} {opt translatet:ext} {opt translatetr:anscripts} {opt lang:uage(name)} {it:options}]{p_end}
{p 8 16 2}{cmd:ctoapi ai status} {it:runid} [{cmd:,} {opt wait} {opt every(#)}]{p_end}
{p 8 16 2}{cmd:ctoapi ai cancel} {it:runid}{p_end}

{pstd}
SurveyCTO can use artificial intelligence (AI) to write out recorded audio as text (transcription) and to
translate answers. Each request starts a {it:run} with its own number (run ID).{p_end}

{synoptset 24}{...}
{synopt:{opt trans:cribe}}write out audio answers as text{p_end}
{synopt:{opt translatet:ext}}translate text answers into {opt language()}{p_end}
{synopt:{opt translatetr:anscripts}}translate the written-out audio into {opt language()}{p_end}
{synopt:{opt lang:uage(name)}}the language to translate into, by name, e.g. {cmd:French} or {cmd:"Brazilian Portuguese"}{p_end}
{synopt:{opt from()}, {opt until()}}only submissions that arrived in this time window{p_end}
{synopt:{opt uuids(list)}}only these submissions (by submission ID){p_end}
{synopt:{opt text:fields(names|all|none)}}, {opt audio:fields(names|all|none)}: which fields; default all{p_end}
{synopt:{opt reprocess(kinds)}}do again what was already done: {cmd:transcriptions}, {cmd:texttranslations}, {cmd:transcripttranslations} or {cmd:all}{p_end}
{synopt:{opt key(text)}}a repeat-protection key (also called an idempotency key): sending the same request again with the same key gives back the same run instead of starting
a second one (and paying twice). One is made for you if you leave it out, and returned in {cmd:r(idempotencykey)}{p_end}
{synopt:{opt wait}}wait until the run is finished, checking every {opt every()} seconds (at least 30; default 60){p_end}
{synoptline}

{pstd}
SurveyCTO adds the results as comments on the submissions; the answers themselves do not change. This uses your
server's AI credits (a paid allowance), and the selected answers are sent to an outside AI service, so check that
this is allowed for your data. Encrypted forms are skipped. Needs a Pro, Advanced or Enterprise plan, SurveyCTO 2.85
or later, and "Can use AI features" turned on for every form. If a run is blocked (for example, no credits are
left), {cmd:ctoapi ai status} shows the reason and what to do.


{marker server}{...}
{title:Server settings}

{p 8 16 2}{cmd:ctoapi server linebreak}{cmd:,} {opt val:ue(text)}{space 3}in CSV downloads, replace line breaks inside answers with {it:text} (e.g. {cmd:value(" ")}){p_end}
{p 8 16 2}{cmd:ctoapi server linebreak}{cmd:, clear}{space 6}keep line breaks again{p_end}
{p 8 16 2}{cmd:ctoapi server exports} {it:formid}{space 7}list the CSV files the server has prepared for a form{p_end}

{pstd}The line-break setting applies to the whole server, and to data that arrives from then on.{p_end}


{marker request}{...}
{title:Any other request}

{p 8 16 2}{cmd:ctoapi request} {it:METHOD} {it:/api/path} [{cmd:,} {opt query("name=value" ...)} {opt json(text)} {opt body(file.json)} {opt file(file)} {opt filep:art(name)} {opt saving(file)} {opt load} {opt noshow} {it:load_options}]{p_end}

{pstd}
For advanced use: sends any request to the server, with the same login, request limit and error handling as the
other commands. Use it for parts of the API that SurveyCTO adds later. {it:METHOD} is the kind of request:
{cmd:GET} (read), {cmd:POST} (create or send), {cmd:PUT} or {cmd:PATCH} (change), {cmd:DELETE} (remove);
{it:/api/path} is the address on the server, e.g. {cmd:/api/v2/forms/ids}. The answer is shown and returned in
{cmd:r(body)}; {opt saving()} writes it to a file instead; {opt load} puts an answer that is a JSON list or a CSV
table into memory.


{marker limits}{...}
{title:Limits and errors}

{pstd}
SurveyCTO answers at most 30 requests a minute per server. {cmd:ctoapi} spaces its own requests to stay under that,
but other programs using the same server count too. If the limit is reached anyway (error 429), {cmd:ctoapi}
waits and tries again. If the server is busy with another request (error 409), it tries again after 5 seconds.
Press Break to stop waiting.

{pstd}
Errors are shown with SurveyCTO's own message. The command then stops with one of these return codes (the
number Stata keeps in {cmd:_rc}):{p_end}
{p2colset 9 18 20 2}{...}
{p2col:r(672)}login failed (error 401), not allowed (403), or your role may not use the API (412); also when
{cmd:ctoapi} refused a redirect or a download link to another address{p_end}
{p2col:r(601)}not found (404){p_end}
{p2col:r(198)}the server could not accept the request (400), or a problem with the options you gave{p_end}
{p2col:r(677)}a clash with something already on the server (409), "please wait" (417) or too many requests (429)
even after waiting; also problems on the server's side (500 and up){p_end}
{p2col:r(631)}the server could not be reached (check its name, the internet connection and proxy settings), or
its certificate was refused (the message says why){p_end}
{p2colreset}{...}

{pstd}
If Java runs out of memory on a very large form, give it more with {cmd:set java_heapmax 4g} and restart Stata.


{marker tested}{...}
{title:What has been tested}

{pstd}
So that you know how far to trust each part, this section says what has been run and seen to work, what has
not been run yet, and what cannot be done at all. It is updated with every release. If you try one of the
"not yet tested" items, please report what happened (see {help ctoapi##author:Author}).

{pstd}{bf:Tested}{p_end}

{phang2}o  On Windows with StataNow 19.5 and Java 21: 456 automatic checks of every command against the
built-in test server, with every release.{p_end}
{phang2}o  On a real SurveyCTO server (a trial account, SurveyCTO 2.86): 135 checks. Connecting; downloads in
every format; {cmd:ctoapi sync}; photos and text audits, also from an encrypted form; form definitions and
their earlier versions; a printable copy (with and without {opt rules}) and a mail-merge template (with and
without {opt groupnames}, also on a form with a group inside a group), the saved files opened and checked;
the printable copy both of a form with attached files and of one without; local times; time per question; comments;
creating, filling, searching and deleting a server dataset; reading users, roles and groups.{p_end}
{phang2}o  New in 1.5.0, on the test server and on the real server: a printable copy and SurveyCTO's import
do-file in a chosen language (six languages on the real server, two of them written right to left); the
mail-merge template with field names or question texts only; a form's attached files; the review document;
the labelling do-file, run on downloaded data; {opt dropempty}. One dataset for each level ({opt bylevel}),
with a repeat group inside a repeat group and one beside them, was checked value by value on the real server
against two interviews entered for the purpose. Original column names in a csv export ({opt orignames}).{p_end}
{phang2}o  Workflow profiles on that server: all eight operations (list, create, get, update, delete, attach
to a role, detach, and asking which profile a role has), the version guard, the phone setup, and the server's
refusals for a profile still in use and for parts the plan does not include.{p_end}
{phang2}o  The login window on Windows, by hand: it opened in front of Stata, took a password with a
{cmd:$} in it, connected to the test server and to a real server, showed the "login refused" line, saved a
credentials file that then connected by itself, and Cancel left the earlier connection in place.{p_end}
{phang2}o  Installing with {cmd:net install} from GitHub, on Windows.{p_end}
{phang2}o  The Java part (connecting, downloading, reading files, naming) is also tested on Linux with every
release, outside Stata.{p_end}

{pstd}{bf:Not yet tested} (expected to work){p_end}

{phang2}o  Stata on a Mac or on Linux, and Stata 17 and 18 (the package is written for Stata 17 and newer).{p_end}
{phang2}o  On a real server: creating, changing and deleting users; AI runs (they need AI credits); the
server setting for line breaks; logging in with an access token. These are checked on the built-in test
server only.{p_end}
{phang2}o  Workflow profiles on a real server whose plan includes them: the web part and the phone part other
than the setup were refused on the server tested, as its plan does not include them. Also not seen: a server
that still uses default device configurations, and a profile that is read-only for the user.{p_end}
{phang2}o  A printable copy, a mail-merge template, SurveyCTO's import do-file or a form's attached files
for accounts that sign in through another service (single sign-on).{p_end}
{phang2}o  The review document opened in Microsoft Word on a Mac, and forms in languages other than the six
tried (English, French, Hindi, Arabic, Urdu, Chinese).{p_end}
{phang2}o  Sensor files recorded by a real phone. The statistics were checked against SurveyCTO's own test
files, where every figure matched.{p_end}
{phang2}o  Local times taken from the device's own clock ({opt timezone(varname)}) for interviews done on a
phone.{p_end}
{phang2}o  Reading form definitions from the server for accounts that sign in through another service
(single sign-on) or with a second step.{p_end}

{pstd}{bf:Known limits}{p_end}

{phang2}o  Stata changes a {cmd:$} followed by a letter, and a left quote, in anything typed in a command,
so such a password cannot be typed in {opt password()} as it is; use a credentials file or
{cmd:ctoapi login} (see {help ctoapi##connect:Connecting}).{p_end}
{phang2}o  Stata does not fill in a macro that comes right after a backslash; {cmd:ctoapi} stops and says so
(see {help ctoapi##description:File and folder names}).{p_end}
{phang2}o  {cmd:ctoapi} cannot send submissions. The server tested refused submissions from anything but
SurveyCTO's own apps (error 402).{p_end}
{phang2}o  Forms filled in a web browser recorded their times in UTC on the server tested, so
{opt timezone(varname)} cannot find the time zone for them; give the zone by name.{p_end}
{phang2}o  {cmd:ctoapi login} needs a screen; in batch mode use a credentials file.{p_end}
{phang2}o  {cmd:ctoapi} does not encrypt the files it saves on your computer (see
{help ctoapi##security:Data security}).{p_end}
{phang2}o  SurveyCTO allows 30 requests a minute, so many attachments take time.{p_end}


{marker mock}{...}
{title:Trying ctoapi without a server}

{pstd}
{cmd:ctoapi_mock start} runs a small pretend SurveyCTO server on your own computer, which behaves like the real
one (same addresses, options, errors and request limits). Connect with
{cmd:ctoapi connect, server(http://localhost:8765) username(tester) password(secret)}.
It has the forms {cmd:household}, {cmd:secure_form} (encrypted: the key file must contain the text
{cmd:TESTKEY}), {cmd:village} and {cmd:longnames} (awkward column names), and the dataset {cmd:cases}. It also
answers to the form {cmd:fieldwork} (text audits, comments and sensor files). {cmd:village} is the small survey
the step-by-step guides use: 6 households, their 11 members, the 8 plots those members farm (a repeat group
inside a repeat group) and the 6 things the households own. The questionnaires of {cmd:household},
{cmd:village} and {cmd:fieldwork} are built in, so {cmd:xlsform(server)} and {cmd:ctoapi form} work with them with no setup.
{cmd:ctoapi_mock stop}
stops it. The test script {cmd:test/ctoapi_test.do} in the kit tries every command on it.


{marker results}{...}
{title:Stored results}

{pstd}Commands leave results in {cmd:r()} for your do-file; {cmd:return list} shows them after any command.{p_end}

{pstd}{cmd:ctoapi connect} and {cmd:ctoapi login} store (and {cmd:ctoapi login} also {cmd:r(file)}, the credentials file it saved, if any):{p_end}
{synoptset 22 tabbed}{...}
{synopt:{cmd:r(server)}, {cmd:r(username)}, {cmd:r(nforms)}}the server, the login and how many forms it can see{p_end}
{synopt:{cmd:r(tls)}}the encryption version used, e.g. {cmd:TLSv1.3} ({cmd:none} for the test server){p_end}
{synopt:{cmd:r(tls_cipher)}}the encryption method (cipher suite){p_end}
{synopt:{cmd:r(cert_subject)}, {cmd:r(cert_issuer)}}who the certificate is for, and who issued it{p_end}
{synopt:{cmd:r(cert_root)}, {cmd:r(cert_expires)}}the top authority behind the certificate; when it expires{p_end}
{synopt:{cmd:r(inspection)}}name of a network inspection product seen in the certificates (empty when none){p_end}
{synopt:{cmd:r(proxy)}, {cmd:r(truststore)}}proxy used, and a trusted-authorities file set in Java's options (both empty when none){p_end}
{synopt:{cmd:r(tls_allowed)}, {cmd:r(java)}}encryption versions allowed; Java version{p_end}
{synopt:{cmd:r(cleaned)}}leftover download pieces deleted from the temporary folder{p_end}

{pstd}{cmd:ctoapi version} stores {cmd:r(version)}, {cmd:r(date)}, {cmd:r(jar)}, {cmd:r(sha256)} (the jar's
fingerprint), {cmd:r(sha256_listed)} ({cmd:match} or {cmd:differs}, against the list installed with the
package), {cmd:r(java)} and {cmd:r(tls_allowed)}. {cmd:ctoapi status} stores {cmd:r(connected)} (1 or 0),
{cmd:r(url)} and {cmd:r(ratelimit)}.{p_end}

{pstd}Commands that load data store:{p_end}
{synoptset 22 tabbed}{...}
{synopt:{cmd:r(N)}}rows loaded{p_end}
{synopt:{cmd:r(k)}}columns loaded{p_end}
{synopt:{cmd:r(last)}}({cmd:data}) time of the latest submission, as seconds since 1 January 1970 (Unix time), ready for the next {opt since()}{p_end}
{synopt:{cmd:r(repeats)}}({cmd:data}, longcsv) repeat groups loaded; {cmd:r(frames)} their frames{p_end}
{synopt:{cmd:r(compressed)}}how many answers from the server came compressed (empty if none){p_end}
{synopt:{cmd:r(bytes)}, {cmd:r(seconds)}}size of the download and time taken, not counting time spent waiting for the server{p_end}
{synopt:{cmd:r(waited)}}seconds spent waiting (request limit, "busy", "please wait"); empty if under a second{p_end}
{synopt:{cmd:r(renamed)}}columns that got a new name, as {it:original}={it:new}; see {help ctoapi##names:Variable names}{p_end}
{synopt:{cmd:r(k_renamed)}}how many columns got a new name{p_end}

{pstd}The monitoring summary ({cmd:data}, {cmd:sync}) stores:{p_end}
{synopt:{cmd:r(first)}}time of the earliest submission (Unix time); {cmd:r(period)} the period as text, in UTC{p_end}
{synopt:{cmd:r(N_approved)}, {cmd:r(N_rejected)}, {cmd:r(N_pending)}}how many approved, rejected and waiting for review{p_end}
{synopt:{cmd:r(versions)}, {cmd:r(N_oldversion)}}form versions seen; submissions not made with the latest version{p_end}
{synopt:{cmd:r(N_dupkey)}, {cmd:r(N_dupid)}, {cmd:r(dupids)}}repeated submission IDs; repeated respondent IDs and which ones{p_end}
{synopt:{cmd:r(dur_median)}, {cmd:r(dur_min)}, {cmd:r(dur_max)}, {cmd:r(N_short)}}interview length in minutes; interviews shorter than {opt short()}{p_end}
{synopt:{cmd:r(N_enum)}, {cmd:r(by_enum)}}how many enumerators; a matrix with each one's last-day count, total and median minutes{p_end}
{synopt:{cmd:r(by_day)}}a matrix of submissions per day{p_end}
{synopt:{cmd:r(k_num)}, {cmd:r(k_str)}, {cmd:r(k_date)}, {cmd:r(k_empty)}, {cmd:r(empty)}}how many variables are numbers, text, dates and entirely empty; the empty ones{p_end}
{synopt:{cmd:r(N_new)}, {cmd:r(N_refreshed)}}({cmd:sync}) new submissions; saved ones sent again{p_end}
{synopt:{cmd:r(matched)}, {cmd:r(unmatched)}}({opt xlsform()}) variables matched to questions in the form; those not found{p_end}
{synopt:{cmd:r(links)}, {cmd:r(N_orphans)}}({opt link}) which frame is linked to which (child:parent); child rows whose parent row is missing{p_end}
{synopt:{cmd:r(exported)}}({opt export()}) the files saved{p_end}
{synopt:{cmd:r(synced)}}({opt export()}, {cmd:sync}, {cmd:attachments}) the cloud service that copies the folder saved into, if any{p_end}
{synopt:{cmd:r(by_type)}}({cmd:attachments}) a matrix of files downloaded, already there, failed, and bytes, by kind of file{p_end}

{pstd}{cmd:ctoapi form} stores {cmd:r(N)} (items), {cmd:r(n_questions)}, {cmd:r(n_groups)}, {cmd:r(n_repeats)},
{cmd:r(n_calculate)}, {cmd:r(n_relevant)} (items with their own skip rule), {cmd:r(n_inherited)} (with a skip rule
only through a group), {cmd:r(n_conditional)} (asked only sometimes), {cmd:r(n_skip)}, {cmd:r(n_repeatlink)},
{cmd:r(n_both)}, {cmd:r(max_depth)}, {cmd:r(max_repeat_depth)}, {cmd:r(n_warnings)}, {cmd:r(n_renamed)} (fields
that get another name in Stata), {cmd:r(form_id)}, {cmd:r(form_title)}, {cmd:r(form_version)} and
{cmd:r(languages)}.{p_end}

{pstd}{opt timezone()} and {cmd:ctoapi rezone} store {cmd:r(tzvars)} (the variables added), {cmd:r(timezone)},
{cmd:r(n_earlier)} and {cmd:r(n_later)} (time-only answers that moved to the day before or after), and with a device-clock
variable {cmd:r(n_clockwrong)}. {cmd:ctoapi paradata} stores {cmd:r(N)} (visits), {cmd:r(files)}, {cmd:r(unreadable)},
{cmd:r(N_rushed)}, {cmd:r(N_counted)}, {cmd:r(N_submissions)}, {cmd:r(N_questions)} and {cmd:r(rushed)};
{cmd:ctoapi comments} stores {cmd:r(N)} and {cmd:r(files)}; {cmd:ctoapi sensors} stores {cmd:r(N)} (submissions),
{cmd:r(files)}, {cmd:r(sensorvars)} and {cmd:r(compare)} (agreement with SurveyCTO's own figures, as
{it:variable}:{it:agreeing}/{it:compared}).{p_end}

{pstd}Other results include {cmd:r(downloaded)}, {cmd:r(skipped)}, {cmd:r(failed)} ({cmd:attachments});
{cmd:r(rows_added)}, {cmd:r(rows_updated)}, {cmd:r(columns_added)}, {cmd:r(values_truncated)} (values cut to 255
characters; {cmd:dataset upload}); {cmd:r(totalrecords)} and the dataset's settings ({cmd:dataset info});
{cmd:r(runid)}, {cmd:r(status)}, {cmd:r(executionstatus)}, {cmd:r(done)} ({cmd:ai}); {cmd:r(id)} ({cmd:workflow});
and {cmd:r(json)}, the server's full answer, for commands that change something. Also:
{cmd:r(dir)} (the folder) and {cmd:r(filebytes)} ({cmd:attachments}); {cmd:r(http)}, the server's answer
code, e.g. 200 ({cmd:request}, and any command the server refused); {cmd:r(urls)} ({cmd:server exports});
{cmd:r(config)} ({cmd:workflow get}); {cmd:r(n_unmatched)}, {cmd:r(n_system)} (columns SurveyCTO adds itself),
{cmd:r(n_valuelabels)}, {cmd:r(form_route)} and {cmd:r(form_server_version)} ({opt xlsform()});
{cmd:r(route)}, {cmd:r(server_version)}, {cmd:r(versions)} and {cmd:r(file)} ({cmd:form} with a form ID);
{cmd:r(file)}, {cmd:r(dir)}, {cmd:r(nfiles)}, {cmd:r(route)} and {cmd:r(language)} ({cmd:form} with
{opt printable}, {opt mailmerge} or {opt dotemplate}); {cmd:r(downloaded)}, {cmd:r(skipped)}, {cmd:r(filelist)}
and {cmd:r(attached)} (the saved files and all attached files, separated by |; {cmd:form} with {opt attached});
{cmd:r(n_rows)}, {cmd:r(n_groups)} and {cmd:r(n_repeats)} ({opt review}); {cmd:r(n_fields)},
{cmd:r(n_valuelabels)} and {cmd:r(n_skipped)} ({opt dofile()}); {cmd:r(levels)} and {cmd:r(n_levels)}
({opt bylevel}); {cmd:r(dropped)} and {cmd:r(k_dropped)} ({opt dropempty}); {cmd:r(name)}, {cmd:r(version)} and {cmd:r(editable)} ({cmd:workflow}).


{marker examples}{...}
{title:Examples}

{pstd}Local times, time per question, comments and sensors for a form in the field{p_end}
{phang2}{cmd:. ctoapi data household_survey, clear timezone(Africa/Nairobi)}{p_end}
{phang2}{cmd:. ctoapi paradata text_audit, form(household_survey) frame(ta) enumerator(enum_id)}{p_end}
{phang2}{cmd:. ctoapi comments comments, form(household_survey) frame(cm)}{p_end}
{phang2}{cmd:. ctoapi sensors stream_sound stream_mov, form(household_survey) quiet still moving}{p_end}

{pstd}Log in through the window once and save a credentials file; later runs use the file{p_end}
{phang2}{cmd:. ctoapi login, server(myserver) username(me@example.org) save("C:/Users/me/secrets/scto.txt")}{p_end}

{pstd}Connect, see what is there, download a form{p_end}
{phang2}{cmd:. ctoapi connect, credentials("C:/Users/me/secrets/scto.txt")}{p_end}
{phang2}{cmd:. ctoapi list forms, clear}{p_end}
{phang2}{cmd:. ctoapi data household_survey, clear review(approved rejected)}{p_end}
{phang2}{cmd:. save hh_raw, replace}{p_end}

{pstd}Daily update: keep {cmd:hh.dta} current with one small request a day{p_end}
{phang2}{cmd:. ctoapi sync household_survey using hh.dta, clear review(approved rejected)}{p_end}

{pstd}A codebook of the questionnaire, showing which fields depend on which, saved for the team{p_end}
{phang2}{cmd:. ctoapi form using "household_survey.xlsx", clear save("codebook.xlsx") replace}{p_end}
{phang2}{cmd:. ctoapi form household_survey, clear}{space 8}(the form in use on the server){p_end}
{phang2}{cmd:. ctoapi form household_survey, printable rules saving("docs")}{space 3}(a copy to print, with skip rules){p_end}
{phang2}{cmd:. ctoapi form household_survey, mailmerge saving("docs")}{space 8}(a Word template, one page per interview){p_end}
{phang2}{cmd:. ctoapi form household_survey, review saving("docs")}{space 11}(a Word file for reviewing the questionnaire){p_end}
{phang2}{cmd:. ctoapi form household_survey, attached saving("docs/attached")}{space 1}(the files attached to the form){p_end}
{phang2}{cmd:. ctoapi form household_survey, dofile("label_household.do")}{space 5}(a do-file that labels a website export){p_end}
{phang2}{cmd:. ctoapi data household_survey, clear bylevel xlsform(server) export(dta) exportdir("data")}{space 2}(one dataset for each level){p_end}
{phang2}{cmd:. list variable link_type parentvar childvar if parentvar != "", noobs}{p_end}

{pstd}Question text as variable labels{p_end}
{phang2}{cmd:. ctoapi data household_survey, clear xlsform(server)}{p_end}
{phang2}{cmd:. char list income[]}{p_end}

{pstd}A daily update with labels, the monitoring summary, and copies in Excel and CSV{p_end}
{phang2}{cmd:. ctoapi sync household_survey using hh.dta, clear xlsform(server) enumerator(enum_name) respid(hhid) target(1200) export(xlsx csv) exportdir("exports")}{p_end}

{pstd}Repeat groups in linked frames{p_end}
{phang2}{cmd:. ctoapi data household_survey, clear format(longcsv) allrepeats link replace}{p_end}
{phang2}{cmd:. frame rep_members: frget hhid region, from(_parent)}{p_end}

{pstd}By hand: only what arrived since the last download{p_end}
{phang2}{cmd:. ctoapi data household_survey, clear since(`r(last)')}{p_end}

{pstd}An encrypted form, with its photos{p_end}
{phang2}{cmd:. ctoapi data clinic, clear key("C:/keys/clinic.pem")}{p_end}
{phang2}{cmd:. ctoapi attachments photo signature, form(clinic) key("C:/keys/clinic.pem") saving(media) generate(file_)}{p_end}

{pstd}Photos named by household and visit date, in one folder per region{p_end}
{phang2}{cmd:. ctoapi attachments photo, form(household) saving(media) name(hhid visit_date) folders(region)}{p_end}

{pstd}Let the server pick submissions (version 2 list){p_end}
{phang2}{cmd:. ctoapi data household_survey, clear format(submissions) filters("submissionDate gte 2026-01-01T00:00:00Z") fields(submissionId reviewStatus age)}{p_end}

{pstd}Send follow-up cases to a server dataset{p_end}
{phang2}{cmd:. use followups, clear}{p_end}
{phang2}{cmd:. ctoapi dataset upload cases, mode(merge) joinfield(id)}{p_end}

{pstd}Add enumerators from a list in Excel{p_end}
{phang2}{cmd:. import excel roster.xlsx, firstrow clear}{p_end}
{phang2}{cmd:. ctoapi users bulkcreate, username(email) role(role) invite}{p_end}

{pstd}Write out and translate audio, and wait until it is finished{p_end}
{phang2}{cmd:. ctoapi ai submit, forms(household_survey) transcribe translatetranscripts language(English) wait}{p_end}


{marker author}{...}
{title:Author}

{pstd}Fahad Mirza{p_end}
{pstd}Source code, examples and the place to report a problem or a test result:
{browse "https://github.com/fahad-mirza/ctoapi"}{p_end}
{pstd}Built from SurveyCTO's published API descriptions (OpenAPI specifications) for versions 1 and 2.
Not connected with or endorsed by Dobility, Inc. (SurveyCTO).{p_end}

{title:Also see}

{pstd}SurveyCTO API documentation: {browse "https://developer.surveycto.com"}{p_end}

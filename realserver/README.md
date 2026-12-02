# Testing ctoapi on a real SurveyCTO server

Everything here is for testing only. None of it is part of the ctoapi package.

| File | What it is |
|---|---|
| `ctoapi_test.xlsx` | Test form (form ID `ctoapi_test`). It has text with leading zeros, numbers, a decimal that is sometimes left empty, a date, a GPS point, single and multiple choice, long text with line breaks, an 18-digit ID, a photo, a text audit, and repeat groups nested two deep: household members, each with their plots. |
| `ctoapi_test_v2.xlsx` | Version 2611281 of the same form: one question added (`visit_comment`). Upload it to `ctoapi_test` as a new version to test reading earlier versions with `version()`. |
| `ctoapi_test_v3.xlsx` | Version 2611291: adds three things. `visit_time` is a time-only question: type the time shown on your clock, so the test can tell which clock time-only answers come on. `starttime_local_text` is a calculate field that records the browser's or phone's own clock at the start, which gives the time zone. `field_comments` is a comments field: add a comment to any question: in the browser, open **Options** at the top of the screen and choose **Add comment** (on a phone: the three-dot menu or the pencil button). |
| `ctoapi_test_secure.xlsx` | The same form, encrypted (form ID `ctoapi_test_secure`). |
| `ctoapi_test_groups.xlsx` | A small second form (form ID `ctoapi_test_groups`) with no attached files. It has a group (`household`), a group inside that group (`dwelling`) and a repeat group (`members`). It tests the printable copy of a form without attached files, which the server sends as one web page, and `groupnames` on the mail-merge template. |
| `ctoapi_test_lang.xlsx` | A third form (form ID `ctoapi_test_lang`) with no attached files. Its questions are in six languages (English, French, Hindi, Arabic, Urdu, Chinese), and it has a repeat group inside a repeat group (`plots` inside `members`) and one beside them (`assets`). It tests `language()`, the review document and `bylevel`. |
| `ctoapi_test_PRIVATE_key.pem` | The private key for the encrypted form. It is a test key that comes with this kit, so never use it for real data. |
| `hhlist.csv` | Household list (30 households) that the form looks up regions in. Attach it to both forms. |
| `ctoapi_push.ado`, `ctoapi_push.jar` | Sends made-up submissions to a form, the way SurveyCTO Collect does. The SurveyCTO API has no way to create submissions, so this uses the same submission address the Collect app uses. |
| `ctoapi_realserver_test.do` | The checks. |

## Steps

1. **Upload the form.** In the SurveyCTO console, go to the **Design** tab and choose **Upload form definition**. Select `ctoapi_test.xlsx`, and add `hhlist.csv` as a media file.
2. **Optional: test encrypted forms.** Upload `ctoapi_test_secure.xlsx` the same way, also with `hhlist.csv`. Then open `https://YOURSERVER.surveycto.com/collect/ctoapi_test_secure` in a browser and submit it 2 or 3 times; any answers will do. The sender can't fill this form, because encrypted submissions have to be encrypted on the device.
3. **Optional: test clocks and comments.** Upload `ctoapi_test_v3.xlsx` to `ctoapi_test` as a new version (after `ctoapi_test_v2.xlsx`, if you uploaded that). Then fill the form once or twice in the browser. In `visit_time`, enter the time shown on your clock, and add a comment to one question (**Options** at the top, then **Add comment**). If the Design tab refuses the comments field, please report the message (open an issue).
4. **Make a credentials file** outside the kit folder, for example `Documents/cto_cred.txt`:
   ```
   server: yourservername
   username: you@example.org
   password: your password
   ```
   Your user needs permission to download data, manage server datasets and submit data.
5. **Set the path** to that file in `local cred` at the top of `ctoapi_realserver_test.do`.
6. **Run it** from the kit folder:
   ```stata
   cd "C:/path/to/ctoapi"
   do realserver/ctoapi_realserver_test.do
   ```

**If your plan refuses outside submissions.** Some SurveyCTO plans and trial accounts answer the sender with "402 Payment Required"; this was the case on the trial server first tested. The do-file then says so and runs its checks on whatever submissions the form already has. For the fullest test, fill the form 3 or more times yourself, in the browser (`https://YOURSERVER.surveycto.com/collect/ctoapi_test`) or in the SurveyCTO Collect app. Use household IDs 001 to 030, give one answer with quotes and a comma, write one long note with line breaks, add a photo, and enter 2 members with plots.

The first run sends 12 test submissions. Later runs don't send more unless you set `local push "1"`.

The run takes a few minutes. SurveyCTO allows 30 API requests a minute, and it allows a full download only once in a while, so ctoapi waits whenever the server asks it to.

## What it changes on your server

- It **adds** 12 submissions to `ctoapi_test` (on the first run only).
- It **creates** a server dataset named `ctoapi_scratch_NNNNNN` and **deletes** it again at the end. If a run stops part-way, delete that dataset by hand.

It does not create users, change server settings or start AI runs (those use AI credits).

## Sending submissions by hand

```stata
adopath ++ "C:/path/to/ctoapi/realserver"
ctoapi_push ctoapi_test, credentials("C:/Users/you/Documents/cto_cred.txt") n(12) hhlist("C:/path/to/ctoapi/realserver/hhlist.csv")
```

## Workflow profiles and the two website downloads (from 1.4.14)

The test makes one workflow profile, changes it and removes it. To test attaching a profile to a role as well, make a role with the ID `ctoapi_test_role` on the server's Configure tab and give it to nobody; the test finds it by that ID and uses only that role. Without it, the attach, detach and role checks are skipped and the summary says so.

To test the printable copy of a form that has no attached files, and `groupnames` on a form with groups of its own, upload `ctoapi_test_groups.xlsx` on the Design tab (no media files, no submissions needed). The test then runs two more checks; without that form it says so and moves on.

The test also fetches the printable copy and the mail-merge template of `ctoapi_test` and reports which login the server accepted for them.

## The third form: languages and repeat groups (optional, for 1.5.0)

Upload `ctoapi_test_lang.xlsx` on the Design tab (no attached files). Then fill it in twice in the browser, in English, with exactly these answers, so that the test can check every row:

**Submission 1:** Household ID `501`, Region North.
- Member 1: name `Yusuf`, age `41`, farms plots: No.
- Member 2: name `Amina`, age `34`, farms plots: Yes. Plot 1: size `0.5`, crop Maize. Plot 2: size `1.2`, crop Rice.
- Asset 1: `Bicycle`, how many `2`. Asset 2: `Radio`, how many `1`.

**Submission 2:** Household ID `502`, Region South.
- Member 1: name `Grace`, age `29`, farms plots: Yes. Plot 1: size `0.8`, crop Beans.
- No assets.

Without the form the test says so and moves on. With the form but other submissions, it runs the checks that do not depend on the values.

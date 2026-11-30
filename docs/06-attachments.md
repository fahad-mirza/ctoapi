# 6. Photos and other files

*New to a word on this page? See [Words you will meet](00-words.md).*

The pictures on this page come from the practice server. To follow along, start it and log in first: `ctoapi_mock start`, then `ctoapi connect, server(http://localhost:8765) username(tester) password(secret)`.

Typed in Stata to get the picture below:

```stata
quietly ctoapi data household, clear
ctoapi attachments photo, form(household) saving("photos") ///
    name(hhid visit_date) folders(deviceid) generate(file_)
list hhid file_photo, noobs clean
```

![Photos saved in folders, with names you can read](images/06-attachments.png)

*Photos saved in folders, with names you can read. Real output from the practice server.*

![The same photo in File Explorer](images/06-photos-explorer.png)

*The result on disk: a folder for each device, and a file named by household, visit date and question.*

Photos, audio recordings, signatures and other files are not part of the data download. The data holds only their names. `ctoapi attachments` fetches the files for the submissions you have in memory.

```stata
ctoapi data household, clear
ctoapi attachments photo, form(household) saving("photos")
```

`photo` is the variable that holds the file names. You can list several variables.

```
------------------------------------------------------------------------------
 ctoapi attachments  household                                        3 files
------------------------------------------------------------------------------
 Files by type                    downloaded  already here  failed       size
   photos (jpg)                            3             0       0   81 bytes
------------------------------------------------------------------------------
 Folder              C:/Users/me/project/photos
------------------------------------------------------------------------------
```

| Column | What it means |
|---|---|
| downloaded | Files fetched in this run |
| already here | Files that were in the folder from an earlier run. They are not downloaded again, so you can run this every day |
| failed | Files the server could not give. A note names each one |

Because SurveyCTO allows 30 requests a minute, a large batch pauses now and then and says so:

```
  ... pausing 41 s to stay under SurveyCTO's limit of 30 requests a minute
```

## Names you can read

By default files keep SurveyCTO's names, such as `1795838042345.jpg`. That tells you nothing. `name()` builds the file name from your own variables, and `folders()` sorts the files into folders.

```stata
ctoapi attachments photo, form(household) saving("photos") ///
    name(hhid visit_date) folders(deviceid) generate(file_)
```

```
 Folder              C:/Users/me/project/photos
 Folders             one for each value of deviceid
 File names          hhid visit_date, then the question name, any repeat
                     number and the first 8 characters of KEY
```

A photo is then saved, for example, as

```
photos/collect_dev1/001_20260221_photo_0001.jpg
```

which reads: device `collect:dev1`, household 001, visited on 21 February 2026, the question `photo`. The last part is the start of the submission's ID (on a real server it looks like `45f1a41f`). It is always added, so that two visits to the same household can never overwrite each other. In a real survey you would sort by something like region or enumerator: `folders(region)`.

- A value label is used where there is one: a region stored as 1 with the label "North East" gives the folder `North_East`.
- `generate(file_)` adds a variable, here `file_photo`, with the place of each file on your computer. You can use it to open or check files from Stata.
- If two files would still get the same name, `ctoapi` stops before downloading anything and tells you which rows clash.

## Useful options

```stata
* only for some submissions
ctoapi attachments photo if hhid == "001", form(household) saving("photos")

* only some kinds of file
ctoapi attachments photo, form(household) saving("media") types(jpg png)

* one folder per submission
ctoapi attachments photo, form(household) saving("photos") subfolders

* an encrypted form: give the private key
ctoapi attachments photo, form(secure_form) saving("photos") key("C:/Users/me/secrets/key.pem")
```

## A word on where you save

Photos of respondents are personal data. If the folder you save to is copied to a cloud service (OneDrive, Dropbox, Google Drive, iCloud), `ctoapi` tells you:

```
note: C:/Users/me/OneDrive/project/photos is synced by OneDrive, so the attachments (photos, audio,
text audits) saved there are also copied to the cloud. If your data protection plan does not allow
that, save to a folder outside it.
```

The files are still saved; the note is there so the choice is yours.

Next: [Interview quality](07-quality.md)

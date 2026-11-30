# 9. Server datasets

*New to a word on this page? See [Words you will meet](00-words.md).*

The pictures on this page come from the practice server. To follow along, start it and log in first: `ctoapi_mock start`, then `ctoapi connect, server(http://localhost:8765) username(tester) password(secret)`.

Typed in Stata to get the picture below:

```stata
ctoapi dataset info cases
ctoapi dataset get cases, clear
list, noobs clean
```

![A server dataset, described and downloaded](images/09-server-dataset.png)

*A server dataset, described and downloaded. Real output from the practice server.*

A server dataset is a table kept on the SurveyCTO server that forms can read: a list of households to visit, of enumerators, of prices. Publishing and updating these from Stata saves a lot of clicking, and makes the update part of your do-file.

## See what is there

```stata
ctoapi list datasets, clear
ctoapi dataset info cases
```

```
Dataset cases
  Title:           Cases
  Type:            CASES
  Status:          READY
  Records:         3
  Unique field:    id
  Fields:          id, label, users, formids
  Group:           1
  Offline updates: yes
  Version:         1
  Created:         05 Jan 2026 10:00:00 UTC
  Modified:        05 Jan 2026 10:00:00 UTC
```

- **Unique field:** the column that tells rows apart.
- **Records:** how many rows.
- **Version:** goes up each time the dataset changes; devices fetch the new version.

## Download a dataset

```stata
ctoapi dataset get cases, clear
```

## Publish data from Stata

```stata
* 1. make the dataset once
ctoapi dataset create hh_list, type(data) title("Households to visit") uniquefield(hhid)

* 2. upload the data in memory
use "data/sample.dta", clear
keep hhid region village
ctoapi dataset upload hh_list
```

```
Uploaded to hh_list (append): 2 rows added, 0 updated, 2 new columns
Setting hhid as the unique field (the column that tells rows apart) of hh_list
```

`type()` is `data` for a plain table, `cases` for case management, or `enumerators`.

## Update it later

| What you want | Command |
|---|---|
| Add rows | `ctoapi dataset upload hh_list` |
| Add new rows and update rows that exist | `ctoapi dataset upload hh_list, mode(merge) joinfield(hhid)` |
| Replace everything | `ctoapi dataset upload hh_list, mode(replace)` |
| Upload a CSV file, not the data in memory | `ctoapi dataset upload hh_list using "lists/hh.csv"` |

After a merge Stata reports what happened:

```
Uploaded to hh_list (merge): 1 row added, 1 updated, 0 new columns
```

SurveyCTO stores at most 255 characters in a cell. If a value was longer, `ctoapi` tells you how many were cut.

## One record at a time

Handy for case management, for example to mark one household as done.

```stata
ctoapi record add    hh_list, values("hhid=B9" "region=Central")
ctoapi record update hh_list, recordid(B9) values("region=Coast")
ctoapi record get    hh_list, recordid(B9)
ctoapi record search hh_list, clear filters("region eq Coast")
ctoapi record list   hh_list, clear
```

`record upsert` updates the record if it exists and adds it if not.

## Removing things

Commands that delete need `confirm`, so nothing is removed by a slip of the hand.

```stata
ctoapi record  delete hh_list, recordid(B9) confirm
ctoapi dataset purge  hh_list, confirm     // empties the dataset, keeps its columns
ctoapi dataset delete hh_list, confirm     // removes the dataset
```

These cannot be undone.

Next: [Users and server settings](10-users-and-admin.md)

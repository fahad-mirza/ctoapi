# Sensor test files from SurveyCTO's scto package

These folders are copied unchanged from the test files of SurveyCTO's `scto` Stata package
(https://github.com/surveycto/stata-scto, `testfiles/sctostream/`), which is released under the
Apache License 2.0 (`LICENSE-scto.txt`, copyright SurveyCTO / Dobility, Inc.).

Each folder has the sensor stream files of 5 test submissions (`media/`) and the form data
(`test_data_form_WIDE.csv`), which holds SurveyCTO's own figures from the phone: `pct_quiet`,
`pct_still`, `pct_moving`. The ctoapi tests check that `ctoapi sensors` gives the same shares.

- `data_1`: one file per sensor and submission, 1 second per row.
- `data_2`: sound pitch also recorded at 10 seconds per row (variables get `_p1` and `_p10`).
- `data_3`: some submissions are missing some sensor files.
- `data_4`: sound pitch only.

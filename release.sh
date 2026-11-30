#!/bin/sh
# Makes the files of a release from the source, the same way every time.
# Usage (from the kit folder): sh release.sh /path/to/sfi-api.jar
#   1. builds the jars and runs the self-tests (java/build.sh);
#   2. copies the jars to ado/ and realserver/;
#   3. writes the fingerprint lists: ado/ctoapi_sha256.txt (installed with the package; every
#      other file in ado/) and SHA256SUMS.txt (every file in ado/, for people who download the kit).
set -e
export LC_ALL=C
cd "$(dirname "$0")"
sh java/build.sh "${1:?give the path to sfi-api.jar}"
cp java/dist/ctoapi.jar java/dist/ctoapi_mock.jar ado/
cp java/dist/ctoapi_push.jar realserver/
(cd ado && sha256sum $(ls | grep -v '^ctoapi_sha256.txt$' | sort) > ctoapi_sha256.txt)
find ado -type f | sort | xargs sha256sum > SHA256SUMS.txt
echo "JDK used: $(javac -version 2>&1 | tail -1)"
grep ' ctoapi.jar$' ado/ctoapi_sha256.txt

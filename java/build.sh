#!/bin/sh
# Builds ctoapi.jar and ctoapi_mock.jar, and runs the offline self-test.
# Needs a JDK and Stata's sfi-api.jar (from <Stata folder>/utilities/jar).
# Usage: sh build.sh /path/to/sfi-api.jar
#
# The jars are built the same way every time (a reproducible build): the files go in in
# alphabetical order, every file carries one fixed date, and no manifest is written (it would
# name the JDK). So the same source, the same sfi-api.jar and the same JDK version give jars
# with the same SHA-256 fingerprint as the released ones. The release notes name the JDK used.
# This needs a JDK whose jar tool knows --date (JDK 19 or newer, 17.0.3+, 11.0.16+).
set -e
export LC_ALL=C
FIXED_DATE=2026-01-01T00:00:00Z
mkjar() { # mkjar <classes folder> <jar file> <package folder>
  (cd "$1" && find "$3" -type f | sort > ../jarlist.txt && jar --create --no-manifest --date=$FIXED_DATE --file "$2" @../jarlist.txt)
}
SFI="${1:?give the path to sfi-api.jar}"
cd "$(dirname "$0")"
rm -rf build dist && mkdir -p build/main build/mock build/test dist
# release jar: compiled for Java 11 against Stata's own API
javac -encoding UTF-8 --release 11 -cp "$SFI" -d build/main $(find src -name '*.java' | sort)
mkjar build/main ../../dist/ctoapi.jar ctoapi
# test server jar: no Stata dependency
javac -encoding UTF-8 --release 11 -d build/mock $(find mock -name '*.java' | sort)
# the practice server's built-in questionnaires for its household and fieldwork forms (so xlsform(server) works there)
cp ../test/household_form.xlsx ../test/fieldwork_form.xlsx ../test/village_form.xlsx build/mock/ctoapimock/
mkjar build/mock ../../dist/ctoapi_mock.jar ctoapimock
# test-kit sender for real servers (realserver/), not part of the package
mkdir -p build/push && javac -encoding UTF-8 --release 11 -cp "$SFI" -d build/push $(find push/ctoapipush -name '*.java')
cp push/ctoapipush/*.xml build/push/ctoapipush/
mkjar build/push ../../dist/ctoapi_push.jar ctoapipush
# self-test: every command against the test server, with stand-ins for Stata's API (testsfi/)
javac -encoding UTF-8 --release 11 -nowarn -d build/test $(find testsfi src mock test -name '*.java')
cp ../test/household_form.xlsx ../test/fieldwork_form.xlsx ../test/village_form.xlsx build/test/ctoapimock/
# test certificates for the encrypted-connection tests (made fresh each build, never shipped)
T=build/tls && mkdir -p $T
mk() { keytool -genkeypair -alias $1 -keyalg RSA -keysize 2048 -validity 3650 -storetype PKCS12 \
         -keystore $T/$1.p12 -storepass changeit -keypass changeit -dname "$2" -ext "SAN=$3" >/dev/null 2>&1; }
mk good      "CN=localhost"                 "dns:localhost,ip:127.0.0.1"
mk wrong     "CN=wronghost.example"         "dns:wronghost.example"
mk untrusted "CN=localhost"                 "dns:localhost,ip:127.0.0.1"
mk inspect   "CN=localhost, O=Zscaler Inc." "dns:localhost,ip:127.0.0.1"
for c in good wrong inspect; do
  keytool -exportcert -alias $c -keystore $T/$c.p12 -storepass changeit -file $T/$c.cer >/dev/null 2>&1
  keytool -importcert -noprompt -alias $c -file $T/$c.cer -keystore $T/trust.p12 -storetype PKCS12 -storepass changeit >/dev/null 2>&1
done
java -Dtlsdir=$T -Djavax.net.ssl.trustStore=$T/trust.p12 -Djavax.net.ssl.trustStorePassword=changeit \
     -Djavax.net.ssl.trustStoreType=PKCS12 -cp build/test ctoapi.SelfTest
mkdir -p build/pushtest && javac -encoding UTF-8 --release 11 -nowarn -d build/pushtest $(find testsfi -name '*.java') push/ctoapipush/Push.java push/test/ctoapipush/PushTest.java
cp push/ctoapipush/*.xml build/pushtest/ctoapipush/
java -Djava.awt.headless=true -cp build/pushtest ctoapipush.PushTest push/test
# fingerprints, to check that an installed copy is exactly this build
(cd dist && sha256sum ctoapi.jar ctoapi_mock.jar > SHA256SUMS.txt)
echo "Built dist/ctoapi.jar, dist/ctoapi_mock.jar and dist/ctoapi_push.jar (fingerprints in dist/SHA256SUMS.txt)"

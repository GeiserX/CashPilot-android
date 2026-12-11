#!/usr/bin/env bash
# Each kind of catalog drift failure gets its own standing issue title.
set -euo pipefail

classify="$(dirname "$0")/catalog-drift-classes.sh"
log=$(mktemp)
trap 'rm -f "$log"' EXIT
failures=0

case_log() {
  local label=$1 expected=$2 contents=$3 actual
  printf '%s\n' "$contents" > "$log"
  actual=$("$classify" "$log" | cut -f1 | paste -sd, -)
  if [[ "$actual" != "$expected" ]]; then
    echo "FAIL $label (got '$actual', expected '$expected')" >&2
    failures=$((failures + 1))
  else
    echo "ok $label"
  fi
}

case_log "a changed referral link" link \
'KnownAppsTest > every referral url matches the web catalog() FAILED
    org.opentest4j.AssertionFailedError: Referral links differ from the web catalog. Update MonitoredApp.kt:
grass: the phone opens https://app.grass.io/register?referralCode=old, the catalog says https://app.grass.io/register?referralCode=new ==> expected: <true> but was: <false>'

case_log "apps the catalogue lists and the app does not watch" coverage \
'KnownAppsTest > the app watches every live Android earner in the catalog() FAILED
    org.opentest4j.AssertionFailedError: The sideload build should watch exactly the live Android earners in the catalog. Missing: [antgain, trees-app]. Not live on Android in the catalog: []. ==> expected: <[antgain]> but was: <[]>
> Task :app:testSideloadDebugUnitTest FAILED'

case_log "the catalogue listing could not be read" fetch \
'KnownAppsTest > the app watches every live Android earner in the catalog() FAILED
    org.opentest4j.AssertionFailedError: Could not list the catalog at https://api.github.com/repos/GeiserX/CashPilot/git/trees/main?recursive=1. A fetch failure, not drift. A 403 is GitHub'"'"'s anonymous rate limit: set GITHUB_TOKEN. ==> expected: <200> but was: <403>'

case_log "a truncated catalogue listing" fetch \
'    org.opentest4j.AssertionFailedError: GitHub cut the catalog tree listing short, so some services/ files are missing from it. A fetch limit, not drift. ==> expected: <false> but was: <true>'

case_log "a changed catalogue layout" fetch \
'    org.opentest4j.AssertionFailedError: Only 3 live Android entries found; the catalog layout changed, fix this test. ==> expected: <true> but was: <false>'

case_log "a build error names no test" fetch \
'e: file:///src/app/src/main/java/com/cashpilot/android/model/MonitoredApp.kt:12:5 Unresolved reference
FAILURE: Build failed with an exception.'

case_log "a link and coverage failure in one run" link,coverage \
'    org.opentest4j.AssertionFailedError: Referral links differ from the web catalog. Update MonitoredApp.kt:
    org.opentest4j.AssertionFailedError: The play build should watch exactly the live Android earners in the catalog. Missing: [trees-app].'

all=$("$classify" --all | cut -f1 | paste -sd, -)
if [[ "$all" == "link,coverage,fetch" ]] && [[ $("$classify" --all | cut -f2 | sort -u | wc -l) -eq 3 ]]; then
  echo "ok --all lists three kinds with three titles"
else
  echo "FAIL --all gave '$all'" >&2
  failures=$((failures + 1))
fi

# The drift job raises the could-not-read issue by itself when the checkout
# failed and this classifier is missing. That title must stay the same.
workflow="$(dirname "$0")/../.github/workflows/catalog-drift.yml"
fetch_title=$("$classify" --all | awk -F'\t' '$1 == "fetch" {print $2}')
if grep -qF "'$fetch_title'" "$workflow"; then
  echo "ok the workflow's fallback uses the fetch title"
else
  echo "FAIL the workflow's fallback title differs from: $fetch_title" >&2
  failures=$((failures + 1))
fi

# The markers above are KnownAppsTest's own failure messages. If one is
# reworded there, the classifier would quietly file it under "fetch".
known_apps_test="$(dirname "$0")/../app/src/test/java/com/cashpilot/android/KnownAppsTest.kt"
for marker in 'Referral links differ from the web catalog' \
  'should watch exactly the live Android earners in the catalog' \
  'Could not read' 'Could not list' 'cut the catalog tree listing short' 'catalog layout changed'; do
  if grep -qF "$marker" "$known_apps_test" && grep -qF "$marker" "$classify"; then
    echo "ok marker: $marker"
  else
    echo "FAIL marker missing from KnownAppsTest.kt or the classifier: $marker" >&2
    failures=$((failures + 1))
  fi
done

[[ "$failures" == 0 ]]

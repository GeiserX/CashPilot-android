#!/usr/bin/env bash
# Prove that check-no-committed-credentials.sh goes red on a credential in a
# build or properties file, and stays green on the shapes this repo really uses.
#
# Each case runs the check in a fresh throwaway git repository that holds only
# the fixture files, so a case cannot pass because of something in this repo.
set -uo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
repo="$(cd "$here/.." && pwd)"
check="$here/check-no-committed-credentials.sh"

# Built at run time, so this file never contains a literal credential itself.
v="Fixture""Value42"

failures=0
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

# run_case NAME EXPECTED_EXIT [FILE...]: each FILE is copied from this repo,
# then every "path<TAB>line" on stdin is appended to path.
run_case() {
  local name=$1 want=$2 dir="$work/$1" f
  shift 2
  mkdir -p "$dir/scripts"
  cp "$check" "$dir/scripts/"
  for f in "$@"; do
    mkdir -p "$dir/$(dirname "$f")"
    cp "$repo/$f" "$dir/$f"
  done
  while IFS=$'\t' read -r path content; do
    mkdir -p "$dir/$(dirname "$path")"
    printf '%s\n' "$content" >> "$dir/$path"
  done
  git -C "$dir" init -q
  git -C "$dir" add -A
  local out got
  out=$("$dir/scripts/check-no-committed-credentials.sh" 2>&1)
  got=$?
  if [ "$got" -ne "$want" ]; then
    echo "FAIL $name: exit $got, wanted $want" >&2
    printf '%s\n' "$out" >&2
    failures=$((failures + 1))
    return
  fi
  if [ "$want" -ne 0 ] && printf '%s' "$out" | grep -qF "$v"; then
    echo "FAIL $name: the value was printed into the log" >&2
    failures=$((failures + 1))
    return
  fi
  echo "ok   $name"
}

# Red: a literal value in each place a signing password could be written down.
printf 'app/build.gradle.kts\t        storePassword = "%s"\n' "$v" | run_case kts-store-password 1
printf 'app/build.gradle.kts\t        keyPassword = "%s"\n' "$v" | run_case kts-key-password 1
printf 'app/build.gradle.kts\t        storePassword.set("%s")\n' "$v" | run_case kts-set-call 1
printf "app/build.gradle\t    storePassword '%s'\n" "$v" | run_case groovy-store-password 1
printf 'app/build.gradle\t    keyPassword("%s")\n' "$v" | run_case groovy-call 1
printf 'gradle.properties\tCASHPILOT_KEYSTORE_PASSWORD=%s\n' "$v" | run_case props-env-name 1
printf 'gradle.properties\tandroid.injected.signing.store.password=%s\n' "$v" | run_case props-injected 1
printf 'keystore.properties\tstorePassword: %s\n' "$v" | run_case props-colon 1
printf 'gradle.properties\tRELEASE_API_KEY=%s\n' "$v" | run_case props-api-key 1

# Green: what this repository actually commits today.
run_case this-repo 0 app/build.gradle.kts build.gradle.kts settings.gradle.kts \
  gradle.properties gradle/wrapper/gradle-wrapper.properties < /dev/null

# Green: values that are not literals.
{
  printf 'app/build.gradle.kts\t        storePassword = keystorePass\n'
  printf 'app/build.gradle.kts\t        keyPassword = System.getenv("CASHPILOT_KEY_PASSWORD")\n'
  printf 'app/build.gradle.kts\t        storePassword = "${System.getenv("CASHPILOT_KEYSTORE_PASSWORD")}"\n'
  printf 'app/build.gradle.kts\t        keyPassword = ""\n'
  printf 'app/build.gradle.kts\t    val p = findProperty("CASHPILOT_KEYSTORE_PASSWORD") as String?\n'
  printf 'gradle.properties\t# CASHPILOT_KEYSTORE_PASSWORD=set this in ~/.gradle/gradle.properties\n'
  printf 'gradle.properties\tCASHPILOT_KEY_PASSWORD=\n'
  printf 'gradle.properties\tsystemProp.https.proxyPassword=\n'
} | run_case not-literals 0

if [ "$failures" -ne 0 ]; then
  echo "$failures case(s) failed" >&2
  exit 1
fi
echo "all credential-check cases pass"

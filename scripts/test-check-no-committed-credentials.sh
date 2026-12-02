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
fail() { failures=$((failures + 1)); }
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

# run_case NAME EXPECTED_EXIT [FILE...]: each FILE is copied from this repo,
# then every "path<TAB>line" on stdin is appended to path. It returns 1 when
# the case fails; callers count that with "|| fail", because a case fed by a
# pipe runs in a subshell and could not update a counter itself.
run_case() {
  local name=$1 want=$2 dir="$work/$1" f
  shift 2
  mkdir -p "$dir/scripts"
  cp "$check" "$dir/scripts/"
  for f in "$@"; do
    mkdir -p "$dir/$(dirname -- "$f")"
    cp "$repo/$f" "$dir/$f"
  done
  while IFS=$'\t' read -r path content; do
    mkdir -p "$dir/$(dirname -- "$path")"
    printf '%s\n' "$content" >> "$dir/$path"
  done
  git -C "$dir" init -q
  git -C "$dir" add -A
  # A case may damage the fixture repo after staging, to test the error path.
  if [ -n "${BREAK:-}" ]; then (cd "$dir" && eval "$BREAK"); fi
  local out got
  out=$("$dir/scripts/check-no-committed-credentials.sh" 2>&1)
  got=$?
  if [ "$got" -ne "$want" ]; then
    echo "FAIL $name: exit $got, wanted $want" >&2
    printf '%s\n' "$out" >&2
    return 1
  fi
  if [ "$want" -ne 0 ] && printf '%s' "$out" | grep -qF "$v"; then
    echo "FAIL $name: the value was printed into the log" >&2
    return 1
  fi
  echo "ok   $name"
}

# Red: a literal value in each place a signing password could be written down.
printf 'app/build.gradle.kts\t        storePassword = "%s"\n' "$v" | run_case kts-store-password 1 || fail
printf 'app/build.gradle.kts\t        keyPassword = "%s"\n' "$v" | run_case kts-key-password 1 || fail
printf 'app/build.gradle.kts\t        storePassword.set("%s")\n' "$v" | run_case kts-set-call 1 || fail
printf "app/build.gradle\t    storePassword '%s'\n" "$v" | run_case groovy-store-password 1 || fail
printf 'app/build.gradle\t    keyPassword("%s")\n' "$v" | run_case groovy-call 1 || fail
printf 'gradle.properties\tCASHPILOT_KEYSTORE_PASSWORD=%s\n' "$v" | run_case props-env-name 1 || fail
printf 'gradle.properties\tandroid.injected.signing.store.password=%s\n' "$v" | run_case props-injected 1 || fail
printf 'keystore.properties\tstorePassword: %s\n' "$v" | run_case props-colon 1 || fail
printf 'gradle.properties\tRELEASE_API_KEY=%s\n' "$v" | run_case props-api-key 1 || fail
printf 'app/build.gradle.kts\t        storePassword = """%s"""\n' "$v" | run_case kts-triple-quoted 1 || fail
printf 'app/build.gradle.kts\textra["RELEASE_API_KEY"] = "%s"\n' "$v" | run_case kts-extra-map 1 || fail
printf "app/build.gradle\t    storePassword '\$%s'\n" "$v" | run_case groovy-single-quoted-dollar 1 || fail
printf 'app/build.gradle\t    storePassword = /%s/\n' "$v" | run_case groovy-slashy 1 || fail
printf 'app/build.gradle\text.credentials = [password: "%s"]\n' "$v" | run_case groovy-map 1 || fail
printf 'gradle.properties\tandroid.injected.signing.store.password %s\n' "$v" | run_case props-space-separator 1 || fail
printf 'gradle.properties\tkeystorePass=%s\n' "$v" | run_case props-storepass 1 || fail
printf '%s\tstorePassword=%s\n' '-secrets.properties' "$v" | run_case props-dash-filename 1 || fail
printf 'custom:signing.properties\tstorePassword=%s\n' "$v" | run_case props-colon-filename 1 || fail
# Latin-1 bytes in the value, which a UTF-8 grep would skip as undecodable.
printf 'gradle.properties\tandroid.injected.signing.store.password=%s\351\n' "$v" | run_case props-latin1 1 || fail

# Exit 2: the scan cannot read what it was asked to read.
printf 'gradle.properties\tstorePassword=%s\n' "$v" | BREAK='rm gradle.properties' run_case deleted-file 2 || fail
printf 'gradle.properties\tstorePassword=%s\n' "$v" | BREAK='printf garbage > .git/index' run_case corrupt-index 2 || fail

# Green: what this repository actually commits today.
run_case this-repo 0 app/build.gradle.kts build.gradle.kts settings.gradle.kts \
  gradle.properties gradle/wrapper/gradle-wrapper.properties < /dev/null || fail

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
  printf 'app/build.gradle.kts\t// storePassword = "set this locally"\n'
  printf 'app/build.gradle.kts\t    val tokenEndpoint = "https://auth.example.com/oauth/token"\n'
  printf 'app/build.gradle.kts\t    val releaseToken = "Bearer ${providers.environmentVariable("RELEASE_TOKEN").get()}"\n'
  printf 'app/build.gradle.kts\t    keyPassword("")\n'
  printf 'gradle.properties\t! storePassword=only an example\n'
} | run_case not-literals 0 || fail

if [ "$failures" -ne 0 ]; then
  echo "$failures case(s) failed" >&2
  exit 1
fi
echo "all credential-check cases pass"

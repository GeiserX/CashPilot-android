#!/usr/bin/env bash
set -euo pipefail

check="$(dirname "$0")/check-release-version.sh"
props=$(mktemp)
trap 'rm -f "$props"' EXIT
failures=0

case_version() {
  local label=$1 expected=$2 tag=$3 contents=$4 actual=0 output
  printf '%s' "$contents" > "$props"
  output=$("$check" "$tag" "$props" 2>&1) || actual=$?
  if [[ "$actual" != "$expected" ]]; then
    echo "FAIL $label (exit $actual, expected $expected)" >&2
    echo "$output" >&2
    failures=$((failures + 1))
  else
    echo "ok $label"
  fi
}

case_version "normal version" 0 v1.99.99 $'VERSION_NAME=1.99.99\nVERSION_CODE=19999\n'
case_version "CRLF lines" 0 v1.1.0 $'VERSION_NAME=1.1.0\r\nVERSION_CODE=10100\r\n'
case_version "mismatched version code" 1 v1.1.0 $'VERSION_NAME=1.1.0\nVERSION_CODE=10101\n'
case_version "embedded carriage return" 1 v1.1.0 $'VERSION_NAME=1.1.0\nVERSION_CODE=1\r0100\n'
case_version "carriage return hides a duplicate" 1 v1.1.0 $'VERSION_NAME=1.1.0\nVERSION_CODE=10100\nfoo=bar\rVERSION_CODE=9\n'
case_version "minor reaches 100" 1 v0.100.0 $'VERSION_NAME=0.100.0\nVERSION_CODE=10000\n'
case_version "patch reaches 100" 1 v0.1.100 $'VERSION_NAME=0.1.100\nVERSION_CODE=200\n'

[[ "$failures" == 0 ]]

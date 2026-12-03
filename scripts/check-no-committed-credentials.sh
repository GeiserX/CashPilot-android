#!/usr/bin/env bash
# Fail if a tracked file states a credential literally.
#
# WHY THIS EXISTS, when GitGuardian is already installed
# ------------------------------------------------------
# The release keystore password sat in a tracked CLAUDE.md, in a PUBLIC
# repository, from 2026-05-25 until 2026-08-06. GitGuardian was running on this
# repo for that entire period and reported a passing check on every PR.
#
# It is not a GitGuardian failure. Secret scanners are built for high-entropy
# tokens and recognisable formats -- an AWS key, a JWT, a PEM block. What was
# committed here was a short memorable phrase in a sentence, after the word
# "password:". To an entropy-based detector that is a sentence.
#
# So this check does the opposite job, crudely and on purpose: it looks for the
# SHAPE A HUMAN WRITES when documenting a credential, and does not care whether
# the value looks random. Between them the two cover both halves.
#
# It reads TRACKED files only -- an untracked scratch file is not a disclosure.
set -uo pipefail
cd "$(dirname "$0")/.." || exit 2
# Byte semantics: in a UTF-8 locale grep skips a line it cannot decode, so a
# Latin-1 value would pass unseen.
export LC_ALL=C

# "password: value" where value is a LITERAL, not a variable.
#
# The distinction is what stops this drowning in false positives: `apiKey =
# localKey` is code passing a value around, while `password: hunter2-abc` is
# somebody writing one down. So the value must either be QUOTED/BACKTICKED --
# how a literal is written in prose and in code -- or contain a character that
# a bare identifier cannot (a hyphen, an @, a dot), which is what most real
# passwords look like and what `localKey` is not.
PATTERN_QUOTED='(password|passwd|passphrase|secret|api[_-]?key|auth[_-]?token)[[:space:]]*(is|:|=)[[:space:]]*[`"'"'"'][A-Za-z0-9_@.+-]{8,}[`"'"'"']'
PATTERN_BARE='(password|passwd|passphrase|secret|api[_-]?key|auth[_-]?token)[[:space:]]*(is|:|=)[[:space:]]*[A-Za-z0-9_]*[-@.][A-Za-z0-9_@.+-]{6,}'

# Deliberately generous: the cost of a false positive is one line of allowlist,
# the cost of a false negative is a public credential.
ALLOW='example|placeholder|your-|<[a-z]|\$\{|\$\(|env|environment|variable|getenv|System\.|findProperty|stringPreferencesKey|BuildConfig|NOT recorded|_KEY|_PASSWORD|_TOKEN|_SECRET|storePassword|keyPassword|keystorePass|keyPass|secret: (true|false)|the (password|secret|token|key)|a (password|secret|token|key)|app signing key|upload key|Play App Signing'

# Exit codes: 0 clean, 1 a credential found, 2 the scan itself failed. A scan
# that cannot read what it was asked to read must never report clean.
#
# `git grep` reads exactly the tracked files, takes any file name safely
# (even "-"), and exits 0 on a match, 1 on none and above 1 on an error. It
# silently skips a tracked file that is missing from the working tree or has
# become a directory, so those cases are refused first.
if ! tracked=$(git ls-files) || [ -z "$tracked" ]; then
  echo "git lists no tracked files here, so there is nothing to vouch for" >&2
  exit 2
fi
if ! missing=$(git diff --name-only --diff-filter=DT) || [ -n "$missing" ]; then
  echo "tracked files are missing or replaced in the working tree, so the scan would skip them:" >&2
  printf '%s\n' "$missing" >&2
  exit 2
fi
scan_failed=0

out_file=$(mktemp) || exit 2
trap 'rm -f "$out_file"' EXIT

# scan_tracked OUT_VAR ALLOW SKIP PATTERN... -- PATHSPEC...
# Stores "file:line" for each line of a tracked file matching PATHSPEC that
# matches any PATTERN. A hit is dropped when "file:line:text" matches ALLOW, or
# the text alone matches SKIP (both EREs, case-blind; empty for none). Only the
# location is kept: CI logs of a public repository are public, and a second
# copy of the value helps nobody.
scan_tracked() {
  local out_var=$1 allow=$2 skip=$3 rc path n text found=""
  shift 3
  local args=()
  while [ "$1" != "--" ]; do args+=(-e "$1"); shift; done
  shift
  git grep -z -n -I -i -E "${args[@]}" -- "$@" > "$out_file"
  rc=$?
  if [ "$rc" -gt 1 ]; then
    echo "git grep failed (exit $rc), so the scan is incomplete" >&2
    scan_failed=1
  fi
  shopt -s nocasematch
  # -z output is "path NUL line NUL text NEWLINE".
  while IFS= read -r -d '' path && IFS= read -r -d '' n && IFS= read -r text; do
    if [ -n "$allow" ] && [[ "$path:$n:$text" =~ $allow ]]; then continue; fi
    if [ -n "$skip" ] && [[ "$text" =~ $skip ]]; then continue; fi
    found="$found$path:$n"$'\n'
  done < "$out_file"
  shopt -u nocasematch
  printf -v "$out_var" '%s' "$found"
}

# Test sources are excluded. Fixtures are SUPPOSED to contain credential-shaped
# strings ("test-api-key", "step2-key"), and scanning them produces permanent
# noise that gets the whole check disabled.
#
# The tradeoff, stated rather than hidden: a real secret pasted into a test file
# would not be caught here. That is a narrower risk than documentation -- a test
# fixture is written to be fake, a doc line is written to be true -- but it is a
# real gap, and GitGuardian remains the backstop for the high-entropy case.
scan_tracked hits "$ALLOW" "" "$PATTERN_QUOTED" "$PATTERN_BARE" -- \
  . ':(exclude,glob)**/src/test/**' ':(exclude,glob)**/src/androidTest/**'

# Build and properties files get a second pass, WITHOUT the allowlist above.
#
# ALLOW exempts storePassword, keyPassword and *_PASSWORD, because in code and
# prose those names usually carry a variable. In a build or properties file
# they are exactly where a signing password gets written down, so the first
# pass can never see one there. GitGuardian cannot either: .gitguardian.yml
# skips app/build.gradle.kts. So here a key whose name ENDS in password, secret,
# token or API key may only take a value that is not a literal: a variable, an
# environment or property lookup, a string with a template in it, or nothing.
KEY='[A-Za-z0-9_.-]*(password|passwd|pwd|passphrase|storepass|keypass|secret|token|api[_-]?key)'
# Properties: "key=value", "key: value" or "key value", with any value. A
# properties file has no variables, so every value there is a literal. An
# empty value is no credential.
PROP_LITERAL="^[[:space:]]*${KEY}[[:space:]]*([=:][[:space:]]*[^[:space:]]|[[:space:]][^=:[:space:]])"
# Kotlin and Groovy: key = "x", key: String = "x", key: "x", key("x"),
# key.set("x"), key 'x', extra["key"] = "x". A /* comment */ may follow. The value must be one whole literal that ends the
# expression: a triple-quoted, double-quoted or slashy string with no $ in it
# (a $ makes it a template), or any single-quoted string (Groovy never
# interpolates those). A literal followed by + is part of a computed value,
# and an empty string is no credential.
GRADLE_KEYSEP='(["'"'"']\])?[[:space:]]*(:[[:space:]]*[A-Za-z_][A-Za-z0-9_.<>?]*[[:space:]]*)?(=|:|\(|\.set\(|[[:space:]])[[:space:]]*'
GRADLE_VALUE='("""([^"$\\]|\\.)+"""|"([^"$\\]|\\.)+"|'"'"'([^'"'"'\\]|\\.)+'"'"'|/[^/*$][^/$]*/)'
GRADLE_END='[[:space:]]*(/\*([^*]|\*+[^*/])*\*+/[[:space:]]*)*([])},;]|//|$)'
GRADLE_LITERAL="${KEY}${GRADLE_KEYSEP}${GRADLE_VALUE}${GRADLE_END}"
# A commented-out line is an example, not a setting: one that starts with //,
# #, ! or * (inside a block comment), or opens a /* comment it does not close.
# A line that closes its comment and goes on is code. The first pass still
# reads comments with its own rules.
COMMENT='^[[:space:]]*(//|#|!|\*|/\*([^*]|\*+[^*/])*\**$)'
scan_tracked prop_hits "" "$COMMENT" "$PROP_LITERAL" -- '*.properties'
scan_tracked gradle_hits "" "$COMMENT" "$GRADLE_LITERAL" -- '*.gradle' '*.gradle.kts'
build_hits="$prop_hits$gradle_hits"

if [ "$scan_failed" -ne 0 ]; then
  echo "The credential scan did not finish, so it cannot say the files are clean." >&2
  exit 2
fi

if [ -n "$build_hits" ]; then
  echo "A build or properties file sets a credential to a literal value:" >&2
  printf '%s' "$build_hits" >&2
  echo >&2
  echo "Signing passwords come from the environment or -P flags only" >&2
  echo "(CASHPILOT_KEYSTORE_PASSWORD, CASHPILOT_KEY_PASSWORD; see app/build.gradle.kts)." >&2
  echo "This repository is PUBLIC. If the value is real, change it and remember" >&2
  echo "that removing it from HEAD does not clear the history." >&2
  exit 1
fi

if [ -n "$hits" ]; then
  echo "A tracked file appears to state a credential literally:" >&2
  printf '%s' "$hits" >&2
  echo >&2
  echo "This repository is PUBLIC. If it is a real credential: remove it, rotate it," >&2
  echo "and remember that redacting HEAD does not clear the history." >&2
  echo "If it is a false positive, add a term to ALLOW in $0." >&2
  exit 1
fi
echo "no literal credentials in tracked files or build settings"

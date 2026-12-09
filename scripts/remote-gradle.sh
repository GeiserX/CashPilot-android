#!/usr/bin/env bash
# Run a Gradle task for this module on the build host, not on this Mac.
#
# WHY THIS EXISTS
# ---------------
# There is no working JVM on either Mac here. The dev machine has no Java at
# all, and Temurin 17 on the other Mac crashes at startup:
#
#   SIGBUS (0xa) ... CodeHeap::allocate
#
# on `java -version`, in interpreted mode, and with a reduced code cache — so it
# is the JVM itself, not Gradle or the Android SDK. That left CI as the only way
# to compile, which is a slow loop for anything larger than a one-line change.
#
# A Linux container on the build host works fine, so this rsyncs the module
# there and runs Gradle inside `eclipse-temurin:17-jdk` — the same major version
# CI uses (see .github/workflows/ci.yml). The SDK and the Gradle cache are
# persistent volumes, so only the first run pays the download.
#
# This pre-check runs the Gradle tasks you pass it. Check GitHub Actions for CI status.
#
#   scripts/remote-gradle.sh test
#   scripts/remote-gradle.sh assembleSideloadDebug
#   scripts/remote-gradle.sh 'test lint'
#
# CONFIGURATION (required, there are no defaults)
# -----------------------------------------------
# Where the build runs is yours to choose and is never written in this public
# repository. Set both variables in the environment, or put them in
# scripts/remote-gradle.env, which is git-ignored and read if present:
#
#   CASHPILOT_BUILD_HOST=user@build-host   # ssh target with Docker and rsync
#   CASHPILOT_BUILD_ROOT=/path/on/host     # holds sdk/, src/, gradle/ and m2/
#
# The environment wins over the file.
set -euo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

ENV_HOST="${CASHPILOT_BUILD_HOST:-}"
ENV_ROOT="${CASHPILOT_BUILD_ROOT:-}"
if [ -f "$HERE/scripts/remote-gradle.env" ]; then
  # shellcheck source=/dev/null
  . "$HERE/scripts/remote-gradle.env"
fi
HOST="${ENV_HOST:-${CASHPILOT_BUILD_HOST:-}}"
REMOTE_ROOT="${ENV_ROOT:-${CASHPILOT_BUILD_ROOT:-}}"
if [ -z "$HOST" ] || [ -z "$REMOTE_ROOT" ]; then
  echo "Usage: CASHPILOT_BUILD_HOST=user@build-host CASHPILOT_BUILD_ROOT=/path/on/host scripts/remote-gradle.sh [task ...]" >&2
  echo "Set both variables in the environment or in scripts/remote-gradle.env." >&2
  exit 2
fi
TASK="${*:-test}"

# --delete keeps the remote tree honest: a file deleted locally must not linger
# there and keep compiling. .beads is excluded because these repositories are
# public and one bead holds real wallet addresses; it has no business leaving
# this machine even to a private host.
echo "==> syncing $HERE -> $HOST:$REMOTE_ROOT/src"
rsync -a --delete \
  --exclude '.git' --exclude '.beads' --exclude 'build/' --exclude '.gradle' \
  --exclude '/scripts/remote-gradle.env' \
  "$HERE/" "$HOST:$REMOTE_ROOT/src/"

# m2/ keeps Robolectric's android-all jar (about 150 MB) between runs. The
# container is thrown away each time, so without it every test run downloads
# the jar again, and Maven Central answers repeat downloads with HTTP 429.
#
# Robolectric downloads into java.io.tmpdir, checks the SHA-512, then moves the
# jar into m2/. With the container's /tmp that move crosses filesystems and
# becomes a copy, so a container stopped mid-copy leaves a truncated jar that
# every later run trusts. With tmpdir inside m2/ the move is a rename: the jar
# is either complete or absent.
#
# The tmpdir is emptied at the start of each run. It now outlives the container,
# so Robolectric's per-test directories, which it often fails to delete, would
# otherwise pile up in the cache (2.1 GB after one day of screen tests).
# CATALOG_DRIFT=1 turns on KnownAppsTest's web catalog check. The container
# starts with a clean environment, so without passing it on the check is
# skipped and the run still reports BUILD SUCCESSFUL. STORE_SCREENSHOTS=1
# makes StoreScreenshots write the store images, the same way.
echo "==> gradle $TASK"
ssh "$HOST" "docker run --rm \
  -e CATALOG_DRIFT=${CATALOG_DRIFT:-} \
  -e STORE_SCREENSHOTS=${STORE_SCREENSHOTS:-} \
  -v $REMOTE_ROOT/sdk:/sdk \
  -v $REMOTE_ROOT/src:/src \
  -v $REMOTE_ROOT/gradle:/root/.gradle \
  -v $REMOTE_ROOT/m2:/root/.m2 \
  -w /src -e ANDROID_HOME=/sdk -e ANDROID_SDK_ROOT=/sdk \
  -e JAVA_TOOL_OPTIONS=-Djava.io.tmpdir=/root/.m2/tmp \
  eclipse-temurin:17-jdk bash -lc 'rm -rf /root/.m2/tmp && mkdir -p /root/.m2/tmp && ./gradlew --no-daemon $TASK'"

# Bring back the SOURCE-TREE artefacts the build writes, which are the only
# outputs that belong under version control: the Roborazzi goldens
# (`recordRoborazziSideloadDebug` writes them) and the diff images a failed
# `verifyRoborazziSideloadDebug` leaves behind. Without this the record task appears to
# do nothing -- the images exist, on a machine you are not looking at.
# The store screenshots come back only with STORE_SCREENSHOTS=1, the one run
# that writes them; any other run would only copy the same files back.
#
# Everything under build/ is deliberately NOT synced back: it is large,
# regenerable, and not the point.
FETCH_DIRS="app/src/test/screenshots app/build/outputs/roborazzi"
if [ "${STORE_SCREENSHOTS:-}" = "1" ]; then
  FETCH_DIRS="$FETCH_DIRS fastlane/metadata/android/en-US/images/phoneScreenshots"
fi
for dir in $FETCH_DIRS; do
  if ssh "$HOST" "test -d '$REMOTE_ROOT/src/$dir'"; then
    echo "==> fetching $dir"
    mkdir -p "$HERE/$dir"
    rsync -a "$HOST:$REMOTE_ROOT/src/$dir/" "$HERE/$dir/"
  fi
done

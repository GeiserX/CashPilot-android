#!/usr/bin/env bash
# Sort a failed catalog drift run into the kinds of failure it holds.
#
#   scripts/catalog-drift-classes.sh drift.log
#   scripts/catalog-drift-classes.sh --all     # every kind, for closing issues
#
# Prints one line per kind found, as "<kind><TAB><issue title>". The drift job
# (.github/workflows/catalog-drift.yml) keeps one standing issue per title, so
# a run that fails the same way again comments on the same issue.
#
# The kinds, matched on the messages KnownAppsTest fails with:
#   link      a referral link differs from the web catalogue
#   coverage  the app does not watch exactly the live Android earners
#   fetch     the catalogue could not be read or parsed, or the check failed in
#             a way that names neither of the two above (a build error, say)
#
# Call it only for a failed run: a log with no known message is "fetch",
# because a failure we cannot read says nothing about the catalogue.
set -euo pipefail

log="${1:?usage: catalog-drift-classes.sh <gradle log>}"

LINK_TITLE='Catalog drift: a referral link no longer matches the CashPilotClub web catalog'
COVERAGE_TITLE='Catalog drift: the app does not watch every live Android earner in the catalog'
FETCH_TITLE='Catalog drift: the check could not read the CashPilotClub web catalog'

if [ "$log" = "--all" ]; then
  printf 'link\t%s\ncoverage\t%s\nfetch\t%s\n' "$LINK_TITLE" "$COVERAGE_TITLE" "$FETCH_TITLE"
  exit 0
fi

found=0
if grep -q 'Referral links differ from the web catalog' "$log"; then
  printf 'link\t%s\n' "$LINK_TITLE"
  found=1
fi
if grep -q 'should watch exactly the live Android earners in the catalog' "$log"; then
  printf 'coverage\t%s\n' "$COVERAGE_TITLE"
  found=1
fi
if grep -q -F -e 'Could not read' -e 'Could not list' -e 'cut the catalog tree listing short' \
  -e 'catalog layout changed' "$log" || [ "$found" = 0 ]; then
  printf 'fetch\t%s\n' "$FETCH_TITLE"
fi

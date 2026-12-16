#!/usr/bin/env bash
# Prints the next release version (X.Y.Z) computed from the conventional commits made since the latest
# vX.Y.Z tag, or prints nothing when no commit warrants a release.
#
#   feat:                       -> minor
#   fix: / perf:                -> patch
#   type!: or BREAKING CHANGE:  -> major (minor while the version is still 0.x)
#   anything else (ci, chore, docs, test, refactor, build, style) -> no release
set -euo pipefail

last_tag=$(git describe --tags --abbrev=0 --match 'v[0-9]*' 2>/dev/null || true)
if [ -n "$last_tag" ]; then
  range="${last_tag}..HEAD"
  current="${last_tag#v}"
else
  range="HEAD"
  current="0.0.0"
fi

bump=none
while IFS= read -r -d $'\x1e' commit; do
  # `git log` separates records with a newline, so every record but the first starts with a blank line.
  commit="${commit#"${commit%%[![:space:]]*}"}"
  subject=$(printf '%s' "$commit" | head -n1)
  if printf '%s' "$subject" | grep -qE '^[a-z]+(\([^)]*\))?!:' ||
    printf '%s' "$commit" | grep -qE '^BREAKING[ -]CHANGE:'; then
    bump=major
  elif printf '%s' "$subject" | grep -qE '^feat(\([^)]*\))?:'; then
    if [ "$bump" != major ]; then bump=minor; fi
  elif printf '%s' "$subject" | grep -qE '^(fix|perf)(\([^)]*\))?:'; then
    if [ "$bump" = none ]; then bump=patch; fi
  fi
done < <(git log "$range" --format='%B%x1e')

IFS=. read -r major minor patch <<<"$current"
if [ "$major" = 0 ] && [ "$bump" = major ]; then bump=minor; fi

case "$bump" in
  major) echo "$((major + 1)).0.0" ;;
  minor) echo "${major}.$((minor + 1)).0" ;;
  patch) echo "${major}.${minor}.$((patch + 1))" ;;
  none) ;;
esac

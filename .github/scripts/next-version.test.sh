#!/usr/bin/env bash
# Tests next-version.sh against throwaway git repositories. Usage: .github/scripts/next-version.test.sh
set -euo pipefail

script="$(cd "$(dirname "$0")" && pwd)/next-version.sh"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
failures=0

# check NAME EXPECTED COMMIT... ; a "TAG:vX.Y.Z" entry tags the history at that point.
check() {
  local name=$1 expected=$2
  shift 2
  local dir="$tmp/$name" i=0 m got
  mkdir -p "$dir"
  git -C "$dir" init -q -b main
  git -C "$dir" config user.email test@example.com
  git -C "$dir" config user.name test
  git -C "$dir" config commit.gpgsign false
  for m in "$@"; do
    if [[ $m == TAG:* ]]; then
      git -C "$dir" tag "${m#TAG:}"
    else
      i=$((i + 1))
      echo "$i" >"$dir/f"
      git -C "$dir" add f
      git -C "$dir" commit -q -m "$m"
    fi
  done
  got=$(cd "$dir" && "$script")
  if [ "$got" = "$expected" ]; then
    echo "ok   $name"
  else
    echo "FAIL $name: expected '$expected', got '$got'"
    failures=$((failures + 1))
  fi
}

check first-feat "0.1.0" "feat: first release"
check first-fix-only "0.0.1" "fix: typo"
check only-chore "" "ci: tweak" "docs: readme" "chore: deps"
check feat-after-tag "0.2.0" "feat: a" "TAG:v0.1.0" "feat: b" "fix: c"
check fix-after-tag "0.1.1" "feat: a" "TAG:v0.1.0" "fix: c" "ci: x"
check fix-buried-deep "0.1.1" "feat: a" "TAG:v0.1.0" "fix: c" "ci: x" "docs: y" "chore: z"
check nothing-after-tag "" "feat: a" "TAG:v0.1.0" "chore: x"
check breaking-pre-1 "0.2.0" "feat: a" "TAG:v0.1.0" "feat!: drop format"
check breaking-footer "2.0.0" "feat: a" "TAG:v1.4.2" "refactor: x

BREAKING CHANGE: api removed"
check breaking-old "2.0.0" "feat: a" "TAG:v1.4.2" "fix!: x" "docs: y"
check scope-and-merge "1.5.0" "feat: a" "TAG:v1.4.2" "feat(ui): b" "Merge pull request #3 from x/develop"
check feat-beats-fix "1.5.0" "feat: a" "TAG:v1.4.2" "fix: c" "feat: d" "fix: e"
check non-conventional-ignored "" "feat: a" "TAG:v1.0.0" "Update stuff" "WIP"

# A real merge commit: commits made on a side branch must be taken into account.
d="$tmp/real-merge"
mkdir -p "$d"
git -C "$d" init -q -b main
git -C "$d" config user.email test@example.com
git -C "$d" config user.name test
git -C "$d" config commit.gpgsign false
git -C "$d" commit -q --allow-empty -m "feat: a"
git -C "$d" tag v1.0.0
git -C "$d" switch -q -c develop
git -C "$d" commit -q --allow-empty -m "feat: on develop"
git -C "$d" switch -q main
git -C "$d" merge -q --no-ff develop -m "Merge pull request #1 from x/develop"
got=$(cd "$d" && "$script")
if [ "$got" = "1.1.0" ]; then echo "ok   real-merge"; else echo "FAIL real-merge: got '$got'"; failures=$((failures + 1)); fi

[ "$failures" -eq 0 ] || { echo "$failures test(s) failed"; exit 1; }
echo "all passed"

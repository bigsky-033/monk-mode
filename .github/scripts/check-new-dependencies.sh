#!/usr/bin/env bash
# Fails when something new has a known vulnerability: a library that ends up in the app, or an
# action that a workflow uses. Build tools and test libraries never reach the phone, so they are left out.
#   .github/scripts/check-new-dependencies.sh [base]
# New means: not in the base, which is origin/main unless given. A vulnerability that becomes known
# later must not stop unrelated work, so it does not fail here.
# Also fails when an action is not pinned, because its version would be unknown.
# Asks the GitHub Advisory Database through `gh`, which needs a token. It starts Gradle, so on the
# owner's computer run it with `.claude/bin/heavy build`.
set -euo pipefail
shopt -s inherit_errexit

cd "$(git rev-parse --show-toplevel)"
base=$(git merge-base "${1:-origin/main}" HEAD)
init_script=$PWD/.github/scripts/app-libraries.init.gradle.kts
parent=${RUNNER_TEMP:-$PWD/.claude/worktrees}
mkdir -p "$parent"
work=$(mktemp -d -p "$parent")
trap 'git worktree remove --force "$work/base" 2>/dev/null || true; rm -rf "$work"' EXIT
git worktree add --quiet --detach "$work/base" "$base"

# Both print one `name@version` per line for the checkout in the given folder
libraries() {
  (cd "$1/android" && ./gradlew -q --no-configuration-cache --init-script "$init_script" :app:appLibraries) | sort -u
}
actions() {
  # `owner/repo/folder@<commit> # v1.2.3` becomes `owner/repo@1.2.3`
  sed -nE 's|.*uses: +([^/ ]+/[^/@ ]+)[^@ ]*@[0-9a-f]{40} # v([0-9.]+).*|\1@\2|p' "$1"/.github/workflows/*.yml | sort -u
}

# Reads `name@version` lines, and prints one line for each known vulnerability
vulnerabilities() {
  xargs -r -n 50 | tr ' ' ',' | while read -r affects; do
    gh api --method GET /advisories -F per_page=100 -f "ecosystem=$1" -f "affects=$affects" \
      --jq '.[] | "\([.vulnerabilities[].package.name] | unique | join(", ")): \(.summary) (\(.severity), \(.html_url))"'
  done
}

: > "$work/found"
check() { # ecosystem, command that lists the names
  # Through files, because a failure inside <(...) would go unnoticed
  "$2" "$work/base" > "$work/before"
  "$2" . > "$work/after"
  comm -13 "$work/before" "$work/after" > "$work/new"
  echo "New in $1: $(wc -l < "$work/new")"
  sed 's/^/  /' "$work/new"
  vulnerabilities "$1" < "$work/new" >> "$work/found"
}

unpinned=$(grep -nE '^ *(- +)?uses:' .github/workflows/*.yml | grep -vE '@[0-9a-f]{40} # v[0-9]' || true)
if [[ -n $unpinned ]]; then
  echo "Pin these actions as owner/name@<full commit SHA> # v1.2.3:"
  echo "$unpinned"
  exit 1
fi

check actions actions
if git diff --quiet "$base" HEAD -- android/gradle ':(glob)android/**/*.gradle.kts'; then
  echo "No build file changed, so the app has the same libraries as before."
else
  check maven libraries
fi

while read -r line; do
  if [[ -n ${GITHUB_ACTIONS:-} ]]; then echo "::error title=Known vulnerability::$line"; else echo "$line"; fi
done < "$work/found"
[[ ! -s $work/found ]]

#!/usr/bin/env bash
# Fails when a commit changes more lines than CLAUDE.md allows.
#   .github/scripts/check-commit-size.sh [range]
# Without a range, it looks at the commits that are not on origin/main yet.
set -euo pipefail

limit=400
range=${1:-origin/main..HEAD}
cd "$(git rev-parse --show-toplevel)"

# Added and deleted lines of one commit. Git finds renames, so a moved file counts only with the
# lines that also changed.
changed_lines() {
  local added deleted path total=0
  while IFS=$'\t' read -r -d '' added deleted path; do
    # A rename has no path here. The old and the new one follow.
    if [[ -z $path ]]; then
      read -r -d '' path
      read -r -d '' path
    fi
    case $path in
      docs/*) continue ;;
      android/gradlew | android/gradlew.bat | android/gradle/wrapper/*) continue ;;
      android/*/schemas/*.json) continue ;; # Written by Room
    esac
    # Binary files have "-" instead of a number
    [[ $added == - ]] || total=$((total + added + deleted))
  done < <(git diff-tree -r --root --no-commit-id --numstat -M -z "$1")
  echo "$total"
}

# On its own line, so that the script stops when the range does not exist
commits=$(git rev-list --reverse --no-merges "$range")
failed=0
for commit in $commits; do
  lines=$(changed_lines "$commit")
  name=$(git log -1 --format='%h "%s"' "$commit")
  if ((lines > limit)); then
    failed=1
    message="Commit $name changes $lines lines. The limit is $limit. Split it."
    # GitHub shows such a line at the top of the run
    if [[ -n ${GITHUB_ACTIONS:-} ]]; then echo "::error title=Commit is too big::$message"; else echo "$message"; fi
  else
    echo "$lines lines: $name"
  fi
done
exit "$failed"

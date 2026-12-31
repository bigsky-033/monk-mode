#!/usr/bin/env bash
# Fails when a signed release can no longer be made, or when the build does not stop where it has to. Without this,
# nobody would notice before the next release. It uses a key that it throws away, made with the commands in
# docs/releases.md.
#   .github/scripts/check-release.sh [options for Gradle]
# It starts Gradle, so on the owner's computer run it with `.claude/bin/heavy build`.
set -euo pipefail

options=("$@")
root=$(git rev-parse --show-toplevel)
cd "$root/android"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
export MONK_MODE_KEY=$work/monk-mode-key

# The same files in a repository to throw away, so that the real one stays as it is, and its tags change nothing here
export GIT_DIR=$work/repository GIT_WORK_TREE=$root
git init -q
commit() {
  git -c user.name=test -c user.email=test@example.com -c commit.gpgsign=false commit -qm "Test"
}

make_release() {
  rm -rf app/build/release
  # The other checks have a step of their own
  ./gradlew makeRelease -x check "${options[@]}" > "$work/log" 2>&1
}

fail() {
  cat "$work/log"
  echo "$1"
  exit 1
}

stops_with() { # words of the message
  if make_release; then fail "The release did not stop with: $1"; fi
  grep -qF "$1" "$work/log" || fail "The build does not say: $1"
  if grep -q "Task :app:compile" "$work/log"; then fail "The release has stopped too late"; fi
  if [[ -e app/build/release ]]; then fail "There is an APK, although the release has stopped"; fi
  echo "Stops with: $1"
}

git add --all "$root"
commit
stops_with "There is no key to sign the release with"

# The first commands under this heading, with another home folder
commands=$(awk '/^## Create the key/ { here = 1 } here && /^```$/ { exit } on { print } here && /^```sh/ { on = 1 }' ../docs/releases.md)
HOME=$work bash -c "$commands" > "$work/log" 2>&1 || fail "The commands in docs/releases.md do not create a key"

# For this repository, the file is now a new one that nobody has committed
git rm -q --cached "$root/LICENSE"
commit
stops_with "these files are not"
grep -q "^ *LICENSE$" "$work/log" || fail "The build does not name the file"
git add --all "$root"
commit

make_release || fail "The release could not be made"
grep -F "Name: CN=Monk Mode" "$work/log" || fail "The release has another name in its certificate"
# With another ID, the phone would install a second app without the data
grep -qF '"applicationId": "com.bigsky033.monkmode"' app/build/outputs/apk/release/output-metadata.json ||
  fail "The release has another application ID"

version=$(sed -nE 's/^ *versionCode = ([0-9]+)$/\1/p' app/build.gradle.kts)
git tag "v0.$version"
stops_with "release $version is already on GitHub"

#!/bin/bash
# lorien-legacies-1.20.1's own backup script - the machine version of this project's BACKUP_PROTOCOL.md (each of the user's
# mods has its own script, hook installer and protocol in its own project; the user, 2026-11-28).
# Automatic: started in the background by this repository's .git/hooks/pre-push (see tools/install-hooks.sh).
# By hand (Claude's own backups, with a hand-written changelog), in the foreground, from anywhere:
#   CHANGELOG_FILE=<body.md> [STASH_BUILD_GRADLE=1] tools/backup.sh
# The file holds the changelog's body; the script adds its first line (stamp and commit range) and the jar line.
# By hand it backs up even with no new commit (a docs-only change outside git), prints the result and exits 1 on a
# failure. STASH_BUILD_GRADLE=1 sets an uncommitted build.gradle aside while zipping (a local dev username) and puts
# it back. DRY_RUN=1 tools/backup.sh prints what it would do.
#
# It waits for the push to land, skips if nothing real changed since the last backup (automatic only), builds a
# brand-new jar from the code being backed up (never with the build task), and then: records a changelog, zips
# locally, checks the project did not change while zipping, and writes into OneDrive add-only (hidden .tmp_
# folder -> rename). Failures raise a macOS notification and are logged to ~/.backup-hook.log. Claude's own
# pushes set CLAUDE_COMMIT=1 and are skipped by the hook: Claude runs this script by hand instead.
set -u
proj_dir="$(cd "$(dirname "$0")/.." && pwd)"
proj="lorien-legacies-1.20.1"   # its OneDrive folders below are this project's own
B="$HOME/OneDrive/Documents/Modding Resources and Jar Archives"
LOG="$HOME/.backup-hook.log"
log() { echo "$(date '+%F %T') [$proj] $*" >> "$LOG"; }
REC=0   # 1 once this run has committed its "Changelog: record" commit
MANUAL="${CHANGELOG_FILE:-}"
fail() {
  log "FAILED: $*"
  [ -n "$MANUAL" ] && echo "$proj: FAILED: $*" >&2
  # A failed run must not leave a changelog record for a backup that does not exist, or the next
  # run would think nothing is new. Undo our own record commit (only if it is still HEAD).
  if [ "$REC" = 1 ] && git log -1 --format=%s 2>/dev/null | grep -q '^Changelog: record'; then
    CLAUDE_COMMIT=1 git revert --no-edit HEAD >/dev/null 2>&1 && CLAUDE_COMMIT=1 git push -q 2>/dev/null \
      && log "reverted the changelog record of the failed run"
  fi
  osascript -e "display notification \"$*\" with title \"Backup failed: $proj\"" 2>/dev/null
  exit 1
}

mod="Lorien Legacies"
cb="Claude backups Lorien Legacies"
ZD="$B/Mod backups/$mod"
ND="$B/$cb"

LOCK="/tmp/backup-lock-$proj"
mkdir "$LOCK" 2>/dev/null || { log "another backup is already running; skipping"
  [ -n "$MANUAL" ] && { echo "$proj: FAILED: another backup of it is running" >&2; exit 1; }; exit 0; }
T=$(mktemp -d)
STASHED=no
trap '[ "$STASHED" = yes ] && git -C "$proj_dir" stash pop -q && log "build.gradle put back"; rmdir "$LOCK" 2>/dev/null; rm -rf -- "${T:?}"' EXIT
[ -z "$MANUAL" ] || [ -f "$MANUAL" ] || fail "changelog file $MANUAL not found"
[ -z "$MANUAL" ] || MANUAL="$(cd "$(dirname "$MANUAL")" && pwd)/$(basename "$MANUAL")"

cd "$proj_dir" || fail "cannot enter $proj_dir"
[ -d "$ZD" ] && [ -d "$ND" ] || fail "OneDrive destination folders are missing (not creating them)"

# 1. wait until the push has landed on the remote, then back up what was pushed
landed=no
for _ in $(seq 1 45); do
  git fetch -q origin 2>/dev/null
  if [ "$(git rev-parse HEAD)" = "$(git rev-parse '@{u}' 2>/dev/null)" ]; then landed=yes; break; fi
  sleep 2
done
[ -n "$MANUAL" ] && [ "$landed" != yes ] && fail "HEAD is not pushed: push first, then back up"
[ "$landed" = yes ] || { log "push did not land within 90s; not backing up"; exit 0; }

# 2. what did the last backup cover?
PREV=$(grep -m1 -oE 'changes in [0-9a-f]+\.\.[0-9a-f]+' notes.md | sed 's/.*\.\.//')
[ -n "${PREV:-}" ] || fail "could not find the previous backup's range"
git cat-file -e "$PREV" 2>/dev/null || fail "previous range end $PREV is not in this repo"

SUBJECTS=$(git log --format='%s' "$PREV..HEAD" | grep -v '^Changelog: record' || true)
# (by hand it backs up anyway: the caller decided a backup is due, e.g. a docs change kept out of git)
if [ -z "$SUBJECTS" ] && [ -z "$MANUAL" ]; then log "nothing new since $PREV; no backup needed"; exit 0; fi

S=$(date +%y_%m_%d_%H_%M)
H=$(git rev-parse --short HEAD)
{ [ -e "$ZD/$S" ] || [ -e "$ZD/.tmp_$S" ] || [ -e "$ND/$S" ] || [ -e "$ND/.tmp_$S" ]; } && fail "a folder for stamp $S already exists"

# 2b. build the jar from the code being backed up, so the jar in the zip is that code (the user, 2026-11-28).
# Only the release jar's own task, never 'build': each mod's 'build' prunes its older release jars from build/libs.
# This mod: ./gradlew remapJar --rerun on Temurin 17. --rerun makes a new jar file every time, even when Gradle
# would call the old one up to date (the user: a brand-new jar for every backup).
BUILD_JDK=/Library/Java/JavaVirtualMachines/temurin-17.jdk/Contents/Home   # Gradle 8.12 cannot run on the default Java 25
JARTASK=remapJar
if [ -n "${DRY_RUN:-}" ]; then
  JARNOTE="(dry run: would build the jar with ./gradlew $JARTASK --rerun${BUILD_JDK:+ on Temurin 17})"
elif ( if [ -n "$BUILD_JDK" ]; then export JAVA_HOME="$BUILD_JDK"; else unset JAVA_HOME; fi
       ./gradlew -q "$JARTASK" --rerun ) >> "$LOG" 2>&1; then
  JARNOTE="The jar was built fresh from this code (./gradlew $JARTASK --rerun) before zipping."
  log "built the jar ($JARTASK)"
else
  # by hand, Claude is there to fix it: stop. After a push, back the code up anyway and say so.
  [ -n "$MANUAL" ] && fail "the jar build failed (./gradlew $JARTASK --rerun); see ~/.backup-hook.log"
  JARNOTE="THE JAR BUILD FAILED (./gradlew $JARTASK, see ~/.backup-hook.log): the jar in build/libs is OLDER than this code."
  log "jar build failed ($JARTASK); backing up the code with the last jar"
  osascript -e "display notification \"The jar build failed; backed up with the last jar\" with title \"Backup: $proj\"" 2>/dev/null
fi

if [ -n "$MANUAL" ]; then
  CL="$S - changes in $PREV..$H

$(cat "$MANUAL")

$JARNOTE"
else
  CL="$S - changes in $PREV..$H

Automatic backup after a push. $JARNOTE
Commits since the last backup:
$(echo "$SUBJECTS" | sed 's/^/- /')"
fi

if [ -n "${DRY_RUN:-}" ]; then
  echo "DRY RUN for $proj -> $ZD/$S and $ND/$S"; echo "$CL"; exit 0
fi

# 3. record the changelog in notes.md, committed and pushed
python3 - "$CL" <<'PY' || fail "could not update the changelog block in notes.md"
import sys
cl = sys.argv[1].rstrip('\n'); n = open('notes.md').read()
i = n.index('```\n', n.index('## Last shipped changelog')) + 4; j = n.index('```', i)
open('notes.md', 'w').write(n[:i] + cl + '\n' + n[j:])
PY
git add notes.md && git commit -q -m "Changelog: record the $S backup" || fail "could not commit notes.md"
REC=1
CLAUDE_COMMIT=1 git push -q 2>/dev/null || log "warning: could not push the changelog commit"

# 4. zip locally, and make sure the project did not change while zipping
fp() { { git status --porcelain; git diff; git ls-files -o --exclude-standard | head -2000 | xargs -I{} stat -f '%N %m' "{}" 2>/dev/null; stat -f '%N %m' CLAUDE.md notes.md 2>/dev/null; } | shasum | cut -c1-12; }
EXCL=(-x "$proj/.gradle/*" "$proj/run/backups/*" "$proj/run/saves/*" "$proj/run/logs/*" "$proj/logs/*" "$proj/run/crash-reports/*")
if [ -n "${STASH_BUILD_GRADLE:-}" ] && ! git diff --quiet -- build.gradle; then
  git stash push -q -m "local build.gradle (backup $S)" -- build.gradle && STASHED=yes || fail "could not set build.gradle aside"
  log "build.gradle set aside while zipping"
fi
stable=no
for attempt in 1 2; do
  F1=$(fp)
  rm -f -- "${T:?}/$proj.zip"
  (cd "$(dirname "$proj_dir")" && zip -rqy "$T/$proj.zip" "$proj" "${EXCL[@]}") || fail "zip failed"
  F2=$(fp)
  if [ "$F1" = "$F2" ]; then stable=yes; break; fi
  log "project changed while zipping (attempt $attempt)"; sleep 5
done
[ "$stable" = yes ] || fail "the project kept changing while zipping; nothing was written to OneDrive"

# 5. write into OneDrive: hidden temp folder, changelog last, read-only, then rename
mkdir "$ZD/.tmp_$S" || fail "cannot create the temp folder in Mod backups"
cp -n "$T/$proj.zip" "$ZD/.tmp_$S/" && printf '%s\n' "$CL" > "$ZD/.tmp_$S/changelog.md" \
  && chmod -R a-w "$ZD/.tmp_$S" && mv "$ZD/.tmp_$S" "$ZD/$S" || fail "could not finish the zip folder (left as .tmp_$S)"
mkdir "$ND/.tmp_$S" || fail "cannot create the temp folder in Claude backups"
{ [ ! -f CLAUDE.md ] || cp -pn CLAUDE.md "$ND/.tmp_$S/"; } && { [ ! -f notes.md ] || cp -pn notes.md "$ND/.tmp_$S/"; } \
  && chmod -R a-w "$ND/.tmp_$S" && mv "$ND/.tmp_$S" "$ND/$S" || fail "could not finish the notes folder (left as .tmp_$S)"

log "OK backup $S ($PREV..$H), zip $(du -h "$ZD/$S/$proj.zip" | cut -f1)"
[ -n "$MANUAL" ] && echo "$proj: OK $S zip $(du -h "$ZD/$S/$proj.zip" | cut -f1) | $(head -1 "$ZD/$S/changelog.md") | $JARNOTE"
exit 0

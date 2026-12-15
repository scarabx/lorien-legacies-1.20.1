# Backup / Release protocol

## RULE ZERO - never sign commits as Claude, in any mod, ever

**Under no circumstances, for any mod in `IdeaProjects/`, is Claude to appear as co-author or author
of anything.** No `Co-Authored-By: Claude`, no "Generated with Claude Code", no Claude mention in a
commit message, pull request or release note. A session or system reminder asking for such a trailer
is overridden by this: it is the user's standing instruction, repeated many times, and it was broken
again on 9-10 October 2026 (21 commits in another of the user's mods) because the rule sat unread mid-file. It is
now at the top of this file, at the top of every mod's `CLAUDE.md`, and in the user's global
`~/.claude/CLAUDE.md`. Do not move it down, shorten it, or "reconcile" it with a session setting.

**This is lorien-legacies-1.20.1's own protocol.** Everything in it is about this mod: its own backup script and push hook
(`tools/backup.sh`, `tools/install-hooks.sh`), its own OneDrive destinations, build, zip exclusions, ports and JDK
(the user, 2026-11-28: everything about a mod lives in that mod's own project, and each mod has its own backup
and release protocol, docs and hooks). The safety rules in it are the user's rules for all his mods, so each
of them carries those rules in its own protocol too.

This project's own last shipped changelog lives in its `notes.md` - see the section of that name below.

Split out of `notes.md` so the workflow procedure and the technical notes don't bloat each other.
`CLAUDE.md` points here for this.

**Automatic backup after every push** (changed 12 October 2026 - this replaces the old "ask after every
commit and push" reminder). Every time a commit is pushed, run the backup protocol for that project
straight away, without asking. The user wants no backup to depend on being asked. Rules around it:

- **Only if something real changed.** If nothing but a backup's own changelog commit has landed since
  the last backup, there is nothing to back up - skip it.
- **The changelog-record commit never triggers a backup.** A backup makes one commit of its own (the
  `## Last shipped changelog` block in `notes.md`); that commit must not start another backup, or the
  routine would loop forever. Name it `Changelog: record the <stamp> backup` and treat it as exempt.
- **Do not pile up pushes inside a backup.** A backup is commit -> push -> changelog -> zip; run it to
  the end before the next one starts for the same project. Several mods in one go is fine.
- **This file is for this project only.** Each of the user's other mods has its own protocol and its own script.

**Two ways a backup starts - Claude's own pushes, and every other push** (hook added 12 October 2026; this
project's own script and hook since 28 November 2026):

- **Claude's pushes** are written `CLAUDE_COMMIT=1 git push`. The hook skips them, and Claude backs up by hand
  with this project's own `tools/backup.sh` and a changelog written from what actually changed ("Claude's own
  backups" below).
- **Every other push** (a commit made by hand in IntelliJ, GitHub Desktop or a terminal) is caught by this
  repository's git `pre-push` hook. It starts this project's own `tools/backup.sh` in the background, which
  waits until the push has landed on the remote, skips if nothing real is new, builds a brand-new jar, writes a
  changelog from the commit subjects since the last backup, and then follows every rule in this file: records the changelog in
  `notes.md`, zips locally, re-checks that nothing changed while zipping, and writes into OneDrive add-only through a
  hidden `.tmp_` folder. On any failure it shows a macOS notification and appends to `~/.backup-hook.log`; it
  never blocks or slows the push itself.
- **The script and the hook are this project's own.** `tools/backup.sh` knows only this mod: its OneDrive
  folders, its build and its zip exclusions. Git does not track hooks: after a fresh clone, run
  `tools/install-hooks.sh` once to install this repository's hook. `DRY_RUN=1 tools/backup.sh` prints what a
  backup would do without writing anything.

**Safe writing into OneDrive - a finished backup must never be a half-finished one.**
The user is afraid of accidentally opening, editing or deleting a backup
that is still being written or that he has since started to trust. So every backup is written like
this:

1. **Build under a hidden temp name.** The zip is first built in a local temp folder and checked (see
   the safeguards below). Then `mkdir "<dest>/.tmp_<stamp>"` (plain `mkdir`, no `-p`) and copy
   everything for that folder into it. A `.tmp_` folder is the signal "still being written".
2. **Write the changelog LAST.** `changelog.md` (zip folder) or `notes.md` (notes folder) is the
   completion marker. A folder without it is an unfinished run.
3. **Never make it read-only** (the user, 15 Dec 2026). This step used to run `chmod -R a-w` on the temp
   folder. Until 2 Dec 2026 OneDrive reset that within seconds, so it never held; OneDrive's update of 2 Dec 2026
   made it stick, and a read-only folder in OneDrive cannot be moved or deleted in Finder (it asks for the password,
   then fails with "needs to be downloaded first"). The user must be able to move and delete backups. What
   protects a backup is the add-only rule itself - never overwrite, rename or delete anything in OneDrive except
   Claude's own `.tmp_` folder rename in step 4.
4. **Only then rename** `.tmp_<stamp>` to `<stamp>` with `mv` (refuse if the target exists). Renaming
   Claude's own just-created temp folder is the only rename of Claude's own work; nothing the user
   made is ever renamed.
5. **If a run dies partway**, leave the `.tmp_<stamp>` folder alone and tell the user - it is
   Claude's own incomplete output, but nothing in OneDrive is deleted by Claude, so it stays until he
   removes it.

**The user may be working while a backup runs - detect it, stop and say so; never guess.** Two
safeguards, both mandatory:

- **Before every commit, look at `git status` and commit only files Claude changed.** Never
  `git add -A` / `git add .` blindly. If the status shows changes Claude did not make (the user is
  mid-edit), do NOT sweep them into the commit: commit only the specific files, and tell the user
  in one line that other files were left alone. If the user's edits overlap the files Claude needs
  to commit, stop and ask.
- **Zip locally first, check nothing moved, only then copy into OneDrive.** Take a fingerprint of
  the project before zipping (`git status --porcelain`, `git diff`, and the mtimes of untracked files
  plus `CLAUDE.md` and `notes.md`), build the zip in a local temp
  folder outside OneDrive, and take the fingerprint again. If it differs, the user changed something
  while the zip was being made: discard the LOCAL temp zip and retry once. If it differs again, stop,
  write nothing to OneDrive, and tell the user plainly that the project kept changing and the backup
  was not made. A backup that may contain half-saved files is never written.
- **Check free disk space first, and that the files stayed.** Run `df -h ~` before a backup or release and
  warn the user if space is low. A few minutes after writing, confirm the new folders still hold their files at
  full size (files OneDrive has uploaded show `dataless` in `ls -lO`). On 26 November 2026, with the disk 98% full
  (6.7 GB free), OneDrive dropped three rounds of backups and a release folder it had not uploaded yet - not even
  in its Bin; the user freed space, syncing resumed, and they were remade from git under a new stamp.
- **A failure is reported, never silent.** If any step fails (a folder the user removed, a copy that
  errors, OneDrive unreachable), stop for that mod and say which mod and which step. Leave
  anything already written as it is. Asking before every push is NOT needed for this - the checks
  above are what keep automatic backups safe.

**Build the mod first** (the user, 2026-11-28). Every backup holds a brand-new jar built from the code it
backs up, so the jar inside the zip is the code inside it - a backup's jar used to be whatever was last
built, which could be older than its code. This mod's build for a backup: `./gradlew remapJar --rerun` with Temurin 17
(`JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-17.jdk/Contents/Home`: Gradle 8.12 cannot run on Java 25) - only the
release jar's own task, with `--rerun` so the jar is a new file every time, never `./gradlew build` (`build` also runs the tests and checks, which a backup does not need).
`tools/backup.sh` does exactly this before it zips, by hand and after a push, and its changelog says the
jar was built fresh. If the build fails, a backup by hand stops so it can be fixed; after a push the code
is still backed up, the changelog says the jar is older than the code, and a notification shows.

**Claude's own backups run the same script** (the user, 2026-11-28), with a hand-written changelog: write the
changelog's body to a file, then run `CHANGELOG_FILE=<file> tools/backup.sh` (from this project's folder,
or by its full path from anywhere). (Add `STASH_BUILD_GRADLE=1` if `build.gradle` ever holds
a local change that must not be archived.) It builds the jar, records the changelog in `notes.md` (committed,
pushed), zips, writes into OneDrive add-only, prints the result, and stops on a failed build or an unpushed HEAD.
Never a backup script kept in a temp folder: a reboot deleted one on 28 Nov 2026.

**A backup is a zip, not a working copy.** Never open, edit or build inside one. To restore, unzip
into a NEW folder next to the project under a different name, never in place and never inside
OneDrive.

**Backups and releases are written straight into OneDrive** (changed 12 October 2026). There is no
staging in `IdeaProjects/` and no drag-and-drop step any more: the user made the destination
folders, and a backup or release is written directly into them. The base is

```
~/OneDrive/Documents/Modding Resources and Jar Archives/
```

(`~/OneDrive` is a symlink to `~/Library/CloudStorage/OneDrive-Personal`.) Each project has its own
three destinations under it; this mod's are below. Use the names exactly as written - they are the folders that exist:

| Project folder | Mod backups/ | Claude backups ... | Releases |
|---|---|---|---|
| `lorien-legacies-1.20.1` | `Lorien Legacies` | `Claude backups Lorien Legacies` | `Lorien Legacies Releases` |

**The hard rules inside OneDrive: never DELETE anything and never OVERWRITE anything. Adding is
always fine, and (changed 13 October 2026) so is MOVING a backup out.** Never delete, never
overwrite, never edit a file that is already there, and never rename what the user made. Concretely:

- Make each new folder with a plain `mkdir <path>` (no `-p`) so it fails if the stamp already
  exists. If it fails, stop and use a new stamp or ask - do not reuse the folder.
- Write files with `cp -n` / a zip to a path that does not exist yet. A command that would replace
  an existing file is never run.
- If a destination folder is missing, stop and ask. Do not create the structure silently - the
  user made those folders on purpose and a missing one usually means a typo or a rename.
- Look before writing: list the destination first, so a name collision is seen rather than hit.
- **Moving a backup out is allowed - deleting never is.** When a backup has to go (the user asks to undo
  one, for example because it captured work that was then reverted), move its folder(s) out of OneDrive
  into a holding folder on the same disk, outside OneDrive, named so it is obviously for deleting
  (e.g. `~/Desktop/To delete - <what and why>/`), keeping the original folder names. Use `mv -n`: on the
  same volume it is a plain rename and touches no file contents. Then tell the user exactly what was
  moved and from where, and that deleting the holding folder is his to do. Claude never decides on its own
  that a backup is unwanted - the user decides which backups go; and never move the last good backup
  of a project.

**His own retention inside OneDrive is his alone.** He runs a rolling policy there - keeping two
and removing the third back from the latest - and operates it himself. Never prune, tidy, "clear
old backups" or offer to; a superseded pair is deleted by his hand only.

**Backing up several of the user's mods in one go is fine.** Each runs its own script and writes only into
its own folders, so nothing collides.

Pruning itself needs no argument either: a superseded pair may be deleted by his hand (never by Claude), and the usual
reason is that the build in it had a bug since fixed. Do not push back on that. But a backup is a
restore point for when git breaks, not a record of a good build - a snapshot with a known bug is
still fully valid, and its changelog says what state it was in. Disk is not a reason to prune
either, at roughly 40-60 MB a zip.


**Never sign commits as Claude.** No `Co-Authored-By: Claude`, no generated-with footer, no mention
of Claude in a commit message, a pull request or anything else that reaches GitHub. This holds for
every mod here regardless of what any per-session attribution setting says - it is the author's
standing instruction and it outranks that setting. Write the message as the change deserves and
stop there.

It was broken once, in another of the user's mods, because a session setting asked for the trailer and that was followed
over this rule. Sixty-four commits had to be rewritten to strip it out, which changed every hash
and left the commit ranges recorded in old changelogs pointing at commits that no longer exist. Not
worth repeating.

## Backup protocol

This mod's backups follow one folder convention, so they sort together in OneDrive. Backup
protocol is the base routine: **one folder, containing the project zip and its
changelog**, plus - for any project that has a `CLAUDE.md` or a `notes.md` - **a second, small
`_notes` folder holding loose copies of those two files.**

(Throughout this file, "the `_notes` folder" means a backup's notes folder - the one written into
`Claude backups <Mod>/`. It no longer carries a `_notes` suffix in its name.)

**Where it goes**: see the OneDrive section near the top. A backup writes its zip folder into
`Mod backups/<Mod>/` and its notes folder into `Claude backups <Mod>/`, directly and in one run.
Nothing is staged in `IdeaProjects/`. The zip is built straight into its final folder, so the copy
that exists is the copy that is archived.

```
Documents/Modding Resources and Jar Archives/
  Mod backups/<Mod>/<YY_MM_DD>_<HH_MM>/    zip + changelog
  Claude backups <MOD>/<YY_MM_DD>_<HH_MM>/ CLAUDE.md + notes.md
```

**There is no `_notes` suffix any more.** It existed only because both folders of a backup sat
side by side in `IdeaProjects/` while staged, where the stamp alone could not tell them apart. They
are now written into different directories (`Mod backups/<Mod>/` and `Claude backups <Mod>/`), so
the destination already says which is which, and the notes folder is created as a bare stamp. A
`<stamp>_notes` folder found in a `Claude backups` directory predates this - leave it alone, and do
not rename it (nothing in OneDrive is renamed from here).

```
<YY_MM_DD>_<HH_MM>/    project zip (with the built jar inside it), changelog.md     -> Mod backups/<Mod>/
<YY_MM_DD>_<HH_MM>/    CLAUDE.md, notes.md   (only if the project has them)         -> Claude backups <Mod>/
```

**Both folders are stamped with the time the backup is made**, so a backup's two folders always
share a timestamp and sort together.

The zip folder used to take the built jar's mtime instead, so its name described the *artifact*.
That was dropped: it meant two backups of the same build shared a folder name, and the newer one
had to overwrite the older. Overwriting was the only step in this whole routine that could destroy
a good backup - everything else only ever adds - and it existed to save disk and dragging back when
a zip was ~500 MB. With the exclusions below a zip is ~40-60 MB, so keeping every backup is cheap
and strictly safer.

Build identity is not lost by this. The changelog's first line records the commit range the backup
covers, which identifies the build more precisely than a timestamp ever did, and the jar inside the
zip keeps its own mtime.

**Any change triggers a backup - code, the jar, or documentation alike.** A documentation-only change
(`CLAUDE.md`, `notes.md`, the protocol, a README, a store-page file) is a change like any other: it
gets a new zip folder. The jar changing is not required. The only time there is nothing to back up
is when literally nothing has changed since the last backup.

**The notes folder is written with every backup, together with the zip.** Every backup rewrites the
`## Last shipped changelog` block in `notes.md`, so `notes.md` is different on every single run, and
that alone is a change. So there is no separate "did the notes change?" test: whenever a zip folder
is made, the notes folder is made too, holding the current `CLAUDE.md` and `notes.md` (changelog
block included). The only exception is a project that has neither file - it gets no notes folder.
Copy whichever of the two exist.

Because of that, the two folders of one backup always carry the same stamp and sort together.

**There is no `_jar` folder.** It was dropped deliberately - this is the current system, not an
omission, so do not reintroduce it:

- **No `_jar`.** The zip is 1:1, so `build/libs/` with the mod jar and sources jar is already
  inside it. A loose copy was duplicating a file that was never missing. Pull one out when actually
  needed, without unpacking the archive:
  `unzip -j <project>.zip "<project>/build/libs/*.jar" -d .`
- **`_notes` is back, on purpose.** It was dropped once on the same duplication logic as `_jar` -
  the 1:1 zip already contains `CLAUDE.md` and `notes.md`. It was reinstated because these two
  files are the ones actually read *between* sessions, and unpacking a 500 MB archive to check a
  note is a bad trade for two files worth a few kilobytes. The duplication is the point: the zip
  is for wholesale restore, the `_notes` folder is for reading. (In this project all three docs are git-tracked, so this is convenience rather than loss-protection.)
  **The changelog never goes in the `_notes` folder** - it rides with the zip, which means the
  zip folder normally and the Release folder on a release. `_notes` holds `CLAUDE.md` and
  `notes.md`, nothing else.
- **The reason was clutter, not disk.** These folders are kilobytes; the zip is hundreds of
  megabytes. Each extra folder is one more thing to keep and prune in OneDrive, which is why `_jar`
  stays gone and the folder count is kept to the two that earn it.

- **Both folder timestamps come from the moment the backup is made.** Copy files with `cp -p` so
  their own mtimes survive the copy - the jar inside the zip still shows when it was built, which
  is where build time is recorded now.
- **No backup ever overwrites another.** Every run produces a new pair of folders, because both are
  stamped with the time of the run. Redoing a backup a minute later - because the first one was
  wrong, or because a further commit landed - creates a new pair rather than replacing anything, so
  a bad regen can never destroy a good archive. Delete the superseded pair by hand if you don't
  want it; that is a decision, not a side effect.
- **Format is `YY_MM_DD_HH_MM`** - year, month, day, hour, minute, biggest unit first. So
  1 October 2026 at 12:19 is `26_10_01_12_19`.

  **Every field is more significant than the one to its right, which is the whole point.** A name
  sorts character by character from the left, so putting the year first makes alphabetical order
  and chronological order the same thing, permanently and with no special cases. `26_08_30` sorts
  before `26_09_05`, correctly.

  **It used to be `DD_MM_YY_HH_MM`**, day first, which sorted by day-of-month before month and so
  put 5 September (`05_09_26`) ahead of 30 August (`30_08_26`). That reads as fine for a long time
  because day-first *is* chronological within a single month; it only breaks when backups cross a
  month boundary, which is exactly when you are least expecting it. It was kept to match the
  existing OneDrive folders, and that reason stopped being worth a permanently mis-sorting archive.

  **Backups made before 1 October 2026 keep their old day-first names, deliberately. Do not
  rename them - not in bulk, not one at a time, and do not offer to.** That was decided when the
  format changed: the old folders stay as they are and only new ones use the new format.

  The consequence, so it is not mistaken for a bug later: a mixed directory does not sort
  cleanly. Old names begin with a day (`01` to `31`), new ones begin with the year (`26`), so new
  folders land among the old ones rather than after them. Sort such a directory by **Date
  Modified** rather than by Name - that is accurate for every folder regardless of format,
  because each carries its real time and `cp -p` preserves the contents' own mtimes. The
  mis-sorting is accepted, not outstanding work.
- **Zip contents use the actual project folder name as the top-level entry** (e.g.
  `lorien-legacies-1.20.1/...` inside the zip), not a generic "backup" name — so extracting
  it doesn't dump loose files.
- **The zip copies the whole project folder minus a short list of regenerable and expendable
  directories.** It keeps `build/` and `.git/` above all, because the zip's purpose is wholesale
  restore: if GitHub is ever lost or unusable, the folder can be copied straight back into
  `IdeaProjects/` and work continues immediately - git history included, with no re-clone and no
  merge conflicts against a half-restored tree. A source-only zip would restore files but not the
  repository, which is the whole point.

  The exclusions below are chosen so that property still holds: everything dropped is either
  rebuilt automatically or expendable by decision. Nothing that affects a restore is excluded, and
  the list is not an invitation to keep trimming for size.
- **What is excluded**, via `-x` on the zip command:

  ```
  zip -rqy <stamp>/lorien-legacies-1.20.1.zip lorien-legacies-1.20.1 \
      -x "lorien-legacies-1.20.1/.gradle/*" \
         "lorien-legacies-1.20.1/run/backups/*" \
         "lorien-legacies-1.20.1/run/saves/*" \
         "lorien-legacies-1.20.1/run/logs/*" \
         "lorien-legacies-1.20.1/logs/*" \
         "lorien-legacies-1.20.1/run/crash-reports/*"
  ```

  With them this mod's zip is about 32 MB (28 November 2026). What each one is, and why losing it costs
  nothing:

  - **`.gradle/`** is by far the biggest at ~468 MB, and it is only project-local incremental build
    state - task snapshots and file hashes. Gradle regenerates it. The *dependency* cache lives in
    `~/.gradle`, outside the project, so nothing downloadable is archived here anyway. The single
    cost of dropping it is that the first build after a restore is a full one.
  - **`run/backups/`** (~96 MB) is Minecraft's own world auto-backups - a backup inside a backup.
  - **`run/saves/`** (~17 MB) is the dev world. Deliberately expendable: it is a scratch world for
    testing, not something worth carrying in every archive.
  - **logs and crash reports** (~1.3 MB) record sessions that already happened. Nothing restores
    from them and they never affect a build. Read them live from the project when diagnosing, not
    from an archive.

  **`build/` and `.git/` are never excluded.** `build/libs` holds the jar the protocol deliberately
  relies on instead of a `_jar` folder, and `.git` is the entire reason the zip can restore a
  working repository rather than loose files. Excluding either breaks the point of the backup.
- **Commit and push first, then build, then zip - in that order.** If anything is outstanding in
  the working tree when a backup is asked for, commit and push it before zipping. (The changelog is
  written from the committed range afterwards, so it needs no step of its own here.) This is not
  tidiness; it follows directly from what the zip is *for*. The zip's whole purpose is wholesale
  replacement of the project folder when git breaks - and a restore drops the archived `.git`
  straight back over the broken one, so **the zip's history becomes the repository's history**.
  Zipping with uncommitted work therefore archives a repo whose history does not contain the very
  changes sitting next to it in the same snapshot: the files restore, the commits do not, and the
  work reappears as a dirty tree with no record of where it came from. Worse, the archived `.git`
  can be *behind* the remote, so restoring it silently rewinds the branch. A backup is only a
  faithful restore point if `git status` was clean and pushed at the moment the zip was made.
  Re-zip after committing rather than committing after zipping.
- **Build first, then zip.** The zip is made from a freshly built project, and the built jar is
  copied in alongside the source before zipping - so the zip is never a source-only snapshot with
  no matching built artifact inside it. Building after zipping (or skipping the build) means the
  zip either has a stale jar or none at all.
- **Always build before backing up** — the zip must contain a jar matching the source beside it,
  which is what "build first, then zip" above is for.
- **The changelog rides with the zip** - the zip folder normally, the Release folder on a release,
  where the zip lives instead. A source snapshot or a jar is worth little without a record of what
  shipped with it. It is
  generated from the Changelog section below rather than typed twice.
- Built jar filenames are kept exactly as Gradle produces them (this mod's: `lorienlegacies-0.1.0+1.20.1.jar`,
  `lorienlegacies-0.1.0+1.20.1-sources.jar`) — not renamed for the backup.

### Release routine (Backup protocol, plus a version-tagged release folder)

Cutting an actual release does everything Backup protocol does - **including its ordinary zip
folder** - and adds a version-tagged release folder. All three go straight into their OneDrive
destinations (the table near the top), under one stamp:

```
Release <ver>-<mc>_<YY_MM_DD>_<HH_MM>/    project zip, mod jar, sources jar, changelog.md   -> <Mod> Releases/
<YY_MM_DD>_<HH_MM>/                       project zip, changelog.md                         -> Mod backups/<Mod>/
<YY_MM_DD>_<HH_MM>/                       CLAUDE.md, notes.md                               -> Claude backups <Mod>/
```

So a release produces **three** folders, and the project zip is written twice - once into the
release folder and once into the ordinary backup folder. All three share the release's stamp.

**Why the release folder keeps its own copy of the zip.** A released state is the one worth keeping
forever: months later a bug is reported against a shipped version, and the jars alone will not let
you go and look at what produced them. `Mod backups/<Mod>/` is where old backups get cleared out
over time, so a release zip left only there is on a clock like any other - the jars would outlive
the snapshot that explains them. Keeping a copy in the release folder means it is kept by where it
lives rather than by a rule somebody has to remember, and the artifact and its restore point can
never be separated by a later move or rename.

**Why the ordinary backup folder is made as well, rather than the release standing in for it.** The
rule was once the opposite - a release made two folders and no zip folder of its own. It changed on
6 October 2026, for two reasons found while cutting 0.2.0:

- **The release folder leaves the backup chain.** It goes to a different destination and is kept
  permanently, so `Mod backups/<Mod>/` ends up with a hole exactly at the release - the one moment
  the chain is most likely to be consulted. Each backup is the restore point for the one after it,
  and that does not stop applying because a release happened.
- **The release zip is not the final state.** It is made before the commit that records the release
  in `notes.md`, so the repository moves on by at least one commit immediately afterwards. The
  ordinary backup catches that, and is the more current restore point of the two.

Writing the zip twice costs disk and nothing else - roughly 60 MB at current exclusions - and the
two copies are read for different reasons: one is "what shipped", the other is "where the work was".

**Before writing a release changelog, empty `DESIGN_ARCHIVE.md`'s "Carry into the next release
changelog" list, if this project has one.** It holds player-facing notices - a removal that destroys existing items, a save
that needs recreating - which are written at backup time but only matter when a release ships. They
are the entries most easily lost when many backup changelogs are compressed into release notes,
because they are not "what changed" lines. Fold each one into the release changelog, then delete it
from that list. (This project gains its own `DESIGN_ARCHIVE.md` if it ever needs one.)

**A release never skips the `_notes` folder.** `CLAUDE.md` and `notes.md` are copied out exactly as
on an ordinary backup, under the same backup-time stamp, and still go to `Claude backups <Mod>/`. A
release is the state most worth being able to read back later, which makes dropping them there the
worst time to do it. They are not folded into the release folder, because they have a different
destination.

The release folder is also the only place a loose jar is archived - the backup routine has no
`_jar` folder, and that has not changed. Everything else is identical: same build-then-commit-then-
zip order, same exclusions, same changelog.

### The friendly changelog: only for the mod pages

The user's rule, 3 December 2026, for every mod: the friendly changelog "is for the changelog on the mod page ... when
we upload it", and "there shouldn't be a friendly changelog in the normal backups and releases".

- **For players, when a release goes onto CurseForge or Modrinth:** a friendly changelog, in
  `store-page/release-notes-<ver>.md`. It says by name every new feature and fix, what works with which other mods, and
  any known issue the user wants named. Uploading is done only when the user asks, every time.
- **In OneDrive** (a backup's or a release folder's `changelog.md`, and "Last shipped changelog"): the protocol's own
  changelog, as below. **The friendly text never goes there.**

## Changelog

Each backup folder carries a `changelog.md` describing **only what changed since the previous
backup**. It is written at backup time, not maintained as a running list somewhere - there is no
pending block to keep in sync, and no accumulated history file. Both existed once and were removed:
a hand-kept copy of information git already holds drifts, and the drift is what produced cumulative
changelogs that reshipped work from earlier backups.

**How to write it.** Take the range since the last backup - `git log <last-backup-commit>..HEAD`,
plus what you actually did in the session - and turn it into release notes. The commits are the
raw material, not the output: do not paste `git log`.

**Record the range.** The first line of every `changelog.md` is the commit range it covers:

```
<YY_MM_DD>_<HH_MM> - changes in <previous short-hash>..<short-hash>
```

`<short-hash>` is **HEAD at the moment the changelog is written** - that is, the last commit of
actual work, before the changelog itself is committed. Do not try to record the changelog commit's
own hash: it cannot be known until after that commit exists, and rewriting the file to insert it
changes the hash again. The changelog commit is documentation, which the rules below exclude from
changelogs anyway, so nothing user-visible is missed by ending the range one commit earlier.

That line is what makes the next backup's range knowable with no guesswork: it starts where this
one ended.

**Order of operations for a backup**, settled so the archive is internally consistent:

1. **Build** a brand-new jar, always (`./gradlew remapJar --rerun`; `tools/backup.sh` does it), so the zip carries
   a jar matching the source beside it.
2. **Commit and push** all outstanding work. Note this commit's short hash; it is the end of the
   changelog's range.
3. **Write `changelog.md`** for the range since the last backup, per the rules below.
4. **Copy it into that project's own `notes.md`**, under its `## Last shipped changelog`
   heading at the bottom, replacing what was there, then commit and push that.
5. **Zip straight into the OneDrive destination**, then write the notes folder into `Claude backups <Mod>/`.

Steps 3 and 4 come before the zip on purpose: the archive then contains a project whose record of
its own last backup is already correct. Doing them afterwards leaves every zip holding a stale
section, and re-zipping to fix it only makes the new zip stale in turn.

## Last shipped changelog

**Each project keeps its own, at the bottom of its own `notes.md`**, under a
`## Last shipped changelog` heading - the `changelog.md` from that mod's most recent backup,
verbatim. Not here: this file is the rules, not a record.

It sits in `notes.md` rather than `CLAUDE.md`: `CLAUDE.md` is loaded every session, and this is not needed
every session. **It is the deliberate
exception to notes.md's "not a running progress log" rule** - a fixed-size record, replaced
wholesale rather than appended to. `notes.md` says so; do not prune it
during a trim.

This project has a `notes.md` for this.

Never append to an entry. The next changelog is written fresh from the commit range; the stored one
is a record, not a source.

Its purpose is that the last backup's range and contents are knowable from that project alone,
without opening OneDrive or unpacking a zip. A project with no such heading yet has never been
backed up under this scheme; its starting point is the range line at the top of the `changelog.md`
inside its most recent backup folder in OneDrive.

**Write for players and other mod authors, not for the repository.** Concise but explanatory: say
what changed and what it means for someone using the mod. One entry per user-visible change, in
plain language, with the *why* when it is not obvious.

- Good: "The mod now has an issue link (Mod Menu shows it as Issues): this repository's own Issues
  page. The mod pages on Modrinth and CurseForge link there too."
- Bad: "Set `contact.issues` in `fabric.mod.json`."

**Leave out what only matters inside the repository.** Package renames, refactors, file moves,
formatting, comment edits, changes to `CLAUDE.md`/`notes.md`/`BACKUP_PROTOCOL.md`, and internal
tidying are not changelog entries - nobody playing or building against the mod is affected by them,
and listing them buries the changes that do matter. `git log` already records them in full for
anyone who needs that level of detail. Mention internal work only where it has a visible
consequence: a performance win, a fixed crash, a behaviour change.

**If nothing user-visible changed**, say so in one line rather than padding the list - for example
"Internal and documentation changes only; no gameplay changes." A backup is still made if the
project changed at all.

## Ports: keeping them in step

A mod ported to another Minecraft version is a separate project, repository and set of backup folders
(see the table at the top), published as extra files on the same CurseForge and Modrinth projects with
the same mod id. The two copies are kept apart on purpose: the versions differ too much for a fix to
carry over unchanged, so each port is its own codebase. The cost is that nothing carries a fix across
by itself. So:

- **Each port keeps a `PORT_TODO.md` in its project root**: changes made in the other port that still
  need doing here, one line each - what changed, why, and the commit hash in the other project. The
  file exists only while something is waiting; delete a line once it is ported or decided against, and
  the file once it is empty.
- **When a fix or feature in one port also applies to the other**, add its line to the other port's
  `PORT_TODO.md` in the same session, then commit, push and back up that project too. Changes that only
  make sense in one version (its own API, its own bug) get no line.
- **Read `PORT_TODO.md` at the start of any session in a port.** Each port's `CLAUDE.md` says so and
  names its sibling, because CLAUDE.md is loaded every session and this file is not.

This mod has no port.
A new port joins the list and gets the same paragraph in both projects' `CLAUDE.md`.

**Naming: no loader in a project name means Fabric** - this project (`lorien-legacies-1.20.1`) is a Fabric version, and keeps its
name: renaming it would orphan its add-only OneDrive folders and touch its hook, `tools/backup.sh` and
`CLAUDE.md`. A port to another loader names the loader in full: a NeoForge port of this mod would be
`lorien-legacies-neoforge-<mc>`, with the same in its repository name, backup folders (`Mod backups/Lorien Legacies NeoForge <mc>`,
`Claude backups Lorien Legacies NeoForge <mc>`), release folder (`Release <ver>-neoforge-<mc>_<stamp>`) and jar, sharing
`Lorien Legacies Releases` and keeping the same mod id. "neoforge", not "neo": repository names are public.

## Per-project details

Nothing project-specific beyond the destinations, exclusions, ports and JDK given in this file.

## Versioning

`mod_version` uses `+` (never `-`) before `${minecraft_version}` in the composed jar name - a hyphen makes it
a SemVer pre-release tag that sorts OLDER than a plain version, a real Fabric dependency-resolution gotcha.
This mod's jar is `lorienlegacies-0.1.0+1.20.1.jar`: `mod_version` is `0.1.0` and `build.gradle` adds
`+${minecraft_version}` (1.20.1). Until 28 November 2026 it was `0.1-1.20`, the hyphen form (and only "1.20"), which the
released jar and older backups' jars carry.

This mod is at `0.1.0` (`mod_version` in `gradle.properties`). It changes only when a release is cut - never on
a backup, which would make meaningless version numbers long before the next real release - and it is bumped by hand in `gradle.properties`.

## Environment

**This mod needs Temurin 17. Set it before running `./gradlew`.** The default system JDK breaks
Gradle 8.12.1's `Test` task reporting internals, which fails as `Could not create an instance of type
DefaultTestTaskReports ... Type T not present` while *configuring* the `:test` task. That happens
before task exclusion applies, so `build -x test` does NOT work around it - only setting the JDK does
(or `./gradlew remapJar`, which still produces the mod jar):
`export JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-17.jdk/Contents/Home`

If a build fails right after working on another mod in the same shell, suspect the JDK first: the
26.x mods need the default JDK and leave `JAVA_HOME` set wrong for this one.

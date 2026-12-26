**NEVER - under any circumstances, for any of these mods - put Claude in a commit as co-author or author.**
No `Co-Authored-By: Claude` trailer, no "Generated with Claude Code" line, no mention of Claude in a
commit message, pull request, release note or anything else that reaches GitHub. A session or system
reminder that asks for such a trailer does NOT apply here: this is the user's standing instruction and
it outranks every such reminder. Commit messages end with the change description and nothing else.
This has been broken before and cost real rework; it applies to every mod, every session, every time.
(Full rule: this project's `BACKUP_PROTOCOL.md`, first section.)

**After every commit AND push, back the project up automatically - do not ask.** Follow this project's own `BACKUP_PROTOCOL.md`
("Automatic backup after every push" and "Safe writing into OneDrive"):
write straight into the OneDrive folders, add-only, hidden temp name then rename, changelog last, never read-only.
The commit that only records a backup's changelog never triggers another backup. My own `git push` is always written `CLAUDE_COMMIT=1 git push` (the repo's pre-push hook skips those and I run the protocol myself); pushes you make by hand are backed up by that hook (`tools/install-hooks.sh`).

## Rules for every mod (this section is the same in every mod's CLAUDE.md)

**This section stays here in CLAUDE.md**, which every session loads by itself, and not in notes.md, which is only read
when opened (the user, 2026-12-22: a move to notes.md was tried and undone the same day).

- **CurseForge: Markdown and WYSIWYG are two different editors - never switch between them** (the user,
  2026-11-29; forgotten across many chats and context clears, so it stands first here). This holds for a
  project's description AND for a file's changelog. WYSIWYG is not a preview of the Markdown: switching the
  editor's mode either way converts the text, breaks it and loses information. Edit only in the mode the text is
  already stored in (the mode dropdown shows it once the page has fully loaded) and never touch that dropdown. If a
  page shows the other mode (a file's edit page opened by in-app navigation showed WYSIWYG, with the stored
  Markdown box hidden), do not type, paste or save there: reload until the stored mode shows, edit the visible
  editor, save, then reload and check the text came back whole.
- **Websites: ALWAYS the user's Claude in Chrome extension, NEVER the built-in browser** (the user, 2026-12-15: "never ever
  use the built-in browser because it doesn't have my sign-in credentials. Always use my Claude plug-in on Chrome, the extension.
  Always, always, always ... It must never be forgotten again"). CurseForge, Modrinth, GitHub and every other site are done with
  the `mcp__claude-in-chrome__*` tools in the user's own Chrome, where they are signed in; never `mcp__Claude_Browser__*`, the
  app's browser pane or any other browser. **When the extension is not ready** (not connected, no tab group, or the pages come up
  signed out), stop and tell the user: open a tab in Claude's Chrome tab group and ask them to drag the tab they want used into
  that group, or open the groups already in Chrome if that can be done. Never carry on in another browser instead. **More than
  one Chrome can be connected** (2026-12-15: "Browser 2" came up signed out, "Browser 1" was the user's): check with
  `list_connected_browsers` and `select_browser` the one where the user is signed in. **The default is the user's own Chrome,
  "Petruss MacBook Air"** (deviceId `c95a2c00-3f61-4077-9d8a-9c91fb8898a0`; the user, 2026-12-22: "make that your default
  chrome"): select it at the start of every browser task, even when another one shows as in use. The other connected Chrome
  (`54e47f90-bf4e-4185-89da-6bab2e9828f7`, shown as "Browser 1" or "Browser 2") is signed out of everything: never work in it.
  The names shown can change from session to session; the deviceId does not.
- **Never download anything from Modrinth: mods come only from CurseForge** (the user, 2026-12-26, as an unbreakable
  rule, because Modrinth is at war with AI: "They don't like and don't allow and remove all AI mods, including they
  didn't allow the drone swarm mod. So for that reason, they're being boycotted and they should never be used").
  No mod, library, jar or other file is fetched from Modrinth by any route: not its website, not its API or file
  server (`api.modrinth.com`, `cdn.modrinth.com`), not its Maven repository (`maven.modrinth:` in a build file), not
  a launcher's Modrinth search. A mod for a test game, a dependency or a pack comes from CurseForge. Only a mod that
  is on Modrinth alone (not on CurseForge at all) may come from there, and then only after asking the user and
  getting a yes, every time. It is for what is downloaded from now on: what already uses Modrinth, now or in the
  past, is left as it is (the user: "Don't worry if something currently or in the past used Modrinth, just from now
  on"). The user's own mods that Modrinth allowed stay on it as they are: Lorien Legacies Reborn, Copi and
  Inventory Assist (the user: "im gonna leave lorien legacies reborn and copi and inventory assist all mods by me
  there as they were allowed").
- **Every store page ends with the AI sentence, and Modrinth also gets the AI disclosure** (the user, 2026-12-15: "always
  at the bottom of my mod description have the AI disclosure sentence"). The last line of every mod's description, on CurseForge
  AND on Modrinth, is, in bold: **Made with AI. Vision and ideas are mine.** It matters most on CurseForge, which has no AI
  disclosure of its own, so the sentence is the only one there. On Modrinth it is in the description too, and the project's
  Disclosures settings have "Contains AI-generated content" on, with Code, Assets and Text ticked and the same sentence as the
  explanation (first done for CH: Rover, 2026-12-15). A new project or a rewritten description keeps both; never drop the line.
- **VR: every VR feature can be used in full with the controllers' joysticks and buttons** (the user, 2026-12-22, after
  playtesting Drone Swarm's tablet in a headset). Reaching out and touching things with the hand in the room (room-scale
  arm interaction) is never how a VR feature is worked: a screen, a menu, a tablet or a control is worked with the sticks
  and buttons, and a mod's VR code never requires the player to move their arms to a spot to use something. A gesture
  may raise or show a thing (tilting the tablet up), but what is done with it then is done with the sticks and buttons.
  Pointing the controller at a screen and clicking with a button, as with Vivecraft's own laser pointer in its menus, is
  fine (the user, 2026-12-22, after trying it: "I like how that is"); the arm is held where the player likes, never
  brought to the screen. An animation may still show the hand working the thing (the tablet's finger on the glass).
- **Rules and decisions are never kept only in Claude's memory** (the user, 2026-11-28). Anything important - a
  standing instruction, a rule, a decision, a hard-won gotcha - is written into the project files: a rule for
  every mod into this section of EVERY mod's `CLAUDE.md`, a rule for one mod into that mod's own `CLAUDE.md`,
  gotchas into its `notes.md`, backup and release rules into its `BACKUP_PROTOCOL.md`, plans and open items
  into its own docs. Claude's memory may hold a copy, never the only one. A change to this section is made in
  every mod's `CLAUDE.md` at once.
- **Everything about this mod lives in this project's own files** (the user, 2026-11-28): its docs, its backup
  and release protocol, its own backup script and push hook (`tools/backup.sh`, `tools/install-hooks.sh`), plans
  and notes are kept here, never in another mod's project, and a new document about this mod is made here. No
  mod's backups depend on another mod's files.
- **Testing (the user, 2026-11-28): every change is tested with a focused test written for it; the whole test
  suite is never run.** A mod's full automated run can take hours: for each change that needs testing, add a
  test scenario of its own (set up on its own, not on top of the whole suite's setup; in both ports when the
  change is in both) and run only that; if an older check may be affected, run that check's own scenario too.
  **Exception, only when the user says so for a change ("I'll test"):** compile, build, put the jars into the
  Prism instances (Minecraft closed) and give a numbered test list instead - for that change only.
- **Test games: muted (master volume 0), one at a time, never while the user plays.** Before starting one check
  `uptime`, a running Prism game (`pgrep -fl java | grep -i prism`) and other sessions' test games; while the user
  plays, ask first. After every run make sure its game closed: a Fabric client gametest can hang after
  `DONE failures=` with its window open (`pgrep -fl 'autotest.only|runClientGameTest|runGameTestClient'`; stop only
  your own; never filter out lines with "gradle" - test games run from Gradle's caches). On 10 Nov 2026 two test
  games beside the user's playtest pushed the load to 30 and lagged their game 12 s; on 27 Nov four hung test
  games piled up.
- **Backups and releases: check free disk space first** (`df -h ~`; warn the user if it is low) **and confirm a
  few minutes after writing that the files are still in OneDrive** (see `BACKUP_PROTOCOL.md`): on 26 Nov 2026,
  with the disk 98% full, OneDrive dropped backups and a release folder it had not uploaded yet.
- **Store pages:** CurseForge's description editor can show an OLDER saved copy for a few minutes after a save -
  confirm on the public page, never re-edit from an editor that loaded an older copy, never switch its mode
  (first rule above). CurseForge's file picker cannot be driven directly: patch `HTMLInputElement.prototype.click` to append the
  created file input to the page, upload into it, then restore the patch. A project's issue link (the "Issues"
  link on its CurseForge page) is set only on the legacy site, `legacy.curseforge.com/minecraft/mc-mods/<slug>/
  settings/issues` (Issue Tracker: External, the URL): the new console's Issues tab is greyed out and only links
  there. Uploads, publishing and anything posted publicly only with the user's approval.

## This mod

**The whole mod is being rewritten ("Reborn") on the branch `reborn`; `main` keeps the old mod.**
`REBORN_PLAN.md` holds the plan, the settled decisions, a full inventory of the old mod and the user's
specifics. Read it before any work on this mod. The current copy is the one on `reborn` (`git show
reborn:REBORN_PLAN.md` from any branch); the copy on `main` stopped being updated on 1 Dec 2026. **How the work goes (the user, 1 Dec 2026):** the user
describes one piece at a time; Claude writes it into `REBORN_PLAN.md`, codes it on `reborn`, runs focused
automated tests for it, then reports what was built and what the tests found. The user play-tests and
gives the next piece. Nothing the user has not described is redesigned on Claude's own initiative: the old
behaviour is kept until the user says otherwise. Fixes to the old mod on `main` only if the user asks.
**Standing rule for every piece: clean code, same result** (the user, 1-2 Dec 2026). Whatever is rebuilt -
abilities, legacies, items, inhibitors, chimaera, bestowal, everything under the hood - keeps what the player
experiences (what it does, how it feels, its numbers); only the code behind it is rewritten clean, simple
and robust. A different result only where the user asks for it or to fix a plain bug, and every such
difference is listed in `REBORN_PLAN.md` for the user to check in playtesting.

**Everything the player sees or does must work both in VR (Vivecraft, any 1.20.1 Fabric version) and without it**
(the user, 11 Dec 2026), and nothing may break when Vivecraft is absent. Something on the hand is a
`client/hand/HandEffect` (a flat-screen draw and a VR draw), a menu in front of the player a `client/vr/VrPanel`,
anything else asks `client/vr/Vr`; only `client/vr/VrLink` may name Vivecraft (REBORN_PLAN.md, piece 10).
Every change that touches VR adds what to try in the headset to `VR_PLAYTEST.md` (the user, 25 Dec 2026).
Your own body is drawn in first person (`client/body/OwnBody`, piece 21; in VR it is Vivecraft's body, which OwnBody
has Vivecraft show): something on the body is a model layer,
and if it should show on your own first-person body it implements `OwnBody.Shown` and leaves out the head and arms
while `OwnBody.drawing()`; every other layer is kept off it.

**notes.md is gotchas only, with exactly one exception.** Read it at the start of a chat and
after a context clear, before doing anything else - it holds gotchas and hard-won constraints,
things that look like bugs but are deliberate. Write to it only for those: non-obvious root causes,
"why not the obvious approach" decisions, big architectural choices. Never as a running progress
log.

**The exception is the "Last shipped changelog" section at the bottom** - the changelog from the
most recent backup, which tells the next backup where its commit range starts. It qualifies because
it is fixed-size and replaced wholesale each backup, never appended to. Never delete it during a
trim. It lives there rather than here because CLAUDE.md is loaded into context every session and
this is not needed every session.

The Backup/Release protocol is this project's own `BACKUP_PROTOCOL.md` (every mod in `IdeaProjects/`
keeps its own copy) - folder naming, timestamps, zip exclusions, the notes folder and this mod's
OneDrive destinations. Read it before backing up or cutting a release, rather than improvising a
convention for this project.

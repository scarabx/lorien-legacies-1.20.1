# Notes

Gotchas and hard-won constraints for this project - things that look like bugs but are deliberate,
non-obvious root causes, "why not the obvious approach" decisions, and big architectural choices.

**This is not a running progress log or a session diary.** Ordinary feature work that a future
session could fully understand by reading the current code gets no entry: new features, routine
fixes, renames, small additions. The test is whether a cold session would otherwise have to
re-derive or re-ask about it. When in doubt, leave it out - an entry that restates the code is
worse than no entry, because it dilutes the ones that matter and goes stale.

The "Last shipped changelog" section at the bottom is the one exception to that rule: it is a
fixed-size record, replaced wholesale each backup rather than appended to, and it is what tells the
next backup where its commit range starts. Never delete it as a progress-log violation.

## Flight (Avex, Intangibility) - `flight/LegacyFlight.java`

- **One authority for flight.** Only `LegacyFlight.tick` (PlayerEntityMixin, tick HEAD, both sides)
  touches `allowFlying`/`flying`. Effects must not set abilities themselves: the old code had Pondus,
  Tired, Pondus cooldown and Float each writing them every tick, which is what made Avex and
  Intangibility fight (Intangibility forced `flying` off when its grace ran out, so it needed the
  Intangifly "tag" effect to stand down). Intangibility only ever turns flight ON; it strips flight only
  that this class granted (`ownsFlight`), never another mod's, and never in creative/spectator.
- **Superman flight keeps `abilities.flying` true** and is "Avex + flying + sprinting". That is built
  only from state the server also has (effects, the flying ability from the client's packet, the
  sprint flag), so both sides agree without a custom packet. Two vanilla lines fight it, each hooked:
  `LivingEntity.tickFallFlying` drops the fall-flying flag every tick without an elytra (the old code
  re-sent a start packet every tick while sneak was held - the flicker), and `PlayerEntity.travel`'s
  flying branch clears the flag, so superman replaces `travel` for the tick.
- **Creative flight's jump/sneak climb is added to velocity in `ClientPlayerEntity.tickMovement`
  before `travel`.** Superman subtracts it again on the client, or holding jump would add ~1.35
  blocks/tick of climb at steady state.
- **Under `noClip`, `Entity.move` returns early and never updates `onGround`.** A stale `true` ended
  creative flight every client tick (vanilla's landing check) and gave flight ground friction, so
  Intangibility sets `onGround` false every tick, as vanilla does for spectators.
- **Never call client-only classes (`ClientPlayNetworking`) from common code** such as a PlayerEntity
  mixin: it runs on the server too and crashes a dedicated server. The old Avex tick did this.
- **Removing a registered status effect is safe for old worlds** on 1.20.1: Fabric remaps a world's
  saved registry in AUTHORITATIVE mode, so a missing entry is only a warning and the saved effect
  (stored by raw id in 1.20.1) loads as nothing. That is how Float and Intangifly were removed.

## Last shipped changelog

The `changelog.md` from this project's most recent backup, verbatim - replaced wholesale each
backup, never appended to. It is a record, not a source: the next one is written fresh from the
commit range. Its purpose is that the last backup's range is knowable from this project alone,
without opening OneDrive or unpacking a zip. See this project's `BACKUP_PROTOCOL.md` for the routine.

_No backup recorded yet. Its starting point is the range line at the top of the
`changelog.md` inside this project's most recent backup folder in OneDrive._

```
26_11_29_08_50 - changes in eb96bf1..db33736

CLAUDE.md: a new first rule in the "Rules for every mod" section (the user, 2026-11-29). On CurseForge, Markdown and WYSIWYG are two different editors, for a project's description and for a file's changelog alike: switching between them either way converts the text, breaks it and loses information. Edit only in the mode the text is stored in, never touch the mode dropdown, reload if a page shows the other mode, and check the text after saving. The "Store pages" rule now points to it. The same rule is also in the user's global CLAUDE.md.

The jar was built fresh from this code (./gradlew remapJar --rerun) before zipping.
```

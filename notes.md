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
26_12_01_12_08 - changes in db33736..ae44e8f

Avex flight is reworked.

- Double-tap jump to take off, just like creative flight, and double-tap again to stop flying. Touching the ground also ends the flight. The old start (hold sneak and jump) is gone.
- While flying, W flies creative style: you hold your height, and jump and sneak take you up and down.
- Sprint while flying for superman flight: the superman pose, flying fast wherever you look (up to 30 blocks a second). Let go of W to drop back to creative-style flight. The pose no longer flickers on and off.
- No fall damage while you have Avex. If you get Tired or inhibited mid-flight, the flight cuts out and you slow-fall until you land.

Intangibility and Avex now work together on their own. Whichever flight you are in, creative style or superman, carries straight through solid blocks, and Avex keeps you flying after Intangibility's 5 second grace period. Intangibility's "W pushes you where you look" movement still works when you do not have Avex.

Removed: the Float (hover) and Intangifly abilities and their entries on the radial menu's Movement page, which now holds only Teleport. Worlds where either was switched on load fine; the effects are simply gone.

Fixed: Avex could crash a dedicated server.

The README and /ll modhelp describe the new flight.

The jar was built fresh from this code (./gradlew remapJar --rerun) before zipping.
```

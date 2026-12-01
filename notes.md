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

## Reborn (branch `reborn`): names, data, no effects

- **The code uses Mojang's names** (`loom.officialMojangMappings()`), not Yarn, so it matches 26.x and
  NeoForge. Old notes, commits and the `pre-reborn` code use Yarn names (`PlayerEntity`, `noClip`,
  `tickFallFlying`); the same things are `Player`, `noPhysics`, `updateFallFlying` here.
- **No status effects anywhere, by the user's decision.** Legacies, switches and stamina are `LegacyData`
  on the player (PlayerMixin), saved under `lorienlegacies` by string id. Ids the build does not know are
  KEPT, not dropped: a dev build that lacks a legacy for a while must not erase it from a world.
- **Vanilla effects a legacy "gives" are faked at the vanilla checks** (`ability/VanillaEffects`): the
  `hasEffect(...)` calls in `LivingEntity.travel/aiStep/hurt`, `LightTexture`, `FogRenderer` and
  `GameRenderer.getNightVisionScale` are wrapped (MixinExtras `@WrapOperation`, so other mods' wraps
  still compose). That gives the exact vanilla physics and numbers (Slow Falling, Dolphin's Grace, Fire
  Resistance, Night Vision) without an effect. Speed V and Strength V are transient attribute modifiers
  with the effects' own numbers; slowing mobs is a transient modifier too (`Afflictions`), never saved.
- **`Level.isRaining()` / `isThundering()` are the VISIBLE rain and thunder levels**, which take seconds
  to build up after the weather is set. Weather control reads `getLevelData()` instead; the old mod read
  the visible levels, which is why its README told players to wait between Rain, Thunder and Clear.
- **Server-to-client sync happens at the end of the server tick** (`ServerNetwork.flush`): a full record
  when `dirty`, otherwise stamina only when it moved. The client stores the copy on its own player, so
  shared code (flight, Accelix, the menu) reads `Legacies.data(player)` on either side. The client
  makes a new player object on join, respawn and dimension change, so each of those resends the record.

## Flight (Avex, Intangibility) - `flight/LegacyFlight.java`

- **One authority for flight.** Only `LegacyFlight.tick` (PlayerMixin, tick HEAD, both sides)
  touches `mayfly`/`flying`. Nothing else may set abilities: the old code had Pondus, Tired, Pondus
  cooldown and Float each writing them every tick, which is what made Avex and Intangibility fight.
  Intangibility only ever turns flight ON; it strips flight only that this class granted (`ownsFlight`),
  never another mod's, and never in creative/spectator.
- **Superman flight keeps `abilities.flying` true** and is "Avex + flying + sprinting", built only from
  state both sides have (the legacy data, the flying ability, the sprint flag), so they agree without a
  packet of its own. Two vanilla lines fight it: `LivingEntity.updateFallFlying` drops the fall-flying
  flag every tick without an elytra, answered by Fabric's `EntityElytraEvents.CUSTOM` (no mixin), and
  `Player.travel`'s flying branch clears the flag, so superman replaces `travel` for the tick
  (PlayerMixin). When superman ends, that same flying branch drops the pose by itself.
- **Creative flight's jump/sneak climb is added to velocity in `LocalPlayer.aiStep` before `travel`.**
  Superman subtracts it again on the client, or holding jump would add ~1.35 blocks/tick of climb.
- **`Player.tick` sets `noPhysics = isSpectator()` at its start**, so Intangibility sets `noPhysics`
  right after that assignment (an injection at the PUTFIELD), not at tick HEAD.
- **Under `noPhysics`, `Entity.move` returns early and never updates `onGround`.** A stale `true` ended
  creative flight every client tick and gave flight ground friction, so Intangibility sets `onGround`
  false every tick, as vanilla does for spectators.
- **A cut flight (exhausted, or Avex switched off) is judged against `wasFlying`, the flying state at
  the end of the previous tick.** The server's "not flying any more" packet can reach the client before
  the client's own tick sees the cut; judged on the current ability the client then missed the cut and
  fell at full speed while the server slow-fell (the `flight` autotest caught it).
- **Never call client-only classes from common code** such as a Player mixin: it runs on the server too
  and crashes a dedicated server. Client code lives only in `client/` and `mixin/client/`.
- **Removing a registered status effect is safe for old worlds** on 1.20.1: Fabric remaps a world's
  saved registry in AUTHORITATIVE mode, so a missing entry is only a warning and the saved effect
  (stored by raw id in 1.20.1) loads as nothing.

## Autotest (`src/autotest`)

- **Scenarios: `data`, `stamina`, `radial`, `flight`, `abilities`** (`./gradlew runAutotest
  -PautotestOnly=<a,b>` on Temurin 17). Screenshots land in `run-autotest/screenshots/`; a screenshot
  taken in a step shows the frame drawn BEFORE that step's changes, so take it a few ticks later.
- **`saveAndReload` quits through `Minecraft.clearLevel`, which runs client ticks of its own while the
  server stops**; the harness's `busy` flag keeps its tick handler from running inside that.
- **A NoAI mob does not move at all**, not even from a push (`isEffectiveAi` gates `travel`); the
  ability tests use plain pigs. The player's eye is 1.62 up: looking level passes over a pig.

## Last shipped changelog

The `changelog.md` from this project's most recent backup, verbatim - replaced wholesale each
backup, never appended to. It is a record, not a source: the next one is written fresh from the
commit range. Its purpose is that the last backup's range is knowable from this project alone,
without opening OneDrive or unpacking a zip. See this project's `BACKUP_PROTOCOL.md` for the routine.

_No backup recorded yet. Its starting point is the range line at the top of the
`changelog.md` inside this project's most recent backup folder in OneDrive._

```
26_12_01_13_20 - changes in e9f87c2..ba9814f

The rewrite has started, on its own branch, reborn. The main branch still holds the old mod unchanged; this backup is of the rewrite.

Legacies are no longer potion effects. Each player's legacies, switched-on abilities and stamina are kept with the player: through death, other dimensions, and saving and loading the world. A Totem of Undying or milk can no longer take them away, and abilities no longer remove your own potions. Every ability works and feels as before.

Cooldowns are gone. Instead there is stamina: a blue bar like the experience bar, above your armor and hunger, that appears as soon as a legacy uses it. Harder things cost more (superman flight more than hovering, moving a cow more than an item, a long teleport more than a short one). At zero you are exhausted and your legacies stop until the bar is back to 20. The low-health Tired cycle is gone too.

The radial menu is new: diamond buttons on rings, every legacy you have on one screen, each legacy in its own direction with its abilities next to it. Hold R and steer with the mouse (the camera stays still and you keep walking), let go to choose, or left-click to choose several at once. Abilities you have switched on glow, and the middle shows your stamina.

Also:
- Accelix, Avex, Noxen, Regeneras and Submari can now be switched off and on in the menu.
- Sturma's weather is one button that steps clear, rain, thunder and back to clear, with no waiting between steps.
- Telekinesis Move now lets go properly: things you held fall again.
- Kills made with abilities now count as yours.

Not in this branch yet: items, inheritance items, inhibitors, chimaera, and getting legacies through stress. For testing, an operator gives legacies with /ll legacy add <player> <legacy|all>.

The jar was built fresh from this code (./gradlew remapJar --rerun) before zipping.
```

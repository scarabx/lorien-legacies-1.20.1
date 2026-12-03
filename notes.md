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

## Radial menu and its art

- **A GUI texture drawn with smoothing (`setFilter(true, ...)`) wraps at its edges**: anything touching
  one edge of the image bleeds in as a thin line at the opposite edge. `tools/gen_icons.swift` keeps every
  icon inside a 5% clear border for that reason (Flaming Hands' forearm showed a line above its flame),
  and fades glow out before its 512 px canvas's edge (`softenBorder`), or glows and rays end in a hard cut.
- **The icons are painted, not drawn: `tools/gen_icons.swift`** (`swiftc -O tools/gen_icons.swift -o
  build/gen_icons && build/gen_icons [names]`; names also write 512 px copies to `build/icons_big/`).
  Core Graphics only makes masks; every pixel is worked out in floats (noise, a height map lit from the
  top left, a fire shader). Swift because pure Python per-pixel work at 512 px is far too slow;
  Core Graphics alone gave the "sharp, perfect" vector look the user rejected.
- **Noise in a height map makes a soft thing look like crumbly rock.** Clouds first took their height
  from the same noise as their wispy edge and came out as stone; their height is now a soft maximum of
  ball-shaped puffs (each with smaller billows on top), and noise only touches the edge and the colour.
- **The faint end of a colour ramp spreads wide**: a fire or trail ramp whose lowest stop is a dark colour
  with some alpha paints a dirty haze over the whole area the noise reaches (the speed icon showed a
  dark square). Keep the faint stops bright, limit the noise to near the shape, and subtract a little
  from exponential glows so they end inside the picture.
- **`RadialMenu.isOpen()` is input, `isVisible()` is drawing.** The menu stops taking the mouse the moment
  R is let go, but keeps drawing while it fades back into the centre; the crosshair, the mouse hook and
  the click rules all ask `isOpen`.
- **The stamina bar is the game's own experience bar, recoloured at every resource reload**
  (`StaminaBarTexture`, a DynamicTexture): copying Mojang's pixels into the mod's files was avoided on
  purpose. In 1.20.1 the bar lives in `textures/gui/icons.png` (y 64 empty, y 69 full); 1.20.2 and later
  (so both ports) split it into the sprites `hud/experience_bar_background` and `_progress`, read from the
  GUI atlas instead. `NativeImage.getPixelRGBA` returns ABGR (red in the lowest byte) despite its name.
- **macOS's `afconvert` reads Ogg Vorbis but cannot write it** (every variant fails with 'fmt?'), and
  Minecraft plays nothing but Ogg Vorbis. A sound made from scratch needs `oggenc` (vorbis-tools, installed
  with Homebrew on 3 Dec 2026 with the user's OK). A synthesized hum is far louder than a click at the same
  peak (sustained energy): compare loudness against a vanilla sound decoded with `afconvert` before
  choosing the `sounds.json` volume.

## Autotest (`src/autotest`)

- **Scenarios: `data`, `stamina`, `radial`, `centre`, `flight`, `abilities`** (`./gradlew runAutotest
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
26_12_03_19_15 - changes in 8ac97cd..4c81fa9

Every icon in the radial menu has been repainted from scratch: realistic, flowing and natural instead of clean vector shapes. Fire is real flickering fire whose irregular tongues reach up (Lumen, Fireball, Flaming Hands, Human Fireball, the explosion). Clouds billow (Sturma, Weather), ice is frosted and cracked (Glacen and its four abilities), stone is rough, energy swirls, and the wing is feathered. Every icon is softly lit, with a soft dark edge so it reads on any background.

The menu's hum is made from scratch instead of using Minecraft's Respawn Anchor sound, and it is about as loud as the old sound was.

With the pointer on nothing, the menu's centre shows your stamina as a number drawn like the experience level: bold digits with a dark outline, in the stamina bar's blue, a size larger, and red while exhausted. There is no circle round it.

The jar was built fresh from this code (./gradlew remapJar --rerun) before zipping.
```

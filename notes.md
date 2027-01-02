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
  one edge of the image bleeds in as a thin line at the opposite edge. `tools/gen_icons.py` keeps every
  icon inside a clear border for that reason (Flaming Hands' forearm showed a line above its flame).
- **The radial menu's icons are line icons, by the user's choice (4 Dec 2026), drawn like the Drones
  mod's remote buttons**: `tools/gen_icons.py`, Pillow vector shapes drawn four times larger, then shrunk.
  Outlines only, coloured by what they show, with a thin dark edge under every line for any background.
  Two richer styles came first and were turned down for these icons as "too extravagant": soft shaded
  vector icons, and a pixel-by-pixel painted set (a Swift noise and lighting painter, since removed).
  This is the user's current choice for the radial menu's icons only. It is not a rule for the mod's
  other art (items, blocks, entities, particles, store pages), and the user may change it.
- **Pillow's `joint="curve"` leaves pinholes** in thick lines, which showed as dark specks through the
  dark edge. `Icon.line` draws a disc at every point instead (round joins and ends).
- **A line whose colour changes along it is one `flowing_line`, never several coloured pieces** (Ximic's
  infinity): every layer gets its own dark edge, so pieces in separate layers would each lay a dark seam
  over the end of the one before.
- **A dash's round ends eat into its gap**: gaps shorter than the line's width close up into a
  notched solid line (Novis's dashes did). Keep gaps wider than the line.
- **Shapes that overlap are outlined as one** (`Icon.outline`: the band along every shape's edge minus
  each shape shrunk by half the line), so a hand or a cloud has no lines inside it. The shapes must
  overlap by more than a line's width, or a seam shows.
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

## Lumen's fireball (piece 5) - `ability/FireballCast`, `ability/Incineration`, `client/fire`

- **A core shader's own `blend` (its json) overrides the RenderType's transparency, unpredictably.**
  `BlendMode.apply` re-applies the json's blend only when a different BlendMode was applied last, so a
  RenderType that pairs vanilla's eyes shader (json: srcalpha, 1-srcalpha) with its own blend sometimes
  gets one, sometimes the other. That is why the fire has a shader of its own (`shaders/core/fx.json`)
  whose json blend IS the premultiplied ONE, ONE_MINUS_SRC_ALPHA.
- **Mod core shaders load through Fabric's `CoreShaderRegistrationCallback`** (namespaced ids work only
  there). Extra textures for a shader (the ash shader's Sampler3-5) are bound in the RenderType's texture
  shard with `RenderSystem.setShaderTexture(i, ...)`: `VertexBuffer` binds `Sampler0..11` from those.
  Units 1 and 2 are the overlay and the lightmap, so `MultiTextureStateShard` (units 0, 1, 2...) cannot.
- **A burned mob must be marked, and the clients told, BEFORE `hurt`.** The Incinerate packet goes out
  first so every client knows before the damage and death packets arrive (no red flash, no tipping over);
  the mob is set silent so `hurt` plays no hurt or death cry; its knockback is zeroed after. If it
  survives (a totem, another mod) all of that is undone.
- **`PlayerRenderer.renderHand` (the first-person arm) calls `setupAnim`**, so the third-person arm pose
  (HumanoidModelMixin) would bend the first-person arm too; `HandFire` sets `drawingFirstPerson` around
  its own first-person draw to keep the pose out.
- **The fire is drawn at `WorldRenderEvents.LAST`, not `AFTER_TRANSLUCENT`.** The fire writes no depth
  (soft, see-through flames), so anything drawn after it lays over it: at `AFTER_TRANSLUCENT` the clouds
  (drawn next) sliced straight through the smoke wherever a cloud lay behind it (the autotest's range is at
  cloud height), and with Fabulous graphics the water layer, composited later, covered a fireball flying over
  a lake. Drawn last, clouds in front hide it and nothing behind it covers it; rain in front of a fireball
  is drawn under it, which is hard to see.
- **A dead iron golem has no health, so vanilla draws its "badly cracked" layer**
  (`IronGolemCrackinessLayer`); on the molten body that came out as black squares all over the iron, so
  the melt skips that layer.
- **A dead mob is drawn with zero limb swing** (`LivingEntityRenderer` passes 0 for a mob that is not
  alive), so a burned body's pose is taken when the Incinerate packet arrives and fed back to
  `prepareMobModel`/`setupAnim`; otherwise it would snap to standing straight the moment it burned.
- **A grown ball's wake smoke must not grow with it** (piece 6). Seen from behind, the wake lies along
  the line of sight straight into the burst, so wide wake smoke stacked up in front of the blast as a dark
  smudge in its middle. The wake's smoke widens only by the square root of the size.
- **A see-through flame over a bright sky turns pink** (piece 7): premultiplied red-orange light plus
  the blue sky showing through its low alpha reads salmon or lavender. The flowing flames
  (`gen_fire.py` `flow_pixel`) are dense, alpha 0.55 to 0.95 through the body with a thin soft edge,
  and hotter-coloured at the edges, so they read orange.
- **The fire sheet is 1024 px**: the old 64-pixel cells in its top-left quarter, the 128-pixel flowing
  flames (16-frame loops) in its right half (`FireRender.cell` / `FireRender.flow`), and since piece 28 the burning
  blocks' blaze loop in its bottom-left quarter (`Flames.BLAZE`, frames 32 and on, which `FireRender.flow` maps there;
  the sheet is full now). The flowing loops scroll two noise layers half a loop apart, each fading out before it jumps
  back, so they have no seam; anything else that moves in them (a point licking up and down) must be a whole number of
  beats over the loop.
- **Two parts of the fire sheet are painted by `tools/fire/FirePainter.java`, not gen_fire.py** (piece 29): the blaze
  quarter and the tongue row. gen_fire.py still paints its old versions there, so running it alone brings them back:
  run the Java painter after it, every time. Its loops are seamless because every noise is periodic and scrolls a whole
  number of its periods over the loop (the blaze also across its width); change a speed only in whole periods.
- **`tools/gen_fire.py` needs Homebrew's Python** (`/opt/homebrew/bin/python3`, which has Pillow); the system's
  `/usr/bin/python3` has none. The whole sheet takes about a minute and a half (`gen_fire.py fire_fx`).
- **Burning blocks (piece 14, `ability/BlockFire`): drops from what a turned block held up cannot be
  stopped by `setBlock` flags.** `Level.markAndNotifyBlock` passes `flags & -34` to the neighbours' shape
  updates, clearing `UPDATE_SUPPRESS_DROPS`, so a torch, carpet or flower popping off its burned support
  always drops. `BlockFire.burnPopped` burns to ash every item entity next to the turned block with
  `tickCount == 0` (born this tick: the world tick ends after the entities have ticked).
- **A waiting or burning block is "gone" only when it is another block, never when its state changed.**
  Fences, panes, walls, stairs, grass (`snowy`), redstone and double chests change state as their
  neighbours burn away or the snow above melts; comparing states left them standing forever.
- **Players burn to ash (piece 27): vanilla's player death differs from a mob's in several places.**
  `LocalPlayer.tickDeath` overrides LivingEntity's (it takes the body away at 20 itself), so the own client's
  hold-until-burst is `mixin/client/LocalPlayerMixin`, not LivingEntityMixin. Player hurt and death cries ignore
  `setSilent` (`Player.playSound` plays regardless), so `PlayerMixin` returns no hurt/death sound while burning.
  The Incinerate packet goes to the player themself too: `PlayerLookup.tracking` leaves out the entity's own player.
  The hurt shake and death roll are `GameRenderer.bobHurt` (cancelled while your camera entity burns).
  **A player's items drop at the death, not held to the burst** as mobs' are: holding them on a body that a respawn,
  logout or save can take away early risks losing or duplicating them; keepInventory applies as on any death.
  A respawn makes a new ServerPlayer/LocalPlayer with the **same entity id**: `FireFx.BODIES` is keyed by id, so every
  lookup checks `Incineration.kind` first (the respawned player is NONE). When the dead body is taken away (now at
  26, vanilla 20) the server untracks every entity for that player, so mobs vanish behind the death screen: vanilla.
  **lumen_fire's message needs a name** (`%2$s`): with no thrower and no kill credit it printed raw "%1$s ... %2$s",
  so a burning block with no thrower uses `lumen_burning` ("burned to ash").

## Glacen's Cryokinesis (piece 22) - `ability/Glacen`, `ability/Freezing`, `client/ice`

- **The frost hit must cancel the game's own hit.** `AttackEntityCallback` runs before vanilla's `hurt`, so a hit
  that encases would at once be followed by the game's damage, which breaks the ice (`Freezing.onHurt`: any hurt
  shatters an encased mob). `Glacen.onAttack` returns true and the callback returns FAIL on the server.
- **Freezing's deaths share Incineration's death byte** (SHATTERED 3, IMPALED 4, FALLEN 5, FROZEN 6 beside ASH and MOLTEN), so
  everything already keyed to "kind != NONE" works for them too: a slime does not split (SlimeMixin), no red flash
  (`BodyRender.noOverlay`), the death timeline is ours (`LivingEntityMixin.tickDeath`). An impaled body is let go as
  FALLEN with `deathTime` set to 0 on both sides, so the game's own tip-over and poof run, without a split; the
  client must zero `deathTime` too or the body snaps flat (it counted up while hanging).
- **The shatter and impale kills use their own damage type (`glacen_ice`), which `onHurt` ignores**: otherwise the
  killing `hurt(MAX)` on an encased mob would shatter it again inside its own shatter.
- **Only something that strikes breaks the ice (a source with an entity, or an explosion).** Burning, lava, falls and
  drowning are `hurt` calls too: a zombie frozen in the sun shattered by itself a second later. The encased tick also
  clears fire, since a zombie in the sun sets itself alight every tick in `aiStep` (which still runs while encased;
  only `serverAiStep` is stopped).
- **The frost hand's hit on a mob in ice shatters it only `STRIKE_TICKS` later** (`Freezing.strike`): the left
  click of a left and right click together is a real attack that reaches the server first, and shattering at once
  left the impale nothing to impale. The impale clears the pending strike. Other hits still shatter at once.
- **A mob frozen to death keeps `encased` > 0 while dead** (kind FROZEN): the client keeps drawing its ice and holding
  its pose until `tickDeath` lets it go; `onHurt` ignores dead bodies so a hit on the corpse does not shatter it.
  A mob's `encased` is `FOREVER` (it never counts down to a thaw); only a player's counts down.
- **Icicles hit with the vanilla `thrown` type**, not `glacen_ice`, so they do break encased ice. Three icicles on
  one mob do one icicle's damage (the invulnerable ticks): the fan is a wider cone, not more damage (the user).
- **The ice is drawn after the world with Lumen's fx type (no depth write), depth-tested against the world**: the
  mob inside the block and the body on the spike hide the ice behind them, so the spike reads as going through.
  Blood on a spike is drawn after the ice, and is the same jagged spear 5% fatter (`Frost.spearShape`'s `inflate`,
  the same seeds): a smooth coat over a jagged spear would let the spear's corners poke through it.
- **The tutorial's stage is turned any way to the camera**: the ice block is built in the stage's own space and each
  corner taken to the camera's (`Frost.block` with a `Space`); building it from camera-space corners sorted into a
  box breaks at any turn but a right angle.
- **`IceFx.lightAt` is full light for a player not in the world** (the tutorial's figure stands at scene
  coordinates, which can be underground in the real world).

## Stone does not burn; the burning hand smelts (piece 25) - `ability/Scorch.fireproof`, `ability/OreSmelting`

- **"Stone and its kin" is the pickaxe tag** (`BlockTags.MINEABLE_WITH_PICKAXE`), plus gravel, sand and concrete
  powder: 1.20 has no block materials any more, and the pickaxe tag catches stone, bricks, concrete, terracotta,
  ores, metal and other mods' stone without a list. Packed and blue ice are in it too, so the ice check (melt) must
  stay before `fireproof` in `Scorch.turn`.
- **A smelt never refuses for a short bar**: `Stamina.spend` always pays (overexertion takes health, or you are
  exhausted), as for every use. Don't test "too little stamina, nothing happens".
- **A furnace's experience can't be summed from orbs exactly**: `ExperienceOrb.award` merges equal orbs dropped
  together into one with a count (no getter). The test counts only the guaranteed whole part.
- **"Error loading class: me/jellysquid/mods/sodium/..." in the log without Sodium is expected**: it is the
  optional `SodiumLightMixin` (piece 24) being skipped. Harmless.

## Fire's light (piece 24) - `client/light/FireLight`, `client/fire/LumenLight`

- **Indigo builds the world's blocks, not the game's mesher.** Fabric API's Indigo renderer has
  "always-tesselate-blocks" on by default, so every solid block of every chunk is built by Indigo, which reads light
  through its own copy of the game's light function (`AoCalculator.getLightmapCoordinates`, reading
  `getBrightness(BLOCK/SKY)` itself). A hook on `LevelRenderer.getLightColor` alone lit only water, particles and
  block entities: the test's numbers were right and the room stayed dark. Hence two hooks: `LevelRendererLightMixin`
  and the optional `IndigoLightMixin` (`@Pseudo`, `require = 0`, method by name only, so it is skipped quietly
  without Indigo).
- **Sodium reads light a third way**: `LightDataAccess.compute(x, y, z)` asks the world slice for BLOCK and SKY light
  itself (neither of the two hooks above). `SodiumLightMixin` raises the argument of its `packBL(int)` call
  (`@ModifyArg` with MixinExtras `@Local` for x, y, z; `@Pseudo`, `require = 0`). Package `me.jellysquid` is Sodium
  0.5 (the last for 1.20.1); 0.6+ moved to `net.caffeinemc` and is not for 1.20.1. Sodium overwrites the vanilla
  `setSectionDirty`, so FireLight's redraw call works unchanged. Its particles and entities still use the vanilla
  light calls. Test with `-Psodium` (build.gradle, Modrinth maven `mc1.20.1-0.5.13-fabric`: the version name has
  "-fabric" on the end).
- **The light map is replaced whole, never changed in place**: chunk meshes are built on worker threads that read it
  while the client tick rebuilds it. Sections are redrawn only when the set of (block-snapped) sources changes, so a
  fire that stays in its block costs nothing.
- **The test measures the blast at the planks it hits, not where the client last saw the fireball**: that lags a
  block or two behind, and reading round it gave 11-13 for a flash of 15 in some runs.
- **Light counts with the test's screenshot brightness, not only `FireLight.at`**: the first test passed every
  number while nothing on screen changed (the Indigo gotcha above). Keep the brightness checks.

## Telekinesis's Grab (piece 23) - `ability/Telekinesis`, `client/telekinesis`

- **The hold puts the held thing back after its own tick, then moves it**: entities tick in `ServerLevel.tick`, the
  player's `doTick` (where `Telekinesis.tick` runs) comes later, from the connection tick. So the thing's own walking,
  flying and gravity are undone by `setPos(hold.placed)` and it is `move`d from there, colliding. No NoGravity flag,
  no "held" tag: nothing about a hold is kept on the entity, so a logout, crash, unloaded chunk or dimension change
  mid-hold leaves an ordinary thing that falls.
- **Never set NoGravity on the server for a hold**: `Entity.saveWithoutId` writes `isNoGravity()` into the "NoGravity"
  tag, so a thing saved mid-hold would float forever (the old Move did this). The floating between the server's
  moves is client-only: `EntityClientMixin` answers `isNoGravity` true only when `level().isClientSide()`. That check
  matters: on the integrated server the server's entity has the same id as the client's.
- **A held player moves on their own client**: the server cannot place them; it sends the speed to go at
  (`setDeltaMovement` + `hurtMarked`), checks their actual move next tick for a slam, and
  `ServerGamePacketListenerImplMixin` zeroes `aboveGroundTickCount` so the held player is not kicked for flying.
- **The scroll wheel and Vivecraft's grips are one hook**: Vivecraft's `MCVR.changeHotbar` calls
  `Inventory.swapPaint`, the same method the mouse wheel calls, so `InventoryMixin` on `swapPaint` takes both.
- **The mouse's push and pull is flat-screen only**: in VR Vivecraft feeds the hand's turning into
  `MouseHandler.accumulatedDX/DY`, so taking `accumulatedDY` there would push the held thing whenever the hand
  turns. VR pushes and pulls with the turning stick's up and down instead (`VrLink.turnStickY`, read by reflection
  from Vivecraft's `vivecraft.key.rotateAxis` action; Vivecraft only uses its X).
- **The haze copies the main target at `WorldRenderEvents.LAST`** (a blit into a `TextureTarget`, then
  `main.bindWrite(false)`): a shader cannot read the target it is drawing into. In VR LAST runs once per eye, into that
  eye's target, so the copy is resized to whatever is bound.
- **A Telekinesis right click cancels the game's own** (`MinecraftMixin` on `startUseItem`): vanilla's use runs in
  `handleKeybinds`, before `ClientInput`'s end-of-tick, so without it a grabbed villager would also open its trades.
  Only when Telekinesis takes the click: at nothing grabbable the right click stays the game's (eating, placing).
- **A slam is hurt by last tick's real speed, not by this tick's push** (`Hold.lastMoved`): a thing pressed still
  against a block and pushed on (or turned on) has a big step every tick and no real speed; hurting by the step hurt
  it every tick for nothing. And a blocked thing's wanted place is reset to where it is (distance, height and
  bearing), or the push stored up flings it when it comes free. `move()` never ends inside a block, but a thing
  already overlapping one can be moved on through, so `carry` undoes any move that ends inside a block.
- **The hum keeps its pitch at 1**: a pitch rising with speed sounded like a motorbike revving (the user, 26 Dec
  2026). Speed is a second loop of the same note, fuller (`telekinesis.hum_swell`), faded in under it; the two loops
  are the same note at pitch 1, so they never beat against each other. Your own hold's hum has no distance fade
  (`Attenuation.NONE`, still placed at the held thing): at 16+ blocks a faded hum was silent.
- **Test steps with a delay of 1 run every second tick** (the delay is the ticks skipped): the test's "0.4 a tick"
  mouse push was really 0.2, too slow to hurt. A step a tick is a delay of 0.

## Stamina settings and overexertion (piece 8) - `stamina/Stamina`, `stamina/StaminaSettings`

- **`setHealth` still shakes the client's screen.** Every health drop the server sends goes through
  `LocalPlayer.hurtTo`, which plays the hurt shake (hurtTime 10) and blinks the hearts unless the client's
  `flashOnSetHealth` is false. Overexertion lets one payment each half second shake (as damage that keeps coming)
  and sends `Packets.Overexerted` before the others, which turns that off for the next health heard
  (`mixin/client/LocalPlayerAccessor`); a shake on every tick's payment never finished (the jitter). The game itself turns it off once on joining, so a test
  of a single payment right after a world opens passes by luck: test several payments in a row (28 Dec 2026).
- Overexertion pays with `setHealth`, never `hurt()`: a hurt would give the player half a second of
  invulnerability per payment (flying while overexerting would make them immune to bullets), plus a flash,
  knockback and armour taking it. Regeneras uses `spendForHealing` (never overexerts): healing paid in
  health would be a free heal loop at the floor. With overexertion on it must not exhaust either: it
  heals on the tick after overexertion takes health, and exhausting you there ended overexertion after
  one payment (the user's playtest, 5 Dec 2026: "no damage", "super little xtra use"). So at an empty bar
  it just stops healing.
- Impenetrable Skin blocks at `Player.hurt` HEAD, before vanilla's half-second hit window, so it pays for
  every bullet of a burst, even those the window would have ignored (GVCR3 squads: 6-12 stamina a second).
  Not changed yet: the user wants it fixed later ("The Skin fix", REBORN_PLAN.md "Order of work").
- GVCLib bullets (`EntityBBase`) override `onHit`, call `super.onHit` and then hurt the target themselves:
  our `Projectile.onHit` bounce mixin cancels only the super call, so against Skin they bounce AND still
  hit (Skin then blocks the hit and pays for it).
- Tests: overexertion is on by default, so an empty bar no longer exhausts; a test of the empty-bar path
  turns it off (`LorienAutotest.overexertion(false)`, `StaminaSettings.load()` after). A test that sets the
  bar empty must also set `lastDrainTick` to now, or the bar starts coming back before the click.

## Autotest (`src/autotest`)

- **Scenarios: `data`, `stamina`, `radial`, `centre`, `art`, `flight`, `abilities`, `hum`, `drain`, `fireball`,
  `bigfireball`, `handfire`, `freepassives`, `overexertion`, `charring`** (`./gradlew runAutotest
  -PautotestOnly=<a,b>` on Temurin 17). Screenshots land in `run-autotest/screenshots/`; a screenshot
  taken in a step shows the frame drawn BEFORE that step's changes, so take it a few ticks later.
- **Steps run on client ticks, which drift from server ticks** (a server tick can run 0 or 2 of a
  step's `server(...)` actions). For anything counted per tick (a hit every 6 ticks, where a ball was on
  its last tick) set `LorienAutotest.serverTick`, a watcher run at the end of every server tick; clear it
  after.
- **`saveAndReload` quits through `Minecraft.clearLevel`, which runs client ticks of its own while the
  server stops**; the harness's `busy` flag keeps its tick handler from running inside that.
- **A sound listener (`SoundManager.addListener`) still hears sounds in a muted test game**: only the
  master volume is 0, and `SoundEngine.play` skips a sound for zero volume using the sound's own category
  volume, not the master's. That is how the `hum` scenario counts the menu's hums.
- **A screenshot stalls the client while the integrated server runs on**, so after a few shots the
  server can be several ticks ahead of the client: compare a timed server state (the fireball's cast)
  BEFORE taking shots, never after. `hideGui` (F1) hides the first-person hand too, so shots of the hand
  keep the HUD on.
- **The test world loads only once the game's first resource load has finished** (`mc.getOverlay()`
  null): loaded earlier, block updates fail on the client ("modelGroups is null") and are lost.
- **A NoAI mob does not move at all**, not even from a push (`isEffectiveAi` gates `travel`); the
  ability tests use plain pigs. The player's eye is 1.62 up: looking level passes over a pig.
- **`SCENARIOS` is `Map.ofEntries`**: `Map.of` takes at most 10 pairs.
- **Never compile while a test game runs**: the game loads the mod's classes lazily from `build/classes`, and a
  `compileJava` mid-run made every class first touched afterwards fail with NoClassDefFoundError (the tutorial, 26
  Dec 2026). Edit freely, compile once the game has closed.
- **A player who just joined cannot be hurt for 60 ticks** (`ServerPlayer.spawnInvulnerableTime`): a scenario run on
  its own reaches its first `hurt` sooner. The bestowal test zeroes it before each hurt.
- **The range floats in the sky**: a camera spot off its floor and pad needs the player flying, or the
  player falls out of the shot (the `bigfireball` scenario lets them fly for its camera spots).

## VR (Vivecraft) - `client/vr`, `client/hand`

- **Only `client/vr/VrLink` may name Vivecraft, and only by reflection.** That is what lets one jar work with no
  Vivecraft and with every 1.20.1 version of it (the official API exists only from 1.3.0; `Internals` covers
  1.0 to 1.2.5), and keeps a port to that one file. Any failure there turns VR off, never the mod.
- **Vivecraft replaces `ItemInHandRenderer.renderArmWithItem` at HEAD (mixin priority 999)**, so in VR a normal
  inject there never runs: the fireball was invisible on the hand. What is on the hand is drawn at
  `WorldRenderEvents.LAST` at the tracked hand instead (`HandEffects.drawInVr`). `VrBareHandMixin` is priority 900
  to run before Vivecraft's.
- **Vivecraft renders the HUD once into a picture it hangs on the wrist**, so nothing in `HudRenderCallback` can be
  in front of the player; the world is drawn once per eye (and mirror), `LAST` firing in each.
- **In VR the player's rotation is NOT where they look**: Vivecraft turns the player towards the hand's crosshair
  (which is why thrown balls fly where the hand points). Where they look is `Vr.head()`.
- **Vivecraft feeds its hand's turning into `MouseHandler.accumulatedDX/DY`**: the menu ignores mouse movement in VR.
- **The VR menu (`VrPanel`) moves once per frame, never per draw:** the world is drawn per eye (and mirror) in one
  frame, and moving it per draw would put it somewhere else for each eye. `follow` gets the tick count plus the
  partial tick, the same for every draw of a frame, and moves only on a new value. Not in the game tick: moving 20
  times a second and blending between showed as jerks (the user's playtest, 12 Dec 2026). It follows on a critically
  damped spring (smooth from a standstill, no overshoot) and stops only once the head and it are both at rest:
  stopping as soon as it caught up made a slow head turn into steps. A curve round the eyes was tried and taken
  out again at the user's wish (piece 11).
- **Your own body in VR is Vivecraft's, drawn only with its "show body" (`VRSettings.shouldRenderSelf`, off by
  default):** it decides the camera's `isDetached`, the player's culling and the model's first-person sizing all at
  once, so the mod sets it per `renderLevel` (`OwnBody.beginLevel`/`endLevel`, through `VrLink.showBody`) and gives
  it back after; never left set, so it is never saved changed. Vivecraft builds its own player renderers outside
  Fabric's layer event, but copies every layer added to a vanilla `PlayerRenderer` onto them by its one-argument
  constructor, so the mod's layers are on VR players too.
- **In VR Vivecraft draws "on fire" as a ring of the game's fire round your head** (`VREffectsHelper`, inside
  `renderLevel`), asking `isOnFire()` with no hook to skip it: `VrHeadFireMixin` answers no for you only while an
  eye is drawn (`OwnBody.inVrEye`) and Human Fireball's flames show.
- **VR tests need no headset:** Vivecraft's NullVR driver (`-Pvivecraft=<jar>`, scenario `vr`), its devices moved by
  reflection. The eye's picture is `vrRenderer.framebufferEye`, not the main target. The jar goes in the test
  game's `mods` folder: as a Gradle dependency Loom strips the libraries inside it and the game does not start.

## Tutorial hologram (piece 15) - `client/tutorial`

- **The scene is drawn into a picture of its own, then laid over the world** (`Hologram.render`, at
  WorldRenderEvents.LAST): the framebuffer and viewport bound at that moment are read from GL and put back
  after, because in VR that is the eye's own framebuffer, not the main target. One picture per size.
- **The hologram shader must keep pixels with no cover but light**: the `fx` render type's glows are pure
  light (premultiplied, alpha 0), so a `discard` on alpha alone threw away the disc, the aura and the burst.
- **The game's fire on a burning entity is drawn by the stage itself** (`Stage.drawBurning`), not by
  `setSharedFlagOnFire`: `EntityRenderDispatcher.renderFlame` turns it by the camera's own yaw, which inside
  the turned stage leaves it facing away, culled (the figure in lava showed no fire).
- **Fluids do not draw through `renderSingleBlock`**: lava is drawn by hand on `block/lava_still`.
- **No translucent blocks in a scene** (glass, ice, slime): under Fabulous `renderSingleBlock` puts them on
  the item-entity target, not the picture being drawn.
- **The figure's hand fire is HandFire's own**, drawn at the figure's size through `HandFire.modelSize`
  (HandFire's sizes are in blocks, not model units, so a half-size figure got full-size flames).
- **Water is drawn by hand with `RenderType.entityTranslucent`** (piece 17): unlike translucent *blocks*, that
  type has no output target of its own, so under Fabulous it still draws into the hologram's picture. Draw it
  after everything solid, or what stands in it is hidden.
- **Dark does not look dark through the hologram**: it is see-through, so darkened blocks and bodies only look
  faded against a bright sky. Noxen's scene stands a dark wall behind the stage (`Stage.dark`) to make it read as
  night.
- **The words grow upward past the title and two lines** (`Hologram.LINES_DOWN`): the stage sits below your eyes,
  so a third line going down ran into the hotbar.
- **Rewinding builds the scene again; it never plays backwards** (piece 18). A scene is cues run forward on a stage
  with state (deaths, ash, ice, particles), so `Hologram.seek` back calls the scene's builder again and `skipTo`s it.
  The pace and the slider make the scene's ticks fractional: `Showing.progress` carries the part of a tick and
  `scenePartial` is the partial tick to draw with - never the game's partial tick, or a slow or paused scene jitters.

## Your own body in first person: behind the eye, upright, the body turned with the view (piece 21)

Seen from the eye looking down, a Minecraft body is a stack of boxes right under you, with the feet flush under the
torso (no feet forward as a real person has). Drawn where it stands, the eye is inside the torso's top: you see the
tops of the shoulders, "inside my head" (the user). Piece 20 leant it back 35 degrees to show its front: it looked
like lying on your back, worst running. So OwnBody moves it behind the eye along the way you look (0.12 blocks, up
to 0.32 looking straight down, where the shoulders would come into view) and keeps the body within 20 degrees of
the view (standing still the game lets it lag 75 degrees, which looked askew). The game's eye is only 0.12 blocks
above the shoulders, so the body is drawn at 0.88 of its height about the feet. Closer than about 0.12 behind, the
torso's flat top shows across the bottom of the view; much further, the legs fall behind the hotbar. Looking down
past 55 degrees the body's own arms are drawn and the first-person hands slide away (both at once would be two right
arms). Human Fireball's flames near the eye are shrunk with distance (BodyFire.OWN_NEAR), or they fill the screen;
the fire is a skin lying close on each part's box (BodyFire.Layer.skin, like an armour layer), never camera-facing
sheets along the limbs (they turned with the view and came off the body when you looked down or bent forward) and
never flame sheets standing on the sides (their square bottoms stacked up as tiles, "wrapped in toilet paper", and
the side ones stuck out edge-on). The skin's tile (body_fire.png) must stay seamless both ways and the fx render
type's texture must wrap (no clamp in a .mcmeta): the faces' UVs run past 0..1 and scroll. Its gaps must cover
(deep red, not clear), or the skin shows through as dark spots. Only the licks on top face the camera. Draw every
skin quad before asking for the sheet's buffer: asking for another render type ends the batch before it. Human Fireball no longer puts fire in the block you stand in: looking down you saw only that fire.

## Last shipped changelog

The `changelog.md` from this project's most recent backup, verbatim - replaced wholesale each
backup, never appended to. It is a record, not a source: the next one is written fresh from the
commit range. Its purpose is that the last backup's range is knowable from this project alone,
without opening OneDrive or unpacking a zip. See this project's `BACKUP_PROTOCOL.md` for the routine.

_No backup recorded yet. Its starting point is the range line at the top of the
`changelog.md` inside this project's most recent backup folder in OneDrive._

```
27_01_02_07_15 - changes in a1c6aa8..78fa8ab

## Sharper, jagged fire, joined into one (piece 28, 2 Jan)

- Burning blocks burn as one connected fire: each block has a joined blaze on its top and up its open sides, its top
  breaking into sharp points that lick up and down, running into the fire of the blocks next to it, with a few loose
  tongues licking off it. Each block's blaze is a little different, so a burning wall shows no rows.
- Every loose tongue of flame is sharper: a needle point with a smaller pointed fork off each side, torn edges.
- The fireball is still one flame, now with a sharp point and a pointed lick off each shoulder.
- The hand's fire is still one flowing mass, now with sharp, pointed flames along its top.

The jar was built fresh from this code (./gradlew remapJar --rerun) before zipping.
```

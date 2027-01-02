# Lorien Legacies Reborn - rewrite plan

**Status: CODING, ONE PIECE AT A TIME (the user, 1 Dec 2026).** The user describes a piece; Claude writes
it here, codes it on the branch `reborn`, runs focused automated tests, and reports what was built and
what the tests found. The user play-tests and gives the next piece. What the user has not described yet
keeps the old mod's behaviour (rebuilt on the new system) until they say otherwise.

**Where it stands (4 Dec 2026):** piece 1 (legacies as player data, the stamina bar, the radial menu) is
built, tested and playtested. Piece 2 (an organic radial menu: icons only, a ripple in and out, a hum,
icons drawn from scratch) is built and tested. Piece 3 (the stamina number styled like the experience
level, a hum made from scratch, every icon redrawn as a clean coloured line icon) is built, tested and
playtested: the user is happy with it (4 Dec 2026). Piece 4 (ability icons only, no legacy icons; the
layout unchanged) is built, tested and playtested: the user is happy with it (4 Dec 2026). Pieces 5, 6 and 7 (Lumen's fireball
redone, a held fireball grows, the fire on the hand and the ball redrawn as flowing flame) are built,
tested and playtested: "I'm happy with how the fireballs work and look" (the user, 4 Dec 2026). Piece 8
(stamina settings and overexertion) is built and tested, waiting for the user's playtest. Piece 9 (small
fireballs char the ground too) is built and tested (5 Dec 2026, with piece 8's Regeneras fix), waiting for the user's playtest. Piece 10 (VR with
Vivecraft: the menu in front of you, the fireball on the real hand) is built, tested and
playtested in VR: "First time correct ... everything works" (the user, 11 Dec 2026); piece 11 (the VR menu curved round you and following
your look) is built and playtested: the following is right, the curve is taken out again and the following made
completely smooth (12 Dec 2026), waiting for the user's playtest of that; piece 12 (bestowal by close calls
without stress, the cap of 5, Ximic learning from creatures) is built and tested (23 Dec 2026), waiting for the
user's playtest; piece 13 (Flaming Hands on the fireball's fire, a hit burning the mob to ash, then Fireball and
Flaming Hands as one ability, Pyrokinesis) is built and tested (23 Dec 2026), waiting for the user's playtest; ability leveling
and stamina growth are planned (under "New features"), not built. The
stamina changes of 4 Dec 2026 (Night Vision and Water Breathing free even when exhausted, the exhausted
caption naming them, the fireball costing twice as much and more as it grows; under "Specifics":
Stamina) are built and tested, waiting for the user's playtest. Then whatever the user picks from "Order
of work" at the bottom.

**Where the user's specifics go:**
- A change to something the old mod has: its row's "Your call" column in the inventory (or, when it is
  long, a subsection under "Specifics, system by system", with the row pointing there).
- Something new the old mod never had: "New features" below.
- Anything still undecided: "Open questions" below. Never guess an answer into the plan; ask.
- Write it in the user's terms, dated, without inventing detail the user did not give.

The inventory below is complete; every "Your call" cell is empty until the user says what changes. The
decisions table is settled except where it says open.

The mod is rewritten in place: same name, project, GitHub repository, mod id `lorienlegacies` and mod
pages. What is redone: the code, the descriptions, the images and the files. "Reborn" is only this plan's
name, not the mod's. The old code stays reachable through the git tag `pre-reborn` (commit `be88d2f`) and the OneDrive backup
`26_12_01_12_08`.

## How the work goes

1. **Rewrite first, on 1.20.1, then port.** 1.20.1 is what the user plays and tests on, and the old
   behaviour can be compared side by side there. Porting first would port code that is about to be thrown
   away, twice; doing both at once makes every bug ambiguous (redesign or version change?).
2. **One system at a time.** Each system gets its own focused autotest scenario (`./gradlew runAutotest
   -PautotestOnly=<scenario>`), or a numbered test list when the user says "I'll test".
   **VR:** the user plays in a headset only now and then, so everything a piece changes in VR is added to
   `VR_PLAYTEST.md`, the list for their next VR playtest (the user, 25 Dec 2026, before two months away from VR);
   once they have tried an item and accepted it, it is taken off.
3. **Only then port the finished code**: 26.3 (Fabric) first, then NeoForge 1.21.1. Each port is its own
   project (`lorien-legacies-26.3`, `lorien-legacies-neoforge-1.21.1`) with its own repository, backup
   folders, `tools/backup.sh`, hook and `PORT_TODO.md`, as `BACKUP_PROTOCOL.md` ("Ports") says. A port
   copies behaviour, never redesigns it.

## Decisions

| Decision | Answer (1 Dec 2026) |
|---|---|
| Name, mod pages, GitHub | All stay: "Lorien Legacies Mod", same CurseForge/Modrinth pages, same repository. Code, descriptions, images and files are redone (store pages only with the user's approval) |
| Old worlds | Not a concern: no conversion code. Ids may change or go; the release changelog says old worlds are not supported |
| Rewrite base | 1.20.1 |
| Version | `1.0.0` for the first Reborn release, set only when that release is cut |
| Clean code, same result | **Standing rule for every piece** (the user, 1-2 Dec 2026): whatever is rebuilt keeps what the player experiences (what it does, how it feels, its numbers); only the code behind it is rewritten clean and simple. A different result only where the user asks or to fix a plain bug, each listed under its piece for playtesting |
| Status effects | **None anywhere in the mod**, not even Tired or Stamina. Every legacy, switch, timer, stress and inhibition is the player's own saved data (see "Player data" below) |
| Mappings | Mojang's names (see "Proposed shape" below) |
| Where the work lives | Branch `reborn` (from 1 Dec 2026) until it has what the user wants, then merged into `main`; `main` keeps the old, working mod meanwhile |
| How legacies are shown on screen | The radial menu shows your legacies, switched-on abilities highlighted; the stamina bar shows stamina (see "Specifics": Stamina, Radial menu) |

## Player data (replaces every status effect)

The user's requirement: invisible, tied to the player, no status effects at all, and it must survive
everything - saving and quitting, rejoining, death and respawn, the End portal, server restarts, and
development itself (a build that adds, renames or drops a legacy must not wipe or corrupt what a dev world
saved).

- **One record per player**, held on the player (a mixin field; each port swaps in its loader's own
  attachment), saved inside the player's own save data under one key, `lorienlegacies`.
- **Saved by name, never by number or position:** each legacy, ability and timer is saved under its own
  string id (`"avex"`, `"pondus.intangibility"`). Ids the running build does not know are **kept as they
  are and do nothing** (not dropped), so a build that temporarily lacks a legacy does not erase it from a
  dev world, and it works again when the legacy is back. New ids start at their defaults. A format number
  in the record allows a one-off upgrade if the shape ever has to change.
- **Copied on death and on dimension change** (vanilla makes a new player object for both), so nothing is
  lost on respawn or through a portal.
- **Stamina is saved with the player** and only drains or comes back while the player is online, so
  logging out neither refills nor drains it. (Cooldown timers were planned here; piece 1 replaced every
  cooldown with stamina.)
- **The server owns it; the client gets a copy** (one sync packet, sent on join, respawn, dimension change
  and whenever it changes), which the radial menu and the on-screen display read.
- Vanilla effects a legacy used to *grant* (Night Vision for Noxen, Speed for Accelix, ...): the legacy does
  the thing itself, with no effect at all (open question 2, answered; built in piece 1).

## How the new code is built

Proposed before coding and all in place since piece 1 (the user vetoed none); each is still the user's to
change.

- **Mojang's names, not Yarn** (decided). Minecraft's code ships with scrambled names, and mods read it through a
  dictionary. This project uses Fabric's dictionary, Yarn (`PlayerEntity`, `ServerPlayerEntity`,
  `getWorld()`); Mojang publishes its own (`Player`, `ServerPlayer`, `level()`). 26.x is no longer
  scrambled and uses Mojang's names, and NeoForge uses Mojang's names, so the two ports need every line
  renamed from Yarn (the drones ports had to). Written with Mojang's names on 1.20.1
  (`loom.officialMojangMappings()`), the code reads the same in all three and a port only changes what
  the game itself changed. Every line is being rewritten anyway, so it costs nothing now. It changes no
  gameplay.
- **One list of abilities drives everything** (`legacy/Ability.java`). Each legacy declares its abilities
  (passive, switch, left-click, right-click, one-shot); the radial menu, the packets and the cancel rules
  are built from that list (the help text will be too, when it is rebuilt). Two packets, Choose and Click,
  replace the old ~27 packet ids. The radial menu shows only abilities you actually have.
- **One gate** (`Legacies.canUse`): alive, not a spectator, not exhausted (a free ability, `Ability.free`,
  works on while exhausted). Inhibition joins it when the
  inhibitors are rebuilt.
- **Client code only on the client.** Nothing client-side in the common initializer or common mixins (Avex
  crashed a dedicated server this way until Dec 2026; the old mod's wrist-wrapped dagger on `main` still
  does it).
- **Game logic in plain classes, a thin version layer** (registration, packets, item data, rendering) -
  the only part a port has to touch.
- **Proper damage sources** (the player's attack, or the mod's own damage types) instead of `generic()`,
  so kills are credited and armor and enchantments behave.
- **Kept as they are:** the flight design in `flight/LegacyFlight.java` (one authority for flight) and the
  autotest harness in `src/autotest` - both re-expressed in the new names, same behaviour.
- **A fresh start in the source tree, not a patch-over.** With no effects and new names, old and new code
  cannot run side by side, so `src/main` is rebuilt from an empty skeleton, system by system; the old code
  stays readable at the `pre-reborn` tag for comparing behaviour. Until the rewrite catches up, the
  development build has fewer features than the old one.

## Specifics, system by system

The user's detailed descriptions of how each system should work in the rewrite, as they come in.

### Piece 1 (the user, 1 Dec 2026): the legacy system, stamina, the radial menu

**The legacy system.** No status effects anywhere: every legacy, switch and stamina value is the player's
own saved data (see "Player data"). Legacies keep the old behaviour, rebuilt on that data.

**Stamina (the user's words, condensed).** Cooldowns are removed completely; there is only stamina. It is
a blue bar that looks exactly like the experience bar but blue, above the hunger and armor bars. It is
full and goes down only while using legacies. It is tied to using abilities and to how intensely you use
them, thought through with realism: abilities that would physically take more out of you cost more. It
appears the moment an ability uses stamina. It must not run out too fast. Starting values are Claude's
choice; playtesting decides the real ones.

**Radial menu (the user's words, condensed).** Much easier, faster and combat-ready; looks far cooler;
redesigned from scratch (assets, visuals, everything), high quality, realistic. The buttons are diamonds
arranged in a radial circle, with circle outlines on either side, concentric (circles in circles). All
abilities fit on one screen, in a workable way. Switched-on abilities are highlighted (agreed earlier).

**The user (1 Dec 2026), while piece 1 was being built:** keep every ability's nature exactly (how it
feels, what it does); only the code behind it is made clean and simple. Example given: the mixin-based
flight hook that "blocks the elytra" (it now uses Fabric's custom elytra event instead).

**Built in piece 1 (1 Dec 2026), Claude's starting choices for playtesting.** All stamina numbers are in
`stamina/StaminaRules.java`, one line each.

- *Stamina bar:* 100 points. Shown as the experience bar turned blue (since 3 Dec 2026, see piece 2) above the armor and air rows (space
  for those rows is always kept, so it never jumps); it appears as soon as stamina drops below full and
  fades out 2 seconds after it is full again; the held item's name moves up above it while it shows.
  While exhausted the bar dims and pulses. Not shown in creative, where legacies cost nothing.
- *Regaining:* starts 1.5 s after the last drain, 5 a second (empty to full in 20 s), half as fast at 30%
  health or less or at 6 food or less. At 0 you are exhausted: every legacy stops (Avex flight turns into
  a slow fall, as Slow Falling) until the bar is full again (until 28 Dec 2026: back to 20; piece 26), except Night Vision and Water Breathing,
  which are free and keep working.
- *Costs:* Avex 0.6/s hovering up to about 2.2/s at superman speed (hover about 2.8 min, superman about
  45 s); Accelix about 1/s at full sprint; Impenetrable Skin 0.8/s plus 0.5 per damage point it stops;
  Intangibility 1/s, 2/s inside blocks; Novis 0.4/s, more while moving; Regeneras 1.5 per half heart
  healed; Submari free; Noxen free; Pyrokinesis (piece 13, Fireball and Flaming Hands as one): a fireball 12,
  plus up to 24 more as it grows on the hand (36 full grown), a burning hit 12, nothing while on (Flaming Hands
  was 2 a hit, then 2.4/s while lit); Iceball 6 a shot; Lightning
  12; Weather 30; Ice Hands 3, Icicles 5 a hit;
  Human Fireball 2.4/s; Freeze Water
  0.2/s plus 0.5 a block frozen; Kinetic Detonation 8 a charge; Push and Pull 3 plus 0.8 per "block of
  volume" moved (capped at 20); Move 0.6/s plus 0.8/s per block of volume held; Deflect 4; Teleport 4
  plus 0.6 a block.
  **Changed 4 Dec 2026 (the user):** "keep regeneras, accelix and invisibility that they drain stamina
  but make invisibility drain slowly and keep the faster drain when moving and make it so that noxen and
  water breathing doesnt use any stamina at all". Novis now costs 0.16/s standing still (was 0.4/s,
  about 10 minutes of a full bar), and while moving exactly what it cost before (0.4/s plus 1/s per block
  a tick of speed, about 0.6/s walking). Submari's water breathing is free (was about 0.16/s under
  water). Noxen was already free. Regeneras and Accelix are unchanged.
  **Changed 4 Dec 2026 (the user):** "noxen and submari/water breathing should use no stamina and also be
  unaffected when other abilities zero your stamina". Night Vision and Water Breathing are free and keep
  working while exhausted (the gate lets a free ability through; `Ability.free`). On the radial menu their
  icons stay bright while every other icon is dimmed, and their descriptions say "free, even exhausted"
  (Water Breathing's still said it drained slowly). The menu's caption while exhausted names them (the
  user, 4 Dec 2026: "Yeah, reword it"), on two lines so it fits a small window: "Exhausted until 20
  stamina", and under it "Night Vision and Water Breathing work on" (or just the one you have); with
  neither it still says "Exhausted: your legacies come back at 20 stamina".
  **Changed 4 Dec 2026 (the user):** "make the stamina use of fireball throwing x2 more and make the
  stamina use of throwing big fireballs more than small fireballs". A fireball now costs 12 when it is
  conjured (was 6). Growing on the hand costs up to 24 more, paid as it grows, in step with its size
  (slowly at first, most midway): a ball thrown at once costs 12, a half-grown one 24, a full-grown one
  36. Holding a full-grown ball costs nothing more. If the stamina runs out while it grows, it stops
  growing where it is (you are exhausted) and can still be thrown at that size; a new one cannot be
  conjured until you recover. (Since piece 8, past an empty bar it grows on paid in health, and stops
  at the overexertion floor.) Its description now reads "Click for a fireball, hold it to grow, click to
  throw; 12, up to 36 grown".
  - **Different from before, to check in playtesting:** the costs above; growing used to be free. A ball
    already on the hand is thrown even while exhausted (before, exhaustion blocked every click, so a ball
    on the hand could only be thrown after recovering).
  - **Tests (4 Dec 2026):** the new `freepassives` scenario: exhausted at 0 stamina, Night Vision and
    Water Breathing work on (full night vision; three seconds under water without losing air or paying
    stamina) while Novis stops; the menu's two lines read "Exhausted until 20 stamina" / "Night Vision
    and Water Breathing work on", each at most 205 wide (the narrowest menu screen is 320); screenshots
    of the menu (the two icons bright, Novis dimmed) and of the night. The `bigfireball` scenario now
    checks the costs: 88 left after the conjure, the growth paid in step with the size (75.55 at 52%
    grown), 36 in all full grown; on a bar of 20 the ball stops growing at 1.50 times, the same size on
    server and client a second later, and is thrown at that size while exhausted. The `fireball` scenario
    was run again (it now clears loot an earlier scenario left lying about): 0 failures in all three.
- *Radial menu:* hold R; the camera holds still and you keep walking; the mouse steers a pointer; let go
  of R to choose, or left-click to choose and keep it open; it closes only when R is let go (the user,
  1 Dec 2026: no right-click to close, R already closes it). Each legacy owns a
  direction: its own diamond on the inner ring, its abilities on the outer ring in the same direction,
  its group marked by a dotted arc in its colour. A flick toward a legacy lands on its abilities. Only
  legacies you have are shown; switched-on and chosen abilities glow; the centre shows your stamina, or
  the icon of what you point at; above the menu, its name, state and cost. Every legacy at once fits on
  one screen (the menu scales itself to the screen). Diamonds, rings, glows and the light wedge are
  drawn by `tools/gen_textures.py`; icons are vanilla items.

**Playtest (the user, 1 Dec 2026): a success.** The radial menu's input stays as it is: let go of R to
choose, left-click to choose more while R is held, let go in the middle to choose nothing; no right-click
to close. Considered and turned down: "hover to select" (the pointer always rests on some diamond, so
reaching one would switch everything it passes over). Kept in reserve, only if clicking ever feels
awkward: "hover and hold" (resting on a diamond about a third of a second switches it, with a filling
ring).

**Where piece 1 differs from the old mod** (each to check in playtesting):
- Cooldowns are gone: Regeneras' 10 s rest, Deflect's 5 s cooldown, Pondus' 60 s/30 s cycle, Kinetic
  Detonation's 10 min/5 min cycle and the low-health Stamina/Tired loop are all replaced by the bar.
- New: the passive legacies (Accelix, Avex, Noxen, Regeneras, Submari) can be switched off and on with
  their diamond. They start switched on.
- Sturma's Rain, Thunder and Clear are one "Weather" diamond that steps clear, rain, thunder, clear, and
  it works straight away (the old one needed a wait between steps).
- Telekinesis Move gives the held thing its gravity back when it lets go (the old one left it floating).
- Burning only adds damage to your hits for a Lumen (the old code did it for any burning player).
- Intangibility no longer protects from the void (falling out of the world could never end).
- Damage from abilities counts as yours (kills give experience, and mobs know who hit them).
- The iceball shatters on what it hits.
- Not in the `reborn` build yet (open question 6; bestowal and Telekinesis on joining came with piece 12, and
  stress is gone): items, inheritance items, inhibitors, chimaera, `/ll modhelp`, the join message and
  the milk ban (no longer needed: milk cannot touch legacies that are not effects). TCT is gone from the
  menu (it never existed); Ximic shows its diamond and does nothing, as before. For testing, an operator
  gives legacies with `/ll legacy add <player> <legacy|all>` and sets stamina with `/ll stamina`.

### Piece 2 (the user, 1 and 3 Dec 2026): the radial menu's look, sound and icons

Described on 1 Dec, settled and built on 3 Dec 2026 (below).

- **Organic, not technological.** The menu as built in piece 1 looks like a cybernetic implant's menu,
  not biological superpowers. Legacies are instinct: controlled by your brain, as walking is. Opening
  the menu must feel like tapping into your own mind. Organic does NOT mean messy.
- **Direction the user has in mind:** something along the lines of a rippling menu that fades in and
  out.
- **Sound:** choosing on the menu makes more of a hum than a click.
- **Icons made from scratch:** the icons inside the diamonds are drawn new by Claude, high quality,
  realistic and cool (2D, not 3D), instead of Minecraft's item textures.
- **Unchanged unless the user says otherwise:** the layout (each legacy's own direction, abilities
  beside it, everything on one screen) and the controls settled in piece 1.
- **The user's decision, 3 Dec 2026: icons only.** Keep the circular layout, but show only the icons
  arranged in a circle: no outlines around the icons (so no diamond buttons any more), no circle lines.
- **Claude's suggestions to go with it, waiting for the user's answer (3 Dec 2026):**
  1. What the pointer is on and what is switched on: a soft glow around the icon in its legacy's
     colour, swelling under the pointer and slowly pulsing while on (instead of a lit frame).
  2. Readable over bright sky or snow: a very soft dark haze behind the icons, with no edge or ring.
  3. Which abilities belong to which legacy: told by spacing (a legacy's abilities a little closer
     together, a wider gap to the next legacy) now that the dotted arcs go.
  4. The hand-drawn icons are designed for this frameless look, since they carry the whole menu.
  - Option to keep a hint of the old diamonds: make the glow around a chosen icon diamond-shaped.
- **The user's answers and go-ahead, 3 Dec 2026:**
  - Keep the glow/highlight around icons that are chosen (and the one pointed at).
  - The icons keep an outline of their own (drawn into the icon), just no extra circle or frame around
    them; they are clear to see and solid.
  - The controls stay exactly as settled in piece 1 (hold R to open, let go to choose and close,
    left-click to choose several, let go in the middle for nothing).
  - It fades in and out. The user asked which way; Claude's answer, built: it opens from the centre
    outward (a thought spreading out of your mind) and closes from the outside back to the centre, fast
    (about 0.2 s in, less out), and it never holds up the controls (you can choose while it opens, and
    the camera is free the moment R is let go).
  - Suggestion 2 (a haze behind the icons) was not answered: Claude keeps only a very faint one, since
    outlined solid icons stay readable without it. Suggestion 3 (grouping by spacing) and 4 (icons drawn
    for this look) are built. The glow is soft and round rather than diamond-shaped (organic); easy to
    change.

**Built in piece 2 (3 Dec 2026).**
- *Look:* only the icons, in a circle; no frames, rings, lines, light wedge or centre disc. A very faint
  haze behind the whole menu, with no edge. What you point at grows a little and glows softly in its
  legacy's colour; what is switched on glows and slowly pulses. While exhausted every icon is dimmed, but
  Night Vision's and Water Breathing's, which work on (changed 4 Dec 2026, see Stamina). The
  icons breathe very slightly (they drift less than a pixel), so the circle never looks frozen.
- *Groups:* each legacy's abilities sit together, with half a slot of space before the next legacy; the
  dotted arcs are gone.
- *Opening and closing:* the inner circle appears at once and the ripple reaches the outer circle 90 ms
  later, each icon swelling out with a slight overshoot (about 0.2 s in all). Letting go of R frees the
  controls at once while the icons fade back into the centre, outer circle first (about 0.15 s).
- *Centre:* your stamina as a number (styled like the experience level, in blue: see the user's answer
  below), or the icon you point at, larger; no disc around it.
- *Icons:* all 32 drawn from scratch by `tools/gen_icons.py` (repainted in piece 3, then redrawn as line icons on 4 Dec 2026; each passive shares its legacy's): soft
  gradients lit from the top left, a gentle bevel and a dark outline of their own. Minecraft's item
  textures are no longer used on the menu.
- *Sound:* choosing hums, a little lower when it switches something off. **For now it is Minecraft's own
  Respawn Anchor charging hum, softened and raised** (`sounds.json`): this Mac can read Ogg Vorbis but not
  write it, so the from-scratch hum (`tools/gen_sounds.py`, already written) needs an encoder,
  `vorbis-tools` from Homebrew. Waiting for the user's OK to install it (open question 8).
- *Tests:* the `radial` scenario checks every icon and the hum exist, that letting go frees the controls
  while the menu fades, and that no two icons on a circle touch; screenshots include one mid-ripple.

**The user, 3 Dec 2026, after piece 2:** the stamina bar is to be blue instead of the ice blue it was,
and look exactly like the vanilla experience bar, just blue. Built the same day: the bar is now the
game's own experience bar, turned blue (its hue turned 125 degrees), made in game from the player's own
game files each time resources load. Nothing of Mojang's art is copied into the mod, and a resource pack
that changes the experience bar changes the stamina bar too. The bar Claude had drawn is gone.

The user also asked whether stamina in the menu's centre should stay a plain number (as built) or become
a shrinking progress circle or bar. Claude's advice: keep the number, since a progress ring would bring
back a circle line, and the blue bar already shows stamina while the menu is open.

**The user's answer, 3 Dec 2026 (question 9):** keep the stamina number, but it must look cool - "maybe
same number style as before the no borders change", so just a number, with no outline circles around it.
Built the same day: the number keeps its place and its small "STAMINA" label underneath, and is now drawn
the way the game draws your experience level above the experience bar - bold digits with a dark outline -
in the same blue the stamina bar is (the level number's green turned blue the same way), a size larger.
The dark outline keeps it readable on any sky or ground without a disc behind it. Red while exhausted.

**The user, 3 Dec 2026, piece 3 (icons and hum):**
- "make from scratch the hum sound": answers open question 8 - the menu's hum is synthesized from scratch
  (`tools/gen_sounds.py`), so Claude installs `vorbis-tools` (Homebrew) to encode it to Ogg Vorbis, and
  Minecraft's Respawn Anchor sound is no longer used.
- Having seen the icons in a screenshot: "completely redo the icons they look terrible make them high
  quality from scratch realistic sleek style visually impressive to look at especially the flame the
  flame/fire should have 'fingers'". Every icon is redrawn from scratch: realistic, sleek, high quality,
  impressive to look at; the flame (and all fire) with tongues of flame reaching up like fingers. Still
  drawn by Claude's own generator, no Minecraft textures; still icons only, no frames (piece 2).
- The user, after a first clean vector redraw: "All icons should be redone. It should look more realistic,
  more cool, more visually impressive, more everything." "Fingers" means the fire's shape - irregular,
  fiery, going up - not hand fingers. None of them "such sharp, perfect": "more flowy and natural". So the
  icons are painted pixel by pixel with natural noise (as game effects are): real flickering fire, billowing
  clouds and smoke, frosted cracked ice, swirling energy, rough stone, textured feathers, all lit softly;
  edges irregular and flowing instead of crisp vector shapes. A soft dark edge stays for readability.

**Built 3 Dec 2026 (piece 3):**
- The hum: synthesized by `tools/gen_sounds.py` (a soft low tone with a breathy rise and fall), encoded
  with `oggenc`; played at 0.25 volume so it is about as loud as the old Respawn Anchor sound was.
- The icons: all 32 pictures repainted by a Swift painter (since replaced, see 4 Dec 2026 below).
  Painted pixel by pixel at 512 px and shrunk to 128: fire from a turbulence shader with irregular tongues
  rising (Lumen, Fireball, Flaming Hands, Human Fireball, the explosion), billowing lit clouds (Sturma,
  Weather), frosted cracked ice and crystals (Glacen and its four), rough stone (Pondus, the telekinesis
  rocks, Kinetic charge), swirling energy (Teletras, Teleport, Push, Pull), a feathered wing (Avex), a
  glowing cat's eye (Noxen), a glossy heart (Regeneras), bubbles (Submari), a glass prism splitting light
  (Ximic), a golden streak (Accelix), dissolving figures (Novis, Invisibility).
- **For the user to check in playtesting:** what each icon shows is the same as before; only the look
  changed. Whether they read well at menu size, and which (if any) still look too sharp or too busy.
- Tests: `art` (every icon 128 by 128 with a clear border and a picture on it; the hum decodes as Ogg
  Vorbis) and `centre` (the number's colour, outline and red when exhausted), plus `radial` again.

**The user, 4 Dec 2026, after seeing piece 3's painted icons:** they are "some of the best, but it's still
not what I want. It is too extravagant." "Visually stunning" never meant moving, fancy or complicated: "I
just mean very clear and look cool." The icons must be "accurate icons, button icons", in almost the same
style as the buttons on the Drones mod's remote: Claude revisits how those were made (the tools and the
way of drawing) and makes these the same clear, cool way. So:
- **Outlines only, no solid fills**, each outline coloured by what it is - fire in orange outlines.
- **Fire:** tongues of fire extending upward, in every fire icon. Lumen is a flame like that. Human
  Fireball: a human player figure inside that fire ("the flame of tongues thing"). Flaming Hands: a hand
  engulfed in fire. Fireball: a ball-shaped flame, with the same tongues as the rest.
- Every icon is redone this way, "cool and clear".

**Built 4 Dec 2026:** all 32 radial menu icons redrawn by `tools/gen_icons.py` (Python and Pillow, as the Drones
remote's buttons are: vector shapes drawn four times larger and shrunk smoothly; the Swift painter is
gone). Outlines only, about a sixteenth of the icon thick, each in its own colour: fire orange (inner
flames amber), ice pale blue, water blue, Accelix gold, Avex white, Kinetic Detonation red-orange, Novis
pale blue, Noxen green, Pondus violet, Regeneras pink-red, Sturma grey cloud and yellow bolt, Submari aqua,
Telekinesis violet force with grey stone, Teletras purple, Ximic white with a rainbow. A thin dark edge
lies under every line so it reads over sky and ground; no frames (piece 2 stands). This style is for the
radial menu's icons only, not a rule for the mod's other art.
- Fire: Lumen is a flame with three tongues reaching up and an inner flame. Fireball is a round ball of
  fire whose top breaks into three tongues, with an inner flame. Flaming Hands is a hand inside a tall
  flame, the tongues rising past its fingers. Human Fireball is a player inside the ball of fire.
- People are drawn as the game's blocky player (head, body, arms, legs): Novis (in dashes), Invisibility
  (whole on the left, dashes on the right), Intangibility (in front of a brick wall, the bricks showing
  through; since piece 4 a purple player in dashes, no wall), Teleport (stepping out of a portal), Human Fireball.
- The rest: Accelix a ball with speed lines (an arrowhead since piece 4); Avex a raised wing; Glacen three ice crystals; Iceball a
  snowflake in a ball; Icicles three spikes; Ice Hands a hand with a snowflake; Freeze Water a curling
  wave and a snowflake; Kinetic Detonation a burst within a burst; Charge a cracked stone with sparks;
  Noxen a cat's eye; Pondus a cracked boulder on bending ground; Impenetrable Skin a shield of six-sided
  plates; Regeneras a heart with a plus; Sturma a cloud with a bolt; Lightning a bolt; Weather sun, cloud
  and rain; Submari bubbles (a fish facing left breathing out bubbles since piece 4); Telekinesis a stone in a ring of force; Push, Pull, Move and Deflect force
  waves, arrows and a stone (since piece 4 Push is Pull with the arrow turned round, and Move a stone
  with four arrows); Teletras a spiral; Ximic a prism splitting light (an infinity sign in the
  legacies' colours since piece 4).
- **For the user to check in playtesting:** whether this is the clear, cool button look meant, and which
  icons (if any) still need changing. Claude's own reading of "a human player icon" is the game's blocky
  player.

### Piece 4 (the user, 4 Dec 2026): ability icons only, no legacy icons

**The user's words, condensed.** "There is a legacy and the ability icon. Don't show the legacy icon, just
the ability icon, but keep everything else the same." Keep the concentric circles (they are what fits
everything in), and keep the pointed-at symbol showing in the middle. A legacy with one ability, where
legacy and ability are the same thing, keeps one icon, named after the legacy ("noxen has one ability
icon called noxen"; Accelix, Noxen, Novis). Novis is turned around: its one icon shows the legacy's
picture (the player all in dashes), not Invisibility's (half whole, half dashes); Kinetic Detonation and
Teletras likewise show the legacy's picture (Teletras taken back the same day, see below). Lumen (several abilities) has no Lumen icon, just its
abilities. The layout is NOT changed by any of this: which circle an icon is on stays as it was.
(Claude misread this twice the same day - first as one single circle, then as moving the one-ability
legacies to the inner circle; neither shipped.)

**Built 4 Dec 2026:**
- The inner circle no longer shows the legacy icons of Glacen, Kinetic Detonation, Lumen, Novis, Pondus,
  Sturma, Telekinesis and Teletras. Everything on the menu is an ability, in the same place as before:
  the passive legacies' one icon (Accelix, Avex, Noxen, Regeneras, Submari) on the inner circle, every
  other ability on the outer circle. Ximic, which has no ability, keeps its one icon on the inner circle
  (choosing it does nothing, as before).
- A legacy with one ability (Accelix, Avex, Noxen, Regeneras, Submari, Novis, Kinetic Detonation):
  its icon shows the legacy's picture. Teletras's Teleport shows its own picture again (the user's
  change of mind, below). Legacies with several abilities show each ability's own picture. Which
  abilities share their legacy's picture is set in `tools/gen_icons.py` (`SHARED`), which writes their
  picture files as copies of the legacy's; the menu just shows each ability's own file. The name above
  the menu: see "next" below.
- Unchanged: the circles and every icon's place and size, each legacy's direction and the gaps, the
  symbol in the middle when pointing, the ripple, the glow, the controls.
- **The user, 4 Dec 2026, next:** the name shown above the menu is where, and how, it shows which
  legacy an ability belongs to: "the legacy name, colon, and the ability name". Built: "Lumen: Fireball",
  "Glacen: Ice Hands"; a legacy with one ability stays just the legacy's name ("Noxen"), as asked above.
  Then, the same day: one-ability legacies too - "accelix: superspeed / noxen: night vision etc". Built:
  every ability is named "Legacy: Ability" ("Accelix: Superspeed", "Noxen: Night Vision", "Novis:
  Invisibility"); only Ximic, with no ability, is just "Ximic". Their pictures stay the legacy's.
  And Accelix: "stripes with an arrow", not with a circle - only the arrow's head, no stem, "a triangle
  with its sharp side pointing to the right". Built: the ball is now an outlined triangle pointing right,
  the three speed lines behind it (Accelix and its Superspeed share the picture).
  Then: "I made a mistake when I said to turn around the teleport ability symbol with the Teletras
  legacy logo, as it is more unclear. Actually revert that one back to the one with a player with a
  portal behind it." Built: Teleport shows its own picture again (the player stepping out of a portal).
  Then Pondus's Intangibility: "I don't like how it looks. Make it not have that weird square thing
  behind the player body ... keep it purple, but make it have broken lines ... a purple player that has
  broken lines like invisibility." Built: the brick wall is gone; Intangibility is the whole player in
  dashes, the same drawing as Invisibility's picture on the menu (Novis's), in Pondus's purple.
  Then Telekinesis's Push: "not wireless symbol pointing away but same as pull just the arrow pointing in
  opposite direction as pull for push". Built: Push is Pull's picture (a point of force, two waves, an
  arrow, a stone) with the arrow pointing out at the stone; Pull is unchanged.
  Then Move: "not a object with a portal arrow under but an object with four arrows on all sides and no
  portal thingy". Built: the stone in the middle with a purple arrow pointing out from each of its four
  sides; the ring and the arrow under it are gone.
  Then Ximic: the user did not like the prism ("not clear enough") and could not think of a symbol for
  all-power mimicry; asked whether a rainbow would be too childish. Claude advised against a rainbow arch
  (it reads as weather, beside Sturma's Weather) and suggested an infinity sign in the legacies' colours,
  for "no limit" (Ximic lifts the legacy cap) and "every legacy". The user: "i forgot about infinity that
  is perfect". Built: an infinity sign drawn as one line whose colour flows round it through the icons'
  own legacy colours: Kinetic Detonation's red-orange, Lumen's orange, Accelix's gold, Noxen's green,
  Glacen's ice blue, Submari's blue, Teletras's purple, Regeneras's pink, and back.
  Then Water Breathing: "a simple fish icon with bubbles coming out of its front". Built: Submari's
  picture, which Water Breathing shares, is a simple fish (body, forked tail, an eye) with two bubbles
  rising from its mouth, in Submari's aqua. Then "turn the fish around so its front points to the left":
  the fish is mirrored, facing left, with the bubbles rising on the left.
  Then the hum: "make radial menu hum little bit louder and make it also hum when opened and closed".
  Built: the hum plays at volume 0.35 (was 0.25, about 3 dB louder). It also plays when the menu opens,
  and when it closes on nothing, a touch lower (pitch 0.9; choosing hums at 1.0, switching off at 0.8).
  Letting go of R on an icon chooses it, and that choice's hum is also the closing hum, so it hums once,
  not twice.
- **Different from before, to check in playtesting:**
  - The eight legacy icons above are gone, and with them the caption with the legacy's name and
    description; pointing there (inside a legacy's abilities) now points at nothing, which also chose
    nothing before.
  - Names above the menu: "Legacy: Ability" for every ability ("Lumen: Fireball", "Accelix: Superspeed";
    they were "Fireball", "Superspeed"). The line under the name (on or off, what it does) is unchanged.
  - Noxen's ability is renamed Night Vision (was Night Sight; the user, 4 Dec 2026: "make night vision"),
    and Noxen's description with it. Only the shown name: its saved id stays `noxen.sight`, so worlds
    keep it.
  - Accelix's picture: an arrowhead with speed lines instead of a ball with speed lines.
  - Intangibility's picture: a purple player in dashes instead of a purple player in front of a brick
    wall. It is the same shape as Invisibility's (pale blue), told apart by colour.
  - Push's picture: Pull's with the arrow pointing at the stone, instead of waves rolling out at a stone.
  - Move's picture: a stone with four arrows out from its sides, instead of a stone lifted by an arrow
    over a ring.
  - Ximic's picture: an infinity sign in the legacies' colours, instead of a prism splitting light.
  - Water Breathing's (and Submari's) picture: a fish facing left breathing out bubbles, instead of three bubbles.
  - The menu hums when it opens and when it closes on nothing (it hummed only when choosing), and every
    hum is a little louder (0.35, was 0.25).
  - Novis and Kinetic Detonation show the legacy's picture (the dashed player, the burst) instead of
    Invisibility's and Charge's (their own drawings stay in the tool, unused). Teleport keeps its own.
- Tests: the `radial` scenario checks that every ability has exactly one icon and no legacy has an icon
  of its own (Ximic aside), that every name reads "Legacy: Ability" (checked on "Lumen: Fireball",
  "Accelix: Superspeed", "Noxen: Night Vision", "Novis: Invisibility"), what pointing in each direction
  lands on, and that choosing Novis turns invisibility on; `art` checks the new Accelix picture and that
  the passives, Invisibility and Charge show their legacy's picture while Teleport shows its own. Screenshots: radial_all and radial_one_ability (pointing at Novis).

#### Possible options: room for more icons (open question 11, not built)

Written down 4 Dec 2026 at the user's request ("document this as possible options dont add it yet").

**How it works now.** Every icon, on either circle, takes its own slice of the menu. The outer circle grows
until the slices are far enough apart (32 menu units), and when that is too big for the screen the whole
menu shrinks. The inner circle never adds room: its icons (the passive legacies and Ximic) each still take
a slice that stays empty on the outer circle. With every legacy today (24 icons and the gaps between
legacies) icons are about 89 px on a 2560x1440 window and 69 px on 1080p, each in an 11.6 degree slice.
With about 20 more abilities they would be about 54 px and 42 px (two thirds of a hotbar item), in 6.7
degree slices: still usable, about 45 icons in all; fiddly past about 60.

**Options:**
1. *Leave it as it is* (shrink to fit). Nothing needed for today's 24 icons.
2. *Smaller step:* the inner circle's icons stop taking a slice of the outer circle, and each circle is
   spaced on its own; the outer circle then holds only the 18 other abilities. With every legacy, icons
   come out about a third bigger than now; with 20 more abilities, about three quarters of today's size
   instead of two thirds.
3. *Inner circle only when needed (Claude's recommendation for later):* while everything fits at a good
   size, keep one set of slices as today (only the direction counts, so a quick flick always lands on
   something: the menu's strength for combat). Instead of shrinking past a set size, fill the inner
   circle: each circle holds its own icons, spaced on its own, and how far you move from the middle picks
   the circle. A legacy's abilities always stay together on one circle. Passive and set-and-leave icons
   (the passive legacies, Ximic) go inside; combat abilities stay outside, where a flick lands. At today's
   sizes the inner circle has room for about 18 icons and the outer about 31, about 49 in all.

**Cost of 2 and 3:** an icon on the inner circle needs you to stop partway instead of flicking: fine for
passives you rarely touch, slower for anything used mid-fight.

### Piece 5 (the user, 4 Dec 2026): Lumen's fireball redone (the first legacy revamp)

**The user's words, condensed, every detail kept.** The fire abilities are being redone, starting with
the fireball ("This is all for now for fire legacy revamp"). This is the first legacy revamp: "code this
first and later i will tell you what other legacies to revamp".
- No vanilla Minecraft fireball.
- With Fireball chosen on the radial menu, a (left) click does not throw a fireball at once: an animation
  plays. It uses the normal first-person arm position. Fire appears from the wrist to the hand, expands
  up and around the hand and engulfs it, coalescing from wrist to hand, with a fiery whoosh. Then the
  fireball pops off the hand and hovers a very short distance above the top of the hand.
- A new hand movement: with the fireball hovering, click again. The hand moves upward, back and towards
  you, then forward until it is almost flat and pointing away, and the fireball is launched with a
  fiery whoosh.
- In flight it leaves a fiery, smoky trail (a wake) behind it. It makes a fiery whoosh, as fire flying
  through the air would really sound.
- When it hits a mob, directly or near it, it explodes into flames that engulf the whole mob and turn it
  to ash, very impressively. The mob keeps its shape and model but turns black with an ash texture, then
  bursts apart into an ash cloud that falls to the ground.
- Timing: the fire grows from wrist to hand progressively, not instantly: very fast, but slow enough to
  see the whole animation. The growing, the pop-off, and the second click with the launch are also very
  fast but visible, fast enough not to lose the combat advantage.
- It kills every mob instantly except the Warden, the Wither and the Ender Dragon. Fire-resistant Nether
  mobs are not resistant to it: it would be unrealistic, and this is a special, biological,
  superpowered fire. The user asked whether Claude agrees; the answer is below.
- The iron golem has its own death animation. It does not turn to ash: from top to bottom it
  progressively becomes molten, and it ends as a puddle of molten iron that hardens, stays for a while,
  then disappears.
- The look is made from scratch, high quality, realistic and visually stunning:
  - The fire growing on the hand is new custom fire, not Minecraft's, licking around the arm in all
    directions in tongues of fire.
  - The fireball is a round flame that is alive, with upward-facing tongues.
  - When it pops off, only the fireball shows, with no fire left on the hand or arm.
  - The explosion's flames look alive.
- All sounds are realistic, high quality and made from scratch.
- Nothing vanilla anywhere in it, except perhaps the hand's position at the start of the animation.
- Learn from the Drones mod which tools it uses for sounds and visuals, and how. Do not copy it: match
  its quality and realism. Then, the same day: "dont look at drone fireball for how lumen fireball should
  look just use to learn style and how it was made and to learn quality". The Drones mod's fireball is
  never a model for how Lumen's looks; the Drones mod teaches only the method (textures painted in code
  from noise, sounds built from filtered noise, resonances and reverb) and the bar for quality.

**Fire-resistant mobs (the user asked whether Claude agrees): yes, agreed.** Blazes, magma cubes,
ghasts, striders, wither skeletons and zombified piglins shrug off ordinary fire, but Lumen's fire is a
power, not ordinary burning. If the one attack meant to kill outright left them standing, the Nether
would be the one place Lumen does not work. So the fireball's damage is the mod's own kind, not fire,
and vanilla's fire immunity never applies to it.

**Claude's choices, where the user left a detail open (all for playtesting, all easy to change):**
- Timings, in ticks (20 a second): the fire grows over the hand for 8 (0.4 s), the ball pops off in 4
  (0.2 s), the throw winds up for 3 and drives for 3 (the ball leaves 0.3 s after the click), and the arm
  settles over 5 more. Click-to-flying-ball is about 0.9 s when the second click comes as soon as it can.
  A click while the fire is still growing is remembered: the ball is thrown the moment it pops off. A
  click during the throw conjures the next one straight after.
- Stamina: 6 a fireball (as before), paid when the conjure starts; the ball on the hand stays even if
  that leaves the player exhausted (it was paid for), and the throw costs nothing more. Exhausted, a
  click conjures nothing. (Changed 4 Dec 2026, see "Specifics": Stamina: 12 a fireball plus up to 24 as it
  grows, and a ball on the hand is thrown even while exhausted.) Switching Fireball off, or losing Lumen, puts out the ball on the hand.
- While the fire is on the hand, the first-person main hand is drawn bare (an item held in it is hidden
  until the throw is over), and the hand is lit by its own fire.
- The ball flies at 30 blocks a second, dead straight (no drop), at whatever the crosshair is on; it
  burns out after 5 seconds (150 blocks) and goes out with a hiss of steam in water.
- "Near it": the ball bursts when it passes within 1 block of a mob's body. Every mob whose body is within
  2 blocks of the burst burns (so a hit on one of a group can take its neighbours).
- The Warden, the Wither and the Ender Dragon take the old fireball's 18 damage. Players hit are treated
  as before (18 damage, set alight for 5 seconds; since piece 27 players burn to ash); armour stands take the 18 and break.
- Ash: flames wrap the body for 0.8 s; it chars black in spreading patches over 0.5 s, a glowing edge
  running ahead of the black; cracked ash smoulders with the last heat in its cracks; at 1.2 s it bursts
  into a cloud of ash and flakes that sinks and settles on the ground. What it wears and holds chars with
  it. It stands exactly as it was when it burned: no falling over, no red flash, no cry, no knock back.
- Iron golem: it glows from the top for 0.3 s, then melts from the top down over 1.7 s, the molten part
  slumping and spreading as it runs, with drips, little flames and steam; the puddle spreads under it,
  glows, hardens over 7 s to grey iron, stays 30 seconds in all, then fades.
- Loot: dropped when the ash bursts (or when the golem has run into its puddle), not at the moment of
  death, and cooked, as fire cooks it (the old fireball set mobs alight, so it dropped cooked loot too).
  Slimes and magma cubes burned to ash do not split.
- Death message: "X was incinerated by Y". Subtitles for every new sound.

**Built 4 Dec 2026.** The vanilla fireball is gone (SmallFireballMixin deleted). `FireballCast` is the
conjure, pop, hover and throw, run on the server (stamina, the real throw) and on every client (the
drawing), kept in step by a packet at each click. `LumenFireball` is the mod's own projectile;
`Incineration` is the burst, the kill (the mod's own damage type, `lumen_fire`, which skips the hit
cooldown so a mob hurt a moment before still burns), the burned body's timeline and its held loot.
On the client (`client/fire`): `HandFire` draws the first-person arm (the game's own empty-hand place,
moved by the throw) and the fire and ball on it (a sheath of flame over the hand, tongues licking out of
it), and the same on other players' models, whose arm rises and swings. Your own fireball is drawn
leaving from the ball on your hand and eases onto its true path within a quarter second; the server
throws it from beside you, never from inside a wall your hand is pressed against. `FireFx` draws the ball in flight, its wake, the blast, the flames on burned bodies, the ash
cloud and the puddle; `BodyRender` draws a burned body; `FireSounds` plays the two lasting roars. Two
shaders of the mod's own: `fx` (premultiplied fire and smoke, one blend for glowing flames and darkening
smoke) and `ash` (the burned body in its own skin: patches charring with a glowing edge, cracked ash
with glowing cracks; or red-hot iron running as molten metal). Textures painted by `tools/gen_fire.py`,
sounds made by `tools/gen_sounds.py` (ignite, pop, hover, throw, fly, two blasts, burn, crumble, melt,
cool, fizzle), all from scratch.

- **Different from before, to check in playtesting:**
  - A click no longer throws at once: it conjures (0.6 s to the hovering ball), a second click throws.
  - The fireball is the mod's own and bigger. It flies at a steady 30 blocks a second from the moment it
    leaves the hand (the blaze's fireball started slow and sped up to about 38), aims at the crosshair
    from the hand, bursts near a mob as well as on contact, and burns out after 5 seconds (the old one
    flew on until it hit something).
  - It kills every mob outright (it did 18 damage and set them alight), fire-resistant ones included,
    except the Warden, the Wither and the Ender Dragon (18 damage, as before). It no longer lights
    blocks on fire where it lands (the blaze's fireball did).
  - Burned mobs turn to ash, iron golems melt; their loot drops when the body is gone, cooked.
- **Tests:** the `fireball` scenario: a click conjures (stamina spent, nothing thrown yet), the ball pops
  and hovers on both sides, still hovers two seconds later, the second click throws exactly one of the
  mod's fireballs and no vanilla one, flying where the player looks; a husk struck, with a pig and a
  blaze beside it, all die at once and burn to ash, their loot waiting until the ash bursts and the
  pig's coming out cooked; an iron golem melts instead, its iron dropping; your own fireball leaves
  from the ball on your hand; thrown with the hand against a wall, it bursts at the wall; exhausted, a
  click conjures nothing. Screenshots of every stage (first person, every tick of the throw, third person, the blast,
  the ash, the golem, the puddle). The `radial` scenario's click check now checks the conjure.

### Piece 6 (the user, 4 Dec 2026): a held fireball grows

**The user's words, condensed, every detail kept.**
- Between the fireball hovering over the hand and the launch click, the longer you wait, the bigger the
  fireball grows, but not without end. From then on everything is the same as the normal fireball,
  except:
  - The bigger the fireball, the shorter its range, shorter than the normal fireball's. If it reaches
    the end of its range before it hits anything, it burns out, even in mid-air.
  - When a big fireball lands or hits a target, it does what the normal one does, except that its
    visuals and effect are bigger, with a bigger area of effect, and the ground at the hit, near it, in
    the area caught in the blast, burns black: it becomes blackened, burned, charred blocks.
- The user asked: does the normal fireball have a maximum range where it burns out (if not, add one)?
  Answer: yes, since piece 5 it burns out in mid-air after 5 seconds, 150 blocks. Kept.
- The user asked: can the fireball be held on the hand indefinitely before the launch (if not, add it)?
  Answer: yes, since piece 5 it hovers until the click, however long (it goes out only if you die, switch
  Fireball off or lose Lumen). Kept.

**Claude's choices, where the user left a detail open (all for playtesting, all easy to change):**
- It starts growing the moment it hovers and is full grown after 4 seconds: 2.5 times as big (its
  flames, its reach and its blast). It grows slowly at first, fastest midway, and eases into its full
  size (half grown after 2 seconds). Growing costs no stamina (changed 4 Dec 2026: it now does, see
  "Specifics": Stamina). A ball thrown the moment it hovers (or by
  an early click) is the normal one.
- Range: 150 blocks for the normal ball, falling evenly with its growth to 40 blocks for a full-grown one.
  Same speed, same aim.
- A grown ball bursts when it passes within 1 block times its size of a mob (2.5 blocks full grown), and
  burns every mob within 2 blocks times its size of the burst (5 blocks full grown). It kills the same
  way; the blast, its flash, flames, embers and smoke, its roar and its sound grow with it.
- Charring is the grown ball's alone: a ball thrown at once chars nothing (as in piece 5; changed 5 Dec
  2026, piece 9: every ball chars as far as its blast reaches). Every exposed
  block within the blast's reach times its growth (5 blocks full grown, a ragged edge) turns into a
  charred block, for good, as fire's damage is: dirt, grass, podzol, mycelium, moss, mud, farmland and
  paths become Charred Earth; stone, granite, diorite, andesite, deepslate, tuff and cobblestone become
  Scorched Stone; logs that burn become Charred Logs (their direction kept); planks that burn become
  Charred Planks. Grass, ferns, flowers, saplings, crops, vines and leaves burn away; snow melts away and
  ice melts to water. Everything else (sand, gravel, ores, metal, glass, wool...) is left as it is.
  The charred ground smoulders for a few seconds, embers and smoke rising from it.
- The four charred blocks are new blocks, drawn from scratch (tools/gen_fire.py). They drop themselves
  (Scorched Stone needs a pickaxe), are mined with a shovel, pickaxe or axe like what they were, do not
  burn again, and sit in the creative menu's Natural Blocks tab.
- It chars only where its thrower may build (not in adventure mode, not in spawn protection).

**Built 4 Dec 2026.** `FireballCast` counts how long the ball has hovered (capped at 4 seconds) and keeps
that charge through the throw; the packet carries it, so every client grows the ball on the hand in step
with the server. `LumenFireball` carries its size (synced, saved): its range, reach and hit box follow it.
`Incineration.blast` widens with the size and calls `Scorch`, which chars the exposed blocks round the
burst (new: `Scorch`, four blocks in `ModContent` with their models, loot, tool tags and textures painted
by `tools/gen_fire.py`). On the client the ball on the hand, the ball in flight, its wake, the blast, the
burn-out and the steam all scale with the size, the two roars grow louder and deeper with it, and
charred ground smoulders for about 4 seconds (little flames, then embers and threads of smoke).

- **Different from before, to check in playtesting:**
  - A ball held on the hand grows: half grown after 2 seconds, full grown (2.5 times) after 4. A ball
    thrown at once is the normal one, as in piece 5.
  - A grown ball flies a shorter way before it burns out (40 blocks full grown, 150 normal), bursts
    further from a mob, and its blast reaches further (5 blocks full grown, 2 normal).
  - (Since piece 9, the normal one chars too.) A grown ball chars the ground where it bursts (nothing did before); the normal one still chars
    nothing.
- **Tests:** the new `bigfireball` scenario: the ball starts as the normal one (1.00), is 1.75 times as
  big after two seconds and 2.5 after five, and ten seconds later still hovers at 2.5, the same size on
  the server and the client; thrown straight up full grown, it flies 40.5 blocks and burns out in mid-air,
  charring nothing; thrown at once, it is the normal ball (1.02) and flies 148.5 blocks. Over a grass
  floor, a normal ball burns the pig it hits, leaves a pig 4 blocks aside alive and chars nothing (the
  poppy and short grass beside it stay); a full-grown ball burns both pigs and chars the ground round the
  burst (47 blocks of Charred Earth in the last run), the stone to Scorched Stone, the log to a Charred
  Log lying the same way, the planks to Charred Planks, burns the poppy and short grass away without
  drops, and leaves the grass far off and the player's stone pad as they were. Screenshots of the ball
  growing (first and third person), its flight, the blast, the smouldering and charred ground, and the
  char from above. The `fireball` scenario was run again.

### Piece 7 (the user, 4 Dec 2026): the fire on the hand and the ball, redrawn

**The user's words, condensed, every detail kept.**
- The fire coming out of the wrist and going over the hand is wrong: too much, too precise and sharp. It
  does not cover the whole hand and gives no feeling of fire; it looks like small flames sticking out of
  the sides. It must be a continuous stream of flame growing around the entire hand, a covering of fire,
  before the ball is launched.
- The ball must be less uniform and more flowing, rounded into one: more like a flame than a ball, but
  ball-shaped. Not a ball with fire fingers: it must flow into one thing, like a big flame with a round
  underside and sides.

**Claude's choices, where the user left a detail open (for playtesting):**
- The covering: the same timing (it starts at the wrist and spreads to the fingertips in 0.4 s, then
  draws together into the ball). Three overlapping sheets of flowing flame, wider than the hand, laid
  over it so it is covered all round and hardly shows through; their tops are flames that merge at their
  roots and rise with the world. No separate tongues any more.
- The ball: one flame, round underneath and at the sides, rising into one soft tip that sways; the fire
  inside it streams upward, with a white-hot heart low in the middle. The same everywhere it is drawn: on
  the hand, in third person and in flight. In flight its flame leans back a little from the way it flies,
  as a flame does.
- Both are new frames painted from scratch (tools/gen_fire.py), 16 frames of a seamless loop each, at
  twice the old cells' resolution.

**Built 4 Dec 2026.** `tools/gen_fire.py` paints the two flowing flames (`flame_ball`, `flame_mantle`)
into the right half of the fire sheet, now 1024 pixels square (the old cells unchanged in its top-left
quarter; the old ball's boil cells are gone). `Flames.ball` draws the ball as that one flame (and a
hotter heart flowing at its own pace inside it) wherever it is drawn; `FireFx` leans a flying ball's flame
back from its flight. `HandFire` lays three overlapping sheets of the hand's flame over the burning part
of the hand in place of the old sheath and tongues; they start small at the wrist, fade in, and grow as
the fire spreads to the fingertips.

- **Different from before, to check in playtesting:**
  - The fire on the hand is one covering of flowing flame over the whole hand, no separate tongues.
  - The ball is one flame, round underneath and at the sides, rising into a single tip; no tongues round
    it. In flight its flame leans back from the way it flies.
- **Tests:** the new `handfire` scenario: a screenshot every tick of the conjure and the pop (the fire
  starting small at the wrist, spreading over the whole hand as one covering, then drawing into the
  ball), the ball hovering (first person, third person from the front and from behind) and in flight
  from the side; the conjure reaches the hover on the server and throws nothing. The `bigfireball`
  scenario was run again for the grown ball in the new look: 0 failures in both.

### Piece 8 (the user, 4 Dec 2026): stamina settings and overexertion

**The user's words, condensed, every detail kept.**
- Playtesting in their own modpack, with terrorist mobs (GVCR3: guerrillas with guns, armed vehicles),
  stamina is sometimes enough, but with many abilities at once it runs out and they die very easily. In
  the books, human conventional weapons had no effect on the Garde. Terrible, dangerous monsters will come
  later, so more stamina everywhere would be overpowered against vanilla enemies.
- "add config option to tune stamina loss/stamina return/stamina use and add overexertion". Asked: "does
  that mean when reaching floor both legacy use and overexertion stops" - yes.
- "tune this current specific pack so the stamina settings makes sense for it check the gvcr terrorist
  mods code to see what would be best to tune stamina to".
- Overexertion as Claude proposed it and the user took it: past zero you keep going and pay in health,
  little health, never below a floor (about 3 hearts); at the floor every legacy stops and you are
  exhausted as before.

**Claude's choices (all for playtesting, all easy to change):**
- A settings file, `config/lorienlegacies.properties`, written with its defaults and a comment on every
  line the first time the game starts; read again whenever a world starts. Server side only: in
  multiplayer the server's file counts. A value that cannot be read falls back to its default, with a
  warning in the log. Settings (defaults = the old behaviour):
  - `stamina.loss_multiplier` (1.0): "stamina loss", what abilities drain while they work (Avex flight,
    Accelix, Novis, Impenetrable Skin's upkeep, Intangibility, Human Fireball, Move, Freeze Water's upkeep).
  - `stamina.use_multiplier` (1.0): "stamina use", what an ability costs each time it is used (a fireball
    and its growth, an iceball, a teleport, Push and Pull, Deflect, lightning, weather, a kinetic charge,
    every hit of the hand abilities, Skin's share of each hit it stops, Freeze Water per block, Regeneras).
  - `stamina.return_per_second` (5) and `stamina.return_delay_seconds` (1.5): "stamina return".
  - `overexertion.enabled` (true), `overexertion.stamina_per_heart` (10: past zero, every 10 stamina an
    ability would cost takes a heart instead), `overexertion.floor_hearts` (3).
  The bar stays 100 (the maximum is for stamina growth, below). The costs written in the menu's
  descriptions are the defaults; with a multiplier they are off by it.
- Overexertion: what the bar cannot pay comes out of your health, as a cost (no hurt flash, knockback
  or sound, armour and absorption hearts do not take it), never below the floor. The payment that
  reaches the floor still goes through (as the last payment into an empty bar always has), and then you
  are exhausted until 20 stamina, Night Vision and Water Breathing still working. Already at or under the
  floor when the bar empties, you are exhausted at once. Regeneras never overexerts (it would heal you with
  your own health): with overexertion on, at an empty bar it just stops healing and never exhausts you;
  with overexertion off an empty bar exhausts you, as before. With `overexertion.enabled = false`
  everything is as before. The stamina bar shows nothing new while you overexert; your hearts go down.
- **Fixed from the user's playtest (5 Dec 2026: "i dont take any damage during overexertion and the
  overexertion gives super little xtra use"):** with Regeneras on (it was, in the user's world), the
  moment overexertion took health Regeneras tried to heal it back from the empty bar and exhausted you,
  which ended overexertion after one payment. Now Regeneras at an empty bar just stops (above), so
  overexertion runs its course down to the floor with Regeneras on.

**Tuned for the user's pack (GVCR3, read from its code, 4 Dec 2026):** a guerrilla has 20 health and an
AK-47 (6 a bullet, bursts of 3 every 1.8 s, 30 blocks), an Uzi (4 a bullet, bursts of 3, 20 blocks) or an
RPG-7 (40, capped at 20 against players by GVCR3's own setting); a veteran (40 health, from 20 minutes in)
a PKM (8 a bullet, bursts of 10 every 3 s, 50 blocks), an anti-tank rifle, a flamethrower or a hammer;
the technical truck's machine gun 3 a bullet. Their bullets are projectiles that hurt you directly, and
GVCR3 leaves vanilla's half-second hit window on. **Found:** Impenetrable Skin stops a hit before that
window is checked, so it pays 0.5 per damage point of every bullet, even the ones the window would have
ignored: a squad's bursts cost it about 6 to 12 stamina a second, a full bar in 10 to 15 s. That is the
main reason a fight against guerrillas empties the bar. Asked whether Skin should pay only for hits that
would land, the user said (4 Dec 2026): "we can change/fix skin later just make sure it is planned and
documented". Planned: "The Skin fix" under "Order of work". The pack's file (in the Prism instance's `config` folder): loss 0.75, use 0.5, return
7.5 a second after 1.5 s, overexertion on at 10 a heart down to 3 hearts. Skin under a squad's fire then
lasts about 15 to 28 s on the bar and 10 to 19 s more overexerting; a fireball costs 6 (up to 18 grown);
flight costs a quarter less; an empty bar refills in about 15 s (1.5 s, then 13.3 s). Measured by the
test (5 Dec 2026), against a squad's AK bullets of 6, one every 6 ticks, with Skin on: the bar lasts 18 s
and overexertion 12.6 s more, Skin stopping every bullet until you are exhausted at 3 hearts.

- **Different from before, to check in playtesting:** past zero, abilities keep working and cost health
  (1 heart per 10 stamina) down to 3 hearts, instead of stopping at once; only then are you exhausted.
  The settings file is new; with its defaults everything else is as before. In the user's pack: the
  tuned values above.
- **Tests:** the new `overexertion` scenario: a missing settings file gives the defaults (the mod's own
  numbers) and is written with every setting; a pack maker's values are read back; a value that cannot be
  read, or is out of range, falls back to its default; the game wrote its own file. Use 0.5: a fireball
  costs 6. Loss 2: Novis standing still drains twice as fast. Return 10 a second after 2 seconds: nothing
  back after 1 second, then 10 a second. Overexertion: at an empty bar a fireball is still conjured, paid
  in health, not exhausted, and its growth too, full grown; 3.5 hearts pay half a heart, stop at the
  3-heart floor and exhaust you, the conjure still going through, nothing more paid after, the ball no
  longer growing; under the floor nothing is paid and you are exhausted at once; Regeneras at an empty
  bar exhausts you, never paying in health; with overexertion off an empty bar exhausts you as before.
  The `stamina` and `bigfireball` scenarios were run again (their empty-bar checks with overexertion
  off). One run, 4 Dec 2026: every check passed but two, the health after the conjure (17.8 for 17.6)
  and after the growth (13.0 for 12.8): the test's empty bar had begun to come back (1 stamina) before
  the click, so the fireball's 12 cost 11 in health, as the code should. The setup now holds the bar
  empty; at the user's word ("leave tests i will test") it was not run again.
  Run again 5 Dec 2026 ("you test the list of 20"), every check passing, with new checks: a changed file
  is read when the world is reopened; the pack's values (a fireball 6, full grown 18, nothing more held
  on; Avex hovering 0.92 in 41 ticks against 1.23 as made; empty to full in 14.85 s); overexertion is a
  cost (no hurt time, invulnerability, knockback or red flash); at the floor the ball is still thrown and
  you stay exhausted until 20 (19.63 exhausted, 20.13 back); Regeneras at an empty bar neither heals nor
  exhausts, and with it on a fireball is paid in health (12 to 9.6, then 7.91 growing) with no exhaustion;
  the squad (above). `freepassives` passed again.

### Piece 9 (the user, 5 Dec 2026): small fireballs char the ground too

**The user's words.** Asking whether the latest jar had "the small fireballs also burn the ground" (it
had not: since piece 6 only a grown ball chars). Claude proposed a small ball charring the ground within
its own blast, about 2 blocks, a grown one further, up to 5 as now; the user: "Yes, build it", and then:
"all sizes must burn ground and scale according to size of fireball explosion/target/ground hit".

**Built 5 Dec 2026.** Every fireball, of every size, chars the ground round where it bursts (on a mob, on
the ground or on a wall) as far as its blast reaches: 2 blocks for a ball thrown at once, growing with the
ball to 5 full grown (`Incineration.blast` passes its blast radius to
`Scorch`; before, the radius times the ball's growth, so nothing for a normal ball). The same blocks
change as in piece 6, with the same ragged edge, and the ground smoulders the same way, over the
smaller area (`FireFx`).

- **Different from before, to check in playtesting:** a normal fireball now chars the ground and burns
  plants away within about 2 blocks of its burst. A part-grown ball chars a little further than before
  (its whole blast instead of a share of it: half grown about 3.5 blocks, was about 1.8); a full-grown
  one is unchanged (5).
- **Tests:** first left to the user ("dont test but tell me what to test"), then run by Claude at the
  user's word (5 Dec 2026: "you test the list of 20"). The new `charring` scenario measures from the
  burst point (worked out from the ball's last tick as the ball does): thrown at the ground, a normal ball
  (size 1.00, blast 2.0) charred 8 blocks, the farthest 1.89 blocks off; half grown (1.81, blast 3.6) 26,
  farthest 3.38; full grown (2.50, blast 5.0) 49, farthest 4.50: each within its blast's ragged edge, each
  further than the last. A full-grown ball on a pig 8 blocks up burst 7 up and charred nothing; on a pig
  2 blocks up it burst 2.25 up and charred 27, all within its reach of the burst. In adventure mode it
  burst and charred nothing (spawn protection exists only on a dedicated server; it goes through the same
  `mayInteract` check). `bigfireball` passed with its new checks (a normal ball on a pig: 3 blocks, all
  within 2.24; grown: 50). Screenshots `charring_1_normal` .. `charring_6_adventure` (the smoke still
  hides much of the ground in them).

### Piece 10 (the user, 11 Dec 2026): VR with Vivecraft

**The user's words.** "The mod is incompatible with VR. Using Vivecraft. ... I can see the radial menu, but
it is on my HUD, on my wrist, and I can't interact with it. Can't select buttons. ... Make it so that the
radial menu isn't attached to your arm, but in front of you in your look direction. Basically then overlaid
with the world, not your arm. Then the other issue is, you see the fireball flying through the air and
exploding. But you don't see the fireball on your hand. Fix this. Make the mod compatible with VR. But do it
in such a way that it must be able to work with or without VR. It must not break without VR. ... also make it
a reusable hook/system that can be used for fixing all animation related things for upcoming legacies." And:
it must "work for any 1.20.1 fabric version" of Vivecraft "and be easy portable"; "It is just the rendering of
the fireball on the hand that has a problem. The flying through the air and aiming and exploding, that works."

**Now or after the port?** (the user asked) Now: the user wants to play it on 1.20.1, and nothing is wasted.
Vivecraft has an official API whose names are the same on 1.20.1 and 26.3, and only one file of the mod knows
Vivecraft at all (`client/vr/VrLink`). A port keeps that file as it is (and can drop its half for old versions);
only drawing code changes, as it does for everything drawn.

**Built 11 Dec 2026.**
- **The menu in VR** hangs in the air 1.2 blocks in front of you, where you looked as you opened it, upright,
  drawn over everything. It stays there as you turn your head and comes along as you move. Your main hand points
  at it (a small buzz on each icon): hold the button, point, let go to choose; the trigger chooses and keeps
  it open, as a left click does. A quick tap (under 0.3 s) leaves it open, for a button that cannot be held
  (Vivecraft's own button menu): then the trigger chooses and closes it, on nothing it just closes it, and so
  does the button pressed again. Pointing well off the menu chooses nothing.
- **The fireball in VR** is on your real hand: the flames over it, the ball floating at its fingertips, growing,
  and gone when it is thrown; the real ball leaves from there. The hand is yours, so no arm animation is played.
  A held item is not drawn while a ball is on the hand, as on a flat screen.
- **The system for coming legacies:** `client/vr/Vr` (is it VR, where are the head and the hands, buzz),
  `client/hand/HandEffect` (something on your hand: one method for a flat screen, one for VR, registered
  once) and `client/vr/VrPanel` (a menu in front of you to point at). Every legacy with something on the
  hand uses `HandEffect` from now on.
- **Without VR nothing is different**: no Vivecraft, Vivecraft with VR off, or a Vivecraft that does not answer as
  expected all leave the flat-screen mod.
- **Playtested in VR (the user, 11 Dec 2026), accepted as it is:** the menu "looks nice, looks big, feels
  immersive, selection works, fireball rendering, everything works". So Claude's choices stand: the menu's
  distance and size, the ball's size on the hand (20 cm across at first), the tap, the menu following as you walk.
  Not its staying put as you look round: see piece 11.
- **Not done:** the stamina bar stays with Vivecraft's HUD on the wrist (the user did not mention it). A
  throw is still a click, not a throwing motion.
- **Tests (11 Dec 2026):** the new `vr` scenario plays Vivecraft 1.3.19 on its own driver that needs no
  headset, moving the head and the hand: all pass (the menu opens in front, the hand picks Fireball and Skin,
  nothing in the middle or far off, the menu stays put as the head turns, letting go chooses, tap and trigger,
  the thrown ball leaves 0.06 blocks off the hand's line). The same through the link for versions before 1.3
  (`vrold`): all pass, on 1.3.19; the names it uses were checked in Vivecraft's source for 1.0.0, 1.1.0, 1.1.14,
  1.2.0 and 1.2.5, but no jar that old was run. `radial` and `handfire` without Vivecraft: all pass; with
  Vivecraft and VR off: all pass (one `handfire` check, the server's cast against the client's on the same tick,
  failed once and passed when run again: test timing). Not tested: seated mode, shaders.

### Piece 11 (the user, 11-12 Dec 2026): the VR menu curved round you, following your look

**The user's words.** 11 Dec, after playtesting piece 10: "it is still just in front of me. It still acts like
when you just turn ... your show HUD on wrist to head ... It doesn't really feel like in the world. ... Make it
attached to my look direction and that where I look the menu goes because I can like activate the menu and look
to the side and stop seeing it. So make it ... really an element in front of you, following you in the world.
Like basically how it would be without a menu when you just walk around and look around"; "I can look around,
the menu just stays behind". 12 Dec, on a voice call (speech recognition, so roughly): the menu is "the control
center to your mind" and must feel organic and immersive; on PC it pops up and "you feel like it's part of you",
but in VR "it feels like a poster in the world you are looking at". Asked whether it should curve around you
or be attached to the hand: attached to the hand "is a very bad idea ... I don't have strong arms and hands,
and I don't have the ability to use room scale ... movements. I need to just use the controller. So ... try the
curved and gaze following, and ... the like it currently is, and using the ... controller to select." Then
"Yeah, do that, and then I will test". And: "The current system for PC should be still the same when you are
PC only. But both should be possible, both should work ... It shouldn't be one prevents the other."

**Why it stayed behind:** Claude's own choice in piece 10, not a Vivecraft limit: `VrPanel.placeInFront` took
the look direction once, as the menu opened, and kept it; only the position followed the head.

**Built 12 Dec 2026, VR only:**
- **It follows your look**, by head or by stick, sideways and up and down: it glides after you and catches up in
  about a quarter of a second, upright. A small still zone (10 degrees): looking less far than that from its
  middle does not move it, so looking over the icons does not slide them away; past that it comes along until
  it is in front of you again. The following runs once per game tick and is smoothed between ticks, so both
  eyes always see it in the same place.
- **It curves round you** like the inside of a bowl at arm's length (1.2 blocks, as before), so every icon
  is as far from your eyes as its middle and faces you, instead of a flat poster. Its circles stay round (the
  menu is wrapped onto the bowl from its middle outward); the caption above it curves with it, its ends
  bending down a little like a gentle arch.
- **Choosing stays as it is:** point the controller (no arm reach needed, it is a pointer) and let go of the
  button, or pull the trigger; the tap. Not on the hand.
- **The PC menu is unchanged**, and nothing changes without VR: the curve and the following are only in the
  VR drawing (`RadialMenu.renderInVr`, `VrPanel`). `VrLink` is not touched, so every Vivecraft version is
  as before.
- **To check in playtesting (Claude's choices):** how fast it follows, the still zone's size, how strongly it
  curves (a bowl round your eyes), the arched caption.
- **Tests (12 Dec 2026), all pass:** `vr` (Vivecraft 1.3.19 on its headset-less driver): the hand, aimed from
  low at the side of the body at where an icon lies on the bowl (worked out in the test on its own), lands on
  it 0.00 units off; a 6 degree look aside leaves the menu still (0.00 units); one tick after a 45 degree look
  it has moved but is not in front yet (it glides); after half a second it is in front again (Skin 2.6 units
  off), also looking 30 degrees up (Fireball 3.0 off) and after a 60 degree stick turn (Fireball 2.4 off);
  then the rest of piece 10's checks (choosing, the tap, the fireball on the hand). `vrold`, the same through
  the link for old Vivecraft versions: all pass. `radial` without Vivecraft: all 70 checks pass and the PC menu
  looks as before. Not tested: a real headset, seated mode, shaders.

**The user's playtest (12 Dec 2026):** "everything works. It follows you, it is smooth, it is curved ... I realized
curving is not needed. Remove a curve and make it how it was. Just keep the follow your look, and then the angles of
when it should follow your look and all that is correct and fine, and it is smooth, but it is a bit too jerky ... When
I move it a bit, it jerks that way and is then smooth ... So fix the jerky, make it completely smooth, and remove the
curve, not needed."

**Changed after it (12 Dec 2026):**
- **The curve is gone:** the menu is the flat panel of piece 10 again (and the caption straight), still following.
- **Why it jerked, and the fix (Claude's reading of "jerks that way and is then smooth"):** (1) crossing the still
  zone, the menu set off at full speed at once (45% of the way in the first twentieth of a second), then slowed:
  now it follows like a weight on a soft spring (critically damped), setting off gently, speeding up and slowing
  down again, never overshooting; (2) on a slow head turn it caught up, stopped, waited for the next 10 degrees and
  set off again, in steps: now, once it follows, it keeps following until the head and the menu have both come
  to rest; (3) it moved 20 times a second and was blended between: now it moves every frame (once per frame, so
  both eyes still see it in one place). The still zone (10 degrees) is unchanged; it is in front again in about a
  third of a second (was a quarter), because it now starts gently.
- **Tests (12 Dec 2026), all pass:** `vr`: a panel of its own given exact frame times (100 a second) after a 45
  degree look: it sets off gently (0.41 degrees in the first hundredth of a second, 1.61 in the third; 7.4 after a
  twentieth, where it jumped 20 before), never moves back or past the look, is 1.7 degrees off after a third of a
  second and 0.00 after a second; in the game: a 6 degree look leaves it still, after a 45 degree look it faces the
  head (0.03 off) and the hand lands on Skin 0.01 units off; a slow, steady head turn (5 degrees a second, 6 s):
  once it follows it never stops and sets off again (0 ticks stopped) and keeps up (0.23 degrees behind); looking
  up and a 60 degree stick turn: the hand lands on Fireball; the pictures show the flat menu again; then the rest
  of piece 10's checks. `vrold`: all pass. `radial` without Vivecraft: all 70 checks pass. Not tested: a real headset.

### Piece 12 (the user, 23 Dec 2026): bestowal by close calls, without stress; Ximic learns from creatures

**Built and tested (23 Dec 2026), waiting for the user's playtest.**

**The user's words.** "My purpose with it is a situational caused legacy bestowal system which has a low chance
... At times it feels too easy, at times it feels too hard ... in the Lorien Legacies book series ... they develop
legacies in situations of high stress. And many times to do with the situation. One of the characters almost
drowned and developed water breathing. Another was in a situation where she was imprisoned and developed
invisibility." On stress: "stress is terrible because it is irritating and not exciting. And doesn't make sense,
and it is too easy, and is even more farmable because ... impenetrable skin ... or regenerate, you can just stand
and get attacked over and over". `LegacyBestowalHandler2` is the in-progress replacement of
`LegacyBestowalHandler`; the legacies handler 2 did not cover yet were left to the old stress system until
handler 2 was finished, on purpose (see "Bestowal by stress" in the inventory).

On Ximic: "In the book, they had limited legacies. But one character had Ximic, which made it so that he could
have any and all and infinite legacies but he had to observe them from others but how on singleplayer and I think
too huge overhaul to add other legacy bearing garde NPCs so what now".

The go-ahead: "Code new planned growing legacy bestowal and ximic as learning from mobs as we figured out and no
player learning in multiplayer yet document as planned for later maybe and do 5 cap".

**Decided by the user (23 Dec 2026):**
- No stress, no stress number on screen, no counting of hits. A legacy comes only from a close call, and the
  situation decides which ("So your idea is to combine the situation with being in danger without stress").
- The chance grows: 5% on the first close call, 5% more after each one that gives nothing, back to 5% after a
  new legacy ("growing legacy bestowal"). Asked whether that is too easy, and whether 1% growing by 1% would be
  better: "So 5% growing by 5 every close call is fine as rest of system balances it out" (Claude agreed, on
  the condition below that only close calls that fit a situation roll; 1% + 1% would mean about 12 close calls
  for a single legacy, 24 or more for one player in twenty).
- Noxen and Sturma need monsters too.
- The cap is 5 legacies, and Ximic comes after the fifth ("5, Ximic after the fifth legacy").
- Ximic learns legacies by watching creatures use their powers ("yes, creatures"), since Garde NPCs are too big.
- Learning from other players in multiplayer: not now. **Planned for later, maybe** (the user: "no player
  learning in multiplayer yet document as planned for later maybe"): watching another player use a legacy would
  count as a sighting, as in the books.

**How it is built** (the details are Claude's, from the proposal the user went ahead with; each is one number or
one rule in `bestowal/Bestowal.java` or `bestowal/Watching.java`, easy to change after playtesting):
- **A close call** is real damage that leaves you alive at 2 hearts (4 HP) or less, as in the old mod; a totem
  that saves you counts. A hit Impenetrable Skin or Intangibility stops is no damage, so it never counts, and a
  danger your legacies protect you from (fire with Lumen) never hurts you, so it never counts either. **A fall
  that would kill you** counts too, in the air, once per fall, judged on where you will land: water, lava,
  powder snow, cobwebs, ladders and vines, and a slime block save you, so they do not count; hay, honey and beds
  soften it; armour (Feather Falling, Protection), Resistance and Jump Boost count; the void always kills.
- **Safe first:** a close call rolls only when you have had none for 3 minutes. Every close call, rolled or not,
  starts the 3 minutes again, so one fight is one roll, and standing in danger (being hurt again and again at low
  health, also with Regeneras healing you in between) gives nothing.
- **The roll:** the chance is 5% plus 5% for every close call since your last new legacy that gave nothing
  (so 5, 10, 15 ... up to 100%), hidden. It is shared: what you nearly die of only picks which legacy. If several
  situations fit (burning in a dark cave in a fight), one of them at random. **Only a close call that fits a
  situation whose legacy you do not have yet rolls and raises the chance** (Claude's call, 23 Dec 2026, so a
  plain zombie hit cannot store chance up for the next real situation; as in handler 2, where only situations
  rolled). Regeneras ("nearly dying from anything, very rare") is its own 1% roll on every close call that gives
  nothing else (the old mod's 1%).
- **What you nearly die of** (at the moment of the close call):

  | Legacy | Situation |
  |---|---|
  | Submari | drowning |
  | Lumen | fire or lava (or you are burning) |
  | Glacen | freezing in powder snow |
  | Pondus | suffocating in a wall |
  | Avex | a fall: one that would kill you (in the air), or one that leaves you at 2 hearts or less |
  | Kinetic Detonation | an explosion (a creeper, TNT, anything) |
  | Accelix | a fight, while running (sprinting now or within the last second) |
  | Novis | a fight, trapped: in all 8 directions a wall or a monster within 3 blocks |
  | Teletras | a fight, cornered: monsters within 8 blocks on at least 3 of your 4 sides |
  | Noxen | a fight, in the dark: light 3 or less where your eyes are (until 27 Dec 2026 light 0; see below) |
  | Sturma | a fight, outside (open sky above you) in a thunderstorm |
  | Regeneras | anything (1%) |

  "A fight" means the damage came from a monster, or a monster is within 10 blocks.
- **The cap:** 5 legacies; Telekinesis does not count (everyone has it) and neither does Ximic. At the cap a close
  call cannot give a normal legacy; it can give Ximic (once: see below; before 26 Dec 2026 the same growing chance
  gave Ximic, certain by the 5th try). With Ximic there is no cap.
  Confirmed by the user on 25 Dec 2026 ("Keep 6 with Tele"), asked whether 5 should include Telekinesis: at the cap
  you have 6 legacies, Telekinesis and 5 earned by close calls; Ximic is the 7th, and after it there is no cap.
- **Ximic is very rare, never guaranteed, but not gone after one unlucky moment: 5 rolls in a player's life, 2%
  each, at most one a minute** (the user, 27 Dec 2026, after a playtest where a storm fight used the one 1% roll:
  "this 1% feels too hard", "not too rare but very rare", "it shouldn't be guaranteed"; then "1 minute" for the wait,
  over Claude's 5). Before (26 Dec 2026): one 1% roll in a player's life ("XIMIC is very overpowered and special.
  You can't always get it. It should be very rare", "out of all 9 garde, only 1 had it"); before that, the growing
  chance made Ximic certain by the 5th try. Now: at the cap, every close call that fits a danger is a Ximic roll,
  1 in 50, unless a Ximic roll was made in the last minute (so one fight rarely takes two); after 5 rolls, hit or
  miss, there is never another. About 1 player in 10 gets it (9.6%), as 1 of the books' 9 Garde. Saved with the
  player (`ximicRolls`); a save from 26 Dec 2026 whose one roll was used has used 1 of the 5. **A miss stirs Ximic,
  fainter each time** (the user, 27 Dec 2026, "Yes" to Claude's proposal, asked whether Ximic should have feedback
  like the others): the opposite of the others' stirring, which grows because their chance grows; Ximic's chance
  stays 2% and its rolls run out, so its infinity sign glows in shifting rainbow colours with one heartbeat, clear
  and loud on the first miss, dimmer and quieter on each (1, 0.8, 0.6, 0.4, 0.2), with "Something vast stirs... and
  sleeps again.", "It stirs again, fainter...", "Fainter still...", "Barely a flicker..."; the fifth flickers out
  with a goodbye, "The stirring fades. It will not come again." (until 27 Dec 2026 a miss showed nothing). Test:
  "ximicstir". A miss is not counted as a miss for the shared chance; a plain close call (no danger) does
  not use a roll. Numbers: `Bestowal.XIMIC_CHANCE`, `XIMIC_ROLLS`, `XIMIC_WAIT`. Test: "bestowal".
- **Noxen's darkness is light 3 or less** (the user, 27 Dec 2026, after being attacked in a dark oak forest at night
  and nothing fitting: "maybe too strict"; "Make Noxen light 3 or less"). It was light 0 (complete darkness: only
  deep caves and closed rooms). Now caves and mines away from torches, unlit rooms at night, under trees and dark
  forests at night, and deep water at night fit; anywhere by day, an open field at night (the moon gives 4) and
  near a torch do not. `Bestowal.DARK`. Test: "bestowal".
- **The list shows the waits** (the user, 27 Dec 2026: "make the list command name the time you have to wait, the
  time left", "the legacy wait should be part of the list"): `/ll legacy list` names each legacy still waiting after
  a close call, with the seconds left, soonest first ("waits: regeneras 5 s, lumen 18 s"), or "no waits". A legacy
  you have is left out. At the cap it shows Ximic's rolls instead: "Ximic 2 of 5 rolls used (2% each), next roll in
  48 s", "the next close call in a danger rolls", or "no more". Test: "legacylist".
- **Messages** (kept from the old mod; the user: "Keep the miss message and bestowal success message"): "You have been bestowed upon the X legacy." on a new legacy, "You felt a
  surge of power... but nothing happened." on every rolled close call that gives nothing. (Piece 16 replaced the
  miss message with the legacy stirring; on 26 Dec 2026 the user had it removed from plain close calls too, so it
  is gone: see piece 16.)
- **Telekinesis for everyone:** every player gets Telekinesis on joining, as in the old mod.
- **Ximic learns by watching.** Only with Ximic, only legacies you do not have. A creature's power counts as a
  sighting; 3 sightings of a legacy teach it ("You have learned the X legacy by watching."), and a sighting of
  the same legacy counts at most once a minute, so it takes three moments, not one burst. Each sighting shows a
  small white shimmer round you and a soft chime only you hear; there is no counter on screen. What counts
  (all vanilla behaviour, no new mobs):

  | Legacy | Sighting |
  |---|---|
  | Lumen | a blaze shoots a fireball at you, or hits you |
  | Glacen | a stray shoots an arrow at you, or hits you |
  | Submari | a drowned attacks you from under water, or a guardian attacks you |
  | Avex | a phantom attacks you |
  | Teletras | an enderman fighting you teleports within 16 blocks of you |
  | Kinetic Detonation | a creeper explodes within 8 blocks of you |
  | Sturma | a charged creeper explodes within 8 blocks of you |
  | Pondus | a vex attacks you |
  | Regeneras | a witch fighting you drinks a healing potion |
  | Novis | a wandering trader drinks its invisibility potion within 16 blocks, in sight |
  | Noxen | a warden attacks you (the bat was dropped: a bat never uses a power at you) |
  | Accelix | an ocelot runs from you |

  An attack counts even when Skin stops it: you still saw it. Every learnable legacy has a creature (the user
  asked, 23 Dec 2026); a few are rare, so their legacies are slow to learn: Sturma (a creeper struck by
  lightning), Noxen (wardens, only in ancient cities), Pondus (vexes, from evokers in mansions and raids).
- **Gone with stress:** the stress number on the action bar, the 5 minute Legacy Cooldown (the 3 safe minutes
  take its place) and the "NEVER DRINK MILK" warning (no status effects, so milk takes nothing). **Dropped by
  the user:** the splash potion of Chimaera Essence with each new legacy ("No chimera potion anymore", 23 Dec
  2026). How a Chimaera is made is for the chimaera piece (open question 6).
- **Saved** in the player's data (`LegacyData`, the same format 1 with new keys): the close calls that gave
  nothing, the time of the last close call, and Ximic's sightings.
- The op command `/ll legacy list` also shows the chance of the next close call, for playtesting.

**Differences from the old mod, for the playtest:** no stress (handler 1's 100-stress roll is gone); Accelix by
running for your life in a fight, not 500 blocks of sprinting; Novis, Noxen, Teletras, Sturma and Kinetic
Detonation by situations of their own (handler 1 gave them by stress); Submari only when you really drown (the old
check let each dip under water roll again); Avex not for a fall into water; a growing chance instead of 10%; the
3 safe minutes; Ximic at the cap (5) instead of 1% at exactly 3, and learning by watching (the old Ximic did
nothing); stress bestowal had no cap, now nothing passes 5 without Ximic.

- **Tests (23 Dec 2026), all pass:** `bestowal` (58 checks): Telekinesis on joining; 9 hearts left is no
  close call; drowning to 1.5 hearts is, an unlucky one gives nothing and the chance goes from 5 to 10%; 5
  seconds later, lucky or not, no roll and the 3 minutes start again; after 3 safe minutes drowning gives
  Submari and the chance is back to 5%; a plain close call does not raise the chance and can give Regeneras;
  burning gives Lumen, an explosion Kinetic Detonation, freezing Glacen; 5 legacies and Telekinesis is the cap,
  where a plain close call gives nothing and suffocating gives Ximic, not Pondus; with Ximic a sixth (Pondus); a
  hit Skin stops is no close call; a fall to 1.5 hearts gives Avex; a zombie's hit in the open daylight is no
  situation, running makes it Accelix, monsters on 3 sides Teletras, a thunderstorm Sturma (not without
  monsters); in a closed dark cell a fight is Novis and Noxen (alone, neither); a real 40 block fall into water
  is no close call and does not hurt, onto stone it gives Avex in the air and you land unhurt; without Ximic
  nothing is learned; a real charged creeper blast is a Sturma sighting (not Kinetic Detonation), a second
  within the minute does not count, the third teaches Sturma; a real enderman teleport (Teletras), a blaze's
  fireball (Lumen), a warden's attack (Noxen), a witch drinking healing (Regeneras, not fire resistance), a
  wandering trader's invisibility (Novis, not milk), a real ocelot running from you (Accelix); the new data is
  saved and loaded, and an older save without it loads as none. Older checks the change touches (Skin in
  `Player.hurt`, joining): `data`, `abilities`, `stamina`, all 87 pass. Not tested: a real game's play (how often
  close calls come, whether 5% + 5% feels right).

**What the old handlers really do (read 23 Dec 2026, `main`):** both run every server tick. Handler 1 adds 1
stress per hit on or from a hostile mob (before the hit is known to land, so blocked hits count), and at 100 gives
a 50% roll from Accelix 4, Noxen 6, Novis 1, Sturma 1, Teletras 1, Kinetic Detonation 1 (a legacy you have
wastes the roll; on average about 2,800 hits for one particular weight-1 legacy). Handler 2 rolls once per
situation: Submari does not check that you are out of air (each time your head goes under at 4 HP or less is a
new 10% roll); Avex counts any fall that would kill you, also into water; Accelix's "500 blocks" is about 185
(it measures from the block corner every tick); Regeneras is 1% each time you drop to 4 HP; Ximic is one 1% roll
when a situation gives you your third legacy. A flat 10% takes 7 close calls for half the players and 29 or more
for one in twenty.

### Piece 13 (the user, 23 Dec 2026): Flaming Hands on the fireball's fire; a hit burns the mob to ash

**Built and tested (23 Dec 2026), waiting for the user's playtest.**

The user's words: "Revamp Flaming hands ability. It should work the same as Fireball, the only difference being
that it ends at the entire hand is filled with fire part. So the same start as Fireball, the same grow over the
hand, but instead of popping off the hand and becoming a fireball, it just envelops the entire hand and stays
like that. And uses stamina while it's on, and then just like the old flaming hands, when you hit something, it
is set on fire. It should use the same visuals as fireball throwing, just stop before becoming a fireball, and
staying like that just before fireball state and using stamina and only disappearing/turning off when stamina
is emptied. When hitting a mob he shouldnt be set on fire with the current/ Minecraft vanilla fire but instead
the fire from your hand should when hitting mob envelop/engulf it and extend from your hit area/from your hand
and over the entire mob/engulfing it without looking like fire is thrown/shot/blasted". Then: "and should do
the same/use the same turn mob to ash visuals and instant death as fireball throwing", and "flaming hands
shouldnt toss a fireball". After the first build: "make it so that you can do both but if flaming hands and
fireball throwing are both on simultaneously and you hit with hand and you are in hand hit range while your hand
are fully covered in flames you do flaming hands attack but with fireball throwing on too at ranged distance
leftclick throws fireball instead of flaming hands attack and during this instance fireball doesnt have to
progress from start but just continues where flaming hands stopped and continues until becoming growing fireball
that pops off hand like normally during fireball throwing and if only fireball throwing or only flaming hands on
they act normally".

**How it is built:**
- **Lighting it:** still a switch on the radial menu. Switching it on lights the main hand the way a fireball's
  conjure starts: the same flowing flame (HandFire), starting at the wrist and spreading over the hand for the
  conjure's first 6 ticks. It stops there, on the conjure's own frame where the whole hand is covered, just
  before the flames would draw together into the ball (which starts to form at 70% of the conjure). No ball
  forms, and the hand stays like that. Lighting it plays the fireball's ignite sound.
- **Stamina:** it drains while it is lit, 0.12 a tick (`StaminaRules.FLAMING_HANDS_PER_TICK`, Human Fireball's
  rate: about 40 s from a full bar; a starting value for playtesting). The old 2 a hit is gone.
- **Going out:** only when the stamina is emptied (you are exhausted). Then it turns off: the switch goes off in
  the menu, and you choose it again to light it. Choosing it while exhausted turns it straight off again. The
  other switches stay on and work again once stamina is back; this one does not, as the user said "turning
  off". Switching it off in the menu, dying or losing Lumen also put it out (dying leaves the switch on, so it
  lights again after the respawn).
- **A hit while it is lit** (any melee hit, as before) does what a fireball's burst does to what it strikes
  (Incineration). A mob dies at once and burns to ash, or an iron golem melts, and its loot comes out cooked.
  The Warden, the Wither and the Ender Dragon take 18 damage. A player takes 18 damage and is set alight for
  5 s, as the fireball does (since piece 27 a player burns to ash). No mob gets vanilla fire. There is no blast, no burst sound and no scorched ground:
  nothing is thrown. The flames start where the hand touched the mob (where the crosshair met its box) and spread
  from there over its whole body in 7 ticks (`Incineration.SPREAD_TICKS`, about a third of a second). The charring
  follows them, spreading from the same place. A fireball's burst still engulfs a mob all at once.
- **The hand:** in first person the burning bare hand is drawn in place of the held item, as the fireball's is,
  and it keeps the game's punch swing. In third person, and for other players, the fire is on the model's hand;
  the arm is not raised, since this is not a cast. In VR the fire is on the real hand, and the item it holds is
  not drawn (as with the fireball). When it goes out, the flames shrink away in 4 ticks.
- **Flaming Hands alone tosses no fireball** ("flaming hands shouldnt toss a fireball"): a click with it is a
  punch. **Both on** (Flaming Hands lit and Fireball chosen for the left click), while the hand is covered in
  flames (no ball on it):
  - a left click on a mob in the hand's reach (where a punch lands: the game's own reach, the crosshair on it) is
    the Flaming Hands hit, and no fireball;
  - a left click on anything further (the air, a block, a mob out of reach) starts a fireball, and the fireball
    does not start from the wrist: its conjure carries on from the frame Flaming Hands stopped on (its 6th tick),
    so the flames draw together, the ball pops off the hand and hovers, grows while held, and the next click
    throws it, as a fireball always does. It costs a fireball's 12 as always; no second ignite sound (the hand is
    already alight).
  - While the ball is on the hand the hand is not covered in flames, so clicks are the fireball's (the next
    throws it) and a punch does not burn. After the throw the hand's fire grows again from the wrist, as at the
    start, and a fireball conjured straight after a throw starts from the wrist too.
  - The client decides which it is (it knows what the crosshair is on): with both on, a click on a mob in reach
    sends no fireball click. Iceball or Lightning chosen with Flaming Hands lit work as before (both happen).
  Only one of the two on: each works as it does alone.
- **Other players** learn that it is lit from a packet (`Packets.Hands`), sent again every second while it is lit.
  A player who comes into view, or you after a respawn or a change of dimension, sees it within a second.

- **Tests (23 Dec 2026), all pass:** `flaminghands` (31 checks, screenshots looked at): switched on, it lights on
  both sides, no fireball comes of it, it grows over the hand and holds on the conjure's frame, and stays lit,
  draining 0.12 a tick (5.5 in 46 ticks); third person front and back show the fire on the model's hand. A real
  click on a husk: it dies at once, the client burns it from the touch (on its near face, at chest height), the
  far side 6.75 ticks later, no vanilla fire, the stone under it unscorched, the hand still lit; the flames and the
  charring spread from the chest over the arms, head and legs, then ash and the burst. A pig's loot comes out
  cooked (3 cooked, 0 raw); an iron golem dies at once and melts; the Warden lives and takes 18, no fire. With
  Fireball chosen a click with the hand burning conjures and throws nothing; a ball on the hand goes out when
  the hand lights. Switched off, it goes out; stamina emptied (no overexertion), it goes out and the switch turns
  off, on the client too; chosen while exhausted, it stays off. `vrhands` (Vivecraft 1.3.19, headset-less driver):
  the fire grows on the real hand and stays (resting, raised, forward), the sword is not drawn while it burns and
  is back after. Older checks the change touches: `fireball`, `handfire`, `vr`, and `abilities` (its combined
  hit no longer includes Flaming Hands, which has its own scenario now: Ice Hands and Icicles), all pass.
- **Tests of both on (23 Dec 2026, later), all pass:** `flaminghands` again: with Fireball chosen too, a click on a
  husk in reach burns it to ash and no fireball comes; a click at the sky conjures a fireball the client first
  sees already past the conjure's 6th tick (the shots, one a tick, show the held fire drawing together into the
  ball with no restart from the wrist), it pops off, hovers and grows (18 ticks), the next click throws it, and
  the hand's fire grows again from the wrist and holds; Fireball alone (Flaming Hands off) conjures from the
  start. `fireball` and `handfire` still pass. Not tested: another
  player seeing it (one client only), and how it feels in real play.

**Differences from the old Flaming Hands, for the playtest:** it costs stamina while lit, not per hit; it goes
out and turns off when the stamina is emptied; a hit kills a mob outright and burns it to ash (the old one did
18 damage and 5 s of vanilla fire); the Warden, the Wither and the Ender Dragon get 18 damage and no fire; the
held item is hidden in first person while the hand burns.

### Piece 13, then (the user, 23 Dec 2026): Fireball and Flaming Hands become one ability, Pyrokinesis

**Built and tested (23 Dec 2026), waiting for the user's playtest.** It replaces Fireball and Flaming Hands; what
piece 13 says above about the burning hand, the hit and the fireball carrying on from the hand's fire still holds.

The user's words: "i got a good plan makes it faster easier more combat advantageous and simple ... i think we
should make flaming hands and fireball throwing one that always when activating it is flaming hands on hit in hit
range but fireball when ranged because while playing it feels stupid to have to switch then basically when
situation wants fball it is fball otherwise fhand". The name: "what do we call it then? pyrokinesis?", then "and
call it pyrokinesis". The stamina: "Pay per use" (Claude's proposal: 12 a burning hit, 12 a fireball plus its
growth as before, nothing while it is simply on). The icon: "so are we going to merge flaming hands and and
fireball radial icon or is that already what fireball icon shows if it is a flaming hand with fireball make the
combined ability just use that icon of fireball throwing" - Fireball's picture was a fireball alone, so the two
pictures are merged: Flaming Hands' hand in its flame, with Fireball's ball hovering over it.

**How it is built:**
- **One ability, Pyrokinesis** (`lumen.pyrokinesis`), chosen for the left click on the radial menu where Fireball
  was; Fireball and Flaming Hands are gone from the menu, which shows Lumen's two: Pyrokinesis and Human Fireball.
  Choosing it puts Iceball or Lightning away (one left-click ability at a time), as Fireball did. A saved player
  who had Fireball chosen comes back with Pyrokinesis chosen; Flaming Hands in a save is dropped.
- **While it is chosen** (and you can use legacies) the hand burns: lit as Flaming Hands lit it, from the wrist,
  holding on the conjure's 6th tick, with the ignite sound.
- **A left click on a mob in the hand's reach** (the crosshair on it, at the game's own punching reach), the hand
  covered in flames: the burning hit (piece 13), 12 stamina (`StaminaRules.BURNING_HIT`, a fireball's price, as
  it does what a fireball does). **Any other left click** (the air, a block, a mob out of reach): a fireball that
  carries on from the hand's fire, 12 to conjure plus up to 24 as it grows, as before. While a ball is on the hand,
  clicks are the ball's. After the throw the hand's fire grows again from the wrist; a fireball conjured while it
  is growing carries on from where it has got to.
- **Stamina per use only:** nothing while it is simply on, so stamina comes back between uses as always (after
  1.5 s without paying anything). The 2.4 a second of Flaming Hands is gone.
- **The stamina emptied** (exhausted): the hand goes out and Pyrokinesis is put away, as Flaming Hands turned off;
  a ball already on the hand is still thrown first (it was paid for), then it is put away. Choosing it while
  exhausted puts it straight away again. Dying or losing Lumen puts the hand out (it stays chosen after death).
- **Its line on the menu** (the user's words, 23 Dec 2026): "Ignite your hands: incinerate mobs up close or
  throw fireballs from range" (first "with a hit", then "use up close instead of with a hit"; no cost in it,
  unlike the other lines).
- **The fire on the hand bigger** (the user, 23 Dec 2026: "the flaming hands and fireball hand fire enveloping
  isnt big enough/covering enough it should completely cover/envelop hand", then "jsut the fire part the fireball
  doesnt need to change"): the flames on the hand (the burning hand, and a fireball's conjure before they draw into
  the ball) are wider, one more sheet of them lies along the hand, and they run from below the wrist to past the
  fingertips, so the whole hand is covered, in first person, third person and VR. At the conjure's 6th tick (where
  the burning hand holds) they still reach down to the wrist; they draw together off the wrist only in the
  conjure's last 2 ticks. The ball is as it was.
- **The icon:** Flaming Hands' hand engulfed in fire, the tongues rising past its fingers, with Fireball's ball
  hovering over it (`tools/gen_icons.py`, `pyrokinesis`).

- **The triangle inside the fire** (the user, 23 Dec 2026, from the playtest: "there is a weird trianlge inside the
  fire not visible on a normal hand"): the hand's fire is flat sheets of flame facing the eye, and the fire was
  tested against the hand's depth, so where the hand came nearer the eye than a sheet it hid the sheet: each sheet
  was cut along the hand's edges, and the cuts showed as sharp nested triangles. In first person (where the hand is
  drawn in a pass of its own) the fire is now drawn over the hand without that test, whole. Darkening the hand under
  the fire was tried first and did not help (the triangles stayed, and the hand showed dark at the pop). VR and
  third person are as before (drawn in the world, where the fire must stay behind walls).
- **Tests of these two (23 Dec 2026), all pass:** `pyrokinesis` and `handfire` (screenshots looked at): the fire on
  the first-person hand is whole, with no triangles, burning and through a conjure and the pop; put away, the
  flames draw back from the fingertips to the wrist over 6 shots, one a tick, and the bare hand is left. `vr` and
  `vrhands` (Vivecraft 1.3.19): the burning hand is bare, its sword back once the fire is out.
- **Going out is the lighting run backwards** (the user, 23 Dec 2026: "the turn flaming hands off click with radial
  just makes it go out isntantly it doesnt reverse the fire and should be the same as envelop with fire when
  turning on just reversed"): put away (on the menu, by choosing another left-click ability, or by the stamina
  emptied), the flames draw back from the fingertips to the wrist and go out there, over the same 6 ticks the
  lighting takes (before: they shrank away in 4 ticks). Lit again on the way, they grow again from where they are.
  **Then (the user, 24 Dec 2026, from the playtest):** "it seems to me it is faster than when the fire turns on. Is
  it? Make it the same progressiveness and speed for turning on and off." Both took 6 ticks along the same steps,
  but going out was drawn a tick ahead, so it began with a jump from the whole fire to five sixths of it (the
  lighting's jump, from nothing to a sixth, does not show). Now both are drawn moving from the last tick's count to
  this one's: the same 6 even ticks, one the other run backwards, with no jump. Tested (`pyrokinesis`, 0
  failures): the going-out shots, one a tick, played backwards match the lighting's shot for shot.
- **On player models** (third person, other players) the hand's flames are brought 0.4 blocks towards the eye
  (first person and VR as before): along the line of sight, so they stay where they are on screen, but a hanging
  hand swings a little behind the body's front, and seen from in front the body hid the flames' inner half.
- **Tests (23 Dec 2026), all pass:** `pyrokinesis` (37 checks, screenshots looked at): chosen, the hand lights on
  both sides and no fireball comes; nothing paid while it burns (0 in 43 ticks), and stamina comes back while it
  burns (50 to 62.75 in 51 ticks); a hit on a husk in reach costs 12.00, throws no fireball, and burns it to ash
  from the touch (the far side 6.75 ticks later), no vanilla fire, no blast; a pig's loot cooked, a golem melts,
  the Warden takes 18; a click at the sky conjures a fireball the client first sees at its pop (carried on from
  the 6th tick), it hovers and grows, is thrown, and the hand's fire grows again; choosing Iceball puts it away
  and the hand goes out, choosing it again puts Iceball away; chosen again it is put away; a fireball that empties
  the stamina leaves the ball on the bare hand, still chosen, the click throws it, then it is put away; chosen
  while exhausted it is put straight away; an old save with Fireball and Flaming Hands loads as
  `["lumen.pyrokinesis"]`. The bigger fire: first person, it grows from the wrist and ends covering the whole hand
  (no skin showing); third person from in front (4 shots) and behind, it wraps the whole hand. `vr` and `vrhands`
  (Vivecraft 1.3.19): the fire covers the real hand resting and raised, the sword is not drawn while it burns and
  is back after; the menu names it. Older checks it touches: `fireball` (now waits for the pop, as the conjure
  carries on from the hand's fire), `bigfireball` (exhausted, Pyrokinesis is put away after the throw: chosen
  again), `radial` (its name "Lumen: Pyrokinesis"), `handfire`, `charring`, `overexertion`, `hum`, all pass. Not
  tested: another player seeing it (one client only), and how it feels in real play.

**Differences for the playtest:** Fireball and Flaming Hands are one ability, Pyrokinesis; the hand burns all the
time it is chosen; a burning hit costs 12 (no drain while lit); a fireball nearly always carries on from the hand's
fire (it starts at the wrist only if the hand's fire has only just begun, as right after a throw); Pyrokinesis is
put away when the stamina is emptied (Fireball stayed chosen); its icon is new; the fire on the hand (and a
conjure's) is bigger and covers the whole hand, and in VR it is now quite large.

### Piece 14 (the user, 24 Dec 2026): every block burns, then turns to ash

**The user's words:** "The turning blocks to ash doesn't work correctly. It doesn't turn all blocks to ash. Make it
turn all blocks to ash. Stairs, slabs, wool, everything and anything. Whether it's a roof, a wall, or a floor. And
also make the blocks turn to ash. First burn a while and then turn to ash. Also by creating / using custom flames /
fire. With custom fire sounds, and it should also, anything that comes in contact with it, it should burn to ash.
It should burn a while and then the block turn to ash. And it should happen progressively, the burning and turning
to ash for blocks."

**What it does now (pieces 6 and 9):** a fireball's blast turns, at once, soil to Charred Earth, stone to Scorched
Stone, logs and planks to Charred Logs and Planks, and burns plants away; everything else (wool, stairs, slabs,
glass, sand, ores, metal...) is left as it is. Only blocks with a face open to the air, inside a ragged ball round
the burst, where the thrower may build.

**Asked 24 Dec 2026, Claude's suggestions in brackets; the user: "Use your suggestions":**
1. What a block turns into: (it burns for a while in the mod's own flames, then crumbles into ash that falls and
   settles as a thin layer of ash on what is below, as a burned mob's ash does: a roof or a wall burns away, a
   floor or the ground is left as a charred block, so the blast leaves a scorched hollow, not a hole into the
   caves).
2. "Anything that comes in contact with it": (a mob, player or dropped item touching a burning block burns to ash
   as a burning hit does; the fire spreads to touching blocks only inside the blast's reach, so one fireball can
   never burn down a whole forest or a whole house).
3. "Everything and anything": (every block that can be broken; not bedrock, barriers, portals and the like; a
   chest burns with what is in it).
4. How long a block burns before it falls to ash: (2 to 4 seconds each, starting at the burst and spreading
   outwards, so the burning and the ash go through the blast area progressively).

**How it is built** (the details are Claude's, from the suggestions the user took; each is one number or one rule
in `ability/Scorch.java` or `ability/BlockFire.java`, easy to change after playtesting):
- **What burns:** every block a blast reaches that can be broken. Not bedrock, barriers, portals, command blocks and
  the like (blocks that cannot be broken); not water, lava or anything waterlogged (wet); not blocks already burned
  (the charred blocks and ash). Only where the thrower may build, as before.
- **What each becomes:**
  - The natural ground stays and chars: soil, sand, gravel, clay, soul sand and soil become Charred Earth; stone,
    deepslate, tuff, netherrack, basalt, blackstone, end stone, sandstone, terracotta, obsidian and ores become
    Scorched Stone (cobblestone is built, so it burns away now; it used to become Scorched Stone). It burns on its surface and the fire goes no deeper into it, so a blast never opens a hole
    into the caves.
  - Snow and ice melt the moment the fire reaches them: snow is gone, ice turns to water (gone in the Nether).
  - Everything else burns away: wood, logs, leaves, plants, wool, carpets, stairs, slabs, fences, doors, glass,
    bricks, metal, furniture, anything. It burns, then crumbles into ash and is gone; a chest burns with what is
    in it. Logs and planks burn to ash too now, where they used to become Charred Logs and Planks.
- **Progressively:** the blast reaches what it did (a ragged ball of 2 blocks times the ball's size round the
  burst). What is open to the air catches first, nearest the burst first (a block of distance every 6 ticks,
  with a little chance in it). A block that burns away sets what touches it alight 6 to 12 ticks after it caught,
  inside the blast's reach only: a wall burns through, what is behind and under it catches, and the fire never
  goes on past the blast's reach. Each block burns 2 to 4 seconds before it turns.
- **The look:** the mod's own flames (tongues of flame from each burning block's open faces, embers, smoke), the
  block cracking apart over the second half of its burning, then (burning away) bursting into a cloud of ash and
  flakes that sinks and settles, as a burned mob's ash does. The ash lands on what is below as a thin layer of
  **Ash** (a new block, layered like snow: about one layer for every two blocks burned away, at most three deep),
  once what it lands on has stopped burning. Charred ground smoulders a few seconds more.
- **The sound** (new, made from scratch in `tools/gen_sounds.py`): a soft whoomp as a block catches, the
  crackling roar of the burning (one sound following the fire, louder the more burns), and a dry crumble as a
  block falls to ash.
- **Anything touching it:** a mob touching a burning block burns to ash, as a burning hit burns it (the Warden,
  the Wither and the Ender Dragon take 18, as from a fireball); a player is set alight and takes 18 (since piece 27: burns to ash); a Lumen
  holder is not hurt (their legacy guards them from fire); a dropped item, minecart, boat, painting, item frame
  or armour stand burns to ash and is gone.
- **Ash** (the block): grey, layered like snow, broken at once by hand or with a shovel, drops nothing; in the
  creative menu's Natural Blocks tab with the charred blocks.
- **Found while building it:** what a burning block holds up (a torch on a wall, a carpet on a floor, a flower on
  charred ground, a door's other half) pops off when that block goes first; what it would drop burns to ash at
  once, so nothing is left lying about. A block that only changes shape while it waits or burns (a fence that lost
  a neighbour, stairs re-turned at a corner, grass whose snow melted) still burns; only another block in its place
  stops it. Ash flakes that settled on a roof fall on when the roof burns away, instead of hanging in the air.
  Charred Logs and Charred Planks stay in the game (old worlds have them) but a blast no longer makes them.
- **Tests (24 Dec 2026), all pass (139 checks, screenshots looked at):** `blockash`, new: a hut (a wool front,
  planks and stone-brick sides, a glass back, a roof of slabs with a row of stairs, a planks floor with a carpet, a
  chest of diamonds, a wall torch) with leaves, a poppy, snow, ice, bedrock and a waterlogged slab round it takes a
  blast from inside. Nothing turns at once; 12 ticks in only 9 of about 474 blocks burn; the floor catches at 10 to
  12 ticks, the roof's far corner at 26 to 27, the open grass outside at 21 to 23, the ground under the floor only
  after the floor (22 to 23); each block standing on its own burns 41 to 68 ticks before it goes; all the hut
  burns away, the diamonds with it, nothing left lying about (the torch, carpet and poppy that popped off burned
  too); ash settles (25 blocks of it, at most 3 layers); no vanilla fire; the grass chars and the dirt under it
  does not; the ground under the burned floor chars; snow gone, ice water, bedrock and the waterlogged slab
  stand, the grass out of reach untouched. A pig put on burning grass burns to ash, an armour stand and a dropped
  item burn away, the player holding Lumen standing in it is not hurt; the client draws the burning (178
  blocks). Shots: the flames on the walls and roof, the cracks, the ash cloud and flakes, the ash ring where the
  walls stood. Older checks it touches, now waiting for the fire to burn out: `charring` (sizes, reach, the pig
  rounds), `bigfireball` (the grass chars, the stone scorches, the log, planks and poppy burn to ash, nothing
  dropped), `fireball`. Not tested: the sounds (the test games are muted), another player seeing it, a fire
  across many chunks, and how it feels in real play.

**Differences for the playtest:** a blast no longer turns anything at once: everything it reaches catches, nearest
first, burns 2 to 4 seconds in the mod's own flames, cracks, and turns; walls, roofs, floors, wool, stairs, slabs,
glass, bricks, cobblestone, metal, chests and all burn away to ash (they were left as they were); logs and planks
burn away too (they became Charred Logs and Planks); snow and ice melt; the ground chars as before, now after its
burning; anything touching a burning block burns (a player not holding Lumen took 18; since piece 27 they burn to ash); ash settles as the new Ash
block; three new sounds (catching, the fire's roar, crumbling); the blast's one smoulder is now each charred
block's own.

### Piece 15 (the user, 24 Dec 2026): the hologram tutorial, how a legacy is gained and how it is used

**The user's words.** First: "Create a tutorial system for the superpowers ... I would like a system where there is a
tutorial hologram. Like when you select how to get Lumen, it shows a hologram of a player going into lava ... I like
in game, in world" (Claude's advice, below "New features", was taken: "Yes"). Then, before it was built: "The
tutorial needs usage instructions to but my idea and what I actually meant and that is higher priority than how to
use power is how to get power I mean the growing change danger situational bestowal system but both important so
implement holographic tutorial in a way of explaining both intuitively".

**How it is built** (the details are Claude's; each is one rule or one line of text, easy to change after
playtesting):
- **Opened from the radial menu, no new menu or key.** The legacies you do not have yet are in the circle too, in
  their usual places: each one icon, its own picture, dim and grey, on the inner circle. Pointing at one shows its
  name and "not yet yours", and under it how it is gained, in one line ("Wakes when you nearly die in fire or
  lava"). A small
  third line says what a click does: on a legacy you lack, "Click: see how it is gained"; on one of your abilities,
  "Right-click: see how it is used" (a left click still chooses it, as before).
- **What plays it:** a click (either button) on a legacy you lack plays how it is gained; a right-click on one of
  your abilities plays how it is used. In VR the hand points as always: the trigger on a legacy you lack, the use
  button on one of your abilities (the controller's buttons only, no reaching out). The menu closes and the scene
  plays.
- **The hologram:** a small living picture of the scene, half size, floating in front of you about two blocks off
  at waist height, where you were looking (it stays there: you can walk round it), on a soft disc of light in the
  legacy's colour. It is see-through, in its own colours, with faint lines of light running through it, and it is
  drawn over the world, so a wall or the ground never cuts it. The figure in it is you (your skin). Over the figure,
  a row of hearts shows its health when that matters. One line of text under it says what is happening, step by
  step. It plays once (10 to 20 seconds) and fades; opening the menu, or walking more than 12 blocks away, ends it;
  choosing it again plays it again. Only you see it, and it works the same in VR.
- **How a legacy is gained** (piece 12's bestowal, told the same way for every legacy, so one scene teaches the
  whole system and each scene shows its own danger): the figure meets the danger (Lumen: it walks into lava and
  burns, its hearts falling to two) and lives: a close call, but nothing happens ("You felt a surge of power... but
  nothing happened"); time passes, its hearts fill again, and a faint glow gathers round it: the next close call is
  more likely; it meets the danger again, and this time the legacy wakes in a burst of its colour, its picture
  rising over the figure. Lumen's lines:
  1. "Lumen wakes when you nearly die in fire or lava."
  2. "Live through it at two hearts or less: a close call."
  3. "Often nothing happens, but each close call makes the next more likely."
  4. "Close calls count three minutes apart. Rest, then face it again."
  5. "Lumen is yours."
- **How a power is used:** the figure does it, step by step, with the button for each step in the line. Lumen:
  - Pyrokinesis: "Choose Pyrokinesis: your hand burns." / "Left-click a mob up close: it burns to ash." /
    "Left-click further off: a fireball forms over your hand." / "Hold it and it grows. Left-click again to throw."
    / "Where it bursts, everything burns to ash."
  - Human Fireball: "Switch Human Fireball on: you burn." / "Mobs touching you burn and die, and fire springs up
    where you walk." / "It drains stamina fast. Switch it off on the menu." (Written first as "Anything touching you
    burns to ash", which is not what it does: it keeps you alight, gives mobs within a block 20 damage and fire,
    and lights fire at your feet; it does not burn them to ash. The line says what it does.)
- **The lines for every legacy now, the scenes Lumen first:** pointing at any legacy you lack tells how it is gained
  (piece 12's table); Telekinesis, which everyone has, and Ximic ("Once you have five legacies, a close call wakes
  Ximic instead") have lines of their own. Lumen's scenes are built first for a playtest; the other legacies' scenes
  come after it, the same way.

**Built (24 Dec 2026), for the playtest:**
- **The menu** (`client/radial/RadialMenu`): every legacy has its group in the circle, always in the same order, so
  each keeps its direction; one you lack is one grey icon on the inner circle (its picture with the colour taken out,
  `LockedIcons`), dim, a little brighter while pointed at. The caption has room for three lines. The lines for all
  14 legacies are in the language file (`tutorial.lorienlegacies.how.*`); the third line ("Click: see how it is
  gained", "Right-click: see how it is used", in VR "Trigger: ..." and "Use button: ...") shows only where a scene
  exists. Starting a scene closes the menu without choosing anything; it opens again only once the key has been let
  go, and opening it ends a scene that is playing.
- **The hologram** (`client/tutorial/Hologram`): once a frame, after the world (each eye in VR), the scene is drawn
  on its own into a picture of the screen's size with the world's camera, then laid over the world through the
  `hologram` shader: see-through (about half), a fifth of the legacy's colour mixed in, fine lines of light drifting
  up and now and then a brighter band climbing. The words are drawn after it, in the world, over everything, facing
  you: the scene's title in the legacy's colour, and the line of the moment, which fades in. It fades in and out over
  0.6 s. It stands 2.8 blocks ahead of the eyes, its floor 0.65 below them (about the waist); the words are on the
  front of its floor, where they are in view when you look straight ahead.
- **The stage** (`client/tutorial/Stage`, `Script`): real blocks and lava, the figure (a player that is never in the
  world, in your skin and model), real mobs, all drawn by the game's own renderers at half size; the figure's hand
  fire and fireball are Pyrokinesis's own (HandFire, drawn to the figure's size: `HandFire.modelSize`); the flames,
  smoke, embers and ash are Lumen's own pictures. Hearts are the game's, shaking at two hearts or less; the stamina
  bar is the HUD's. A mob burned by Lumen gets Lumen's flames, darkens to a husk and crumbles to ash (no vanilla
  fire); a block burns, darkens and crumbles into a little pile of ash; the ground chars into Charred Earth.
- **Lumen's scenes** (`client/tutorial/LumenScenes`): how it is gained, 20 s: into the lava, the hearts fall to two,
  out, a pale ring of light (the surge, nothing happened) and a faint glow that stays (the next is likelier); a
  clock over the figure counts 3:00 down while its hearts fill; into the lava again, and at two hearts a burst in
  Lumen's orange, sparks, Lumen's picture rising, the fire on it gone, its hand lit. Pyrokinesis, 17 s: the
  Pyrokinesis picture (chosen), the hand lights; a pig up close is struck and burns to ash; a zombie further off:
  a click conjures the ball, it grows while held, the next click throws it, and the burst burns the zombie, a
  plank block, a poppy and grass to ash and chars the ground round it. Human Fireball, 13 s: chosen, the figure
  catches fire, walks; fire springs up at its feet; a pig it touches burns and dies (the game's death); the stamina
  bar drains; chosen again, the fire goes out.
- **Only Lumen has scenes yet** (`client/tutorial/Tutorials`): a click on any other legacy you lack shows its line
  but plays nothing.

**The look, settled** (the user, 24 Dec 2026, after watching a test game): "it looks stunning my idea was actually
everything light blue and i worried about colored details and your approach is better than mine". So the hologram
keeps the scene's own colours (blocks, skin, fire), see-through, with only a touch of the legacy's colour, not
everything in one light blue.

**Tests** (`autotest/TutorialScenario`, "tutorial", and "tutorialvr" with a Vivecraft jar): the grey icons and
their caption; a click plays the gain scene, the menu closes and stays shut while the key is held; each line at its
moment, with screenshots; it ends by itself; a right-click on Pyrokinesis plays its scene and letting go of the
key does not choose it; opening the menu ends it; Human Fireball's scene; going 14 blocks away ends it; a legacy
with no scene plays nothing. In VR: the trigger on the grey Lumen and the use button on Pyrokinesis, seen in the
eye. "radial" checks the grey icons too.

**Differences for the playtest:**
- The radial menu now shows every legacy: the ones you lack as grey icons, so the circle is fuller and a little
  bigger when you have few legacies.
- A right-click on Pyrokinesis or Human Fireball in the menu plays its scene (before, a right-click did nothing).
  In VR the use button on the menu does the same (before, it was swallowed).

### Piece 16 (the user, 24 Dec 2026): getting a legacy feels like going after a superpower, not a chore

After a few minutes with piece 12, the user: "I've played the game for a few minutes and already felt that the power
system is too hard or too unforgiving or too grindy ... does every power have a 3-minute cooldown? And is it
universal? ... that sounds very irritating like what to do during that 3 Min". Then: "I'm worried that this is gonna
feel like a chore and not like I'm going after a superpower." Claude's explanation: the 3 minutes locked nothing,
but they were one wait shared by every legacy, every close call (even one that could give nothing, such as a plain
zombie hit) started them again, and a hidden 5% + 5% meant about 5 near-deaths for one legacy (9 or more for one
player in ten), each one a failed try that said only "You felt a surge of power... but nothing happened". Claude
proposed four changes; the user: "Build all four". On the wait: "But is 30 seconds not too short? Should it be rather
1 minute" (Claude: 30 seconds is enough, since the wait only keeps one danger from counting many times, and being hurt
again and again in it starts the wait again whatever its length; it is one number to change after playtesting).
Then: "And shouldn't we also make the waiting time per legacy? ... the lumen wait can make it more unforgiving to
wait for another legacy" (Claude agreed: one wait for each legacy).

**Decided:**
1. **Fewer tries:** the chance is 20% on the first close call and 20% more after each one that gave nothing (20, 40,
   60, 80, 100%): usually 2 or 3 close calls, never more than 5. Still one chance shared by every legacy, back to
   20% after a new legacy.
2. **A short wait, one for each legacy:** a close call tries for a legacy only when you have not tried for that
   legacy in the last **30 seconds**. A try for Lumen makes only Lumen wait: you can try for Submari at once. Only a
   close call that could give that legacy starts its wait again (being hurt again and again in the same lava is one
   try); a plain zombie hit no longer blocks anything. At the cap Ximic has its own wait (since 27 Dec 2026 Ximic has 5 rolls in a life, at most one a minute: see the cap in piece 12). Regeneras ("nearly dying
   from anything", its own 1%) waits 30 seconds after any close call, so standing at two hearts while being hit
   cannot roll it every second.
3. **You feel it getting closer:** a try that gives nothing makes the legacy stir, stronger each time, as powers
   first show in the books: its picture glows in front of your eyes in its colour for about three seconds, with a
   heartbeat (one beat, then two, then three) and a line under it: "Something stirs in you...", then "It is
   waking...", then "It is almost awake." It replaces the "surge of power... but nothing happened" message for a
   try; a plain close call (one that could only give Regeneras) says nothing (the message is gone altogether: the
   user, 26 Dec 2026, "i dont like that message for no match ... should we have no message", then "Remove it"). If the close call fitted
   several legacies, one of them stirs. In VR it hangs in front of your eyes the same way, and the controllers
   pulse with the heartbeat.
4. **The tutorial shows the same:** Lumen's gain scene: after the first close call Lumen's picture flickers faintly
   over the figure with the first line; the clock shows 0:30; the second close call wakes it. Its lines 3 and 4
   become "If it does not wake, it stirs: the next close call is likelier." and "Close calls count 30 seconds
   apart. Heal, then face it again."

**Built (24 Dec 2026):** `bestowal/Bestowal.java` (the numbers, the waits; each legacy's last try is saved in
`LegacyData` as `lastTries`; the old shared `lastCloseCall` is dropped on loading), `Packets.Stir` and
`client/bestowal/Stirring.java` (on the screen over the crosshair; in VR on a panel in front of the eyes, fog
switched off while it draws so it shows in lava and under water; the heartbeat is the game's own warden heartbeat),
and the tutorial's `Stage.stir`.

**Tests:** "bestowal" (the 20% steps; 5 seconds later no roll and the wait starts again; a try for Submari leaves
Lumen free; a plain close call starts no legacy's wait; Regeneras waits after any close call; 100% after 4 misses;
Submari and then Lumen stirring on the screen with the right lines; saved and loaded, and an older save), "tutorial"
(the new lines and the 0:30 clock) and "tutorialvr" (the stirring in front of the eyes in VR).

**Differences for the playtest:**
- A legacy usually wakes after 2 or 3 close calls (before about 5), never more than 5.
- 30 seconds between tries for the same legacy (before 3 minutes for all of them together).
- A failed try shows the legacy stirring instead of the chat message "You felt a surge of power... but nothing
  happened"; a plain close call (one that fits no danger, or at the cap no danger for Ximic) shows nothing at all
  (the message removed, 26 Dec 2026; test "bestowal" checks nothing reaches the chat).



### Piece 17 (the user, 24 Dec 2026): how every legacy is gained, as a hologram

The user asked: "Make a holographic tutorial for every ability. I'm planning to overhaul every ability. Should we wait
until then? ... would it be fine to create it now and ... recreate it again later?" Claude's advice: the hologram
itself is built once and each scene is a short script on it, so an overhaul only rewrites that ability's script. How
each legacy is **gained** does not depend on how its abilities work, so all of those now; how each ability is **used**
as the last step of that ability's overhaul (as Pyrokinesis got its scene after its rework), or sooner for one that
confuses now. The user: "Yes" (to building the gain scenes for the other legacies next).

**Every gain scene tells the same story, on the same clock, so one teaches them all** (Lumen's, piece 15, now on it
too): line 1 names the danger; the figure meets it and its hearts fall to two ("Live through it at two hearts or less:
a close call."); it gets away, and the legacy stirs over it ("If it does not wake, it stirs: the next close call is
likelier."); the clock counts 0:30 while it heals ("Close calls count 30 seconds apart. Heal, then face it again.");
it meets the danger again and the legacy wakes ("<Legacy> is yours."); one last line says what the legacy does now,
and the scene shows it. Clicking a grey icon on the menu plays it, as for Lumen. Telekinesis, which everyone has, has
none. The scenes, and what each shows after it wakes (true to the game now; passives start on when a legacy wakes):
- **Submari:** the figure drops into a pool and drowns, bubbles rising; it climbs out. After: it stays under, calm,
  no bubbles, its hearts still: "Now you breathe underwater."
- **Glacen:** it sinks into powder snow, frost creeping over it, its hearts frozen. After: the frost melts away:
  "Now the cold cannot freeze you."
- **Pondus:** sand falls on it and buries it; it digs out. After: Intangibility switched on, it walks out through the
  sand: "Switch Intangibility on: you pass through blocks."
- **Avex** (told as the game has it, piece 12): a fall that would kill you counts while you are still falling, so
  the figure climbs a pillar and jumps off ("It counts while you are still falling."); in the air Avex stirs, and the
  fall kills it ("It did not wake, so the fall killed you."); it respawns ("If it does not wake, it stirs: ..."), the
  30 seconds pass, it jumps again, and Avex wakes in the air: it flies, and lands gently: "Double-tap jump to fly."
- **Kinetic Detonation:** a creeper walks up and blows up beside it. After: Charge switched on, a cobblestone it
  throws blows up a zombie: "Switch Charge on: a stone you throw explodes."
- **Accelix:** zombies chase it and hit it as it runs; it fights them off. After: it is gone in a streak: "Sprint, and
  nothing can catch you."
- **Novis:** walls and zombies hem it into a corner; it fights them off. After: Invisibility switched on, it
  vanishes, the zombies look round for it, and it shows itself again across the stage: "Switch Invisibility on, and
  they cannot see you."
- **Teletras:** zombies close in on three sides. After: Teleport chosen, it is gone in a purple flash and appears
  across the stage: "Choose Teleport: right-click takes you where you look."
- **Noxen:** the torch goes out and a zombie attacks in the dark. After: the dark lifts into a pale night sight, and
  it kills the zombie: "Now you see in the dark."
- **Sturma:** rain and lightning, a zombie fight in the storm. After: Lightning chosen, bolts strike the two
  zombies: "Choose Lightning: left-click strikes what you look at."
- **Regeneras** (its own story, since it is a rare 1% that neither grows nor stirs): "Regeneras may wake after any
  close call, whatever nearly killed you."; a fight brings it to two hearts and nothing stirs ("It is rare: most
  close calls give nothing, and it never stirs."); the wait; the next one wakes it, and its hearts fill fast in
  green sparks: "Now your wounds heal fast."
- **Ximic:** five legacies shine in a row over the figure ("With five legacies, a close call wakes Ximic
  instead."); into lava, the stirring (Ximic's), the wake, and Ximic joins the row. After: "Now watch creatures use
  their powers: three sightings teach you that legacy."; an ocelot runs past three times, and Accelix wakes from
  watching it and joins the row.

Built: `client/tutorial/GainScenes` (the shared steps: `scene`, `closeCall`, `stirs`, `waits`, `wakes`, `now`, on
one clock, and the twelve scenes; Lumen's uses the same steps, its words unchanged, now shared keys); the stage
gained what they needed: see-through water, bubbles, snow, dust, sparkles, speed streaks, a creeper's blast (white,
grey smoke, flying clods), lightning bolts and flashes, rain, the dark and night sight, frost over a body, frozen
hearts, falling blocks, a thrown block, invisibility, a teleport, a respawn, and a row of legacies over the figure;
in the dark a night wall stands behind the stage, so the dark reads as dark through the see-through hologram. The
words now grow upward when they need more than the title and two lines, so a long line never runs into the hotbar,
and the title may be a little wider (a long legacy's name stays on one line).
All in VR too (the same hologram). Tests: "gainscenes" plays each scene to three moments (the danger, the stirring,
once it wakes), checks the words and takes screenshots (`gain_*`); "gainscenesvr" sees three in the eye.

Differences for the playtest: none in how legacies are gained (the scenes only show it). Lumen's scene is the same;
its title is now the shared "How Lumen is gained". To check: the Avex scene shows the figure dying, because that is
how the game has it (a missed roll on a fall that would kill you is a death); say if Avex should save you anyway.


### Piece 18 (the user, 24 Dec 2026): a hologram of how every ability is used

After piece 17 Claude wrongly said "we agreed" the usage holograms would wait for each ability's overhaul; it had
only been Claude's advice, and the user's "Yes" was to the gain scenes. The user: "yes add usage holograms to all is
it easy to change later" (yes: each is one short script on the shared stage; an overhaul rewrites only its script).
Asked whether usage holograms spoil the powers: they play only from an ability on the menu, and a legacy's abilities
are on the menu only once it is yours, so you see how to use a power only when you have it. The gain scenes' last
seconds show a glimpse of the power (piece 17); the user asked if that is fine, Claude said yes (what the power is,
not how to use it, and it gives the chase a goal), so it stays.

**Every ability has its usage hologram**: right-click it on the menu (the use button in VR), as for Lumen's two.
Each says how it is chosen (always on / switch it on / choose it for left or right click / use it on the menu), shows
it working as the game has it, and says what it costs. True to the game now:
- **Superspeed:** sprint and you run with superspeed; sprint in water and you swim like a dolphin; drains while you
  run fast.
- **Flight:** double-tap jump to fly; sprint while flying for superman flight; drains while flying.
- **Night Vision:** always on: in the dark you see as by day; free, even exhausted; it can be switched off.
- **Regeneration:** hurt, you heal fast; each heart healed costs stamina; exhausted, it stops.
- **Water Breathing:** under water you never drown; free, even exhausted.
- **Iceball:** left click throws an iceball; what it hits is held frozen for a few seconds; 6 a throw.
- **Icicles:** switched on, every hit raises icicles under what you hit, hurting it and holding it; 5 a hit.
- **Ice Hands:** switched on, every hit freezes what you hit solid, shaking with cold, unable to move for over a
  minute; 3 a hit.
- **Freeze Water:** switched on, water under you and water you look at turns to ice: walk across it.
- **Charge:** switched on, holding cobblestone, dirt, sand or gravel, one block is charged into an explosive;
  right-click throws it; it blows up where it lands, even on a near miss; 8 a charge.
- **Invisibility:** switched on, you vanish and monsters lose track of you; drains, faster while you move.
- **Impenetrable Skin:** switched on, almost nothing hurts you, arrows bounce off, and you hit as with Strength V;
  drains, more for every hit it stops.
- **Intangibility:** switched on, you pass through blocks, monsters and arrows and nothing hurts you; twice the
  drain inside blocks.
- **Lightning:** left click strikes the creature you look at, up to 10 blocks off; 12 a strike.
- **Weather:** used on the menu, the weather takes a step: clear to rain, rain to thunder, thunder to clear; 30 a
  step.
- **Push / Pull:** right click throws every creature and item around you away / pulls them in; heavier costs more.
- **Move:** switched on, the nearest creature or item floats in front of you and follows your look; switch it off
  to let go; drains by weight.
- **Deflect:** right click: for one second almost nothing hurts you and arrows bounce off; 4 a deflect.
- **Teleport:** right click the block you look at, up to 10 blocks off, and you stand on it; further costs more.

**The hologram's speed and controls** (the user, 24 Dec 2026: "For hologram tutorials for how to get it is too fast.
Make it slower and make it also possible to change the speed faster and slower of a slider when it appears, the
hologram, and also make it possible to rewind and forward and pause."):
- The gain scenes play at three quarters of their old pace (a third longer); the use scenes at their own.
- While a hologram plays, its controls are a bar at the top of the screen: back 5 seconds, pause / play, forward 5
  seconds, a speed slider (0.25x to 2x of the scene's pace; the chosen speed stays for the next hologram until the
  game is restarted) and close, with a line under it of how far the scene is. Keys as well: space pauses, the left and
  right arrows go back and forward, up and down change the speed. The game goes on behind it, unpaused.
- Escape or close ends the hologram; the bar goes by itself when the hologram ends. In VR the bar is a screen like the
  game's own, pointed at and clicked with the controller (Vivecraft's laser pointer).

**Accelix's gain scene** (the user, 24 Dec 2026: "you run while zombies hit you and reach end of hologram area and
stop running change that either when reaching end you keep running in place or make entire hologram animation tutorial
you running in place you decide"): at the edge it keeps running on the spot, dust at its heels, while the zombies hit
it from behind, then turns to fight them off. Claude chose this over the whole scene on the spot, as the escape at its
end runs across the scene.

**Differences to check in playtesting:**
- The controls are a screen, so while a hologram plays the mouse is free and you do not walk or look round; the radial
  menu does not open over it (before, opening the menu ended the hologram; now Escape or close does).
- Each usage scene is a first version, to be rewritten with its ability's overhaul.

**Built:** `client/tutorial/UseScenes` (the 20 scenes, registered in `Tutorials`), `HologramControls` (the bar),
`Hologram` (pace, pause, seek by building the scene again, speed), new stage parts (arrows and items, icicles, ice,
thrown items, held items, frozen solid, running on the spot).
**Tests:** "usescenes" (every ability has a use scene; each new one jumped to each of its lines, words checked, a
screenshot each), "usescenesvr", "hologramcontrols" (pace 3/4, pause, 2x, 0.5x, back and forward 5 s, Escape, Accelix
running on the spot), "hologramcontrolsvr"; "tutorial", "tutorialvr" and "gainscenes" again: all pass.

### Piece 19 (the user, 24 Dec 2026): mining at full speed while flying with Avex

The user: "make it so you are not penalised and not forced to mine slow make normal mining/breaking
physics apply while in avex creative flight mode".

- Vanilla breaks blocks 5 times slower while your feet are off the ground. While flying with Avex
  (creative-style or superman flight) that penalty is skipped: blocks break as fast as standing on the
  ground. Everything else in mining is vanilla (tool, enchantments, Haste, water penalty).
- Only Avex flight: falling, jumping, slow-falling after Avex is cut, and Intangibility's flight on its
  own keep the penalty.
- **Built:** `LegacyFlight.minesAsOnGround`; `PlayerMixin` turns `onGround()` inside
  `Player.getDestroySpeed` true for it.
- **Tests:** `AvexMiningScenario` ("avexmining"): ground speed on the ground, 1/5 off the ground,
  ground speed flying with Avex, 1/5 flying without Avex.
- **Difference to check:** a new behaviour the user asked for; the old mod mined slowly while flying.

### Piece 20 (the user, 25 Dec 2026): Human Fireball revamped and folded into Pyrokinesis

The user: Human Fireball's fire should climb the body as Flaming Hands' fire covers the hand ("start from the
legs and go up and cover the body and the arms one after the other progressively in a growing fashion"), the
whole body "enveloped in flames", not "one single fireball"; reuse the hand's look or make new flames of the same
look. Combine everything into one ability: left and right click together is Human Fireball, a left click near
something the burning hand, further off a fireball. While it lights you look down and see your whole body in
first person. A burning hit: the fire "should move / climb, expand from your hand to the thing being attacked",
never a beam or a shot, then spread as it does. Hitting a block or the ground with the burning hand burns it.
The burning hit is what the hand really hits (the game's own reach and crosshair), not anything merely near.

**Settled with the user (25 Dec 2026):**
- The ability keeps the name **Pyrokinesis** (Lumen is the legacy); Human Fireball is no longer an ability of its
  own (gone from the menu; a save with it switched on loads without it).
- The body shows in first person **only during Human Fireball**.
- Lighting it **tilts the camera down by itself** to watch the flames climb, then gives it back. In VR the user
  asked for the same, done smoothly; not possible (see Differences).

**How it works:**
- **Both clicks:** with Pyrokinesis chosen, a left and a right press within 4 ticks (0.2 s) of each other, either
  first, lights Human Fireball; again puts it out. The left click goes at once as always; a fireball it began is
  taken back by the server and its stamina given back (`Lumen.ignite`). A right click for the chosen right-click
  ability (Telekinesis, Teletras) waits those 4 ticks while Pyrokinesis is chosen, so a both-click never fires it.
  In VR: both triggers. Human Fireball goes out with Pyrokinesis (put away, exhausted, legacies unusable) and when
  its drain (unchanged, 0.12 a tick) finds nothing left; it is not saved.
- **Body flames** (`client/fire/BodyFire`): the burning hand's flowing sheets of flame laid along each part of the
  model; over 24 ticks they catch at the feet and climb, each sheet growing as the fire reaches it: legs, body,
  arms (shoulders down to the hands), head; going out they run back the same way. A glow over the body. The game's
  own "on fire" flames (on the body and across the screen) are hidden meanwhile; the player still burns as before
  for the game (mobs touching you burn, fire at your feet, fire immunity).
- **First person:** while it burns your body is drawn in first person without its head, in place of the
  first-person hands (BodyViewMixin, PlayerRendererMixin, ItemInHandRendererMixin), leant back 35 degrees about the
  feet and moved 0.75 blocks forward (a box-shaped body seen from straight above shows only its shoulders: notes.md);
  its flames are drawn smaller (0.55) and without the glow, being right under the eye. Lighting it tilts the camera
  to 75 degrees down over 7 ticks, holds while the flames climb, and eases back to where it was (8 ticks); the
  mouse does not turn the view meanwhile.
- **Fire where you walk:** it springs up in the block you just left, never the one you stand in (before: the one
  you stood in, every tick). Standing in a fire block filled the new first-person view with the fire block and its
  smoke.
- **VR:** the view is never moved and the first person is Vivecraft's; the flames are drawn round where your body
  is (legs and body under the headset, the arms from the shoulders out to the controllers).
- **The burning hit's fire creeps** (`FireFx.creep`, `Packets.Creep`): small tongues catch along the way from the
  hand to where it touched, the newest at the front, over 4 ticks, each rising and dying where it is; then the mob
  burns from there as before.
- **A block:** the burning hand (no ball on it) clicking a block in the game's reach sets that block burning as a
  fireball's burst does (Scorch, that block alone), for a burning hit's stamina (12), with the same creep. Holding
  the button still mines it.
- **Hologram:** Pyrokinesis's usage scene goes on with a block catching and Human Fireball (both clicks, the flames
  climbing the figure, fire where it walks, both again to put it out); Human Fireball's own scene is gone.

**Differences to check in playtesting:**
- VR: the camera is not tilted. A headset's view is the player's own head; a game can only "tilt" it by tilting the
  whole world round the player, which is what makes people sick, and Vivecraft offers no way to do it. In VR you
  look down yourself.
- Human Fireball is no longer on the menu; it is not saved (it starts out after a reload).
- A both-click that starts with a right click on something usable (placing a block, eating) still does that
  vanilla use; a both-click with the crosshair on a mob still gives the left click's burning hit.
- The first-person view shows the model's arms while burning: no first-person item draw; a helmet may show at the
  view's edge.
- A right click for a right-click ability comes 0.2 s later while Pyrokinesis is chosen.
- Fire where you walk is left behind you, not under you; standing still leaves none.
- **Then (the user, 25 Dec 2026): the trail burns with Lumen's fire.** "Change the trail to lumen fire": each block
  you leave burns as a fireball's burst burns blocks (Scorch round the bottom of that block, radius 0.9): the
  ground catches Lumen's flames and chars (Charred Earth, Scorched Stone...), what grows there burns to ash, snow
  melts; no vanilla fire blocks any more, so it no longer spreads through forests, and only where you may build.
  The hologram's floor chars behind the figure. Tested in "humanfireball"/"humanfireballvr": the ground you left
  and the grass you walked through burn, no vanilla fire, not where you stand, and the ground is Charred Earth
  80 ticks later.
- **Then (the user, 25 Dec 2026): mobs touching you burn to ash with Lumen's fire, the fire reaching out from the
  body.** "Make them burn to ash with lumen fire and ... like Flaming hands, it should move/extend from body to the
  victim." A mob within a block of you burns as a burning hand's hit burns it (Incineration.touch: dies on the spot,
  chars, turns to ash; fire-resistant mobs too; the Warden, the Wither and the Ender Dragon only hurt), each once.
  Before: 20 damage and 20 s of vanilla fire every tick, so big or fire-resistant mobs lived. The fire creeps to it
  from the spot on your body nearest it (Packets.Creep's fromBody), as the burning hand's creeps from the hand.
  Tested in "humanfireball"/"humanfireballvr": a zombie and a blaze beside you both burn to ash and are gone.
- The first-person body view is a first version: the body is leant back to be seen at all; judge how it looks.
- After putting it out you may be standing in the fire it left behind you, which lights you as any fire does (as
  before).

**Built:** `client/fire/BodyFire` (state, layer, VR flames, camera tilt, hand position), `FireFx.creep`,
`Lumen.ignite`/`burnBlock`/`creep`, `ClientInput` (both-click, held-back right click, block touch), packets
Ignite, BurnBlock, BodyFire, Creep; client mixins BodyViewMixin, PlayerRendererMixin, VanillaFireMixin,
ScreenFireMixin, and ItemInHandRendererMixin / MouseHandlerMixin additions; Pyrokinesis's hologram extended,
Human Fireball's removed; `Ability.LUMEN_HUMAN_FIREBALL` removed (LegacyData drops it from old saves).

**Tests:** `HumanFireballScenario` ("humanfireball", "humanfireballvr"): left then right lights it (the fireball
taken back, its stamina back, Push not fired), the camera tilts to watch and is given back, the flames climb over
the whole body, the game's fire hidden, the body shown in first person (not in VR); right then left puts it out; a
right click alone still pushes; the burning hand sets planks burning for a burning hit's stamina with no fireball;
a pig hit burns to ash; screenshots of the climb, third person, the creep onto the block and the pig. Run with
"pyrokinesis", "abilities" and "tutorial" (updated for the merge): all passed; "tutorialvr" passed on its own.


### Piece 21 (the user, 25 Dec 2026): a realistic first-person body, always on, with a key; Human Fireball saved

The user, after playing piece 20: "the entire body first person during human fireball looks terrible i dont want to
see from top above head inside my head dont change my vision or head or put me in head keep look out of head just
basically look down at you body/feet in a realistic way and also make it better managable/controllable/look good
for looking at body throughout having human fireball on and also make this realistic first person on at all times
and design it in such a way that we can easily hook it into working with all abilities (now and coming) first person
animations from this mod ... like fireball on hand does weird things in entire first person mode and make it on and
off turnable with keybind". Then: "make human fireball persist across entering and exiting game/world".

**Decisions**
- Your view is never touched: the camera stays at your eyes, the mouse always turns it. Piece 20's tilt down when
  Human Fireball lights is gone, and so is the body leant back and moved forward.
- Looking down you see your own body as you would: chest, belly, legs and feet below you, the body moved a little
  behind the eye (as a real neck is behind the eyes), never drawn round the camera. No head (no helmet, nothing
  worn on it), no arms on it: your arms stay the game's first-person hands, so everything on the hands (the burning
  hand, the fireball on the hand, items, swinging) stays exactly as it is without the body.
- On at all times on a flat screen in first person, not only during Human Fireball; a key turns it off and on
  ("First-person body", B by default, in Controls under Lorien Legacies), remembered between games
  (`config/lorienlegacies-client.properties`). In VR it is not drawn: Vivecraft draws your VR body itself.
- Not drawn while sleeping, swimming, gliding with an elytra or spin-attacking (a body lying flat would be drawn
  round the camera), nor in spectator mode.
- **The hook for every ability, now and coming** (`client/body/OwnBody`): something an ability shows on the hands is
  a `HandEffect` (unchanged: the first-person hands, and VR). Something it shows on the body is a model layer; if
  it should also show on your own body in first person it implements `OwnBody.Shown` and asks `OwnBody.drawing()`
  to leave out the head and arms there. Every other layer (the game's held items and head items, arrows stuck in
  you, parrots, other mods' layers, HandFire's hand layer) is left off your own first-person body, so nothing is
  drawn twice or round the camera.
- Human Fireball's body flames are bigger and wider (the user: "isnt big enough doesnt cover body enough"): each
  limb's sheets 0.95 (from 0.6) of the model size, the body two columns of 1.3 (from one of 1.0); in VR likewise.
- The burning hand's creep is bigger and slower (6 ticks, from 4): a bright front throwing embers, the way behind it
  alight until it arrives, a flare where it catches (the user: "more clearly visible/eye-catching/dramatic").
- The burning hand and Human Fireball going out play the rush of fire lighting them plays, a little lower (the user).
- Human Fireball on your own body in first person: the flames climb your legs and body, smaller than seen from
  outside, the arms burning as the burning hand on the first-person hands; the game's fire stays hidden.
- **Human Fireball is saved**: still lit after leaving and coming back to the world. It still goes out when
  Pyrokinesis is put away, when stamina runs out, and on death.

**Then, after the user played it (25 Dec 2026)**
- "now arms are gone/invisible/cut off": looking down past 55 degrees the body's own arms are drawn, hanging at your
  sides with what they hold and the burning hand's fire on them; the first-person hands slide down out of the view
  between 40 and 60 degrees and come back looking ahead (OwnBody.armsShown, handsAway).
- "it doesnt force me to look down": the tilt is back (82 degrees, steeper than piece 20's 75 so your legs show above
  the hotbar), only with your own body seen; the first "dont change my vision" meant not putting the camera in the head.
- Your own body is drawn at 0.88 of its height about the feet: the game's eye is only 0.12 blocks above the
  shoulders, which put the shoulders and arms right at the camera.
- "it doesnt follow your body ... when i look down and my tilt forward it exits the fire ... not form a uniform ball
  of fire around your entire body but follow your shape": Human Fireball's flames now sit on the body's own shape.
  Every part's box (each leg, the body, each arm, the head) has flames standing on its four sides in rows, lit from
  where the part catches, moving with the part (a leg swinging, the body bent forward crouching, an arm raised); no
  camera-facing sheets along the limbs any more (those turned with the view and left the body). The glow is smaller.
  On your own body (seen from above) the flames lean well out, fanning round you; upright, from above they were
  thin lines.
- VR (the user, 25 Dec 2026: "give mod vivecraft support enabling this"): your body in the headset is Vivecraft's
  own, posed from the headset and controllers. Vivecraft only draws it with its own "show body" setting on (off by
  default), so the mod turns that on while it draws each eye and gives the setting back after; the first-person
  body key (B) turns it off in VR too. Human Fireball's flames sit on that body like any other (Vivecraft copies the
  mod's layers onto its own player renderer). The old VR flames drawn round where your body was are gone. While
  Human Fireball burns, the ring of the game's fire Vivecraft draws round your head in VR is hidden too, as the
  flat screen's fire across the view already was.

**Then, after the user played it again (25 Dec 2026)**
- "The first person renders perfectly and brilliantly" (kept as it is), "but the human fireball fire is still wrong
  ... layers stacked on each other ... like I'm wrapped in toilet paper ... more than one part just permanently sticks
  out. Must cover the entire body, but must body shape hug ... uniform and natural and covering": the rows of flame
  sheets on each part's sides are gone (their square bottoms showed as stacked tiles, and the sheets on the sides of
  the head and arms stuck out edge-on). Now each part (each leg, the body, each arm, the head) is wrapped in a skin of
  fire lying close on its box, like an armour layer, two layers deep, moving with the part: one seamless sheet of
  flame streaks per face (a new texture, body_fire.png), streaming upward and flickering, no seams, no rows, nothing
  standing off the body. Licks of flame rise from the top of the head and the shoulders (camera-facing, so never seen
  edge-on), and from the edge of the fire while it climbs; the climb itself is unchanged (feet first, then the body,
  the arms from the shoulders down, the head last; going out the same way back), its edge soft.

**Differences for the user to check in playtesting**
- The camera tilt when Human Fireball lights is kept (piece 20), only with your own body seen.
- VR: your own body is shown (Vivecraft's, its arms at the controllers) whenever the first-person body is on, not
  only while burning; B turns it off. Vivecraft's own "show body" setting is never changed for good.
- How far behind the eye the body sits (0.12 blocks, easing to 0.32 between 60 and 90 degrees down, 0.25 crouching; behind along the way you look; the body turned at most 20 degrees from the view; 0.88 of its height) is a first choice: judge it.
- Your own body in first person shows no armour on the head and arms, nothing held on the model (the first-person
  hands show it), no parrots on the shoulders.
- Human Fireball goes out on death (it was never saved before, so this is the first rule for it).

### Piece 22 (the user, 26 Dec 2026): Glacen's Iceball, Icicles and Ice Hands become one ability, Cryokinesis

**Built 26 Dec 2026, for the user to playtest.** The user's words: "Just like with lumen pyrokinesis, make Glacen ability a unified
ability called cryokinesis. Make it so that the current freezing hands work in the following new way. When hitting
a mob, it is encased in a block of ice. and can't move, and gets damaged over time. And you can then break the block
of ice with a mob inside, and then it shatters apart, destroying the mob inside. And then make left click from
range, not launch ice balls anymore, but high quality, from scratch, visually impressive, realistic, same style as
the rest of the mod, icicles that shoot from your hands. And when pressing left and right click while looking at
the mob, visually impressive, high quality, from scratch, made by you, realistic, same style as the rest of the
mod, icicles should grow out of the ground and impale mob with blood visuals and the visual of it impaling the mob,
and it should die instantly, and make it impale in different ways depending on where the mob is, and yeah, make it
sometimes it goes through the head, sometimes through the body, sometimes through the leg, different ways. Specific
details follows now. When activating cryokinesis, just like with flaming hands, it extends from your wrist upwards,
but different than flaming hands, a icy bluish, icy colored cloud of cold air, of icy air, grows from your wrist
until your entire hand is covered. And when you then hit a mob, the icy cloud extends and freezes the mob, extends
from your hand. And then, just like fireball throwing, just different, when you then left click at range, inside
the cloud of ice, hovering above your hand, should appear an icicle. It should grow progressively. And just like
with fireball, pressing left click and waiting, it increases, but not becomes bigger. The icicles become more
spread out and more, for a maximum of 3. And when you then left click, you launch them all. The effect of it should
be just wider attack cone, basically attacking in a bigger area, hitting in a bigger area. And regarding icicles,
all the necessary information is already given. Everything should have custom, made by you from scratch,
realistic, visually impressive, visual sounds, assets, etc."

**How it is built** (as Pyrokinesis is built, piece 13 and 20):
- **One ability, Cryokinesis** (`glacen.cryokinesis`), chosen for the left click where Iceball was; Iceball,
  Icicles and Ice Hands are gone from the menu. Choosing it puts Pyrokinesis or Lightning away (one left-click
  ability at a time). A saved player who had Iceball chosen comes back with Cryokinesis chosen; Icicles and Ice
  Hands in a save are dropped. **Freeze Water stays its own switch and the passive (you never freeze) stays**: the
  user did not mention them, so they are kept as they were.
- **The frost hand:** while Cryokinesis is chosen (and legacies can be used) a cloud of icy, bluish cold air grows
  from the wrist until the whole hand is covered, over the burning hand's 6 ticks, and stays; put away, it draws back
  to the wrist the same way. Cold air sinks: wisps of it slide off the hand and fall, fading, with glints of frost
  in it. First person, third person (other players too), your own first-person body and VR. Nothing is paid while
  it is on; the stamina emptied puts it away, as Pyrokinesis.
- **A hit on a mob in reach** (the crosshair on it, the hand covered, no icicle over it): the cloud reaches out from
  the hand to the mob and freezes it: ice grows over it from where the hand touched until it is encased in a block
  of ice. **Encased, it cannot move or act, and takes 1 damage a second (the cold); after 10 seconds the ice cracks
  and falls away and it is free.** 12 stamina, a burning hit's price.
- **Breaking the ice:** any hit on an encased mob (yours, anyone's, a hand, a weapon, an icicle, an arrow) breaks
  the ice: it shatters apart and the mob with it, in shards of ice and frozen pieces in the mob's own colours. It
  dies; its loot drops (not cooked). What strikes nothing (fire, lava, a fall, drowning) hurts it without breaking the ice, and
  the ice puts out a burning mob: a zombie frozen in the sun stays frozen (found in testing: the sun's fire broke the
  ice a second after the hit).
- **The Warden, the Wither and the Ender Dragon** are not encased (as fire does not burn them to ash): the hit does
  18 damage with a burst of frost. **Players** are encased and held as mobs are, 1 damage a second; breaking the ice
  on a player does 18 damage and frees them (it never kills outright; when this was written fire never burned a player to ash, which piece 27 changed: frost is unchanged).
- **A left click further off:** an icicle forms in the cloud, hovering above the hand, growing from a sliver to its
  full length (8 ticks, as a fireball's conjure), 6 stamina (Iceball's price). **Waiting, it does not grow bigger:
  more icicles form beside it, spreading out into a fan, up to 3:** the second 1.25 seconds after the first hovers,
  the third 1.25 seconds after that, 6 each, paid as each forms (with nothing left to pay, no more form). **The next
  left click launches them all**, the hand driving forward as it throws a fireball: one flies at the crosshair, two
  5 degrees either side of it, three 10 degrees apart: a wider cone. **Each icicle does what an iceball did:** 10
  damage and the mob held frozen 5 seconds; it shatters on blocks. It breaks an encased mob's ice.
- **Left and right click together while looking at a mob** (up to 48 blocks, with ground under it within 10
  blocks): spikes of ice burst out of the ground and impale it; it dies at once, held up on the spike, blood running
  down the ice and dripping; after 3 seconds the spikes shatter and the body falls. 18 stamina. Not looking at a
  mob, nothing happens and nothing is paid (an icicle the left click of the pair began is taken back, its stamina
  given back, as Pyrokinesis's both-click does). **How it impales depends on where the mob is:** in the air, a spike
  shoots straight up from the ground below through its body; a small mob (under 0.9 blocks high) is skewered from
  below and lifted high; a big one (2.2 blocks high or 1.4 wide) takes two or three spikes, through a leg, the body
  and often the head; any other at random through the head (1 in 4), the body (nearly half) or a leg, the spike
  coming up on the far side of it and leaning towards you, so its bloody tip bursts out of the side you see (first
  built leaning away from you: in testing the tip came out behind the body, out of sight). The Warden, the Wither and the Dragon take 18 damage and
  are not held; a player takes 18.
- **Everything new is made from scratch** (no vanilla textures or sounds): the textures by `tools/gen_frost.py`, the
  sounds by `tools/gen_sounds.py` (glacen/*), the icon by `tools/gen_icons.py`.

**My choices for the user to judge in playtesting** (the user gave no numbers): 10 seconds in the ice, 1 damage a
second; 12 a frost hit, 6 an icicle, 18 an impale; the second and third icicles 1.25 seconds apart; the fan 5 and 10
degrees; the impale's reach 48 blocks; the spikes stand 3 seconds; players encased too.

**What it looks and sounds like** (all drawn and made from scratch):
- **The frost hand:** a bluish cloud of cold air wrapping the hand from below the wrist to well past the
  fingertips: a steady heart of slowly turning puffs, so the hand is always covered, and puffs churning round it,
  each living about a second and a half and reborn elsewhere, sinking a little as it lives; soft puffs of cold air
  sinking off the hand. No glints, stars or streaks in it. The icicle that forms points where you look (in VR where the
  controller points), hovering above the hand in the cloud: a faceted, clear icicle with streaks and bubbles in its
  ice, bright at its edges; the icicles slide apart into the fan as the next one forms. The throw is the
  fireball's. In flight each icicle trails cold air.
- **A frost hit:** cold air streams from the hand to the mob; the ice grows over it from where the hand touched,
  over 6 ticks, a lumpy, faceted block of clear ice (not a cube) with the mob inside, held in the pose it was in and
  pale blue with cold, the block reaching further out on the side it faces (a pig's snout, a zombie's arms); nothing
  moves over it. It never thaws on its own: the mob stays in it, hurt by the cold, until it dies; dead, it stays as it
  is while the ice cracks for a second, then the ice breaks up into chunks that fall and melt away and the body falls
  over and goes. Your hit on it cracks the ice and, a moment later (6 ticks), it shatters with the mob.
- **Shattering:** the block bursts into chunks of ice and frozen pieces of the mob in its own colours (read from its
  skin), which tumble, bounce, settle and melt, and a puff of powder snow.
- **Impaling:** the ground cracks and frosts over and many jagged spears of ice burst up out of it with clods of
  earth and ice: the spike that kills, two or three more through the body coming out of it at angles, and nine to
  thirteen round it leaning out, long and short, thick and thin (drawn only: the damage is the one spike's). The
  body is carried a little up the spike and tips; blood sprays out where the spikes come through, drips from the
  wound and splashes on the ground; the tips that came through the body are bloodied, streaks of blood thinning to
  the point, the rest of the ice clear. After 3 seconds the spears shatter and the body falls.
- **Sounds** (`tools/gen_sounds.py`, glacen/*): the frost gathering, an icicle forming, the icicles flying, an icicle
  shattering (2), piercing, the ice encasing, thawing, shattering with the mob (2), spikes erupting, impaling.
- **The menu picture:** a hand in a cloud of cold air with three icicles fanned over it. **The tutorial** (the use
  button on the menu) shows all of it on a figure: the frost hand, a pig frozen and shattered, three icicles formed
  and launched at a zombie, the zombie impaled.

**The user's feedback on the first build (26 Dec 2026), done:** "remove the flashing, glittering stars in the ice
cloud and make the ice cloud bigger, covering the hand more, and the icicle going through a mob shouldn't go red
too ... It should cause blood but not self be red. And also remove glittering, glinting lines going in and out,
flowing over the ice block when turning a mob into ice." Then: "change the icicle coming out of the ground to be
more than one icicle. To be many, of different sizes and shapes and jagged. But still sharp ice spear thingies, but
just many. Even though it doesn't do more damage." And: "The ice spikes coming from the ground can still have a
bloodied tip, but not be entirely red and bloodied." And, pointing at the white streaks sliding down a frozen
mob's block in a screenshot: "this lines remove it". No glints, snowflakes or streaks anywhere in Cryokinesis now
(the hand, the block, the cold reaching out, icicles in flight, ice breaking); the cold air sinking off the hand is
soft puffs.

**The user's second round (26 Dec 2026), done:** "The ice block around a freeze-handed enemy should only break when you
break it. It shouldn't break on its own automatically. If you do nothing, it should just keep getting damaged until it
dies. And when it after the animal died, it breaks. And also, it shouldn't shatter apart when using icicles from ground
on it. It should just die." So:
- A mob in ice stays in it until it is broken or dies (no 10 seconds any more). The cold hurts it 1 a second (a zombie
  lasts 20 seconds, a pig 10, an iron golem 100). Frozen to death, it stays as it is in the ice while the ice cracks
  (about a second), then the ice breaks off and the body falls over and goes; its loot drops then (raw).
- Dead of anything else in the ice (lava under it, say), the ice breaks off at once.
- The frost hand's hit on a mob in ice cracks the ice, and it shatters with the mob 6 ticks later; in those ticks the
  right click of a left and right click together impales it instead. (Before, the left click of the pair broke the ice
  at once, so the mob shattered and the spikes found nothing.) Any other hit (a sword, an arrow, an icicle, another
  player) shatters it at once, as before.
- An impale on a mob in ice: it dies on the spikes as any impaled mob does; the ice breaks off it and falls; no shatter.
- Players are not changed: held 10 seconds, then they thaw free (a hit frees them at once). An invulnerable mob is not
  encased (it could never die in the ice).
- The tutorial's line 2 now ends "until it dies"; its hit on the pig cracks the ice, then it shatters.

**Freeze Water (the user, 26 Dec 2026):** it stays its own ability, on its own icon under Glacen ("Glacen: Freeze
Water", a switch), not part of Cryokinesis; it was never folded in. "keep it using normal Minecraft ice, but just change
it. At the moment, it doesn't melt. Make it melt, just like frost walker ice." Now it makes the game's frosted ice, as
Frost Walker does: it cracks and melts back into water after a few seconds (slower in the dark, as Frost Walker's). As
with Frost Walker, only still water freezes (before, flowing water froze too; frosted ice melting would turn it into
still water and make new water sources). The tutorial's line 2 adds "It melts again soon, as Frost Walker's does."

**Differences from before, for the user to check:** Iceball, Icicles and Ice Hands are gone (one ability now). Ice
Hands froze a mob for over a minute with no damage; a frost hit now holds it 10 seconds, hurting it, and any hit
shatters it. Icicles from the ground on every hit are gone (they are the both-click impale now). An icicle does what
an iceball did (10 damage, 5 seconds frozen). A both-click on a mob in reach first encases it (the left click) and
then impales it; the frost hit's 12 stamina is given back.

### Piece 23 (the user, 26 Dec 2026): Telekinesis rebuilt as one ability, Grab; Deflect a timed guard inside it

The user's words: "Rebuild telekinesis ... make it a unified ability. Make push, pull, move 1. Make it so that when you
move your mouse forward, you move the grabbed mob forward, and when you move your mouse back, you move it toward you
... using our scroll wheel, you move a mob up or down, change its altitude. And it should be visible but subtle. Just
like in real life, like how heat haze works ... between you and the mob, there is a heat haze subtle effect in the
air, showing the power of you holding it ... keep it so that telekinesis is activated by the opposite mouse click of
glacen/lumen and make it so that when you activate telekinesis in the radial menu, it doesn't do anything until you
look at the mob and click. Then you grab it, and you don't bring it to you yet. It just stays there where you grabbed
it ... when you do the grab ... it should already float a little bit above the ground. It should also make a humming
sound when used. In all its modes. And when you click again, for example, when it's high in the air, the grab is
lifted and it falls ... the faster you move your mouse forward or backward, the more intense the push or pull gets.
And when you move the mob forward very fast and it hits a block, it should get damaged, equal to how hard you pushed
it. Meaning a harder push can instantly kill it, a slower push just damages it a bit. and make its stamina use in
such a way that it can be used for long." Then: "make everything grabbable, including players, even when PvP isn't
on ... you can grab a [Wither] or a Warden or a Ender Dragon, but make each stamina use scale ... Anything smaller
than that uses the amount of stamina that means you can use it for long, but these use more and scale depending on
size." On Deflect: "the current deflect doesn't work well. You almost always hit ... revamp deflect to not give you
too much time, but also not too little, and to block the moment you are attacked from any hits", then "make deflect
activated by left and right click at the same time, which is actually an issue. It is going to conflict with the
rest. How are we going to combine it with the rest of telekinesis without making it conflict with other abilities?" And
while it was being built: "the deflect should be redesigned. It shouldn't use impenetrable skin anymore." (It does not:
Deflect is a guard of its own in Telekinesis, with no Skin and no Strength.)

**Built (one ability, "Telekinesis: Grab", on the right click; Push, Pull, Move and Deflect are gone from the menu):**
- **Grab:** chosen, it does nothing until you look at something and right-click. That thing is held where it is
  (not brought to you) and lifts 0.6 of a block if it stood on the ground. Everything can be grabbed: mobs, players
  (PvP or not), animals, items, boats, minecarts, arrows in flight, falling sand, lit TNT, the Wither, the Warden, the
  Ender Dragon (its body, by any part). Not: paintings and item frames (they would drop off their wall), and you
  cannot grab whoever is holding you, or the thing you ride. Up to 20 blocks away; something already held by someone
  else is taken from them.
- **Holding:** mouse forward pushes it away from you, mouse back pulls it in, from 1 block beyond your reach of it out
  to 24 blocks; the faster the mouse, the faster it goes (up to 2.5 blocks a tick, 50 m/s). The scroll wheel lifts it
  and lowers it (half a block a notch). Turning and walking carry it round with you at its distance and height, as
  Move followed your look before. While you hold something your view turns up and down to keep it in sight (the
  mouse's up and down is the push and pull now; Claude's choice, to check). Right click again: you let go and it
  falls, keeping its speed (let go while swinging it and it flies on). Fall damage counts from where you let go.
- **Impact:** it moves with collisions (it never goes through blocks). When it is pushed into a block faster than
  0.2 blocks a tick, it takes damage by how fast: (speed - 0.2) x 13, so a hard push (2.5) does 30 and kills a zombie
  at once, a slow one (0.4) about 2.6. Credited to you ("experienced kinetic energy whilst trying to escape you").
  It then rests against the block and is not hurt again until pushed again. The speed counted is how fast it was
  really going into the block, along the way the block stopped it (sliding along a wall is no hit; pressed still
  against a block and pushed on, it is not hurt). Blocked, it stops there: pushing, lifting or turning on does not
  drag it round the block or store up a fling for when it comes free; turn or pull back to bring it away. Lifted or lowered into a block (the
  scroll wheel, the grips) it is never hurt: it stops and presses there (the user, 26 Dec 2026, after the first build
  killed a mob lifted up into a tree: "it should stop and push against the tree and just stop there and don't go up
  more. It shouldn't go into the tree and suffocate and die"). And it is never left inside a block: a move that would
  end inside one is not made.
- **Stamina:** 0.04 a tick for anything but three, about 2 minutes on a full bar (the user, 26 Dec 2026: "make the
  stamina use more expensive ... you said it's 4 minutes, and I mean make it 2 minutes"; it was 0.02, 4 minutes). The
  Wither, the Warden and the Ender Dragon cost more, by their size: (2 + 1.5 x the square root of width x height)
  times as much, so the Warden 4.4x (about 28 s), the Wither 4.7x (about 27 s), the Ender Dragon 19x (about 7 s).
  Out of stamina, it drops.
- **Your hand** (the user, 26 Dec 2026: "you extend your hand and you make your hand flat, straight, forward way. Like
  when you throw a Lumen fireball ... and actually make it so that your hand moves in the direction you move it"):
  while you hold something your main arm is out, the hand almost flat, as at the end of Lumen's throw, reaching out in
  a few ticks as you grab and coming back as you let go. It leads the way the held thing goes: further out as you push
  it away, back as you pull it in, up and down as you lift and lower it (tipping with it), aside as you swing it
  round; by how fast it goes, never more than a hand's width or so. The haze starts at its palm. In third person, and
  for other players, the arm points at what is held, following it. In VR the hand is your own: nothing moves it or
  hides what it holds, and the haze starts at your controller.
- **The heat haze:** between your hand and what you hold the air shimmers as over hot ground, the view behind it
  bent a little (a real refraction of what is behind, not a drawn picture), flowing from your hand to it, with a
  faint shimmer round the held thing itself. Subtle; a little stronger while it moves fast. Wide (the user, 26 Dec
  2026: "Make the heat haze area bigger"): about a hand's width at your palm, widening to a little more than the held
  thing, and the shimmer round it half as big again as the held thing (it was about half as wide). Everyone sees anyone's. No
  particles (the user, 26 Dec 2026: "the area between you and the target should distort your vision, what you see
  behind it ... Maybe then no particles is even needed"). The tutorial's hologram, which has no haze, shows the force
  with a few faint sparkles ("If sparkles are needed for visibility during tutorial, it is fine").
- **The hum:** a low, living hum while you hold something, subtle but hearable (the user, 26 Dec 2026), and your own
  is heard however far off the held thing is (still from where it is). Moved faster it never rises in pitch (the
  user, 26 Dec 2026: rising, it sounded "like a motorbike revving"; it should sound "like humming when you move
  something faster"): the same note hums harder, a fuller layer of it swelling in under it, a little louder; a hum
  swelling up as you grab, falling away as you let go, a pulse as you raise Deflect and a deep thump with a ring when
  it stops a hit; a heavy thud when a held thing slams into a block. All made from scratch (tools/gen_sounds.py).
- **Nothing is left behind:** nothing about a hold is saved on the held thing (no gravity flag is changed: the held
  thing is moved each tick after its own move, and its own gravity is simply undone), so a crash, a logout, a chunk
  unloading or a dimension change mid-hold leaves it a normal thing that falls. The old Move's floating-forever bug
  cannot come back.
- **Deflect, a timed guard, on sneak and right click (Claude's answer to the user's question, 26 Dec 2026):** left and
  right click together is already Pyrokinesis's Human Fireball and Cryokinesis's impale, so it would clash whenever
  either is chosen for the left click; sneak and right click is free with every ability, and sends at once (no wait to
  see if a second click comes). Sneak and right click on a block within reach is still the game's own (placing
  blocks while sneaking keeps working). Pressing it raises a guard for 0.5 s: the first hit in that time is
  stopped, and every other hit in the 0.25 s after it (two attackers at once, a volley of arrows). An arrow or other
  projectile it stops is swatted away and falls (the user, 26 Dec 2026: "push / deflect the arrow away from you, but
  not all the way back to the attacker. And it shouldn't just change its direction, it should get literally deflected
  backwards/away and fall"): its speed is gone, it is knocked off away from you at 0.3 blocks a tick, turned 25 to 60
  degrees off to one side of the way it came, with a little pop up, and drops 3 or 4 blocks away. It stays the
  shooter's. A fireball or wither skull, which do not fall, are knocked off the same way and drift on away from you. "A hit" is any damage something dealt you: a blow, a projectile, an explosion, the Warden's
  sonic boom, thorns, a thrown potion. Not falling, fire, drowning, starving, the void. If nothing hit you, the guard
  cannot be raised again for 1 s, so pressing it over and over leaves you open two thirds of the time; after a hit it
  stopped, you can raise it again at once. 4 stamina a guard, nothing for what it stops. In VR it is the sneak button
  and the use button.
- **VR:** point the controller at a thing and press use (A on Touch controllers) to grab and let go. The right stick's
  up and down pushes and pulls (Vivecraft turns with its left and right only; the further you tilt it, the faster);
  the grip buttons, which change the hotbar slot, lift and lower it while you hold something (one step a press). The
  haze starts at the controller. No arm movement is needed for anything.

**Differences from before, for the user to check:** Push and Pull (everything within 6 blocks thrown at once) and Move
(the nearest thing floating in front of you) are gone; Grab does all three, one thing at a time. Deflect was a
one-second Impenetrable Skin on its own icon (it also gave Strength V for that second, and each blocked hit cost
stamina); it is now the 0.5 s guard above, with no Strength. A saved world with Push, Pull or Deflect chosen has Grab
chosen instead.

### Piece 24 (the user, 26 Dec 2026): Lumen's fire lights up what is around it

The user: "flaming hands, human fireball throwing, everything about Lumen/pyrokinesis, fire on the ground, fire
explosion, everything must make light. And the more dramatic, the more light. For example, human fireball gives much
more light than flaming hands. But it shouldn't be in a very wide area, just around you. It shouldn't be better than
night vision."

- **Every fire of Lumen's lights the blocks and mobs around it**, as a torch does, for everyone who sees it, with or
  without VR: the burning hand, a fireball on the hand, a fireball in flight, its blast, Human Fireball, fire creeping
  from the hand onto what it touched, a burning body (and an iron golem's molten iron while it glows), every block
  burning from a blast and the ground smouldering after it. Before, none of it made any light (the mod draws its own
  flames; vanilla fire blocks are not used).
- **The more dramatic, the more light**: brightest at the fire, fading to nothing a few blocks away (never the whole
  area, never brighter than a torch at the fire itself, so never as bright as Night Vision, which lights everything):

  | Fire | Light at it (torch 14, max 15) | Gone at |
  |---|---|---|
  | Human Fireball | 15 | 6.5 blocks |
  | A fireball's blast (a flash, dying away in under a second) | 15 | 7 blocks (a grown ball's further, at most 10) |
  | A block burning | 12 | 3.5 blocks |
  | A fireball in flight | 12 | 5 blocks (a grown one 6) |
  | A fireball on the hand | 11 | 5 blocks |
  | A burning body | 11 | 4.5 blocks |
  | Fire creeping onto what the hand touched | 10 | 4 blocks |
  | The burning hand | 9 | 4 blocks |
  | Molten iron while it glows | 8 | 3 blocks |
  | The ground smouldering | 5 | 2 blocks |

  Each grows as its fire grows (the hand catching, the body climbing alight) and dies with it (going out, burning
  down). Where two overlap, the brighter wins.
- **Light only on this client's picture** (client/light/FireLight): nothing is placed in the world, so nothing can be
  left behind by a crash or a logout, and nothing is sent between server and client for it. The blocks within reach of
  a fire are redrawn as it moves from block to block or grows; at most the 64 fires nearest you light things at once.
  The blocks take it whether the game, Fabric API's own block renderer (Indigo, which builds every block by
  default) or Sodium (0.5, the last for 1.20.1; the user, 26 Dec 2026: "Make it sodium compatible") draws them.
- **Tested** ("firelight", in a closed stone room with no daylight): nothing lit at first; the burning hand 9 at the
  hand, 2 three blocks off, none at 5, and the room visibly lighter; Human Fireball 15 at you, 8 three blocks off,
  none at 7, the room far lighter than by the hand; Night Vision lighter still; all of it gone once the fires are
  out; a fireball in flight 12 along its way; its blast a flash of 15 that dies away; the planks it set burning 12.
  "firelightsodium" (run with `-Psodium`, which puts Sodium 0.5.13 in the test game) does the same with Sodium and
  gets the same numbers and the same pictures (brightness 10.7 dark, 18.5 by the burning hand, 45.9 by Human
  Fireball).

### Piece 25 (the user, 26 Dec 2026): stone and ores do not burn; the burning hand smelts an ore

The user: "make gravel, concrete, stone, and any blocks that are familiar with this, including all ores, unburnable
by Lumen. But make it so that only if you flaming hands on an ore block, it breaks it and smelts it and results in an
ingot, or whatever the smelted form is of that ore. And if it is an ore that can't be smelted, it is just, the ore
just drops. but make it heavy on stamina. This smelting shortcut."

- **Stone and its kin never burn** with any of Lumen's fire (a fireball's blast, Human Fireball's trail, the burning
  hand): whatever a pickaxe mines (every kind of stone, cobblestone, bricks of every kind, deepslate, concrete,
  terracotta, sandstone, obsidian, netherrack, blackstone, basalt, end stone, every ore, metal blocks, anvils,
  furnaces and the like, also from other mods), and gravel, sand and concrete powder. They stand as they are: no
  flames, no Scorched Stone, no ash. Before, the ground's stone and the ores charred to Scorched Stone, gravel and
  sand to Charred Earth, and everything else built of stone (cobblestone, bricks, concrete ...) burned away to ash.
  Snow and ice still melt (packed and blue ice are mined with a pickaxe too); dirt, grass and the like still char,
  and wood, wool, glass and the rest still burn away. Scorched Stone stays in the game but no fire makes it now.
- **The burning hand on an ore smelts it**: left click on an ore in reach with the burning hand breaks it, and what a
  furnace would make of it drops instead (iron and gold and copper ores an ingot, coal ore coal, diamond ore a
  diamond, lapis lapis, redstone redstone, nether quartz quartz, nether gold ore a gold ingot, ancient debris
  netherite scrap), with the experience a furnace gives for it. An ore that cannot be smelted (another mod's)
  drops as the ore block itself. Any tool, any ore: the fire does not need a pickaxe. Only where you may build.
- **Heavy on stamina**: 25 a smelt (a quarter of the bar; a fireball is 12), paid as every use is: on an empty bar
  overexertion takes health, or you are exhausted.
- **Only the burning hand smelts** (the user, 26 Dec 2026: "Only the burning hand"): a fireball's blast and Human
  Fireball's trail leave ores alone, as stone. The user had asked whether all of Lumen's fire should smelt, or
  whether that would use up stamina by accident; Claude advised against it (a blast in a mine reaches many ores and
  would empty the bar mid-fight; Human Fireball's trail would smelt every ore in the floor you walk over; ores you
  would rather mine with Fortune would be lost).
- The burning hand's click on a block that does not burn (stone and its kin, bedrock ...) now costs nothing and
  does nothing; before, it cost a burning hit (12) for nothing.
- **Tested** ("lumensmelt"): a real left click with the burning hand on iron ore broke it and dropped one iron
  ingot, for 25 stamina; deepslate gold, copper, coal, diamond, lapis, redstone, emerald, nether quartz and nether
  gold ore and ancient debris each gave what a furnace makes (gold ingot, copper ingot, coal, diamond, lapis,
  redstone, emerald, quartz, gold ingot, netherite scrap), 25 stamina each, with experience; a block no furnace
  smelts comes back as itself; the hand on stone left it and cost nothing; on planks it still set them burning for
  12. A blast over stone, cobblestone, stone bricks, deepslate, concrete, concrete powder, gravel, sand,
  terracotta, obsidian, an iron block, bricks and four ores: none of the 16 ever caught, all stood, while planks,
  glass and wool beside them burned away and dirt charred. "blockash" (the hut's stone-brick wall now stands, the
  rest burns away) and "bigfireball" (its stone now stands) pass with their checks changed to match.

### Piece 26 (the user, 28 Dec 2026): an empty bar pauses abilities, they come back when it is full

The user: "make it so that reaching zero stamina doesnt turn off an ability just turns it off and back on again after
regaining stamina but not in a way that it too quickly turns on and empties it before it can recharge eg duration
abilities so i think make it turn on when stamina is full again".

- **Nothing is turned off by an empty bar any more.** Before, emptying the bar put Pyrokinesis and Cryokinesis away
  (unchosen): you had to choose them again. Now they stay chosen: the hand goes out (a ball or icicles already on it
  can still be thrown) and burns or freezes again by itself when the bar is full.
- **Exhausted until the bar is full** (`StaminaRules.RECOVER_AT` = 100; it was 20). Every ability still switched
  on or chosen (Avex flight, Impenetrable Skin, Accelix, the hands ...) pauses and comes back together when the bar
  is full, so a draining ability can no longer come back at 20 and empty the bar again at once. Night Vision and
  Water Breathing stay free and keep working, as before.
- **The cost of this** (Claude points it out, for playtesting): while exhausted nothing works, clicks included, and
  from empty the bar takes 20 seconds to fill (40 at low health or hunger), where before you were back at 20 after
  4 seconds. If that is too long, an option is: clicks (a fireball, a hit) come back at 20 as before, and only what
  is switched on waits for a full bar.
- The overexertion floor (3 hearts) works as before; past it you are exhausted until full.
- **Overexertion shakes as normal damage does, no longer jitters** (the user, 28 Dec 2026: "overexertion has a
  problem. You jitter and shake and get like stuck in it. Like get trapped between getting damaged and healed"; they
  had turned overexertion off long ago for it; then "the normal damage shake should be kept for overexertion", "just
  normal Minecraft damage shake ... during overexertion"). A plain bug: every health drop the server sends makes the
  client start Minecraft's hurt shake, and overexertion pays health every tick while something drains (flight,
  Skin ...), so a new shake started every tick and the camera never finished one. Now it is Minecraft's own damage
  shake, as from burning: once every half second while overexertion takes health, each one played out; the
  payments in between lower the hearts quietly (the server tells the client first, `Packets.Overexerted`, and the
  client uses the game's own switch for it, `LocalPlayer.flashOnSetHealth`). Real hits shake as before.
- Tests: "pyrokinesis" (the bar emptied by a fireball: the ball is still thrown, Pyrokinesis stays chosen, the hand
  stays out at 90 and lights by itself when the bar is full), "overexertion" (exhausted at 99, back when full; four seconds of flight on an empty bar paid in
  health shake 6 to 9 times, each played out before the next, never restarted every tick; a real hit still shakes),
  "flight" (flight back after recovering) and "bigfireball" (its short bar is now its own 20).

### Piece 27 (the user, 29 Dec 2026): players burn to ash

The user, seeing that Lumen's fire only damages players and sets them alight: "something I want to change in Lorien
Legacies. I want players to turn to ash."

- **A player Lumen's fire reaches dies on the spot and burns to ash, as a mob does:** a fireball's burst, a burning
  hand's touch (Pyrokinesis), and a block a fireball set burning (piece 14's accepted suggestion already said "a mob,
  player or dropped item touching a burning block burns to ash as a burning hit does"; a Lumen holder is still not
  hurt by burning blocks). Flames wrap the body, it chars black in its pose and bursts into an ash cloud, drawn by the
  same body rendering as a mob's: no falling over, no red flash, no hurt or death cry, no knockback. Before, a player
  took 18 damage and was set alight for 5 seconds.
- **The Warden, the Wither and the Ender Dragon are unchanged** (18 damage, not ash), and so are armour stands (18,
  they break).
- **Creative players and spectators are left alone** (no damage, no fire, no ash; before, a creative player was set
  alight).
- **A player dies as from anything else:** the death screen, the death message ("X was incinerated by Y"), the kill
  credit and statistics, a Totem of Undying saving them (then nothing burns), PvP being off on a server sparing them.
  What they carry and their experience drop **at the moment they die**, as on any death, and keepInventory keeps it
  (a mob's loot waits for the ash to burst; a player's cannot: held back, it would be lost or doubled when the player
  respawns, logs off or the server saves before the burst).
- **Their body stands and burns while the death screen is up**, and goes when its ash bursts (1.2 s, on every client
  and their own: the game's own death takes the body away at 1 s). Respawning before that (the button comes at 1 s)
  takes it away at once, its ash cloud bursting there; the respawned player is an ordinary player.
- **The view stays as it was while you burn:** no hurt shake and no roll of falling over (Claude's choice, to match
  "it stands exactly as it was"; the shake at the hit is easy to give back). The death screen's red tint is the
  game's own. With your first-person body on (piece 21) you see your own body char when you look down.
- **Death message with no one to name** (a plain bug found while building this): a burning block whose thrower is not
  about (logged off, another dimension) killed with the raw text "%1$s was incinerated by %2$s"; it now says "X burned
  to ash" (the damage type `lumen_burning`, the same in every other way).
- **To check in playtesting:** a Lumen holder is not immune to another player's fireball or burning hand (they took 18
  before; now they burn to ash), only to burning blocks. What a player drops onto ground that is still burning (grass,
  wood) burns to ash with it, as any dropped item touching Lumen's fire does; on stone it stays. A fireball bursts
  *near* a mob (within 1 block) but only on *touching* a player, as before: a near miss flies past a player, though
  the burst still burns every player within its reach.
- Code: `Incineration.strike` / `burnsToAsh` / `incinerate` (now for any living body), the packet also to the burning
  player themselves; `PlayerMixin` (no cries), `client/LocalPlayerMixin` (your own body's timeline), `client/
  GameRendererMixin` (the still view), `damage_type/lumen_burning.json`.
- Tests: "playerash" (new; see the scenario's own list): passed with 0 failures on 29 Dec 2026 (fireball, touch with
  keepInventory, burning block with an early respawn, totem, creative and spectator).
- **To do next (the user, 29 Dec 2026, not built yet): "Your own Lumen powers shouldn't be able to kill yourself."**
  Your own fireball's burst, your own burning hand's touch and the blocks your own fireball set burning never burn
  you to ash (nor hurt you). Another player's Lumen fire still does. To settle while building: whether a burning block
  remembers who set it (it has a thrower, `BlockFire`), so your own spread fire is told apart from someone else's;
  that a Lumen holder is already spared by burning blocks (piece 14), so this matters most for your own fireball and
  touch, and for a player who took Lumen off after setting the fire. Then a focused test (the "playerash" scenario's
  fireball and touch rounds now strike the player with their own power and will change).


Things the old mod never had.

- **Ability leveling and stamina growth (the user, 4 Dec 2026; planned, not built).** "I also want to add
  growth, but I also want to add ability leveling where you need to get good at one ability before you
  can get the next one. But I also want to add this that the more you use your powers, you get better
  and your stamina lasts longer." The user asked whether stamina growth should wait for ability
  leveling; Claude's advice, which the user then asked to be written here: build them together as one
  piece, since both come from how much you use your powers (one practice count, balanced together);
  growth built alone would have to be retuned when leveling comes. Open for the user to describe: what
  "good at one ability" means and how it is measured, the order abilities unlock in (per legacy, or
  across them), what a new player starts with, and what grows (the bar's size, its return, the costs).
  The stamina settings (piece 8) stay as the pack maker's dial on top of it.

- **A tutorial for the legacies (the user, 24 Dec 2026; asked, not decided).** "Create a tutorial system for the
  superpowers ... Should it be a book? The thing with a book is it is cliche and not very unique. I would like a
  system where there is a tutorial hologram. Like when you select how to get Lumen, it shows a hologram of a player
  going into lava. But I'm just worried that is too much work for a simple system, and ... if it would be a lot of
  extra menus to activate it ... I like in game, in world." Claude's advice (24 Dec 2026): the hologram, in the
  world, with no new menu: the radial menu also shows the legacies you do not have yet, greyed; pointing at one
  shows how it is gained in its hover line, and clicking it plays a short hologram scene a couple of blocks in
  front of you (a see-through glowing player in a small scene: for Lumen, walking into lava, burning down to two
  hearts, then the Lumen glow), with that one line under it; clicking again replays it. It works the same in VR
  (pointer and button). Not much work per legacy once the hologram player and its scene player exist (the mod
  already draws the game's blocky player for its effects): build those with Lumen's scene first, playtest, then
  the other eleven. The user: "Yes", then asked for how each power is used too: piece 15.

### Piece 28 (the user, 1 Jan 2027): sharper, jagged fire, joined into one

The user, playtesting ImagiVentions' fire and asking for Lorien Legacies to be fixed together with it: "when you're
going to change that and code that, you should actually fix [Lorien Legacies] too. Firstly, [Lorien Legacies]
should, in the first place, get that more sharp, pointy tongue like fire. And actually make the fire in
[ImagiVentions] also more pointy, sharpy, but make it more connected, like in real life. A fire must be all
connected"; then "And the connectedness thing, yeah, and the more jaggedness of a fire should be applied to [Lorien
Legacies] too".

- **Lumen's fire gets sharper, pointier, more jagged tongues of flame, joined into one connected fire** as real fire
  is, not individual flames side by side.
- **Done together with ImagiVentions' fire change** (`imagiventions-1.20.1/design/AUTOBOW_DESIGN.md`, "Found while
  playtesting, to fix", 9). Each mod keeps its own code; ImagiVentions may be read for how, never copied.
- ~~Not built yet.~~ **Built 2 Jan 2027** (how it looks is Claude's, not confirmed; all painted from scratch by
  `tools/gen_fire.py`). What changes, for the user to check in playtesting:
  - **Burning blocks: one joined blaze instead of single tongues** (`client/fire/BlockFlames.render`, the new `blaze`
    loop in the fire sheet's free bottom-left quarter, `Flames.BLAZE`). Each burning block has a wide sheet of flame on
    its top (facing you) and one up each open side (lying on the face, rising past its top edge): one joined body whose
    top breaks into five sharp points of different heights, each licking up and down on its own beat and swaying, their
    edges torn into small points. It is 1.6 times the block's width and fades out at its sides, so the fire of blocks
    side by side runs together as one fire; its root fades in on the block. It stays there and moves, on a loop of its
    own for every block and face, instead of coming and going. Under a block only the loose tongues hang, as before.
    Past 28 blocks from you only the tops' blazes are drawn (the sides too where there is no open top), past 64 none.
    **A difference:** the loose tongues from a burning block are about a third as many as before; they lick off the
    blaze now instead of making up the whole fire. The charring ground's blaze is a little lower and dies down with it,
    as its tongues did.
  - **The tongue is sharper and forked** (the sheet's first row, used by every loose flame: a burning block's, a
    body's, the fireball's trail). Its body narrows, the sides curving in, into a needle-sharp point, with a smaller
    pointed fork splitting off each side partway up (small when the lick is young, growing with it), all joined at the
    rounded root; its edges are torn into small points. It still grows, licks, breaks off and burns out over its eight
    stages as before.
  - **The fireball: still one flame (piece 7), now with a sharp point** instead of a soft round tip, and a smaller
    pointed lick rising off each shoulder on its own beat, joined to it at the root; its upper edge is torn into small
    points. Round below as before, same size, same flow and heart.
  - **The hand's fire: still one rounded mass (piece 7), now with sharp, pointed flames along its top** (four, the
    middle two tallest, each licking up and down on its own beat) instead of broad rounded flames, its edges torn into
    small points. **A difference from piece 7's words** ("no sharp spikes"): piece 28 asks for the sharp points; the
    flames still rise out of the one mass and join at their roots, so it doesn't break into separate flames.
  - **Not changed:** the body fire of Human Fireball (its tile of flame streaks), the colours, the fire's light, its
    sounds, how things burn and for how long.
  - Each block's blaze roots at its own height in the face's lower part, is a little taller or shorter, wider or
    narrower, and shifted sideways, so a burning wall shows no rows of flame along its blocks' rows.
  - Tested 2 Jan with the `blockash` (all pass), `handfire` (all pass) and `fireball` scenarios and their pictures.
    `fireball` fails one check, "hovering at the wall: timed out", on the code from before this piece too, so it is
    older than piece 28 and not looked into yet. VR: `VR_PLAYTEST.md` 51.

### Piece 29 (the user, 2 Jan 2027): realistic fire, like real fire

The user sent ImagiVentions three photos of real fire from the internet ("fire is still wrong here is images from
internet to symbolise what i want make them realistic"; they are in `imagiventions-1.20.1/design/drawings/`,
"Reference - real fire 1 to 3"), then: "After you finished it, the fire changes for imagiventions. Also apply it to
Lorien legacies."

- **What the photos show:** fire as light, not outlined shapes. Many thin tongues flowing up, curling and tearing off,
  joined low down into one bright mass; white-yellow at the bottom, yellow and orange through the middle, deep
  orange-red and see-through at the tips, which break into wisps; dark gaps between the tongues.
- **Built 2 Jan 2027** (how it looks is Claude's, not confirmed; painted from scratch by the new
  `tools/fire/FirePainter.java`, Lumen's own, in Java since Python without numpy would take hours). What changes, for
  the user to check in playtesting:
  - **The burning blocks' blaze** (piece 28's loop in the sheet's bottom-left quarter) is painted anew: instead of
    one body breaking into five drawn points, a mass of many thin, flowing tongues made by turbulence streaming up
    through it, faster higher up, curled by a slower swirl, some tearing off into wisps, with dark gaps between them.
    The same 16 frames, size, place and drawing as piece 28 (1.6 times the block's width, soft sides so blocks side by
    side run together, each block's own height, width and shift); its root is now soft and uneven, with no edge.
  - **The flame tongue** (row 0, every loose flame: a burning block's, a body's, the fireball's trail) is painted the
    same way: a single fire of thin flowing tongues instead of piece 28's needle point with two forks. Its eight stages
    still go born, licking up, breaking off (its root cools away and it rises) and dying into wisps.
  - **The colours** of these two are the photos': white-yellow at the root, orange, a deep orange-red at the tips.
  - **Not changed:** the fireball (piece 28's pointed flame), the hand's fire, Human Fireball's body fire, smoke,
    embers, the fire's light, sounds and how things burn. They can be done the same way if wanted.
  - **How to repaint:** `tools/gen_fire.py` first, then `java tools/fire/FirePainter.java`, which paints the blaze and
    the tongue over its sheet (notes.md).
  - **Its shape, not only its look** (the user, 2 Jan, about ImagiVentions' fire, which was drawn the same way: "how
    the fire looks is correct. It's just their geometry and shape that's wrong ... They are too straight. The fire
    should be ... curvy and irregular like in real life ... that is 3 separate stripes ... many separate stripes not
    connected"). **A difference from piece 28:** a burning block's top had one blaze through its middle, so a burning
    patch was straight, separate strips. Now its top has up to four blazes near you (three farther, two far off) at
    their own spots scattered over it and a little past its edges, each its own height, width and place in the loop,
    wandering a little (`BlockFlames.topField`), so the fire over many blocks is one field with a ragged, curving edge.
    They still face you and lean back as you look down. Up each open side near you there are two blazes, each
    rooted at its own height in the face's lower part and shifted along it, so a burning wall is one climbing fire,
    not a band along each row of blocks.
  - Tested 2 Jan with `blockash` (all pass, run after each step), `handfire` (all pass) and `fireball` (only its old
    "hovering at the wall: timed out", as before piece 28), and their pictures.
  - VR: `VR_PLAYTEST.md` 52.

## Open questions

| # | Question | Notes |
|---|---|---|
| 1 | ~~Where do stamina and cooldowns show?~~ | Answered 1 Dec 2026: cooldowns are gone; stamina is a blue bar (see "Specifics": Stamina) |
| 2 | ~~Vanilla effects that legacies grant today?~~ | Answered by "no effects anywhere": each legacy does the thing itself (Noxen brightens the view, Accelix speeds you up, ...) with no status effect, on you or on mobs |
| 3 | ~~Is stress still shown, and where?~~ | Answered 23 Dec 2026: the hit-counting stress is retired, so there is nothing to show (see "Stress" in the inventory) |
| 4 | ~~How does the new stamina and cooldown system work?~~ | Answered 1 Dec 2026, see "Specifics": Stamina |
| 5 | ~~Stress, bestowal, the Legacy Cooldown after a bestowal, Telekinesis for everyone on join~~ | Answered 23 Dec 2026: piece 12 (no stress, close calls, the Legacy Cooldown gone, Telekinesis on joining kept) |
| 6 | Items, inheritance items, inhibitors, chimaera | Not part of piece 1; not in the `reborn` build until the user describes them |
| 7 | Active Legacy Inhibition gave Blindness, Weakness and Slowness VII as real effects: rebuild those without effects (as piece 1 did for Speed and Night Vision), or drop them? | Raised 2 Dec 2026, for when the inhibitors are rebuilt. Being inhibited itself will be player data in the one gate |
| 9 | ~~Stamina in the radial menu's centre: a plain number, or a shrinking progress circle or bar?~~ | Answered 3 Dec 2026: the number, no circles, looking cool (see piece 2) |
| 8 | ~~May Claude install `vorbis-tools` (Homebrew) so the menu's hum is made from scratch?~~ | Answered 3 Dec 2026: "make from scratch the hum sound" (piece 3) |
| 10 | ~~The legacy cap without Ximic: 3 or 5 legacies?~~ Answered 23 Dec 2026: 5, and Ximic comes after the fifth (piece 12) | Raised 3 Dec 2026: the user said "you can only have 3. Or I think it's 5". The old mod stops situational bestowal at 5 (stress bestowal had no cap); 5 stays until the user says. For when bestowal is rebuilt (question 5) |
| 11 | How should the radial menu make room for more icons: keep shrinking, or use the inner circle? | Raised 4 Dec 2026, with about 20 more abilities possible later. Options written down, nothing built (the user: "document this as possible options dont add it yet"): see "Possible options: room for more icons" under piece 4 |

## Inventory of the current mod (as of `be88d2f`)

### Core systems

| System | What it does today | Your call |
|---|---|---|
| Stress | +1 for hitting a hostile mob, +1 for being hit by one (even when the hit is cancelled). Saved in the player (`lorien_stress`). Resets on death and when it reaches 150 | The user, 23 Dec 2026: retired. "stress is terrible because it is irritating and not exciting. And doesn't make sense, and it is too easy, and is even more farmable" (standing in Impenetrable Skin or with Regeneras and being hit over and over). |
| Bestowal by stress | At 100 stress: 50% chance (README says 33%) of a weighted random legacy from Accelix 4, Noxen 6, Novis 1, Sturma 1, Teletras 1, Kinetic Detonation 1. Then a 5 min Legacy Cooldown. Rolling a legacy you have is a wasted roll | Retired with stress (the user, 23 Dec 2026): `LegacyBestowalHandler2` (by situation) replaces it, and the old one was kept to go back to. In the old mod both still run, on purpose: handler 1's pool was cut to the legacies handler 2 has no situation for yet (Accelix, Novis, Noxen, Sturma, Teletras, Kinetic Detonation; Accelix is in both), so they could still be had until handler 2 was finished (the user's plan). In `reborn` each of them needs a situation of its own. Handler 1 stays available on `main` |
| Bestowal by situation | Lumen: on fire at 4 HP or less, 10%. Glacen: freezing at 4 HP or less, 10%. Submari: underwater at 4 HP or less, 10%. Pondus: suffocating in a wall at 4 HP or less, 10%. Regeneras: 4 HP or less, 1%. Avex: falling to your death, 10%. Accelix: 500 blocks of sprinting, 10%. Each try says "You felt a surge of power... but nothing happened" on a miss || Being redone without stress: see piece 12 (23 Dec 2026) |
| Ximic chance | After a situational bestowal, if you have exactly 3 legacies: 1% chance of Ximic | Changed 23 Dec 2026: Ximic comes after the fifth legacy, from a close call at the cap; with it, legacies are also learned by watching creatures (piece 12) |
| Legacy cap | Situational bestowal stops at 5 legacies unless you have Ximic | The user, 3 Dec 2026: "you can only have 3. Or I think it's 5. And then if you want more, you need to have Ximic." A cap on how many legacies you can have; past it only with Ximic. Answered 23 Dec 2026: 5, and Ximic comes after the fifth (piece 12) |
| Telekinesis for everyone | Every player gets Telekinesis on joining | |
| Chimaera Essence on bestowal | Every new legacy also gives a splash potion of Chimaera Essence | Dropped (the user, 23 Dec 2026: "No chimera potion anymore"); piece 12 |
| Stamina / Tired | When hit at 5 HP or less: 5 s Tired (no legacies), then 10 s Stamina, looping while at 5 HP or less | |
| Legacies survive death | Legacies, switched-on abilities and timers are copied to the respawned player | |
| Milk ban | Drinking milk is blocked (client side only) because milk would remove the legacies | |
| Inhibition | Legacy Inhibition (permanent, from the Inhibitor) and Active Legacy Inhibition (5 s: no legacies, plus Blindness, Weakness, Slowness VII) | |
| Action bar | Every tick: Stress, Legacy Cooldown, Stamina/Tired, DANGER (Red Bracelet), Pondus stamina/cooldown. Overwrites every other action-bar message | |
| Join message | "/ll modhelp" hint and "NEVER DRINK MILK" warning on every join | |

### Legacies and their abilities

| Legacy | What it does today | Your call |
|---|---|---|
| Accelix | Speed V while sprinting on land, Dolphin's Grace V while sprinting in water | |
| Avex | Flight: double-tap jump (creative style), sprint for superman flight; no fall damage; Tired cuts it with slow falling (rewritten Dec 2026, keep the design) | |
| Glacen: Iceball | Left-click shoots an iceball (radial switch) | |
| Glacen: Icicles | On hit: icicles entity at the target, 20 damage, Slowness VII 5 s (radial switch) | |
| Glacen: Ice Hands | On hit: freezes the target ~87 s with Slowness VII (radial switch) | |
| Glacen: Freeze Water | While on: water under you and the water you look at (5 blocks) turns to ice | |
| Glacen: passive | You never freeze (powder snow) | |
| Kinetic Detonation | While on: cobblestone, dirt, sand or gravel in your main hand turns into a Kinetic Projectile (one at a time) that you throw and that explodes (chain detonation). 10 min stamina, then 5 min cooldown | |
| Lumen: Fireball | Left-click shoots a small fireball, 18 damage and 5 s fire on hit (radial switch) | Redone: piece 5 (4 Dec 2026); one with Flaming Hands as Pyrokinesis (piece 13, 23 Dec 2026) |
| Lumen: Flaming Hands | On hit: 18 damage and 5 s fire (radial switch) | Redone: piece 13 (23 Dec 2026); one with Fireball as Pyrokinesis (23 Dec 2026) |
| Lumen: Human Fireball | You burn; every tick mobs within 1 block take 20 damage and 20 s fire; fire under your feet (radial switch) | |
| Lumen: passive | Permanent Fire Resistance; while on fire every hit does 18 damage and sets fire | |
| Novis | Invisibility while switched on | |
| Noxen | Permanent Night Vision (the README says "only at night, in the dark, underwater or underground", the code gives it always). Steps aside for two effects of crazy-overpowered-ideas (`copi:converted`, `copi:ucss_on`) | |
| Pondus: Impenetrable Skin | Immune to most damage, Strength V, projectiles bounce off | |
| Pondus: Intangibility | Immune to all damage but /kill, walk and fly through blocks and entities, projectiles pass through; 5 s flight grace after leaving blocks; with Avex the flight continues | |
| Pondus stamina | Switching either on starts 60 s stamina, then 30 s cooldown (neither works), looping | |
| Regeneras | Regeneration V while hurt; 10 s cooldown at full health | |
| Sturma: Lightning | Left-click strikes the living thing you look at within 10 blocks (radial switch) | |
| Sturma: Weather | Rain (only from clear), Thunder (only from rain), Clear (only from thunder) | |
| Submari | Water Breathing while underwater | |
| Telekinesis: Push | Right-click pushes every mob and item within 6 blocks the way you look (not just the one you look at) | |
| Telekinesis: Pull | Right-click pulls every mob and item within 6 blocks to you; also makes the thrown Joust Staff return | |
| Telekinesis: Move | While on: the nearest mob or item within 6 blocks floats in front of you and follows your look | |
| Telekinesis: Deflect | Right-click: 1 s of Impenetrable Skin, then 5 s cooldown | |
| Teletras | Right-click teleports you onto the block you look at, within 10 blocks | |
| Ximic | Meant to let you pick any legacy (radial page 6). Page and packets are commented out: today it does nothing but lift the 5-legacy cap | The user, 3 Dec 2026: "Ximic doesn't have an ability, it's passive. It just enables you to learn more, to learn all legacies." So Ximic has no ability of its own and no page to pick legacies from: having it lifts the legacy cap (see "Legacy cap" under bestowal), so you can go on gaining legacies, up to all of them |
| Tactile Consciousness Transfer (TCT) | In the README, the help pages and the radial menu, but there is no code behind it; choosing it on the radial menu crashes the game | |

Switch rules today: Fireball, Iceball and Lightning cancel each other (left-click). Push, Pull, Deflect,
Teletras and the three Chimaera commands cancel each other (right-click). Everything else stacks.

### Chimaera

| Feature | What it does today | Your call |
|---|---|---|
| Chimaera Essence | Splash a tamed wolf, parrot or horse, or an axolotl: it becomes your Chimaera. Wolves get Strength, Resistance III and Speed | |
| Morph | Right-click a Chimaera to cycle wolf, parrot, axolotl, horse (health carried over) | |
| Mark Target | Right-click a mob: your Chimaera wolf attacks it | |
| Call | Right-click: every loaded Chimaera teleports to you | |
| Chimaera Parrot entity | Registered with its own model and renderer but never spawned anywhere (morphing uses vanilla parrots) | |

### Items (`lorienlegacies:` ids)

| Id | What it does today | How you get it | Your call |
|---|---|---|---|
| `green_stone` | Right-click underwater: boost the way you look | Ocean ruin chests 33% | |
| `x_ray_stone` | Right-click: mobs within 30 blocks glow; 5 min cooldown (the README says 5 s) | Shipwreck treasure 33% | |
| `diamond_dagger` | Melee; right-click wrist-wraps it: double damage, locked in its slot (cannot be dropped, moved or switched away from) | Desert pyramid 25% | |
| `retracted_leather_sleeve` | Right-click extends a needle blade that kills most mobs in one hit | Ancient city 25% | |
| `silver_pipe` | Right-click turns it into the Joust Staff | Buried treasure 10% | |
| `joust_staff` | Melee 10 damage and 20 s fire; right-click throws it; sneak right-click on a block turns it back into the pipe; shift-left-click deflects (README) | From the Silver Pipe | |
| `spiky_yellow_ball` | Thrown, it becomes a Spiky Black Ball that breaks blocks and kills mobs (chain explosion) | Igloo 10% | |
| `spiky_black_ball` | Item form of the black ball | From the yellow ball | |
| `strand_of_green_stones` | Right-click: becomes an Empty Blackhole | Jungle temple 5% | |
| `empty_blackhole` | Right-click: a blackhole that sucks up blocks for 5 s, then drops as a Filled Blackhole | From the strand | |
| `filled_blackhole` | Right-click: a blackhole that shoots arrows in all directions for 5 s | From the empty one | |
| `red_bracelet` | Held: DANGER on the action bar with hostiles within 15 blocks; turns into the Red Shield with hostiles or projectiles within 3 blocks | Woodland mansion 5% | |
| `red_shield` | Held: blocks all mob and projectile damage, pushes projectiles away; turns back into the bracelet when clear | From the bracelet | |
| `shock_collar` | Thrown: 5 s Active Legacy Inhibition on the player it hits | Crafted (diamonds, eye of ender) | |
| `inhibitor` | Hit a player: permanent Legacy Inhibition, then it breaks | Crafted (netherite, nether star) | |
| `inhibitor_remote` | Right-click an inhibited player within 10 blocks: 5 s Active Legacy Inhibition (500 uses) | Crafted (netherite, nether star) | |
| `deinhibitor` | Right-click: removes your Legacy Inhibition, then it breaks | Crafted (8 netherite, nether star) | |
| `loralite` | No use yet | Smelting the ore, or from the block | |
| `loric_stone` | No use yet | Crafted (loralite, diamond) | |
| `iceball` | Item shown by the flying iceball (Glacen) | Not in the creative tab | |
| `kinetic_projectile` | Thrown explosive (Kinetic Detonation) | From the legacy | |
| `loralite_block`, `loralite_ore` | Block items | Ore never generates (no world generation) | |

Item models that are states, not items: `extended_leather_sleeve`, `wrist_wrapped_diamond_dagger`.

### Blocks, entities, potion

| Kind | Ids | Your call |
|---|---|---|
| Blocks | `loralite_block` (like emerald block), `loralite_ore` (drops 3-6 XP; diamond tool) | |
| Entities | `chimaera_parrot` (unused), `iceball_projectile`, `thrown_kinetic_projectile`, `shock_collar_projectile`, `spiky_yellow_ball`, `spiky_black_ball`, `empty_blackhole`, `filled_blackhole`, `joust_staff`, `icicles` | |
| Potion | `chimaera_essence` (also as splash and lingering) | |

### Status effects (51 ids, all `lorienlegacies:`)

Legacies: `accelix avex glacen kinetic_detonation lumen pondus novis noxen regeneras sturma submari
telekinesis teletras ximic`.
Switches: `toggle_icicles toggle_ice_hands toggle_shoot_iceball toggle_freeze_water toggle_kinetic_detonation
toggle_human_fireball_aoe toggle_flaming_hands toggle_shoot_fireball toggle_impenetrable_skin
toggle_intangibility toggle_novis toggle_conjure_rain toggle_conjure_thunder toggle_conjure_clear_weather
toggle_lightning_strike toggle_telekinesis_push toggle_telekinesis_pull toggle_telekinesis_deflect
toggle_telekinesis_move toggle_teletras`.
Timers and states: `kinetic_detonation_stamina kinetic_detonation_cooldown pondus_stamina pondus_cooldown
regeneras_cooldown stamina tired deflect_stamina deflect_cooldown legacy_inhibition active_legacy_inhibition
legacy_cooldown x_ray_stone_cooldown`.
Chimaera: `chimaera_essence chimaera_morph mark_target_for_wolf chimaera_call`.

All 51 go (decided): the rewrite registers no status effects.

### Controls, menus, commands

| Feature | What it does today | Your call |
|---|---|---|
| Radial menu | Hold R, point, release to choose. The mouse wheel changes page (the README says Shift). Pages: Combat (12 entries), Movement (Teleport), Defense (Skin, Intangibility), Utility (Freeze Water, Rain, Thunder, Clear, Novis, TCT), Chimaera (Morph, Mark, Call). Every page shows every entry whether you have the legacy or not | |
| Left/right click | Every click is sent to the server, which fires whichever switched-on ability fits | |
| `/ll modhelp [index | 1-19]` | 19 hard-coded help pages (page 19: recipes) | |
| Creative tab | `itemgroup.lorien_legacies` | |

## Bugs and oddities found while reading

The rewrite drops these unless the user wants one kept. Status as of 2 Dec 2026 in brackets.

- Choosing TCT on the radial menu crashes the client (the page has 6 names and 5 packets). [Gone in
  piece 1: TCT is not on the new menu.]
- `LorienLegaciesMod` (common) registers a client tick for the wrist-wrapped dagger: a dedicated server
  cannot load it. [Waits for the items piece; the `reborn` build has no client code in common code.]
- Abilities strip your own potions: Pondus removes Strength every tick while Skin is off; Accelix removes
  Speed and Dolphin's Grace when you stop sprinting; Submari removes Water Breathing out of water; Novis,
  Noxen, Regeneras and Active Legacy Inhibition remove Invisibility, Night Vision, Regeneration, Blindness,
  Weakness and Slowness whatever gave them. [Fixed in piece 1 for the legacies; inhibition waits.]
- A Totem of Undying (and `/effect clear`) removes every legacy, since legacies are status effects.
  [Fixed in piece 1.]
- The milk ban runs only on the client, so it is not enforced on a server. [Not needed any more: milk
  cannot touch legacies that are not effects.]
- Novis, Noxen and Regeneras share one static tick counter across all players, so their "every 5 ticks"
  throttle is effectively random with more than one of them. [Fixed in piece 1.]
- Telekinesis Move turns gravity off for the moved mob and never turns it back on: it floats for ever.
  [Fixed in piece 1.]
- Push and Pull hit everything within 6 blocks, not the target you look at (as the README says). [Kept
  as the old mod did it ("clean code, same result"); the user's call.]
- Human Fireball deals 20 damage every tick to everything within 1 block. [Kept; vanilla's hit cooldown
  limits it in practice.]
- Deflect is faked by adding Pondus and Skin with amplifier 99 for one second, which the stamina effects
  then have to special-case. [Fixed in piece 1: a one-second state of its own.]
- Every ability damage uses `generic()`: no kill credit, no armor or enchantment logic. [Fixed in piece 1.]
- Stress is added before a hit is known to land (also for cancelled hits). [Gone with stress in piece 12; a close
  call needs real damage.]
- Static per-player maps are never cleared on logout. [Piece 12 keeps bestowal on the player too; piece 1 keeps everything on
  the player or in maps that forget unloaded entities.]
- The action bar is rewritten every tick, hiding vanilla's own action-bar messages. [Gone in the
  `reborn` build; how stress shows is open question 3.]
- The README and help pages disagree with the code in several places (33% vs 50%, Shift vs the mouse
  wheel, Noxen's conditions, Ximic's page 6, Pondus 10 s/5 s vs 60 s/30 s, the X Ray Stone's cooldown).
  [Waits for the descriptions piece. The README on `reborn` still describes the old mod.]
- In the autotest harness, the Tired check (Tired cuts Avex flight mid-air) fails for unexplained
  reasons while the user's manual test passed - to look at again in the rewrite. [Solved in piece 1: the
  client could miss the cut because the server's "not flying" packet arrived first; the rebuilt check
  (exhaustion) passes.]

## Order of work

Each piece ends with its own autotest scenarios passing (or the user's test list), a commit, push and
backup. The user picks the order of what is left.

1. **Done (piece 1, 1 Dec 2026):** the mappings, the player data, the ability list, packets, the gate,
   every legacy rebuilt, the stamina bar and the radial menu, the autotest harness in the new names.
2. **Built, waiting for playtest (piece 2, 3 Dec 2026):** the radial menu's look, sound and icons (see
   "Specifics").
3. **Left, in the order the user picks:** ability leveling and stamina growth, together (see "New
   features"); the Skin fix (below); ~~stress and bestowal (with Telekinesis for everyone on joining)~~ (piece
   12);
   inhibitors; inheritance items and the other items; chimaera; blocks, loot and recipes; the help
   command, the README and the store descriptions; any change the user wants to a single legacy.
   - **The Skin fix (the user, 4 Dec 2026: "we can change/fix skin later just make sure it is planned and
     documented").** Impenetrable Skin stops a hit at the start of `Player.hurt`, before vanilla's
     half-second hit window is checked, so it pays 0.5 stamina per damage point of every hit, even the
     ones the window would have ignored (a burst of bullets all charge, though at most one would have
     hurt). The fix: Skin pays only for what would have landed, as if the window applied to it: after a
     hit it pays for, further hits in the next half second cost only what they exceed the last one by
     (vanilla's rule for a bigger hit inside the window). Against GVCR3 squads that caps Skin at about 6
     stamina a second at the default use cost, instead of 6 to 12. A difference to list for playtesting;
     the pack's tuned settings (piece 8) may then be eased. Found and measured in piece 8; code:
     `Pondus.blocksDamage`, called from `PlayerMixin` (hurt, HEAD).
4. **Then:** release on 1.20.1 (version 1.0.0), merge `reborn` into `main`, then the 26.3 port, then the
   NeoForge 1.21.1 port.

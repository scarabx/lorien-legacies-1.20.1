# VR playtest list (Vivecraft)

What to try in the headset the next time you play in VR. Your last real-headset playtest was **12 Dec 2026**
(pieces 10 and 11, the menu). Everything built after that has only been tested by the automated tests, which run
Vivecraft's test driver with no headset.

**Up to date with:** piece 27, players burn to ash (29 Dec 2026). Every piece that changes something in VR adds its
checks here (see "How the work goes" in `REBORN_PLAN.md`).

When you're done, tell Claude the numbers that were wrong and what you saw, for example "7: the flames stay on my
legs but not my arms".

---

## Before you start

1. Close Minecraft, then start the Prism instance **"scarab shenanigans"**. It already has the newest jar; if a
   newer one was built since, Claude copies it there.
2. Vivecraft: the tests use **1.3.19 for 1.20.1**. Any 1.20.1 Fabric version should work.
3. Vivecraft's own **"show body"** setting can stay **off**. The mod switches your body on by itself (see 30).
4. Use a creative world, and give yourself the legacies with the chat command:
   `/ll legacy add @s lumen` (or `/ll legacy add @s all`). `/ll stamina @s 100` fills your stamina.
5. Every feature must work with **only the sticks and buttons**, with no reaching out with your arms. If anything
   needs you to move your arm to a spot, that's a bug: write it down.
6. **Controller buttons for the mod's keys:** the legacies menu (keyboard R) and the first-person body (keyboard
   B) need controller buttons. Bind them in Vivecraft's / SteamVR's controller bindings, where the mod's keys are
   listed with the others. If a mod key can't be bound to a button, that's a bug: write it down.

## The legacies menu (pieces 10 and 11)

7. Hold the menu button: the menu appears about an arm's length in front of you, flat.
8. Look to the side, by head and by stick: it **follows your look smoothly**, with no jerks, and a small look over
   the icons doesn't move it. (After your 12 Dec playtest the curve was removed and the jerkiness fixed; you
   haven't tried the fixed version.)
9. Point the controller at an icon (small buzz on each), let go of the button: it's chosen. The trigger chooses
   too.
10. Quick tap of the button: the menu stays open; the trigger chooses and closes it.

## Pyrokinesis: the burning hand and fireballs (pieces 13 and 14)

11. Choose **Pyrokinesis** on the menu: your real hand catches fire from the wrist, with the fire sound. Whatever
    you're holding isn't drawn while it burns.
12. Point at a mob **in punching reach** and pull the trigger: a burning hit. The fire **creeps from your hand to
    the mob** (big, bright, with embers), spreads over it, and it burns to ash.
13. Point at a block in reach and pull the trigger: the fire creeps to the block, it burns, then turns to ash
    or charred stone.
14. Pull the trigger at the air or something far away: a fireball forms on your hand and grows while held;
    let go to throw it. It flies where the hand points and explodes, charring the ground.
15. Put Pyrokinesis away (menu): the flames **shrink back** off your hand, **with the fire sound** (a bit lower).

## Human Fireball (pieces 20 and 21)

16. With Pyrokinesis chosen, pull **both triggers** at once (within 0.2 s): Human Fireball lights.
    Your view is **not** tilted in VR (on purpose: tilting a headset's view makes people sick).
17. Look down: the flames **catch at your feet and climb**: legs, then body, then arms.
18. Look down while it burns: your legs and body are **covered in a skin of fire that hugs their shape**, the
    flames streaming upward over it, even all over, no stacked tiles, nothing sticking out, not a ball of fire.
    While it climbs, small licks of flame rise from its edge.
19. Walk, crouch, turn: the flames **move with your body** and never leave it.
20. Hold your hands out: your arms (Vivecraft's, reaching from your shoulders to the controllers) are covered in
    the same skin of fire, from the shoulders down, with the burning hand's fire on your hand.
21. **No ring of blocky game fire round your head** while it burns (Vivecraft used to draw one).
22. Walk over grass: the ground you leave burns with Lumen's fire (not vanilla fire) and chars.
23. Let a zombie walk into you: Lumen's fire reaches out from your body to it, and it burns to ash.
24. Both triggers again: Human Fireball goes out, the flames **run back down**, with the fire sound going out.
25. Light it, leave the world, come back: **still burning**. Die while it burns: after respawn it's **off**.
26. Ask someone to look at you in multiplayer (or check the mirror if you use Vivecraft's third-person mirror):
    the flames follow your body there too.

## Your body in VR (piece 21)

27. Look down without any legacy on: you see **your own body** (Vivecraft's body, posed from your headset and
    controllers).
28. Press the **first-person body button** (item 6): your body goes away; press again: it's back. The game
    remembers it after a restart.
29. With the body off, Human Fireball still lights and works (you just don't see it on yourself).
30. Open Vivecraft's settings afterwards: its own "show body" is **still as you left it** (the mod only switches
    it on while drawing and never saves it).

## Holograms (pieces 15 to 18)

31. Open the menu, point at a **grey legacy you don't have**, pull the **trigger**: a hologram of how it's gained
    plays in front of you. The menu's third line says "Trigger: ...".
32. Point at **one of your abilities**, press the **use button**: a hologram of how it's used.
33. While a hologram plays, its **control bar** shows. Point at it with Vivecraft's laser and click: pause,
    back and forward 5 s, speed, close.
34. A close call that makes a legacy stir (for example lava with Lumen on its way): the "Something stirs in
    you..." picture hangs in front of your eyes, and the **controllers pulse with the heartbeat**.

## Other

35. Avex flight: fly and mine. Blocks break as fast as standing on the ground.

## Cryokinesis (piece 22, added 26 Dec 2026)

36. Choose **Cryokinesis** on the menu: a cloud of **icy air grows from your wrist over your real hand** and stays,
    soft puffs of cold sinking off it, with no glints or streaks. Turn your hand every way: the cloud stays on it.
37. Point the controller at a mob within reach and **hit it**: the cold reaches out from your hand and the mob is
    **frozen in a block of ice**. Hit it again: the ice cracks and it **shatters** with the ice. Left alone, it stays
    in the ice until the cold kills it, then the ice breaks off and it falls.
38. Point further off and pull the attack button: an **icicle grows over your hand**, pointing where the controller
    points. Wait: a second and a third form beside it, fanning out. Pull again: the hand throws and **all of them
    fly** where you point.
39. Point at a mob and press **attack and use together**: **many jagged spears of ice** burst from the ground under
    it and impale it; the killing spike's tip bursts out of it towards you, only the tips that went through it
    bloodied; it hangs on them with blood dripping, then falls.
    Nothing needs your arm moved to a spot: just point.

## Telekinesis (piece 23, added 26 Dec 2026)

40. Choose **Grab** (Telekinesis's one icon). Point the controller at a mob and pull the **use button** (A on
    Oculus Touch): it is **held where it is**, a little up off the ground, with a **faint shimmer of heat haze in the
    air from your hand to it** and a low **hum**. Turn and walk: it stays at its distance, the haze following your hand.
41. Push the **turning stick up**: it goes away from you, faster the further you tilt; **down** brings it in. Turning
    with the stick's left and right still works as before.
42. The **grips** (the hotbar buttons) lift it and lower it, half a block a press; the hotbar does not change while
    you hold something.
43. Push it hard into a wall with the stick at full tilt: it dies at once. Gently: it is only hurt a little.
44. Pull the **use button** again: it is let go and falls. The haze fades and the hum dies away.
45. **Deflect**: hold the **sneak button** and pull the use button just before a skeleton's arrow or a zombie's blow
    reaches you: it is stopped, with a ripple in the air; the arrow is knocked off to one side and falls a few blocks
    away. Nothing on your arm moves.
46. (Added 26 Dec 2026.) Hold a mob: the **haze is wider** now, about a hand's width at your controller, widening to a
    little more than the mob. Your **hand is not moved** and keeps what it holds (on a flat screen the arm goes out
    flat; in VR it is your own arm). The **hum is quiet but there**, even with the mob far off; push it fast with the
    stick: the hum **hums harder and fuller, never higher** (no engine revving). Lift it fast into a tree's leaves or a
    ceiling with the grips: it **stops there, unhurt**, never inside the block.

## Fire's light (piece 24, added 26 Dec 2026)

47. At night or in a cave, choose **Pyrokinesis**: your burning hand lights the ground and walls **a little, just
    round your hand**, following the controller as you move it. Light **Human Fireball**: far brighter, a pool of
    light round you that fades out a few blocks away, never the whole cave. Throw a fireball: it lights its way, its
    blast **flashes** and dies away, and the blocks it set burning glow. Nothing stays lit once the fire is out.
    With Sodium in the pack too: the same.

## Stone does not burn; the burning hand smelts ores (piece 25, added 26 Dec 2026)

48. Throw a fireball at stone, cobblestone, gravel or an ore: it **does not burn** (no flames, no scorch); grass,
    wood and wool beside it still do. With **Pyrokinesis** (the hand burning, no fireball on it), point the
    controller at an ore within reach and press **attack**: the ore **breaks and its ingot (or coal, a
    diamond ...) drops**, and the bar drops by a quarter. Pointed at stone, attack does nothing and costs nothing.
    Nothing needs your arm moved to a spot: just point.

## Ximic's fading stirring (added 27 Dec 2026)

49. With 5 legacies (`/ll legacy add @s ...`) and no Ximic, nearly die in any danger (2 hearts or less): if Ximic does
    not come, its **infinity sign glows in front of your eyes** in shifting rainbow colours, with one heartbeat and
    both controllers pulsing once, and "Something vast stirs... and sleeps again." under it. A minute later, another
    near-death: the same, **fainter and quieter**. `/ll legacy list` shows "Ximic 2 of 5 rolls used". The fifth miss
    **flickers** and says "The stirring fades. It will not come again." Nothing needs your arms: it just shows.

## Players burn to ash (added 29 Dec 2026)

50. In survival, take Lumen off (`/ll legacy remove @s lumen`) and walk onto burning ground (a fireball's burst on
    grass, set before taking Lumen off): you **die at once**, the death screen comes up, and the **view stays still**
    (no shake, no roll to the side). With your own body showing, look down: it is **wrapped in flames, chars black and
    bursts into ash** about a second later. Respawn with the death screen's buttons (laser pointer and trigger): you
    come back as an ordinary player, nothing burning. Nothing needs your arms.

## Sharper, joined fire (piece 28, added 2 Jan 2027)

51. With **Pyrokinesis**, look at your burning hand: the fire on it is **one flowing mass with sharp, pointed flames
    along its top**, licking up and down, not rounded bumps. Throw a fireball and watch it fly: **one flame with a sharp
    point** and a smaller pointed lick off each shoulder. Set a patch of grass, planks and a tree burning: each burning
    block has **one joined fire on its top and up its open sides**, running into the fire of the blocks next to it, with
    sharp points licking up and a few loose tongues, nothing flickering in and out. Look at it from close by and from
    above, and with both eyes (nothing should show in one eye only). Nothing needs your arms: just look.

## Realistic fire (piece 29, added 2 Jan 2027)

52. Set a patch of grass, planks and a tree burning and look at it from close by, from a few blocks off and from above,
    with both eyes: each burning block's fire is **many thin tongues flowing up**, curling and tearing off into wisps,
    white-yellow low down and orange-red at the tips, with dark gaps between them, **no edge** where it meets the block,
    and the fire on blocks side by side runs together into **one fire with a ragged, curving edge**, never straight
    strips or bands along the rows of blocks, on the ground or up a wall. The loose flames off it, on a burning body and behind a thrown
    fireball look the same way. Nothing should show in one eye only. Nothing needs your arms: just look.

## Never tested anywhere yet

- Vivecraft's **seated** mode.
- **Shaders** (Iris) in VR.
- An old Vivecraft (before 1.3.0). Its code path is only tested on 1.3.19.

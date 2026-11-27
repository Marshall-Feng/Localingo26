# gallito3d: Gallito's 3D pipeline

Gallito is built here as a small 3D model and filmed into the flat vector clips the app plays
(`app/src/main/res/raw/gallito_*.json`, the Lottie subset of the app's rig engine). This folder is outside the APK.
It needs only Python 3 (no library).

```
python3 gallito3d/build.py                      # rebuild every clip into the app
python3 gallito3d/build.py avatar_wave          # one clip
python3 gallito3d/build.py --out /tmp/clips     # into another folder, to look first
```

## How it works

1. **The model** (`model/gallito.py`) takes every outline and color from the designers' rest drawing
   (`model/designers_rest.json`) and places it in 3D: the egg-shaped body, the eyes and belly painted on it, the
   wings against its sides, the tail and comb behind it, a solid beak. Its bones turn about the designers' pivots, so
   the rest pose is their drawing.
2. **The motion** of a clip is the designers' own clip (`designers/`, their 33 original files), re-targeted onto the
   3D bones with their timing and easing (`model/retarget.py`), plus a 3D layer that follows it: the head turns where
   the eyes look, a rising wing swings toward the viewer, the body turns into its lean, the tail and comb sway in
   depth. Their effects (stars, tears, the thought cloud) come in as flat shapes placed in the 3D scene.
3. **The camera** looks straight at him with no perspective, so every flat part is an exact affine view of its
   outline; the beak's outline is computed each frame (`engine/parts.py`).
4. **The writer** (`engine/lottie_writer.py`) bakes 60 frames a second and writes the skeleton as 2D bones, each
   part relative to its bone, with only the keyframes needed (about a tenth of a pixel). The app also draws between
   two frames, so the writer keeps those moments right too: a bone that turns over (a spin, a turn into the walk)
   carries no other part; a part that turns over keeps its turn and narrows through edge-on about its own middle, and
   where it flips across its width it holds its pose for that one frame step; a layer that turns fast turns about the
   point that moves least (a wing about its shoulder). `tools/check_between.py` checks it.

## Folders

| Folder | What it holds |
|---|---|
| `build.py` | builds the clips |
| `clips/` | one line per clip: which designers' clip it rebuilds, its effects, its own 3D additions |
| `model/` | the 3D model, the re-targeting, the designers' rest shapes |
| `engine/` | the math: rig, parts, frames, animation, the writer, the designers' file reader |
| `designers/` | the designers' original files: the source of every clip's acting |
| `tools/` | extract the designers' shapes, draw frame sheets, compare with the app's engine, check the joins |

## Changing a clip

- Its acting: change the designers' file in `designers/` (or ask them), then `build.py`.
- Its 3D motion: give its `rebuild(...)` line in `clips/` an `extra` function that adds to the pose
  (`clips/emotion.py` has `wings_forward` for the sad moods), then `build.py`.
- The 3D amount for every clip: `DEPTH_AMOUNT` and the gains above it in `model/retarget.py`.
- After the designers change their files: `python3 gallito3d/tools/extract_designers.py`.
- A motion of his own, with no designers' clip (walking, looking, pecking, preening, dozing and the hop between
  screens on the Living stage): keyed poses in `clips/stage.py`. The app copies the walk's speed and the hop's frames
  (`view/core/StageGallito.kt`): change them in both places.
- His perch shows (a yawn and stretch, a shake, a one-leg balance, nodding off, a sneeze, humming): keyed poses in
  `clips/idle.py`. The app copies the sneeze's feather frame and the humming's note frames (`view/core/PerchShows.kt`):
  change them in both places.
- The worm snack (an idle move: stalking, pecking, chewing with full cheeks, gulping, hopping home): keyed poses in
  `clips/bug.py`. Its cheeks are the face rig's (`model/face.py`). The app copies the catch frame and the hop's frames
  (`view/core/BugMove.kt`): change them in both places. The chew's length and how far the cheeks travel are
  `CHEW_CYCLES` and `CHEEK_TRAVEL` there.
- The distractions (idle moves on his perch: a butterfly, a falling leaf, a ladybug, a soap bubble, his own tail, and
  the dizzy pieces the tail chase and the tap reactions share): keyed poses in `clips/critters.py`, which also writes
  where each critter is at each frame to `res/raw/critter_paths.json` (his head and eyes follow those places; the app
  draws the critters there and copies no numbers).
- His reactions to the learner (the wing-five, the confetti toss, taking notes, the peek and wave of the welcome back,
  the giggle and the dizzy spin): keyed poses in `clips/react.py`. The app copies a few frame numbers from there (the
  slap, the clap, the toss's release, the peek's rise, the hop's takeoff and landing) into `view/core/*Move.kt`. The
  same file makes the hint's peek over a key, its calm wait and its duck (`hint_*`).
- The Look page's showcase (he carries two parts of the app on his open wings, like trays; the pairs swap; a happy hop on
  a tap): keyed poses in `clips/look.py`. The app copies the tray point (`TRAY_BACK`, `TRAY_UP`, `BODY_CLEAR`,
  `HOLD_ANGLE`) and the swap's frame (`SWAP_FRAME`) into `view/core/ShowcaseMove.kt`: change them in both places.
- The playful extras (peck the glass, tug a card, the morning crow): keyed poses in `clips/playful.py`. The app copies
  their frame numbers (`view/core/KnockMove.kt`, `TugMove.kt`, `CrowMove.kt`): change them in both places.
- The nightcap (`model/nightcap.py`): parts on a bone at the top of his head, in every clip and hidden at rest. Its
  shape is one cone given by a center line and its widths (`SPINE`, `WIDTHS`), cut at a round knee (`KNEE`) where the
  tip's bone turns; change those numbers to change its shape. The writer keeps a part the app switches on apart from
  its place in the drawing order: the part is written as if shown and its shape group's opacity is 0 (the app sets
  `<part>><part>_0.o`, and `comb>comb_0.o` to 0 to tuck his comb inside the cap). `build.py` works out the tip's swing after
  his moves for every clip (`with_cap_swing`). After a rebuild of every clip, `tools/compare_clips.py OLD NEW` checks
  that nothing drawn changed (`--show-cap` writes a copy with the cap on).
- Every clip has his legs and ground shadow, also the avatar files and the close-ups the designers drew without them:
  on the Living stage he always stands on a card.
- His size: the designers film thinking, sad and mind blown as a close-up. The app leaves it out, so he keeps one
  size in every clip (the chosen design for the Living stage; `CLOSE_UP` in `model/retarget.py`); `--close-up`
  builds them with it, to compare.

## Checking

```
python3 gallito3d/build.py --depth 0 --out /tmp/flat
python3 gallito3d/tools/check_attachment.py /tmp/flat gallito3d/designers --limit 5
python3 gallito3d/tools/check_attachment.py app/src/main/res/raw gallito3d/designers --3d --limit 8
python3 gallito3d/tools/check_seams.py app/src/main/res/raw gallito3d/designers
python3 -I gallito3d/tools/check_between.py /tmp/between 8
python3 gallito3d/tools/check_engine.py --app app/src/main/res/raw/gallito_avatar_wave.json
python3 gallito3d/tools/sheet.py out.svg 0,12,24,36 gallito3d/designers/gallito_avatar_wave.json app/src/main/res/raw/gallito_avatar_wave.json
```

`check_attachment.py` follows the parts that belong to another part (the mouth on the beak, a tear in its eye, a brow
over its eye, the wing cupped at his ear ...) and prints how far each one strays from where the designers put it
relative to its anchor, in pixels of Gallito at rest. Built with the 3D layer off (`--depth 0`), every part must stay
within 5 pixels (the 3D beak's parts have shapes of their own, so a few pixels remain); the real clips may differ up
to 8, because when he turns the parts at the front of his face shift against the ones behind (with `--3d` the belly,
which slides over his round body on purpose, is left out). `check_seams.py` prints the largest jump where clips join
(under a pixel is seamless). `check_between.py` writes every clip again into a scratch folder and compares what it draws
at a quarter, a half and three quarters of every frame with the 3D model's true pose there, part by part; it prints
where a part strays more than the pixels given (8 is a good limit: a fast move may be drawn on the straight line
between two frames). `check_engine.py --app` compares the pipeline's copy of the engine with the app's own
(after `./gradlew --offline :core:compileKotlin`, which also builds the AI module the engine reads JSON with; it runs
`tools/EngineCheck.java` with Android Studio's Java).
`sheet.py` draws frames side by side (on a Mac, `qlmanage -t -s 1600 -o . out.svg` makes a PNG).

The guide (Gallito flying to a button) uses `res/raw/gallito_guide_rig.json`, the designers' rest file written by
`engine/guide_rig.py`: its poses move the designers' named bones, which the rebuilt clips do not have.

Every file also has Gallito's face rig, hidden at rest, so the app's face
layer can play an expression or a blink over any clip: brows (`brow_L`, `brow_R`), cheek pouches with their crease
(`cheek_L`, `crease_L`...; scale 0 at rest), blush (`blush_L`, `blush_R`), the closed line and the happy arch
(`closed_L`, `arch_L`...), a holder bone for each eye (`eye_L`, `eye_R`: its anchor is the eye's middle, so a scale
widens the eye) and a still top bone `head_tilt` (it turns about his feet). The writer keeps these parts even in a
clip that never shows them. The designers' brows of the confused and thinking clips move the face rig's brows.

The face clips (`clips/face.py`, written by `engine/face_writer.py` as `gallito_face_<name>.json`) are the expressions
and blinks the app plays over any clip: each holds only the face channels it moves (named as in the body clips), its
fade `face_hold` (an opacity, 0 to 100), its still frame `face_still` and, for one that holds or loops,
`face_loop` (first and last frame). `clips/face.py` also has helpers for a clip that bakes a face into its own motion
(`blink`, `look`, `wide_eyes`, `expression`).

Every file has five attach points (`beak`, `wing_L_tip`, `wing_R_tip`, `foot_L`, `foot_R`: null layers named
`attach_<name>`, listed in `model/gallito.py`) for a later feature where Gallito carries something. The app reads one
with `RigEvaluator.attachPoint(name, frame, pose)`.

## Other players

The files are compact: they leave out Lottie values the app's engine does not need (a layer's `ip`, `op` and `st`,
a mask's `x`, empty group transforms, a key's `i` and `o` when it holds). The app reads them as they are. A player
such as lottie-web expects those values: add their defaults before loading a file there (the design reference pages do it
with a small converter).

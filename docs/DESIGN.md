# Design

How Localingo looks, and the rules every screen follows. It is written for a new teammate: you do not need to know
Android to read it. The app's own words (check-in, Diary entry, mood, hint, ...) are explained in
[GLOSSARY.md](GLOSSARY.md); how the screens and the AI steps work is in [HOW_THE_APP_WORKS.md](HOW_THE_APP_WORKS.md).

**The Diary is the main design reference**.
The app follows the Figma design of the Localingo team; when two frames of the design disagree, the Diary wins. A screen
the design does not draw is built from the same parts. A theme changes colors, fonts and, later, the
shapes of the parts; the screens, the words and Gallito stay the same. There are no other personal colors or pictures
.

The look is made of **tokens** (named colors, sizes and text styles), **part styles** (a button, a card, a chip, ...)
and a few **shared components** (the header, the microphone, a list row, ...). A layout never writes a color, a size or
a font of its own: it names a token or a style.

### The "Clay keys" look

Since the parts have depth:

- **A key** (a button, a round button, a chip, a day, the microphone) is a face on a darker **ledge**. The
  face is a gentle gradient, lighter at the top, with a thin light rim; a darker line runs under the ledge; a soft warm
  shadow (the view's elevation) sits under the key. The ledge is inside the key's size, and the bottom padding is
  larger than the top by the ledge, so the words stay centered on the face.
- **A press pushes the key down** onto its ledge (`res/animator/key_press.xml`: 70 ms down, 120 ms up, at once with
  "Remove animations"). A chosen chip or option stays pressed in. A quiet button is not a key: pressed, it shows a pale
  pill.
- **A card is a tile**: white, with a hairline, on a thin sand ledge, with a soft warm shadow. Gallito's words on Today
  (`gallito_bubble.xml`, a box at the top of Today's card) are such a tile; the learner's bubble (`bg_bubble_learner`) is a pale tile on
  a pale ledge. A layout never tints these: a tint paints the ledge the same color as the face.
- **Sunk parts** (the gray box, a field, a track, the info row) look pressed into the page: a darker band along the top.
- **The page** has a warm wash at its top (`bg_window.xml`, the window background), so a screen's root never paints
  `@color/screen` itself.
- Shadows come only from elevation (drawn by the phone's graphics hardware); a row inside a card has none, so long lists
  stay fast.

### How a part can move and change

The design leaves room for later features, such as Gallito carrying a button or a button wearing out. None is built yet. The parts keep to these rules so such a feature needs no
new drawable and no screen change:

- **A part is one self-contained view.** Its look is its background drawable and its style; it never reads its parent
  or its place on the screen. Moved, scaled or rotated (x, y, scale, rotation), it still draws and works, and its
  shadow follows.
- **A key's own translationY and translationZ belong to its press** (`key_press.xml`). A feature that moves a key
  moves a holder around it, never the key's own translation.
- **Values a feature may change while the app runs:** shadow depth is elevation; tilt is rotation; size is scale; fade
  is alpha. A key's layers are named (`@id/key_face`, `key_rim`, `key_ledge`, `key_ledge_line`, in `ids.xml`), so code
  can change one layer's color or insets. Wear or damage marks are drawn on the key's overlay (`view.overlay`), not by
  changing its drawable.
- **Lifting a part out of its screen** (agreed with the screen work): the real view moves into a holder in
  a touchable top layer, at the same place on the screen; a placeholder of the same size keeps its spot, so nothing
  jumps; the view keeps its listeners. Putting it back reverses this. The layer goes in `main_activity.xml`, just
  under `GallitoLayer` (which takes no touch), and is built by the first feature that needs it. A screen sends every
  tap to its presenter, never to a view's place, and keeps each button one view in a plain parent, so a placeholder
  can take its spot.
- **Gallito carrying a part** (agreed with the Gallito work): every Gallito file has five named attach
  points (`beak`, `wing_L_tip`, `wing_R_tip`, `foot_L`, `foot_R`; see "Attach points" under Gallito). In flight he holds
  a part with `wing_L_tip`, his near wing. `GallitoLayer` maps that point to the window and tells the holder its x, y
  and angle each frame while he is out, and gives nothing (null) once when he goes home; the holder follows. Picking
  up and dropping stay the screen's decision. `GallitoAnchor` skips the views inside a holder and treats the holder's
  box as the part.
- **Gallito playing on a part** (proposed by the Gallito play work): a part he lands on may be pushed down
  up to 5 dp for about a third of a second, with one small wobble; it never fires a tap. The push uses the view's
  animation matrix (`setAnimationMatrix`, cleared after), never its translation, so a key's press and a card's own
  moves keep working. His dust is `gallito_dust`.

### The living stage

Since every screen is a card floating over one scene, and Gallito lives on it.

- **The scene** (`view/ui/StageSceneDrawable.kt`, colors in `view/ui/StageColors.kt`): a sky with a clay sun and clay
  clouds, and a sand shelf made of the same clay as the keys, with a pot and books on it. It only paints; the view that
  shows it, `view/core/StageScene.kt` (the screen work's), owns the motion and gives it the shelf's line
  (`setStageLine`) and the slide (`setSlide`). It is decoration: no touch, hidden from screen readers.
- **The shelf is always the card's top edge**, where Gallito stands: `stage_tile_top_hero` (300 dp under the status bar)
  on Today, for big Gallito, who stands in the middle between the Review key and the settings key with his words in a
  box at the top of Today's card, and `stage_tile_top` (185 dp) on
  every other screen. On a phone shorter than
  914 dp (the one the stage was approved on) the sky and Gallito scale with the phone's height, so they keep the same
  share of the screen: on a 640 dp phone Today's
  sky is about 196 dp (drawn from 280 dp on a short phone) and Gallito about 168 dp, elsewhere about 130 dp and 115 dp (124 seated). The shelf moves up or
  down with the card. On a short phone a jump in his clip (Today's happy cheer) is drawn lower at its top when his comb
  would pass the sky's top, never lower than his perch, so nothing of him enters the status bar (as the hop's clamp;
  `GallitoLayer.jumpCap`).
- **Seated on every screen but Today**: where he is small he sits like a hen on a nest, with no nest or egg drawn. He is drawn
  `StageGeometry.SEAT_DROP` (0.165 of his size) lower and cut at the card's top edge, so his feet and the bottom of
  his body are down in the edge. The room it saves makes him bigger: his perch is
  164 dp (`GALLITO_DP`, his size standing, which fits the 185 dp sky with his nightcap) and he is drawn `SEAT_GROWTH`
  (8 percent) bigger seated, about 177 dp, so his comb's top is where it was when he stood at 150 dp. He sits in
  every clip whose body stays on the ground, a mood's, an idle move's or a reaction's (`SEATED_CLIPS` in
  `StageGallito`: the idle loops, talking, listening, thinking, confused, sad, the wave, the looks, peck, preen, the
  perch shows but the balance, dozing and sleeping, the notes, the ladybug, the knock, the giggle and dizzy, the
  wing-five's raise); on a small perch he does not stroll (a look takes its place). He springs up in 0.12 s only for
  a clip that needs his feet (a jump of joy or cheer, the hop between screens, a dive or a flight, the balance, his
  close-up, the Look page) and sits down again in 0.25 s. On Today he always stands. With "Remove animations" he is
  still, seated.
- **A tab change slides the scene with the cards**: the pot and books pass at full speed and the clouds at half, both
  repeating so no edge shows; the sun stays put. With "Remove animations" it moves at once.
- **Time of day**: the sky, sun, clouds' ledges, shelf and ground take the morning (5 to 10 o'clock), day (11 to 16) or
  evening (17 to 4) colors (`stage_morning_*`, `stage_day_*`, `stage_evening_*`), checked when the app comes back. The
  cards and every word on them never change, so their contrast never changes.
- **The keys of the sky**: the settings key at the top right of every screen that has it, and
  on a task's screens the terminate key (a round X) at the top left, which ends the whole task and asks first when
  unsaved progress would be lost; the card's own back key goes one stage back. Gallito never stands under a key
  ("Gallito should not be under any button directly. If there is a setting on the right, then make Gallito stay on left.
  If left has exit button, then let Gallito stay in center."): where the terminate key shows he stands in the middle (50
  percent of the card's edge; he walks 38 to 62), elsewhere at the left (24 percent; he walks 20 to 26 on Today, 15 to 45
  elsewhere). The hint planner reads the keys as icons, and a touch on a key is always the key's.
- **A screen's card** (the style `StageCard`, `bg_stage_card`): today's cream page as a tile with a hairline, on a sand ledge, 28 dp corners
  (`radius_stage_card`), 12 dp from the sides and the tab bar (`stage_card_margin`), with the warm shadow of
  `card_elevation`. It adds no padding. Inside it the white cards, chips and keys keep their look and contrast.

## Where the design lives

The paths below start at the project's root; a path that starts with `view/` is in
`app/src/main/java/com/localingo/`.

| File or folder | What it holds |
|---|---|
| `app/src/main/res/values/attrs_colors.xml` | every color's name and the job it does |
| `app/src/main/res/values/theme_*.xml` | the five themes: each one's value of every color, its fonts and its system bar icons |
| `app/src/main/res/color/<name>.xml` | one file per color: the chosen theme's value of that color, for `@color/<name>` |
| `app/src/main/res/values/colors.xml` | the few colors the system draws outside the window (the splash, the notification icons) |
| `app/src/main/res/values/attrs_shapes.xml` | the theme's shapes: the corners of keys, cards and chips, and their lines |
| `app/src/main/res/values/attrs_fonts.xml`, `app/src/main/res/font/` | the theme's fonts: the font families and the font files (their licenses in `app/src/main/assets/licenses/fonts/`) |
| `app/src/main/res/values/dimens.xml` | every size: space, corners, parts, Gallito's discs, text sizes |
| `app/src/main/res/values-zh/dimens.xml` | taller lines for Chinese (the same text sizes) |
| `app/src/main/res/values/type.xml` | the nine text styles |
| `app/src/main/res/values/widgets.xml` | the part styles (buttons, card, box, chip, tag, ...) |
| `app/src/main/res/values/themes.xml` | the base of the themes (`Theme.Localingo.Base`), the dialogs and the time picker |
| `app/src/main/res/drawable/` | the shapes of the parts (`bg_*`) and the icons (`ic_*`) |
| `app/src/main/res/animator/` | how a key moves when pressed (`key_press.xml`, `mic_press.xml`) |
| `app/src/main/res/color/button_*.xml`, `time_picker_*.xml` | the colors of a button's text in each state (pressed, off) |
| `app/src/main/res/layout/` | one layout file for each screen or piece of a screen |
| `app/src/main/res/values*/strings_<feature>.xml` | the words, in English, Spanish and Chinese |
| `app/src/main/res/raw/` | Gallito's animation files (built from his 3D model by `gallito3d/`) |
| `app/src/main/java/com/localingo/view/ui/` | the shared components and Gallito's player |

## The screen rules

These come from the Diary. Every screen keeps them.

- **One main button in view.** The main button is the terracotta key (`Button.Main`) and there is at most one on the
  screen at a time. A second choice is the white key (`Button.Outline`), a quiet action is a text button
  (`Button.Quiet`), and the choices of a card are soft pale-terracotta keys (`Button.Soft`). A page that is done may
  have the Finish key (`Button.Finish`, Figma's dark "Back to Today") as its main key instead.
- **Delete and discard are red, carry their icon, and the app asks first.** A discard on a page is red words with a
  cross (`Button.Discard`), and a question comes before anything goes; in that question the "yes" is the red key with
  a trash can (`Button.Danger`; the dialogs of `view/ui/Dialogs.kt` with `destructive`). A delete is never the main
  button of a screen.
- **Bold sentence-case card titles.** A card is white on the cream page, and its title is bold, in sentence case ("Try
  to say", not "Try To Say"), with the style `Text.CardTitle`. A sentence to read or say sits in a gray box (`Box`).
- **A tappable part is at least 48 dp** (`size_touch`). A button is at least 52 dp high (`size_button`) and grows with
  its words; a round button and a chip are 48 dp to touch even where they are drawn smaller (44 and 40 dp).
- **Color never carries meaning alone.** A chosen option also has a check mark and stays pressed in, the chosen tab has
  a key behind its icon, a success also has its words, and where an open check-in is shows as a tag in words ("Waiting
  for you", "Working", "Paused"; "Needs a retry" only on the note's own page).
- **Text is easy to read.** Every text color over the color it is drawn on has a contrast of at least 4.5 to 1. Check it
  again when you change a color.
- **Every theme keeps these rules.** A new color gets a value in all five themes, and every text color over its
  background reaches 4.5 to 1 in each of them. There is no night folder of resources: dark looks are themes.

### Nothing scrolls

The team's rule. A screen's card (`view/core/CardZoom.kt`) fits its screen in this order:

1. **The largest size that fits**, 100 to 145 % (more words and pictures where there is room).
2. **90 % on a short phone** (shorter than 914 dp), when the whole screen fits then. Every tappable part keeps a 48 dp
   touch area: a touch just beside a small key goes to it (`TouchStretch.kt`). Text never goes below 90 %.
3. **Folds.** A layout marks the parts that may fold with a `tag` element, `fold_hide` or `fold_more`, whose value is
   the order (1 first; `FoldingParts.kt`). A `fold_hide` part only hides (Today's hint room, then its week strip, the
   goal's line and the weekday; its shortcuts never fold, since with Talk gone they are Today's quick way to a place;
   on a short phone Today's sky is also drawn from 280 dp instead of 300). A `fold_more` part goes into the page's chip "More" (`ui_more_key.xml`), which opens the
   folded parts in a sheet (`MoreSheet.kt`; the AI pages' helpers). Mark a frame around a part the screen shows or
   hides itself, never that part. Long lists fold too (`FoldingList.kt`: what fits, then "See all").
4. **Pages.** What still does not fit turns pages like swapping cards: the column of a page (`PagedColumn.kt`, the
   column inside every page's ScrollView) shows the whole parts that fit and the keys that turn the page
   (`ui_pager.xml`: back, "Page 1 of 3", on); the innermost column whose every part fits on a page pages. A part
   marked `page_pin` (a tag element, like the fold marks) is the page's main control (Today's main key, the
   check-in's box and Send or microphone, the setup's Continue): it stays at the bottom of every page, under the keys.
   A part marked `page_start` begins a new page while the column turns pages (the busy page's ready card, after what
   happened and what is kept, then one ready phrase per page). Gallito's ask and a heading lead into what follows them
   (`page_lead`): they never end a page alone; an ask the screen's title asks too (`page_lead` value 2, "Did I get it
   right?") is left out on a page too short for it and its first row. "See all" opens a list as a page of its own that
   turns the same way. This also covers a large text size and the open keyboard (a text box with the focus brings its
   page into view). A part is never cut, but a PagedColumn inside a PagedColumn lends its parts to the outer one, so
   make a tall block a PagedColumn (the first launch's language blocks) or split it into smaller parts (Settings' rows
   of tiles).

   A tag element inside a `Space` is not read: mark a frame around the Space instead.

Two exceptions: the practice talk on "Your talk" scrolls, with a soft fade at its edge while more is below, and the practice chat keeps its newest lines in view, the oldest fading out at the top
(`NewestLinesColumn.kt`), with every line in "Whole conversation". A single part taller than the whole card (at a very
large text size) can still be reached by its ScrollView.

### Patterns shared by the AI pages

The check-in, a Diary note and a place's phrases are runs of the AI module, and their pages share these patterns:

- A page that asks the learner to decide keeps its buttons in a white bar pinned at the bottom (`BottomBar`), so the
  "yes" is always in view. The practice pins its answer (the box with Send, the microphone chip, "Whole conversation")
  the same way.
- A safety note always comes first, calm, titled "A note from Gallito" (`ui_safety_note.xml`).
- A missing setup is found before the learner speaks or chooses, and shown as a calm card (`ui_setup_card.xml`), never
  as a failure.
- A problem says what happened in plain words and offers the action that fits it (the setup, Settings, "Try again"); a
  stop is the learner's choice and is calm.
- Words the model or the learner wrote are shown as written, except where they become a name or a label (the other
  person's role over their lines, a place's choices and the tags of a phrase start with a capital). The facts under
  "Gallito will remember" each start with a capital, one per line.

## Themes

Since the learner chooses one of five themes: **Clay** (the default, the look this document describes), **Night** (Clay after dark),
**Galaxy** (deep space, violet glows), **Comic** (a bold comic menu of our own: black, white and red) and **Notebook**
(warm paper, blue ink, a highlighter), or **Match the phone**.

- **How it works.** Each theme is one style (`theme_clay.xml` is `Theme.Localingo`, the others
  `Theme.Localingo.Night` and so on), and each sets every color, its three fonts and its system bar icons. A color's
  file in `res/color/` points at the theme's value, so a layout, a style, a drawable or Kotlin code keeps saying
  `@color/accent` or `R.color.accent` and follows the theme. `view/core/AppThemes.kt` picks the style; `MainActivity`
  sets it before the window is made, and Settings' Look page (`LookSection.kt`) makes the window again after a change.
- **Read colors with the window's context.** `context.getColor(R.color.x)` gives the theme's value;
  `resources.getColor(R.color.x, null)` has no theme and must not be used.
- **Outside the window** the system draws with no theme: the splash screen and the notification icons use the fixed
  colors of `colors.xml`, and the launcher and splash icons write their colors out.
- **Dark themes** (Night, Galaxy) ask for light system bar icons and stronger shadows; Comic's ground is black.
- **Fonts**: Clay and Night use Nunito for titles and button labels and Inter for text; Galaxy Sora and Manrope; Comic
  Anton (button labels in capitals) and Barlow; Notebook Patrick Hand (titles only) and Atkinson Hyperlegible. All are
  under the SIL Open Font License. Chinese uses the phone's own Chinese font in every theme.
- **The button roles** stay the same in every theme: Main, Second, Finish, Card choice, Quiet, Discard and Delete
.
- **Shapes** (`attrs_shapes.xml`): every theme keeps the same parts and sizes (a key is a face on a ledge, a card a
  tile), so paddings, touch areas and the press stay the same; a theme changes only the corners and the lines. Galaxy's
  keys are pills and its main key floats higher, so its violet shadow glows; Comic's keys are square with a black line
  on a black or red ledge and lean forward (`view/ui/SlantedDrawable.kt` around the usual key drawables, named by the
  theme: `keyMainBackground` and the like; the words stay upright); Notebook's parts look handwritten: keys, cards,
  chips, options, round keys and the screen card are sketched in ink with pencil hatching where the ledge was
  (`view/ui/SketchedDrawable.kt`, the theme naming `cardBackground` and the like), quiet buttons have a hand-drawn
  underline, its checks are drawn by hand (`ic_check` and `ic_check_circle_filled` show the theme's `iconCheck` and
  `iconCheckCircle`), and it has no soft shadows. The
  tab bar has its own colors (`tab_bar`, `tab_bar_line`, `tab_icon`, `tab_label`): black with white icons in Comic.
- **The scene** of the living stage takes the theme's colors (`stage_*`) and its kind (`sceneKind`, read by
  `StageSceneDrawable`): Clay's clay sun and clouds; Night's crescent moon and stars; Galaxy's ringed planet, stars and
  a soft glow; Comic's starburst sun, black outlines and a corner of halftone dots; Notebook's ruled paper with a red
  margin, a doodled sun, outlined clouds and a ruler for a shelf. Nothing in it moves by itself.
- **Gallito's disc** takes the theme's `gallito_disc`: the view's disc (`bg_disc`) and the disc his avatar clips paint
  (`RigCanvas` paints the clips' disc color, used by the disc only, in the theme's color). Gallito himself never
  changes color with the theme.

## Colors (`attrs_colors.xml`, `theme_*.xml`)

A color is named by the job it does, never by how it looks: a layout says `@color/accent`, not "orange". A new color is
one attribute in `attrs_colors.xml`, one file in `res/color/` and one value in each `theme_*.xml`, and nowhere else: a
layout, a style or a drawable never writes a color value itself (except the launcher and splash icons, see below). The
values below are Clay's.

| Name | Value | Job |
|---|---|---|
| `screen` | `#FFF6F1` | the cream page |
| `card` | `#FFFFFF` | a card |
| `quote` | `#F2EFE8` | the gray box of a sentence |
| `track` | `#EAE1D2` | an empty bar |
| `line` | `#E6DCD2` | a thin line |
| `text` | `#1A1411` | text |
| `text_soft` | `#6D645B` | quiet text: captions, translations, hints |
| `accent` | `#D5613C` | terracotta for fills that carry no text: a bar, the chosen day, an icon |
| `accent_strong` | `#B04827` | darker terracotta: the main button, and terracotta words on the page |
| `on_accent` | `#FFFFFF` | white text on terracotta |
| `accent_soft` | `#F9E4DB` | the pale fill of a chosen option, a tag, a past day, a soft button |
| `ink`, `on_ink` | `#1D1C1A`, `#FFFFFF` | the dark disc of the microphone, and white on it |
| `danger`, `on_danger` | `#C8291C`, `#FFFFFF` | the red words and icons of discard and delete, and the words on the red key |
| `success` | `#659E75` | done and kept: marks and the switch |
| `success_text` | `#2F7048` | done and kept: words |
| `success_soft` | `#E4F1E8` | done and kept: the box behind them |
| `goal` | `#F0B857` | the real-use goal bar |
| `gallito_disc` | `#E4F0FE` | the light-blue disc behind Gallito |
| `accent_halo`, `accent_halo_faint` | `#33D5613C`, `#1AD5613C` | the rings of a microphone that listens (terracotta at 20 and 10 percent) |
| `off_fill`, `off_text` | `#E4DDD3`, `#8A8178` | a control that cannot be used now |
| `ripple` | `#1F1A1411` | the touch ripple of the framework's own controls (the app's keys press down instead) |
| `splash` (fixed, `colors.xml`) | `#E7E2D6` | the system splash screen while the app starts |
| `notification_ink`, `notification_disc` (fixed, `colors.xml`) | `#1A1411`, `#E4F0FE` | the notification icons |
| `scrim` | `#1A1411` | what dims the screen behind Gallito's close-up |
| `wash` | `#FFEEE4` | the warm light at the top of every page |
| `key_main_*`, `key_danger_*` | top, bottom, rim, ledge, ledge_deep | the faces and ledges of the main and red keys (`key_danger_top` is the red key's face, `#DA2E20`); white words reach 4.7 and 4.8 to 1 at the lightest top |
| `key_white_bottom`, `key_edge`, `key_sand`, `key_sand_deep` | | the white key: its face, hairline and sand ledge |
| `key_soft_*`, `key_chosen_ledge` | | the soft key, and a chosen chip or option pressed in |
| `tab_bar`, `tab_bar_line`, `tab_icon`, `tab_label` | `#FFFFFF`, `#E6DCD2`, `#6D645B`, `#B04827` | the tab bar (`bg_tabs`): its fill, its top line, a tab icon's outline, the chosen tab's name |
| `key_outline` | `#00000000` | the line around a key's colored face, as wide as the theme's `keyOutline` (none in Clay; black in Comic) |
| `key_ink_*`, `key_off_ledge`, `goal_top`, `goal_ledge`, `success_ledge` | | the microphone's dark key and the Finish key; the ledge of a key that cannot be used; the goal and switch ledges |
| `card_edge`, `card_ledge` | | a card's hairline and sand ledge |
| `sunk`, `track_sunk`, `success_sunk`, `field_sunk`, `field_sunk_focus` | | the darker band at the top of a sunk part |
| `pressed_fill`, `pressed_edge` | | a quiet button or a list row while pressed |
| `shadow_warm`, `shadow_accent`, `shadow_danger` | | the tints of the soft shadows |

## Text (`type.xml`)

Nine styles. A layout says `style="@style/Text.Title"` and never a size. Each style's size and line height are in
`dimens.xml` (`text_*` and `line_*`); Chinese gets lines about 8 percent taller in `values-zh/dimens.xml`, because its
script is taller. The fonts come from the theme (`attrs_fonts.xml`): `Text` uses its body font, `Text.Big` and
`Text.Title` its title font, `Text.Button` its button font (in Clay: Inter, and Nunito for titles and buttons).

| Style | Size / line (sp) | Used for |
|---|---|---|
| `Text.Big` | 32 / 38, the title font at weight 900, a little tighter | the page title of a tab ("My Week") |
| `Text.Question` | 24 / 30, bold | the question Gallito asks |
| `Text.Title` | 22 / 28, bold | the title of a page ("Diary", "Your phrases") |
| `Text.Phrase` | 20 / 26, bold | a sentence in the language being learned: a phrase, the sentence to say |
| `Text.CardTitle` | 18 / 24, bold | a card title ("Check Notes", "Try to say") and a section title |
| `Text.Body`, `Text.Body.Soft` | 16 / 22 | ordinary text; the Soft one in the quiet color |
| `Text.Small`, `Text.Small.Soft` | 14 / 20 | small text: a translation, the line under an option |
| `Text.Caption` | 12 / 16, quiet color | a caption above a title ("Save a moment") and a small label |
| `Text.Button` | 16 / 20, medium | the label of every button |

## Sizes and shapes (`dimens.xml`, `drawable/bg_*.xml`)

| Group | Names (dp) |
|---|---|
| Space | `page_margin` 20; `card_padding` 16, `card_padding_roomy` 24; the gaps `gap_xs` 4, `gap_s` 8, `gap_m` 12, `gap_l` 16, `gap_xl` 24, `gap_xxl` 32 |
| Corners and lines | `radius_card` 22, `radius_button` 18, `radius_box` 14, `radius_round` 100 (fully round: a chip, a tag, a round button), `radius_tail` 4 (a bubble's small corner); `card_elevation` 3; `border` 1, `border_strong` 1.5, `border_ring` 4 |
| Keys | ledges `key_ledge` 4 (a button: a 48 dp face on a 4 dp ledge), `key_ledge_small` 3 (a chip, a round button, a day), `key_ledge_tag` 2, `key_ledge_mic` 6, `card_ledge` 4; `key_press` 3 (how far a press moves a key); `key_elevation` 3, `mic_elevation` 6; the paddings that center words on a face (`button_padding_bottom`, `card_padding_bottom`, `chip_padding_*`, ...); `sunk_band` 2, `field_band` 4 |
| Parts | `size_touch` 48 (the smallest tappable part), `size_button` 52, `size_icon` 24, `size_icon_small` 16, `size_check` 24, `size_mic` 80 (86 high with its ledge, `size_mic_key`; its rings 108, 134 and 160), `size_day` 40 (43 high with its ledge), the tab key 56 by 34, `size_countdown` 128, the switch 56 by 32, the bars `size_bar` 8 and `size_bar_goal` 12 |
| Gallito's discs | `disc_small` 96 (on a page with other content), `disc_page` 160, `disc_diary` 200 (the Diary and Today); out of his disc: `gallito_guide_height` 104 and `gallito_guide_tap` 6 |

The shapes are the `bg_*` drawables (card, box, field, chip, tag, the buttons, Gallito's disc `bg_disc`, ...), and they
take their colors and corners from the tokens above. A key's drawable is a selector of layer lists: at rest (the darker
line, the ledge, the rim, the face), pressed (the face over a 1 dp line) and off (gray, no shadow).

### Part styles (`widgets.xml`)

A layout puts a part on a view with `style="@style/..."`; the text inside a part takes a text style from `type.xml`.

| Style | The part |
|---|---|
| `Button.Main`, `Button.Outline`, `Button.Finish`, `Button.Soft`, `Button.Quiet`, `Button.Discard`, `Button.Danger` | the seven buttons, the roles Main, Second, Finish, Card choice, Quiet, Discard and Delete (see the screen rules); Quiet and Discard are words, the others keys. Discard carries a cross and Delete (the red key) a trash can |
| `RoundButton` | a round key with an icon: the back button of a header, the close button, a row's delete |
| `MicKey` | the microphone: a big round key, dark while it waits, terracotta while it listens |
| `TabKey` | the icon of a tab, with a pale key behind it while the tab is chosen |
| `Card`, `Card.Roomy` | a white tile on a sand ledge with a soft shadow; the roomy one for the question of a step. A layout never sets `android:padding` on it (the bottom padding covers the ledge) |
| `Box` | the gray box of a sentence |
| `Chip`, `Chip.Add` | a chip the learner can choose (it gets a check mark when chosen), and the chip that adds one |
| `Tag` | a small label in a pale pill ("Family", "Casual") |
| `Info` | a pale green box with a check and a sentence |
| `Field` | a text field |
| `Option` | an option card: a check, a title and a line under it |
| `Header` | the header of a page: back button, caption over title, the step text and the bar of steps |
| `Switch` | the green switch: a sunk track and a small white key; its words are beside it (a `SwitchRow`), never inside |
| `BottomBar` | the white bar pinned under a page that asks the learner to decide |
| `Divider` | a thin line between two things |

### Shared components (`view/ui/` and small layouts)

| Component | What it is |
|---|---|
| `AppHeader`, `StepBar` | the header of every page and its bar of steps |
| `MicDock` | the microphone: a dark key in three rings that pulse while it listens |
| `WeekStrip` | the seven days of the week on Today, each a small round key |
| `TabBar` (in `view/core/`) | the bottom bar of the four tabs |
| `ChipRow` | chips that wrap onto new lines |
| `SwitchRow` | a title, a line under it and the switch |
| `ItemRow` | a list row: text, a line under it, a link, a delete button, an arrow |
| `LabelChip` | a small tag of a phrase (tone, region, function) |
| `SpeechPackBox` | what shows in place of the microphone when the phone lacks the language's speech pack |
| `RatingBox` | the optional question "How well does this fit your life?": the answer stays chosen (a check mark, selected for the screen reader) until the learner leaves the page; another answer changes it, a second tap on the chosen one takes it back, "Skip" hides the question |
| `ButtonRow` | buttons side by side that stack when a label does not fit |
| `TileGrid` | tiles two to a row, as tall as each other (Settings, My data: `row_settings_tile.xml`) |
| `NewestLinesColumn` | the practice chat: its newest lines stand at the bottom, the oldest fade out at the top |
| `PagedColumn`, `FoldingParts`, `MoreSheet`, `TouchStretch` (in `view/core/`) | the ways a card fits without scrolling (see "Nothing scrolls") |
| `RunWords` | the tag and the line for where an open check-in is |
| `Dialogs` | the questions: yes or no (the yes a main key, the red key for a delete), choose one, one or two text boxes |
| `GallitoView` | Gallito in a mood (see below) |
| `ui_gallito_says.xml`, `ui_safety_note.xml`, `ui_setup_card.xml`, `ui_turned_down.xml` | Gallito small with one line beside him; the calm safety note; the calm "Set up Gallito" card; the folded versions the learner turned down |
| `QuickSheetView` (`view/quick/`) and the settings key | the round key with the sliders over the sky (`main_activity.xml`, 6 dp under the status bar, on the side away from Gallito's perch) and the quick sheet it opens: a dialog fixed to the bottom like Review's phrase sheet, with the five looks as swatches (each in its own theme's colors, the chosen one with a check), the row to the phone's own settings, "Hear it slower" and the white key All settings, so the screen under it keeps its one main key |

### Motion (`view/ui/Motion.kt`)

Besides Gallito and the microphone's rings, the screens move in three ways, all in `Motion.kt`: a tab change fades
through, a pushed screen slides in sideways with a fade, and a chat bubble fades in and rises. A key also moves down
when pressed (`res/animator/key_press.xml`). All follow the phone's "Remove animations" setting: with it on, every
movement ends at once.

## How a layout and a screen's words are organized

**One screen, four parts.** Every screen has a state (what is shown), a presenter (what a tap does), a screen class
(draws the state) and a layout (XML). The layout only arranges views: a second layout for the same screen must never
need a change of the presenter.

**The header comment of a layout.** Every layout file starts with a comment that says what it is, which Figma frame it
follows (its name and node id), or that it is "derived" (built from the design's parts where the design draws no frame),
and, often, which screen class fills it. For example, `diary_record.xml` names "Interface 3.2.1 / 3.2.2 Diary Interface
start, idle" (nodes 46:211 and 77:6562), and `row_mydata_why.xml` says "Figma: derived". An XML comment never contains
two hyphens in a row: that is not valid XML, and the build fails.

**The words of a screen.** Every word the learner reads is in `res/values/strings_<feature>.xml` (for example
`strings_diary.xml`, `strings_mydata.xml`), with the Spanish in `res/values-es/` and the Chinese (Simplified) in
`res/values-zh/` under the same file name. One file per feature means two people working on two features never edit the
same file. Each file starts with a comment that says which screens its words belong to; a comment above a word says what
it is for and, where it is not clear, what its placeholders (`%1$s`, `%1$d`) stand for.

- The app's own words are English, Spanish or Chinese (Simplified), as the learner chooses. The choice is one setting, applied in one place
  (`view/core/AppLanguage.kt`).
- What a model wrote and what the learner wrote are never translated.
- A count uses a plural (`<plurals>`), so "1 phrase" and "2 phrases" both read right in every language.
- Two exceptions stay in English only: the app's name (`strings_app.xml`, not translatable) and Developer options
  (`strings_dev.xml`, a screen of debug builds, for developers).
- The Spanish and Chinese words were drafted and have not yet been reviewed by a native speaker.
- The words (in all three languages) are reviewed text: they change only with approval.

**Other rules for resources.**

- A resource is defined once, and a resource nothing uses is deleted.
- A resource that the code looks up by a name it builds at run time (the tab labels `tab_*`, the profile lists of My
  data `mydata_path_*`) is listed in `res/raw/keep.xml`, or the release build's shrinker removes it.
- An icon is a vector drawable (`ic_*`) and takes its color from a token. The one exception is the launcher icon and the
  splash icon, which write their colors out: the app does not theme them.

## Gallito

Gallito is the app's mascot, a blue rooster. He is decoration: he never carries information the learner needs.

### How he is drawn

- **The app's own rig engine, no library**. The engine is plain Kotlin in
  `core/src/main/java/com/localingo/model/app/rig/`. It reads each file as a rig: a null layer is a bone (it moves
  things and draws nothing), a shape layer is a part (drawn with the designers' own shapes and colors). Besides playing
  a file, it can move him by poses (a reach of his wing, a flight).
- **Built from a 3D model**.
  His clips in `res/raw` (Lottie JSON, named `gallito_<category>_<name>_<part>`, for example
  `gallito_emotion_happy_start`) are written by the pipeline in `gallito3d/` (outside the APK; its README says how to
  run it): a 3D Gallito made from the designers' outlines and colors, moved with the designers' own acting and timing,
  plus depth (the head turns on the round body, the wings swing toward the viewer), filmed flat with no shading. The
  designers' original files are kept there as the source; a clip is changed there, never by editing `res/raw`. The
  files are read from `res/raw` only, never from an address on the internet.
- **The guide's rig.** The guide (below) moves the designers' named bones with its poses, so it reads
  `gallito_guide_rig.json`, the designers' rest file written by the pipeline: the same look at rest.
- **Attach points**, for a later feature where Gallito carries something. Every file, the guide's rig included, has five named points: `beak`, `wing_L_tip`,
  `wing_R_tip`, `foot_L` and `foot_R`. `RigEvaluator.attachPoint(name, frame, pose)` gives one as (x, y, angle) in the
  file's canvas pixels and degrees, frame by frame; the view maps it to the screen like the rest of the drawing.
- **The player.** `view/ui/GallitoView.kt` is the one view that shows him; `GallitoPlayer.kt` plays a file's frames,
  `RigDrawable.kt` and `RigCanvas.kt` draw them. The view draws his disc (`bg_disc`); the avatar files draw the same
  disc over it, cropped by `DiscCrop.kt`.
- **Between frames and at a cut**. The phone draws him at any moment, also between two frames of a clip, so the pipeline
  keeps those moments right too (a spin, a fast flap; `gallito3d/tools/check_between.py` checks every clip). On the
  stage, when a clip is cut short (a tap, a hint or a new mood stops a perch show or a blink halfway), he does not jump
  to the next clip's first pose: `GallitoLayer` mixes the last picture into the new clip's frames over 0.12 s (core
  `ClipBlend.kt`), shape by shape. A clip that ends normally needs none: the clips join without a seam. A clip is never
  drawn at its very last frame, where its layers end and nothing would show.

### The moods (`view/ui/GallitoMood.kt`)

A mood is a short chain of files: a start part (played once), a loop part (played again and again) and an end part
(played when the mood changes). A one-shot plays once and then settles into a follow-up mood. **The screen picks the
mood; a presenter only gives facts.**

| Mood | Files in `res/raw` | Look and use |
|---|---|---|
| `IDLE` | `gallito_avatar_idle_loop` | in his disc, breathing; also for a safety note and a stopped step (calm) |
| `SLEEPING` | `gallito_avatar_idle_long` | the long idle (a yawn) |
| `WAVE` (one-shot, then `IDLE`) | `gallito_avatar_wave` | waves hello or goodbye ("Nothing today") |
| `TALKING` | `gallito_avatar_talk_start`, `_loop`, `_end` | speaks |
| `CONFUSED` | `gallito_avatar_confused_start`, `_loop`, `_end` | "I did not hear that": head tilted, a hand at the ear, a "?" |
| `LISTENING` | `gallito_listen_avatar_start`, `_loop`, `_end` | leans out of the disc to listen |
| `HAPPY` | `gallito_emotion_happy_start`, `_loop`, `_end` | jumps for joy |
| `CHEER` | `gallito_emotion_cheer_start`, `_loop`, `_end` | roots for the learner |
| `CELEBRATE` | `gallito_emotion_clap_start`, `_loop`, `_end` | claps |
| `JOY_TEARS` | `gallito_emotion_joytears_start`, `_loop`, `_end` | laughs; drops of joy fly out and up, never down |
| `SURPRISED` (one-shot, then `IDLE`) | `gallito_emotion_mindblown` | a short surprise |
| `THINKING`, `WORKING` | `gallito_loading_thinking_start`, `_loop`, `_end` | a model step is running |
| `SAD` | `gallito_emotion_sad_start`, `_loop_light`, `_end` | his own trouble (see below) |
| `CRY` | `gallito_emotion_sad_start`, `_loop_strong`, `_end` | his own trouble, after "Try again" failed too |

### The rules

- **Gallito never guilt-trips.** He is never sad or crying about what the learner chose or did: skipping a day, "Nothing
  today", "Again" in review, a different meaning in practice, turning a data source off, deleting anything, a week below
  the goal. Those get `WAVE`, `CHEER`, `THINKING` or `IDLE`.
- **`SAD` and `CRY` are only for his own trouble**: a failed model step, a model file that failed, a saved file that
  could not be read. `CRY` only comes after a step failed again after "Try again". Today exactly three files may show
  them: `view/checkin/MessagePage.kt` (a failed step), `view/settings/ModelFileBlock.kt` (a model file that failed) and
  `view/core/MainActivity.kt` (a saved file that could not be read). A new use is a deliberate design change.
- **Calm where it matters.** A safety note is calm (`IDLE`), a stopped step is `IDLE`, and nothing near a delete reacts.
  My data and the dialogs show no Gallito at all.
- **Hidden from screen readers.** A screen reader skips him (`GallitoView` and the guide layer are not important for
  accessibility): he is decoration, and every word he "says" is also on the screen as text.
- **Still when animations are removed.** With the phone's "Remove animations" setting on, he shows a still pose (the
  first frame of his mood; for a one-shot, of the mood it settles into). Nothing moves while he is hidden.
- **Nothing flashes more than three times a second.** Fast motion is allowed.
- **Not a copy of another app's mascot**: a blue rooster, nothing green or borrowed.

### His face and his close-up



- **The face layer** (`core GallitoFace`, used by the stage's Gallito) plays over every clip he plays: blinks at random
  (2.2 to 5.5 seconds apart, one in five a double, the eye shut fully as the full-body clips shut it), the sleepy lids
  in the last half minute before he dozes off, and the expressions a screen or an idle move asks for by name. No blink
  comes while his eyes are already shut. Brows appear only during an expression.
- **The expressions and when they fit**: happy for praise, wink for a tip, curious when he asks a question or a new
  word comes, surprise for a first time, sleepy for a long quiet pause, listen while the learner speaks, puff and chew
  for the bug moment. The squint is playful doubt about a word, never about what the learner did or chose.
- **The close-up** (`view/core/GallitoCloseUp.kt`): when the learner starts recording he first leaves, then, while the learner holds a record
  button, he comes back from below, closer and bigger: he rises huge from the bottom of the screen with a little tilt
  and perspective, listening, and the screen dims a little; the mic dock's disc
  and close button glide up to the side, so he never covers them all, and a held finger keeps its hold; a tap where
  the disc rests stops the listening too, so the learner taps the same place to start and to stop. On release he
  goes back (a release before he has arrived lets him arrive first, so nothing jumps). For a big moment (the learner's first check-in, a week of check-ins kept, their first practice finished;
  each once, never two on one day, never after a safety note) he comes face to face for about two seconds, in place of
  the done page's wing-five. A big moment is only a celebration: nothing counts the days toward one or reacts
  to a missed day. Never to scold or call the learner back. With a screen reader's touch exploring nothing moves; with "Remove animations" he is close at once and still
  while the learner speaks, and a big moment only beams on his perch.

### Out of his disc: the guide and the hints

Gallito can leave his disc and go to a button to show the learner what to do next.

- **One layer over the whole window** (`view/core/GallitoLayer.kt`, the last child of `main_activity.xml`) draws him
  above the screens and the tab bar. It takes no touch (every tap reaches the app under it; the exceptions are a tap on
  Gallito himself on his perch, the raised wing of a wing-five and the worm, below) and a screen reader never
  sees it. One Gallito is out at a time. Being last is not enough on Android (a raised sibling, such as the settings
  key over the sky, is drawn over a flat one whatever their order), so the layer is raised above every key and card
  (`gallito_layer_elevation`), with no outline and so no shadow.
- **He leaves the phone free while he is calm**. The layer draws the window again only for a picture that changed enough to be seen. While
  only his clip is drawn (he stands calmly on his perch, waits calmly in a hint's peek or beside a button, carries a
  pair on the Look page), a change under half a pixel is not drawn, and a change under 3 pixels (his breathing) at
  most 30 times a second, about 8 while the window's own frames take longer than 33 ms (a slow phone, the emulator's
  software graphics), back to 30 as soon as they are fast again. A blink, a glance, every move, reaction and cut is
  drawn at full rate, and every clip plays at its own speed. A Gallito view held by the stage (whose one Gallito
  draws it) is not drawn again while unseen. With "Remove animations" he is still, as before.
- **He never covers text or an icon, and he stays on the screen.** The planner (`GuidePlanner.kt` in the rig engine)
  reads the boxes of every text and icon on the screen (`view/ui/GallitoAnchor.kt`), tries places beside the button,
  nearest first, and may make him smaller. **With no free place there is no hint**. When a scroll makes
  his place cover text, he is placed anew or hidden until a place is free. His parts behind the button are clipped out
  of its outline, and his reaching wing is drawn over it, so nothing passes through the button or its label. He is
  either all beside the button or cleanly behind it: his eyes over its top edge, and the rest of him that is hidden
  within its sides and above its bottom, never a button with only his wing and feet showing. Every other
  key counts whole for every hint (the guide, the peek, the lift), not only its label: he never stands on another key,
  as he did on the end of "Practice again" while showing "Back to Today".
- **The motion** (`GuideMotion.kt`): he flies from his disc on a rising arc, lands with a small squash, taps the button
  once, then waits calmly, looking at the button and then smiling at the learner. With "Remove animations" on he appears still beside the button, with no flight, and leaves at once.

**The hints**. Each step's main key has a `view/core/GallitoHint.kt` (a screen's
`ScreenHints` updates them after each render from whether each key is shown; Today and Review use a presenter's fact):

- He flies off and peeks out from behind the key (`GallitoLayer.peekBehind`, the reactions work's `PeekMove`), then
  waits calmly; with still no progress 10 s later he comes back and lifts the key twice (`offerButton`). Where he
  cannot peek he lifts at once; where he cannot lift, the guide below stands beside the key (also the still hint with
  "Remove animations"). Today's question stays in view while he hints: it is in the box at the top of Today's card.
- He comes after 4 s without progress the first time the learner meets the step (`AppSettings.hintsSeen`), after 10 s
  afterwards. Progress is a tap on something that does something, a drag, or typing; `HintTouches` sorts the taps,
  and two taps on something that does nothing within 5 s bring the hint at once. A hint ends any idle move first.

The two first hints:

| Screen | The need (the presenter's fact) | He guides to | He comes from |
|---|---|---|---|
| Today | `needsCheckIn`: no check-in today and none open, check-ins on, a model ready | the main button (it then reads "Daily check-in") | his disc on Today |
| Review | `needsReview`: phrases are due and no delete question is open | Start | the disc above Start |

- He goes out when the need has held for the wait above without progress.
- He goes home when the need clears, or when the learner taps the button; after that tap he does not come back while the
  screen stays shown.
- His disc shows empty while he is out; when he is back, his mood starts again. When the screen is hidden he goes at
  once, with no flight.

### The worm snack (an idle move)

A rare delight while the app sits calm: a little inchworm pops up from
behind the card Gallito stands on and inches toward him; he notices it, stalks it in three tiptoe steps, pecks it up
with a quick dive (a soft puff of crumbs, nothing more), chews with full round cheeks like the reference (his
body travels a small loop, the cheeks circle after it), gulps, pats his belly and hops back to his place. A tap on the
worm while he stalks makes it dash away, and he hops after it first.

- **When**: picked by the director like every idle move (calm, quiet for a while, two minutes after the last idle
  move), at most once a day, only where his card has room on one side. Never during a task, never with "Remove
  animations".
- **A touch elsewhere ends it**: the worm slides back behind the card and he goes home (once the worm is eaten he
  finishes swallowing first). Gallito still takes no touch; only the worm does, in a 48 dp area, while he stalks.
- **Like all his own moves**, his wings are hidden while he moves (only the near wing comes out for the pat on the
  belly) and his eyes close with the upper lid alone. Today's question stays in its box at the top of the card.
- **Files**: `view/core/BugMove.kt` (the scene), `view/core/WormDrawing.kt` and core `Worm.kt` / `WormShape.kt` (the
  worm, drawn by the app in the theme colors `gallito_worm_*`), the clips `gallito_bug_*` from `gallito3d/clips/bug.py`.
- **The chew** plays six loops of the team's measured reference (5.6 s), the cheeks travelling 70 percent of the
  measured distance.

### The distractions (idle moves)

Something small catches his eye on his perch, for 3 to 4.5 seconds:

- **Butterfly**: a sunny yellow butterfly flutters round his head; he follows it with his whole head, a hopeful snap
  misses as it flutters up and away, and he looks a little sheepish (a blush, smiling eyes, brows lifted, a glance
  away). Never sad.
- **Falling leaf**: an autumn leaf swings down on his right; he reaches up and catches it in his beak, looks at it
  cross-eyed with his brows up and a tilt of the head one way and the other, and flicks it away.
- **Ladybug**: it lands on his comb's tallest point; he goes cross-eyed looking up at it (his lids wide open, so the
  pupils show), tilts his head to see it, and it opens its shell and flies off; he blinks.
- **Soap bubble**: it floats in from his left at beak height; he follows it, pecks it, it pops (a ring and eight drops,
  once), and he jumps a little, wide-eyed, and blinks twice.
- **His own tail**: it twitches; he glances at it, crouches and spins a full circle with small quick steps, gets dizzy
  (a circling wobble, his pupils rolling, three little goal-yellow stars circling over his head about once a second),
  then shakes it off. The dizzy clip and the stars are shared with the tap reactions' three-tap spin.

- **When**: picked by the director like every idle move (calm, quiet for a while, two minutes after the last idle
  move). Never during a task, never with "Remove animations". He stays on his perch, so Today's question stays. The
  ladybug waits for the day while he wears his nightcap (it covers his comb).
- **Where**: the critter comes from the side with more room; his clips are played mirrored when that is the other side.
- **A touch ends it**: the critter fades away and the rest of his clips play quickly (within 0.6 s), back to rest.
  Gallito and the critters take no touch.
- **Like all his own moves**, his wings are hidden while he moves and come back at the end; his eyes close with the
  upper lid; while he follows a critter his lids open and level (his resting lids read as cross at phone size).
- **Files**: `view/core/CritterMove.kt` (the five moves, `Distraction`), `view/core/CritterDrawing.kt` and
  `view/core/DizzyStars.kt` (the drawings, colors in the theme tokens `gallito_critter_*`), core `CritterPaths.kt` (where each
  critter is at each frame, read from `res/raw/critter_paths.json`) and `DizzyStarCircle.kt`, the clips
  `gallito_critter_*` and `gallito_dizzy*` from `gallito3d/clips/critters.py`, which also writes the paths file.

### His perch shows and his tempo

His life on the perch: short, quick and smooth. Every move of his own is
short ("the animation should be short rather than long to user"): he walks a brisk trot, 5 steps a second; a look takes
0.9 s, a peck 1.2 s, a preen 1.7 s, dozing off 1.6 s and waking 1.7 s (two waves); the hop between screens keeps its
0.43 s, timed to the cards' change. A small idle comes every 5 to 10 seconds while the app is calm.

- **The six perch shows**, each in place of a small idle: a yawn and stretch (1.7 s: a beak-wide yawn with his eyes
  squeezed shut, then one leg and one wing stretched back), a shake off (1.4 s: a feather shake, fluffy, then smoothed
  down), a one-leg balance (1.6 s: he wobbles, tips and catches himself with a quick flap), nodding off (1.8 s: his
  head droops, snaps up wide-eyed, he looks around as if nothing happened), a sneeze (1.1 s: one feather pops loose and
  falls onto his card through the feathers of the idle moves) and humming (2.6 s: he sways with his eyes closed, and a
  music-note bubble rises from his beak on each beat, at most three at once, in the theme colors `gallito_note_fill`, `gallito_note_ring` and `gallito_note`).
- **When**: at most one every 40 seconds, only after 20 seconds without a touch, never the same one twice in a row;
  late at night every other one is the yawn. Never during a task, never with "Remove animations". A touch or a change
  of the screen's mood ends one at once, so a reaction never waits for it.
- **Like all his own moves**, his wings are hidden while he moves; they show for the stretch and the shake (like the
  preen) and for the balance's catching flap. His eyes close with the upper lid alone, and the face layer's random
  blinks keep away while a show moves his eyes. A move that ends "as if nothing happened" passes through an open, level
  look, since his resting lids read a little cross at phone size.
- **Files**: `view/core/PerchShows.kt` (which clip each show plays), `view/core/NotePainter.kt` (the note bubbles,
  `ic_gallito_note.xml`), the director's `PerchShow` and the clips `gallito_idle_*` from `gallito3d/clips/idle.py`.

### His reactions to the learner

 A screen or a touch asks for them, never the director; each is
a move of the stage (`view/core/Reactions.kt`), drawn and cancelled like the idle moves.

| Reaction | When (who decides) | What he does |
|---|---|---|
| Wing-five (`WingFiveMove`) | A done page's celebration (check-in, practice, review round), in place of the celebration flight | Raises his left wing, palm to the learner, for up to 2.5 s; a tap on it is a high five (a small burst, happy eyes); with no tap he gives himself one, a clap in front of his chest |
| Confetti toss (`ConfettiMove`) | "I used it" reaches the week's real-use goal (core `GoalConfetti.kt`, once a week) | Flings both wings up; confetti from his wing tips flutters down onto his card's top edge, rests and fades |
| Taking notes (`NotesMove`) | The learner types in the check-in's or the practice's box (`typingOnStage`) | Holds a tiny pad and pencil on his perch, eyes on the pad; small strokes only while keys come in (still 0.6 s after the last one); the pad goes away when the learner sends or leaves the box |
| Welcome back (`WelcomeMove`) | The app comes back after 4 hours or more, once a day, not the first start (core `WelcomeBack.kt`) | Peeks over his card with wide eyes, looks both ways, hops up onto his perch and waves |
| Peek from behind the key (`PeekMove`) | A hint's first part (`GallitoLayer.peekBehind` and `endPeek`; the hints' logic decides when and which key) | Flies up and out of the window, peeks out from behind the key (his eyes over its top edge, a look at the key and at the learner), waits calmly; on the key's tap or the hint's end he ducks, rises behind his card and hops onto his perch. Needs room free of text for his head and tail over the key, and a key wide enough to hide the rest of him |
| Brings you the button (`OfferMove`) | A hint's second part, when the peek brought no progress (`GallitoLayer.offerButton`, `endOffer`) | Flies to the button, grips its top edge with his feet, lifts it 14 dp toward the learner twice and flies home. Needs room free of text for all of him holding it up and for the band it rises into |

- **A tap on him** counts only on his body above his card's top edge, or on the raised wing of a wing-five, while he
  stands calmly on his perch: no control is ever there, so no tap
  meant for the app is lost. The layer keeps that one touch. Everywhere else, and during a flight, a play, a hint, the
  close-up or the learner's typing or speaking, every touch passes through as before. With a screen reader's touch
  exploration the layer keeps no touch at all (the wing-five then ends by itself).
- **Taking notes is not an idle move**: like listening while the learner speaks, it is how he attends to the learner's
  task, so it may play while they type; it stays small, on his perch, away from the box, never looks at the learner,
  has no words on the pad and nothing that blinks.
- **A hint comes before his idle life**: the peek and the lift end a running idle move, a perch show, a small idle or a
  stroll at once; a close-up, a screen hop or another reaction still wins. Today's question stays in view during a hint
  (in the box at the top of Today's card).
  With "Remove animations" the peek shows him still, peeking over the key (the peek's last frame), until the key is
  tapped or the hint ends; the lift gives back false.
- **A part he moves** (the button of a hint) moves through its own animation matrix (`PartNudge.kt`), never its
  translation; it keeps working, goes back at once on any touch (the touch still reaches the app), and he never taps it.
- **What he holds or throws** (pad, pencil, confetti, the burst, the stars) is drawn by the layer at his attach points,
  in the theme colors `gallito_confetti_*`, `gallito_pad_*`, `gallito_pencil*` and `gallito_burst_*` (the confetti and
  the burst take each theme's accent, goal and success). Confetti lands on his
  card's edge, never over its words; a piece turns over about once a second at most.
- **Wings** stay hidden while he moves on his own (the spin, the dizzy wobble, the peek and the hop up) and show when a
  wing does something (the five, the toss, the pad, the wave, the flight with the button).
- **Remove animations**: no reaction moves; for the confetti and the welcome he only beams on his perch (as a big moment
  does), the notes and the button do nothing, and a tap passes through.
- **Clips**: `gallito_react_*` from `gallito3d/clips/react.py`; the frame numbers the moves need are copied from there.
  The same file makes the hint's pieces:
  `gallito_hint_peek` (0.73 s over the key's top edge, a look down at the key and up at the learner),
  `gallito_hint_wait` (a calm 2 s loop), `gallito_hint_duck` (0.25 s), then `gallito_react_hop_up` onto his perch.

### On the Look page: he carries the theme

On Settings' Look page Gallito shows what the theme changes. He hops to the middle of his card's top edge, opens his wings like a waiter's
palms, and two parts of the app rest on them, a pair at a time: the main key and a chip, the second key and an option
row, the finish key and the quiet button, a new pair every 4.5 s (a 0.4 s dip of his wings, the next pair arriving as
they rise).

- **The parts are the app's own views** (`Button.Main`, `Chip`, `Button.Outline`, `Option`, `Button.Finish`,
  `Button.Quiet`), made in the window's theme and drawn by the layer on his wings (`view/core/ShowcaseMove.kt`), so
  they change with the theme. Their words are the app's own (Next, Travel, Skip, Work, Done, Not quite). They are
  decoration: no screen reader meets them, and a tap on them is no button.
- **Where a part rests**: on the top side of the wing near its tip (the tray point of `gallito3d/clips/look.py`), moved
  out until it clears his body, so it never covers his face; it tilts only as his wing does (level while he carries).
- **A tap on him**: a small happy hop (`gallito_look_happy`); the parts ride along.
- **Remove animations**: he stands still at the middle carrying the first pair.
- **A new theme** makes the window again on the page: he is there at once, carrying, with no hop.
- **A short phone**: Look's sky shrinks like every screen's, and he with it; the parts follow
  his size but never go under 90 % of their own, so their words stay readable.
- **Clips**: `gallito_look_show`, `_hold`, `_swap`, `_happy`, `_hide` from `gallito3d/clips/look.py`; the tray numbers
  and the swap's frame are copied into `ShowcaseMove.kt`.

### The playful extras and the time of day

Four small extras, each short, never during the learner's task, none
with "Remove animations" (the nightcap excepted: it is a look, not a move):

- **Peck the glass** (`view/core/KnockMove.kt`, an idle move): on his perch he knocks twice on the screen with his beak,
  a small ring and a breath of fog at his beak each time (`gallito_knock_*`), then tilts his head with interest. He
  keeps his size. 1.4 s.
- **Tug a card** (`view/core/TugMove.kt`, an idle move): he hops to where his card's top corner is in reach (his dive
  must keep him on the screen), dives to it, takes the edge in his beak, pulls it up with two little tugs and lets go;
  he rocks back, surprised, and hops home. Only the corner moves, at most 12 dp, through the card's animation matrix
  (`PartNudge`, the moving-parts contract above), so the card stays readable and tappable; it springs back in 0.35 s
  with one wobble, and a touch puts it back at once. 1.5 s plus a hop each way.
- **Morning crow** (`view/core/CrowMove.kt`, started by `StageGallito`, not the director): on the day's first open
  between 5:00 and 10:59 (the morning tint's hours), at his first calm rest pose within a few seconds, he crows without
  a sound, his wings hidden, while a clay sun rises in a small bubble (`SunBubbleDrawing`, the stage's morning sun
  color) in place of Today's question. Once a day; none when the app opens straight into a task.
- **Nightcap** (`StageGallito.lateNight`): from 22:00 to 4:59 (the late part of the evening tint) he wears a soft deep
  blue cap with stars and a pompom: a slumped cone that leans over and curls its point down. It is part of his 3D
  model, on his head, so every clip carries it (hidden) and the app switches it on through its parts' shape groups,
  and his comb off (tucked inside the cap); its tip swings after his moves and hangs when he leans, and the cap stays
  in one piece when he turns. Late at night the yawn among his small idles comes more often. Both hours are read when the app comes back, as the scene reads its tint, and
  only from the phone's clock (core `DayClock.kt`).

### Adding to Gallito

- **A new animation file**: put the designers' `.json` in `gallito3d/designers/`, add its line to `gallito3d/clips/`,
  run `python3 gallito3d/build.py`, and name the file it writes in a `GallitoMood` entry. Every file in `res/raw` must
  be used by a mood (or, for `gallito_guide_rig`, by the guide); the rig engine stops with a message that names
  anything in a file it cannot read.
- **A new mood**: one entry in `GallitoMood` (its loop part, and its start and end parts when it has them; a one-shot
  names the mood it settles into). Every part starts and ends on the rest pose of its kind, so moods chain without a
  seam (`gallito3d/tools/check_seams.py` checks it).
- **A new movement** is a designers' file, a 3D addition in the pipeline or a pose, never a new library.
- **Using a mood on a screen**: call `gallito.show(GallitoMood.X)` in the screen class. Check the rules above first,
  especially for `SAD` and `CRY`.

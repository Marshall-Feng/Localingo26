# Localingo

Localingo is an Android app for adult language learners. This repository is a **demo of the three tasks of our
course design**: a daily check-in to get ready for a conversation, phrases for a place the learner goes to, and saving
a moment the learner could not say. Gallito, a small animated rooster, is the app's guide on every page.

- **The AI is scripted.** There is no language model: `fakeai/FakeAi.kt` waits 1.5 to 3 seconds (Gallito thinks), then
  gives back the story's next answer, whatever the learner said or typed.
- **The recording is pretend.** A tap on the record key starts it (the key turns terracotta and glides aside, rings
  swell around it, Gallito comes to the front and listens); a second tap stops it, and the "heard" words are the
  story's sentence. The phone's microphone is never used.
- **Nothing is saved.** Everything lives in memory while the app runs; closing the app starts the demo again on Today.
- **No permissions.** The app asks for none and uses no network.
- **Three UI languages**: English, Spanish and Chinese. The app follows the phone's language.
- **Five themes**: Clay (the default), Night, Galaxy, Comic and Notebook, plus "Match the phone" (Settings > Look).
- Every page is drawn with Jetpack Compose (its foundation library only, version 1.12.1; no Material library).

**Team:** Marshall Feng, Xinwei Yu, Yugandhara Rajesh Shinde and Sotheara Veng

**Figma prototype:** https://www.figma.com/design/locallingo

Video link: https://youtu.be/4yzE0esIg4I

Early Documents : https://drive.google.com/drive/folders/1PXm58K89-oxmvIHSS1i2IMcQbOxrkX5G?usp=sharing 
## Run it

You need Android Studio (a version that supports Android Gradle Plugin 9.4.0 and Kotlin 2.4.20) with SDK Platform 37,
and an emulator or a phone with Android 12 (API 31) or later.

- **Android Studio**: open this folder, wait for the Gradle sync to finish, then press Run (the `app` configuration).
- **Command line**: `./gradlew assembleDebug` builds `app/build/outputs/apk/debug/app-debug.apk`
  (`./gradlew installDebug` also puts it on a running emulator or a connected phone).

Only the first build on a new computer needs the internet (Gradle downloads itself, the plugins and the libraries).
After that, the project builds offline.

If the build fails at once, or Android Studio still lists the modules `AI_architecture` or `core` (left from an
older copy of this project), Android Studio is using an old picture of the project:

1. **File > Sync Project with Gradle Files**, then build again.
2. If that does not help: **File > Invalidate Caches...**, tick every box, **Invalidate and Restart**; after the
   restart, sync again (step 1).
3. On the command line, `./gradlew clean assembleDebug` builds everything from scratch.

To start a recording take from a fresh demo, swipe the app away in the phone's recent apps and open it again.

## The three tasks, tap by tap

Today shows the weekday and the date (with the Settings key at the top right), a card with this week and the real-use
goal, Gallito, the place chip ("Add a place" at first) and the main key **Start check-in**. Back (the header's back
key or the phone's back gesture) always goes one step back, and from the first step of a page to Today. While the
keyboard is open, the phone's Back first closes the keyboard; the next Back goes one step back.

### Task 1: a daily check-in (Sunday's video call)

1. On Today, tap **Start check-in**. The check-in opens on Tell ("What's coming up?") with **Next Up** chosen; Gallito
   asks "Anything you want to say on your next conversation? Or something that did not go well today?". **More** shows
   an example sentence.
2. **Tap** the record key (right under **More**, with faint rings around it when the card has room for them), then
   tap it again. The words heard are the story's sentence, in the phone's language ("On Sunday's call I want to thank
   my partner's parents for the invitation, politely."). Or tap **Type instead**, type anything and tap **Send**.
   While you type, Back first closes the keyboard, then brings the record key back; with the keyboard closed, the
   record key also shows under the box and **Send**. **Type instead** again keeps what you typed, the cursor at its
   end.
3. The words stay in the box for a moment, then Gallito thinks ("Gallito is working out what happened...").
4. Focus, "Did I get it right?": a card with "You want to say" and "Where". Tap **Yes, make my phrases**.
   - Optional: tap **Not quite**, tap "I meant something else" (its words go into the box; a second tap takes them
     out) or type a note, tap **Try again with this**. Gallito thinks again and comes back with "Thanks. Is this
     closer?". Then tap **Yes, make my phrases**.
5. Gallito writes the practice talk and its phrases; the two rows check off by themselves.
6. Two phrase cards "For Sunday's call" (1 of 2, 2 of 2): tap **Keep it** (or **Skip**) on each. After **Keep it**
   Gallito jumps for joy for a moment, then the next card comes.
7. The practice, "Try saying": the partner's mother asks her line in Spanish. Tap the record key and tap it again;
   your answer appears and Gallito says "Well done.". Tap **Go on**.
8. Done, "Nice work!": the kept phrases. Tap **Back to Today**. Today's week now shows a check mark on today.

Early ends: **Skip practice** (at the top right of the practice) goes straight to Done; Back on Tell goes to Today.

### Task 2: phrases at the gym

Task 2 starts from the notification **1 new card**, which takes the place of Gallito's bubble at the top of Today's
card a moment after Today appears ("Phrases for the places you go"), or from **Add a place** on Today. The notification waits when the app
starts, and again after leaving Settings or ending Task 2 early (Back, **Not now**, **Not today**); it does not come
back after a check-in (Task 1 or Task 3), so today's new check mark stays in view.

1. Tap the notification (or **Add a place**). Settings opens on the Place profile; after a moment Gallito hops onto
   the switch.
2. Tap **Save places**. The question "Place cards?" opens over the page. Tap **Turn on**: the question closes, the
   switch slides on, then the next step comes.
3. Where you are: "At the gym" (the arrival is simulated; there is no GPS). Tap **Save this place**.
4. Back on Today, the chip **At the gym** is there, and the notification comes again with "At the gym? What fits
   today?". Tap it (or the chip).
5. "What fits today?": tap **Chat with friends** or **Ask about machines**.
6. Gallito writes three phrases for the gym, on a working page like Task 1's ("Using what you told me and the goals
   you set"): a card of what he does, with your choice done ("Understood: Chat with friends") and "Making your
   phrases" turning until the set comes.
7. "Here are 3 phrases for the gym. Practice these?": tap **Practice these**. (**Different ones** gives another set
   that fits the same choice, up to two more times.)
8. One phrase per page (1 of 3, 2 of 3, 3 of 3): tap **Keep it** or **Skip**; the last key is **Keep it and finish**.
   After **Keep it** Gallito jumps for joy for a moment, then the next page comes.
9. Done, "Kept 2 phrases" (or "No phrases were kept."): tap **Done** to go back to Today.

Early ends: the notification's close key (Dismiss) puts it away; **Not now** on "Place cards?" leaves the switch off
and goes back to Today; **Not today** on "What fits today?" goes back to Today. After both, the notification comes
again.

### Task 3: save a missed moment (the hotel front desk)

1. On Today, tap **Start check-in**, then the chip **Got Stuck**. Gallito's question changes to "What did you
   want to say? But could not say correctly.".
2. Tap the record key, then tap it again. The page fades to **Check Notes**: how long you spoke (for example "00:03")
   and the words heard, with one word misheard: "...if you confirm **to fight**." (each language of the app has its
   own misheard word). Typed words also work: they become the note.
3. Fix the words: tap the record key again, twice (the words become "...if you confirm tonight."), or tap the
   pencil (**Edit**), correct them with the keyboard and press the keyboard's Done key (or a hardware keyboard's
   Enter; Back first closes the keyboard, then ends the edit). While you edit, the pencil stays at the box's top right
   (a tap on it brings the keyboard back), and the record key, **Save and practice** and **Discard** stay under the
   note when the keyboard leaves room for them.
4. Tap **Save and practice**. Gallito thinks, on a working page like Task 1's ("Gallito is working...": what you
   said, done; understanding it; making your phrases).
5. Try to say: "Si, si confirma esta noche." with how to say it and its meaning, and the record key at the bottom of
   the card. Tap the record key and tap it again: Gallito jumps for joy.
6. Done, "You practiced it. Next time, you can say it.", with the line you practiced under "Now you can say it": tap
   **Done**. The check-in counts on Today.
7. Past notes: the note "Driver booking". Tap **I said it for real**: the note shows **Completed**, and Today's
   real-use goal goes up by one (with a dot under today).
8. Tap **Back to Today**.

Early ends: **Discard** under "Save and practice" asks "Discard this note?" over the page; the red **Discard** goes back to Tell
(with "Couldn't say it" still chosen) and **Keep** closes the question. Back on Check Notes also goes back to Tell.

## Where things are

The app's code is in `app/src/main/java/com/localingo/`:

| Folder | What it holds |
|---|---|
| (top) | `MainActivity.kt`, the app's one window: which page is shown and what the whole demo shares; `Page.kt`, the list of pages; `PageBack.kt`, Back inside a page; `ComposeHost.kt`, which puts Compose into the window |
| `today/` | Today: the page, the week strip and the real-use goal bar |
| `checkin/` | Tell, the check-in's first step, which Task 1 and Task 3 share |
| `task1/` | Task 1's page and its steps (Focus, Not quite, phrase cards, practice, Done) |
| `task2/` | Task 2's page, its steps and the notification "1 new card" |
| `task3/` | Task 3's page, its steps (Check Notes, Try to say, Done, Past notes) and what the page remembers |
| `settings/` | Settings: its two tiles, the look (the themes) and the place profile, where Task 2 starts |
| `stories/` | The scripts: every answer Gallito gives in the three tasks; `StoryWords.kt` reads the lines a page shows from `res/values*/strings_stories.xml` in the phone's language |
| `fakeai/` | The scripted fake AI that gives the story's answers after a short wait |
| `ui/` | Shared parts: the living stage (sky, shelf, stage card), card, keys, chips, record key, typing box, header, step bar, questions and sheets, Gallito's mood timing |
| `ui/theme/` | Theme plumbing (treated as a black box): the five themes, the text styles and the themed drawables |
| `animation/` | Motion: the numbers (`Motion.kt`), the screen change (a card rises or lowers), the step change and the key press |
| `checkinWorker/` | Handles calendar notification |

The resources are in `app/src/main/res/`:

| Folder | What it holds |
|---|---|
| `values/` | The English words (`strings_<feature>.xml`), the sizes (`dimens*.xml`), the text styles (`type.xml`) and the five themes (`theme_*.xml`, `themes.xml`, `attrs_*.xml`) |
| `values-es/`, `values-zh/` | The Spanish and Chinese words, with the same file names and keys (`values-zh/dimens.xml` gives Chinese taller lines) |
| `color/` | Each theme color by name; it follows the chosen theme |
| `drawable/` | The faces of keys, cards and chips, the icons and the launcher icon |
| `font/` | The themes' fonts (their licenses are in `app/src/main/assets/licenses/fonts/`) |

Gallito is a module of his own, `gallito/`, treated as a black box (his rig engine and his clips in
`gallito/src/main/res/raw/`).

## How to change things

- **A story line** (what Gallito answers, or the sentence the record key "hears"): the words a page shows are in
  `res/values/strings_stories.xml`, with the same key in `values-es/` and `values-zh/`; the Spanish being learned and
  the fields no page shows are in `stories/Task1Story.kt`, `Task2Story.kt` or `Task3Story.kt`.
  `stories/StoryParts.kt` gives the shapes of the answers.
- **A word on screen**: `res/values/strings_<feature>.xml`, and the same key in `values-es/` and `values-zh/`. The
  Kotlin code never holds the learner's words.
- **The highlight of a Spanish line** (its verbs in the accent color and underlined, its question words in green,
  and the legend under a phrase): `ui/SpanishText.kt`. The words of each kind are listed there; a new verb in a
  story goes into its list.
- **A key's look**: `ui/ClayKey.kt` (its kinds: MAIN, SECOND, SOFT, FINISH, DANGER, QUIET, DISCARD), `ui/Chip.kt`, `ui/RoundKey.kt`;
  the faces come from the theme (`res/drawable/`, `ui/theme/`).
- **How long and how far things move**: `animation/Motion.kt`. How long Gallito thinks: `fakeai/FakeAi.kt`. How long
  he talks or is glad: `ui/TalkThen.kt`.

## Gallito

Gallito is used through a few calls of `gallito/src/main/java/com/localingo/gallito/Gallito.kt` and nothing else:

- `rememberGallitoStage()` and `GallitoPage(stage, mood) { ... }`: the window with Gallito living on it. There is one
  Gallito for the whole window (MainActivity); each page gets his stage and his mood holder, stands him on its card
  with `ui/StageCard.kt` and writes his mood (a page that is leaving gets a stage and a holder nobody reads).
- `Modifier.gallitoPerch(stage, along, height)`: the card or gap he stands on. A new perch box makes him hop there.
  `ui/StageCard.kt` marks the card's top edge again at every new step of a page (its `step`), so he hops in place,
  or along the edge, at each step change, quickly, as in the old app (landed in about 0.58 seconds; the new step's
  mood shows about 0.63 seconds after the change). When he already thinks there and the new step asks him to think
  again (the next row of a working page), he stays and goes on thinking. Onto a new card he hops in
  `GALLITO_HOP_MS`, takes his new size early when he shrinks, and, hopping from above it, never goes below the card's
  top edge, so a card rising under him (Today's notice card "1 new card") lifts him and he never covers its words
  (from beside a key in the card he rises from where he stands). His hop passes over the card's edge, not across its
  title: going down he moves along first, then drops; going up he rises first, then moves along. At every frame of a hop
  (its crouch and spring too) and of his hop up behind a card, his comb stays inside the window
  (`gallito/player/RoomCeiling.kt`).
- `Modifier.gallitoHintKey(stage, along)`: the key he shows in his HINT mood. He peeks from behind a wide key, small,
  near its right end (its words stay readable); at a round or small key (the record key, the pencil, the switch) he
  stands beside it, on its right when the card has room there, else on top of it (smaller, toward the right end of a
  long key such as the switch, clear of the page's title also in Spanish; smaller on the pencil, clear of the step bar
  above the note). He never crosses the page's words on the way (`gallito/player/SideFlight.kt`): he flies up out of the
  top of the window and comes in from its right edge at the key's height; back, he flies out past the right edge (the
  takeoff never lifts his comb over where it was, and in a hurry, about 0.13 seconds, when the key has left the page: a
  new step's words may come where he stood) and comes down from above onto his perch. When the page goes back to Today
  while he peeks from behind a key, he drops out of sight behind it at once and comes up behind Today's card only once
  the leaving card has gone down past it. When the learner taps the key he shows and the page asks for his joy ("Keep
  it"), he goes home the quick way (behind the key, then up behind the card; landed in about 0.55 seconds) and his joy
  goes on there from its jump, so all of it shows within `JOY_MS` before the next card comes. When the next page asks
  him to think (a working page), he lands the same quick way and begins thinking at once. When a new page's card rises
  from below over the key he shows (Today's **Start check-in** tapped while he peeks over it), he steps up onto the key
  and hops onto the rising card's edge, small at first, riding it up.
- `GallitoHolds(stage, left, right)`: two parts of the page he holds on his open wings while he is calm. Settings >
  Look gives him a sample of the main key ("Next") and of a chip ("Travel"), drawn in the chosen look; they take no
  room, no touch and no keyboard focus, and are never read out.
- `Gallito(mood, modifier)`: Gallito in a box of his own.
- `GallitoMood`: IDLE, THINKING, LISTENING, TALKING, JOY, HINT (a page only says his mood). THINKING starts a little
  into its start part (`gallito/player/MoodClips.kt`), so his thought bubble shows about 0.2 seconds after he begins.
- LISTENING on a page is his close-up (the old app's): he takes off and leaves through the top of the window (from
  beside the record key, where his hint stood, out past its right edge, so he crosses none of the card's words), then
  rises huge at its bottom left and listens, tilted a little, while the page dims 7 percent behind him. When the mood
  leaves LISTENING he springs back onto his perch (rising and shrinking fast at first, so he crosses the page's words
  small), and the new mood begins there. His close-up fills a box of 243 x 233 dp from the window's bottom left
  (narrower higher up), so a page keeps the record key and the heard words (`ui/HeardWordsOverlay.kt`) clear of it. In
  his own box (`Gallito(mood, modifier)`) he listens on his floor.
- `readGallitoAhead(context)` and `gallitoReady()`: his calm clip is read as the app starts, so he is on the first
  frame.
- `GALLITO_HOP_MS`: how long his hop onto a new card takes until he has landed; a mood asked for while he hops shows
  from then on (the quicker hop of a new step shows it sooner, see above).

He is decoration: hidden from screen readers, never takes a touch, never flashes, and stands still when the phone's
animations are removed.

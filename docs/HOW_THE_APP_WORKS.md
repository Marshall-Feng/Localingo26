# How the app works

This document is for a new teammate. It explains what each screen is for, how the AI steps turn a check-in into
practice, what the app saves, and what may leave the phone. It names the files to open for each part, so you can go
from a sentence here to the code.

Read [GLOSSARY.md](GLOSSARY.md) first: it explains the app's own words (check-in, run, step, writer, profile, Gallito's
moods), and this document uses those words. The fields of the learner's profile are in
[profile_fields.md](profile_fields.md). Colors, text styles and Gallito's rules are in [DESIGN.md](DESIGN.md).

A word in `code style` is a name in the code or a file name. Paths start at the project folder unless a table says
otherwise.

## The big picture

The app has three parts, called modules:

- **`AI_architecture/`** is the AI module (`com.localingo.ai`): plain Kotlin, with no Android code, and its own tests.
- **`core/`** is plain Kotlin, with no Android code: the saved data and Gallito's rig engine (`com.localingo.model`),
  and the presenters and screen states (`com.localingo.controller`). It uses the AI module.
- **`app/`** is the Android app: the screens, the shared UI pieces, Gallito's player and the phone services
  (`com.localingo.view`), and the layouts, words, prompts and animation files (`app/src/main/res/`,
  `app/src/main/assets/ai/`).

Only `app/` uses Android. When plain-Kotlin code needs a phone service (speech, notifications, downloads, the key
store), `core` declares a small interface, called a **port**, and `app` fills it in (for example the port `Speaker`
in `core/.../controller/core/Speaker.kt` and the class `AndroidSpeaker` in `app/.../view/platform/`).

### The life of a screen

Every screen has the same four parts: a **state** (what is shown, plain data), a **presenter** (what a tap does), a
**screen** (draws the state) and a **layout** (the XML file of its views). A presenter never holds display text and a
screen never decides.

```
  route ---> newPresenterFor (ScreenPresenters.kt) ---> Presenter ---> State ---> Screen.render(state) ---> layout
                                                           ^                             |
                                                           +-------- Actions <-----------+
                                                                (the learner taps)
```

1. Something asks the **navigator** to go to a **route** (`core/.../controller/core/Route.kt`), for example
   `Route.Practice(checkInId)`, whose text key is `practice:<check-in id>`.
2. The **app services** (`AppServices`) hold one presenter for each route: the table in `ScreenPresenters.kt` makes
   it the first time, and the same presenter is kept after that.
3. The **screen factory** (`app/.../view/core/ScreenFactory.kt`) builds the screen of the route and pairs it with
   its presenter. The **screen host** (`ScreenHost.kt`) shows it on the **living stage**: every screen is a card
   (`CardZoom.kt`, which draws the screen as large as fits, up to 145 %, and folds its long lists to what fits, then
   "See all", `FoldingList.kt`) floating over one scene, the Clay shelf (`StageScene.kt` moves the style work's
   `StageSceneDrawable`), and Gallito stands on the card's top edge (`StageFrame.kt`; the measures are in
   `StageGeometry.kt` and `dimens.xml`). A tab change slides the cards and the scene with them, a pushed screen rises
   as a new card, and Back lowers it; the shelf's top edge follows the shown card's.
4. Every time the presenter sets a new state, the screen draws it again (`render`). A tap calls one of the screen's
   **actions** (an interface such as `PracticeActions`), which the presenter implements.
5. When a screen is hidden, its presenter keeps its state, so turning the phone or opening another screen loses nothing and
   stops no running step.

### Threads

- The **main thread** owns every presenter and the saved data in memory. It never waits.
- The **model thread** (the AI module's one `Worker`) runs every model call, one at a time.
- The **io thread** writes the saved files.

`Runner.kt` (`onModel`, `onIo`, `onMain`) is where a presenter sends slow work; the result comes back on the main
thread.

## The screens

One row per route. The presenter column is relative to `core/src/main/java/com/localingo/controller/`, the screen
column to `app/src/main/java/com/localingo/view/`. On every screen but My data, Gallito stands on the top edge of the
screen's card (big and on the left on Today, near the right end elsewhere): a layout marks its Gallito with the tag
`perch`, and `StageFrame` lifts him onto the stage. Each screen's layouts are in `app/src/main/res/layout/` and its
words in `app/src/main/res/values/strings_<feature>.xml` (Spanish in `values-es/`, Chinese in `values-zh/`).

| Screen | Route (text key) | What the learner does there | Presenter and state | Screen |
|---|---|---|---|---|
| Review | `review` | Opened over Today from the Review key (Back returns to Today). Starts a round from the card with the number due; reads the kept phrases as short rows (with a speaker button), grouped by where they came from; a tap opens a phrase's sheet with its tags and tip, "I used it" (a real use goes into the profile) and Delete (after a question). Gallito may guide to Start when phrases are due. | `review/ReviewPresenter.kt`, `ReviewState.kt` | `review/ReviewScreen.kt` |
| Review round | `reviewround` | Goes over the due phrases one card at a time (Gallito asks "How do you say this?" in his bubble), grades each one ("Again" or "Got it"); may type it first and tap "Hear it". | `review/ReviewRoundPresenter.kt`, `ReviewRoundState.kt` | `review/ReviewRoundScreen.kt`, `ReviewRoundSummary.kt` |
| Check-in | `checkin:type`, `checkin:voice`, `checkin:suggestions` (a plain `checkin`, or an old `checkin:diary`, reads as `type`) | Says what they tried to say and couldn't (chips start the sentence: "I want to say...", "I couldn't say...", "At the gym I wanted to ask..."), answers a follow-up question or skips it, confirms the situation ("Did I get it right?"), confirms the practice conversation, sees the translation, and ends on the done page ("Now you can say it", and "Gallito will remember" as a green note). Four named steps in the header: Tell, Focus, Your talk, Practice; "Start over" at the top right where the learner decides. | `checkin/CheckInPresenter.kt`, `CheckInState.kt`, `CheckInActions.kt`, `CheckInChat.kt`, `CheckInFacts.kt` | `checkin/CheckInScreen.kt` and its pages `AskPage`, `FollowUpPage`, `FocusPage`, `ConversationPage`, `TranslationPage`, `ThinkingPage`, `MessagePage`, `DonePage` (with `StepHeader`, `ReasonPanel`, `TurnedDown`, `ProgressRows`, `ProblemParts`, `RetryCountdown`, `AskVoice`, `GallitoText`) |
| New phrases | `phrases:<check-in id>` | Goes through the phrases a check-in made, one by one or as a list: chooses a version, edits, adds, skips or reports each; ends on a summary. | `phrases/NewPhrasesPresenter.kt`, `NewPhrasesState.kt` | `phrases/NewPhrasesScreen.kt` |
| Practice | `practice:<check-in id>` | Talks through the approved conversation as a chat with Gallito, who plays the other person; answers in a message-style box (or rehearses with the microphone); gets a soft tip under each answer (never "wrong"); at the end may tap "I used it", practice again or rate the conversation. The talk stays as it was when the learner goes elsewhere and comes back in the same run of the app; only "Practice again", the terminate key, "Back to Today" and a restart start it afresh. | `practice/PracticePresenter.kt`, `PracticeState.kt`, `PracticePartner.kt` (`ScriptedPartner`) | `practice/PracticeScreen.kt`, `PracticeVoice.kt`, `PracticeDonePage.kt`, `ConversationDialog.kt` |
| Phrases at a place | `place:<type>` (for example `place:gym`) | Says what fits today at the place, gets a set of three phrases, says "Practice these" or "Different ones" on the overview, then keeps or skips each phrase (kept ones go to Review). | `place/PlacePracticePresenter.kt`, `PlacePracticeRun.kt`, `PlacePracticeState.kt`, `PlacePracticeStateBuilder.kt` | `place/PlacePracticeScreen.kt`, `PlaceOverviewPage.kt`, `PlacePhrasePage.kt`, `PlaceProblemCard.kt` |
| Place profile | `placeprofile` | Turns the place profile on or off, adds or removes kinds of place, pauses places (home is paused by default). | `place/PlaceProfilePresenter.kt`, `PlaceProfileState.kt` | `place/PlaceProfileScreen.kt` |
| Settings | `settings` | Opened from the settings key on Today, or from the quick sheet's All settings over a task (the list then starts with "Back returns to your ..."). Picks a group from tiles, two to a row (each says what is set): Languages (tiles again: App language, I speak, I am learning with the one "Practicing now", Add a language), Goals and roles, How Gallito thinks (tiles again: the writer, a model for each step, the providers' keys, the model files, "Use the internet", the setup), Reminder and sound (the reminder, quiet mode, vibration, Hear it slower), Look (the five themes as one-line tiles, Match the phone, Highlight key words; Gallito carries the theme's keys on his wings); a group opens on its own page. Place profile, My data and (debug builds) Developer options open their screens. | `settings/SettingsPresenter.kt`, `SettingsState.kt`, `SettingsStateBuilder.kt` (with `ModelChoiceState.kt`, `ModelFileStates.kt`, `ModelFileDownloads.kt`, `Reminders.kt`, `UiLanguages.kt`); the languages: `languages/LanguagesPresenter.kt` | `settings/SettingsScreen.kt` and its sections (`LanguagePages`, `AppLanguageSection`, `LanguageSection`, `ModelPages`, `ModelChoiceSection`, `ModelSection`, `ModelFileList`, `ModelFileBlock`, `PreferenceSection`, `ProfileLists`, `LookSection`, `SettingsSection`) |
| Quick sheet | none (a sheet over any screen but Today and Settings' pages) | Opens from the settings key at the top of the screen; changes the look (five swatches), opens the phone's own settings for text size, animations and the voice of Hear it, turns "Hear it slower" on or off, or opens All settings over the task. The screen under it stays as it was, also when a new look makes the window again. | `quick/QuickSheetPresenter.kt`, `QuickSheetState.kt` | `quick/QuickSheetView.kt` (layout `ui_quick_sheet.xml`; the key is in `main_activity.xml`, placed by `core/ScreenHost.kt`) |
| My data | `mydata` | Sees everything the app saved, as rows of one card with "See why" and delete for each; a switch for each data source; "Export my data"; "Delete everything" (a red text button, two questions). | `mydata/MyDataPresenter.kt`, `MyDataState.kt`, `MyDataStateBuilder.kt`, `CheckInRemoval.kt` | `mydata/MyDataScreen.kt`, `MyDataList.kt`, `MyDataQuestion.kt`, `MyDataTexts.kt` |
| First launch | `onboarding` | One question a page: a welcome (with a chip that changes the app language), the language they speak, the one they learn (three chips: English, Spanish, Chinese), goals, and an optional role. Nothing is sent anywhere. | `onboarding/OnboardingPresenter.kt`, `OnboardingState.kt` | `onboarding/OnboardingScreen.kt`, `WelcomePage.kt`, `LanguagesPage.kt`, `GoalsPage.kt` |
| Add a language | `addlanguage` | The same pages, from the language (no dialect in this version); the new language becomes the active one. | `onboarding/OnboardingPresenter.kt` (made with `addingLanguage = true`) | `onboarding/OnboardingScreen.kt` |
| Set up Gallito ("How should Gallito think?") | `setup` | Ticks which model to download (the small model, Gemma, or both), answers "Use the internet?", connects a free online writer's key when there is no Gemma and the internet is on, waits for the downloads. Can be skipped on any page. | `setup/SetupPresenter.kt`, `SetupState.kt`, `SetupFacts.kt` | `setup/SetupScreen.kt`, `ModelsPage.kt`, `InternetPage.kt`, `KeyPage.kt`, `DownloadsPage.kt`, `DonePage.kt` |
| Developer options (debug builds only) | `developer` | From a list of four groups (each on its own page), a developer loads a sample learner, makes the Demo fail or slow, sets what the microphone "hears", reads the model attempts and repairs, reads a step's prompt and picks a variant, tries "Arrive at" a place. | `dev/DevPresenter.kt`, `DevState.kt`, `DevSamples.kt`, `DevLink.kt` | `dev/DeveloperScreen.kt` and its sections |
| Start problem | none (the window shows it) | A saved file cannot be read at start: "Close" (the main button), or "Start fresh" (the file is moved aside as `<name>.broken`, never deleted). | `core/BrokenFiles.kt` (`moveAside`) | `core/MainActivity.kt` (layout `start_problem.xml`) |

How the screens connect:

- **Today** is the app's home and its only root (`TABS` in `Route.kt`); there is no tab bar. Every other
  screen is pushed on top of Today and has the round back button of the header (`AppHeader`); Review opens from the
  Review key at the top left of Today's sky, Settings from the key at the top right. Talk and the Diary's own screens
  went. The order of the screens is drawn in [SCREEN_FLOW.md](SCREEN_FLOW.md).
- **Back and the terminate key**: the card's back key goes one stage back (the screen host keeps the page a covered
  screen had open, ScreenHost.keptVisual); the terminate key at the top left of a task's screens ends the whole task
  (TerminatePresenter: it asks the task presenters, UnsavedProgress, and asks the learner first when something would be
  lost; then it shows the task's tab and drops its screens' presenters, so only the saved data stays).
- A **check-in** starts from Today's main button (typing, the microphone or the suggestions); its done page leads to
  its new phrases.
- The app's own **notifications** ("Practice ready" and the daily reminder) open a screen through the window's
  notification entry (`NOTIFICATION_ENTRY`). A debug build also accepts the **debug link**: a command that names a
  route or a Developer option.

## The AI workflows

### The parts

The AI module (`AI_architecture/src/main/java/com/localingo/ai/`, its own Gradle module) turns what the learner types
into practice, step by step, with the learner confirming what matters. It is plain Kotlin, with no Android class and no
library. Its chart (`AI_architecture/docs/workflow_chart.svg`) draws this whole section on one page, and its tests run
it without the app (`AI_architecture/README.md`). It has three parts:

- `framework/`: the workflows and steps as tables, the run, the prompts and replies, the profile and its summary,
  merging a session into the profile and removing one, the model registry and the catalog of downloads, JSON.
- `bert/`: the **small model**, an encoder engine written in plain Kotlin, its tokenizers and its file reader
  (`.lpack`), and the understanding step it can run.
- `llm/`: the **writers**: the online providers (`OnlineWriter`, `Providers.kt`), the model on the phone behind a port
  (`PhoneWriterFactory`), and the Demo (`DemoWriter`, scripted replies, debug builds only).

The app holds one object of the module, the **facade** `AiReadWrite` (made in `app/.../view/core/App.kt`, held by
`AppServices.ai`). The app gives the module three things through ports: the key store (`Keys`, filled by
`AndroidKeys`), the model on the phone (`PhoneWriterFactory`, filled by `GemmaWriterFactory`, which runs Gemma with
LiteRT-LM) and the folders of its files (`AiFiles`, filled by `AiFolders.kt`: the prompts and the small model's data
copied out of the APK, and the folder of downloaded models).

The **prompts** are the team's text, in `app/src/main/assets/ai/prompts/`: one file per step (`llm1_...` to
`llm5_...`) and shared files. The safety rules are only in `_shared_rules.md`, which comes before every step's prompt.
A prompt, and the small model's `labels.json` and `templates.json`, change only with approval.

### The check-in (`CHECK_IN`)

The learner answers "what did you try to say and couldn't?" in their own words. The run then goes through four steps
(the tables `STEP_TABLE` in `framework/StepTable.kt` and `CHECK_IN` in `framework/WorkflowTable.kt`):

| Step | Prompt file | What it makes | Who confirms |
|---|---|---|---|
| `understand` | `llm1_infer_context_and_issue.md` | The **situation**: what happened, what the learner wanted to say, and why they could not. It may ask a follow-up question first. | The learner, always |
| `conversation` | `llm2_generate_conversation.md` | A short practice conversation, written entirely in the learner's **preferred language**. | The learner, always |
| `translate` | `llm3_translate_conversation.md` | The approved conversation in the **target language**: one line for each turn; the learner's main message in a `simple` and a `fuller` version (each with a tone and a region); 2 to 4 key phrases, each with its function, tone and region. | Nobody (it goes on by itself) |
| `profile_update` | `llm4_merge_background.md` | What the session adds to the learner's profile, proposed as additions that the code checks and applies. | Nobody (it goes on by itself) |

The rules of the check-in:

- **The learner confirms the situation and the conversation**, in every workflow; the workflow table refuses a
  workflow that says otherwise. The learner can say "Not quite" (with a quick reason, a free text or none), and the
  step runs again and is told what was turned down, so it writes something different
  (`prompts/_rejected_attempts.md`).
- **The translation and the profile update go on by themselves**, unless a result has a safety note, or the learner
  has **stepped in** during the run (turned something down, asked for it again or gone back). Then they wait for the
  learner too. Their ground truth is the approved situation and conversation; they take no feedback.
- **Follow-up questions.** When the understanding step cannot tell where the learner was and with whom, or what they
  wanted to say, it may ask one short question, in the learner's own language, at most 2 in a check-in. The reply
  always holds the model's best guess, so **a skip costs no model call** and ends the questions. No question comes
  after a skip, after a rejection or with a safety note. The answers live only in the run; they are never added to the
  profile. The small model never asks a question.
- **A bad reply is asked for again**, up to three tries. A reply that is only slightly wrong is put right by the code
  (a **repair**: a missing optional field gets a default, an unknown tone is cleared, a key phrase that is not in a
  line is dropped, a fifth key phrase is dropped, a pronunciation that came in several styles keeps the learner's
  style). The code never invents text, and only developer views show repairs.
- **A short rate limit is waited out, once.** When a free provider says "too many requests" and asks for 60 seconds or
  less (30 when it says nothing), the step counts the wait down on the screen ("The free model is busy. Gallito tries
  again in N s") and makes the refused call once more. A second failure, a longer wait and every other problem are
  shown as they are, and the learner can press "Try again". This is the only retry a failed step gets by itself.

### The place phrases (`PHRASE_SET`)

The second workflow has one step, `phrase_set` (`llm5_phrase_set.md`): **three phrases** for a goal, a role or a place
of the learner's profile (the `Focus`). The app uses it for the phrases at a place:

1. The learner says what fits today at the place (one of their own interactions there, or the general one).
2. One run writes three phrases for it. The model is asked only after the learner chose, and only the chosen thing is
   sent as what they do there.
3. The new set waits on an overview: "Practice these" confirms it; "Different ones" (with an optional reason) turns it
   down, and the run writes another set that differs from it.
4. The learner keeps or skips each phrase. Kept phrases are saved with the place as their source and show up in Review.

The presenter drives the run through `PlacePracticeRun.kt`, the same way the check-in drives its run: a busy line, Stop,
and the problems in plain words.

### A run: its states and events

A **run** is one pass of a workflow (`framework/Run.kt`). At every moment it is in exactly one **state**
(`framework/RunState.kt`), and a screen draws that state:

| State | What it means | What the learner can do |
|---|---|---|
| `Working` | A step is running on a model. When a rate limit is being waited out, it also has the seconds left. | Stop |
| `Waiting` | A step's result waits for the learner (with its safety note, when it has one). | Confirm, turn it down (where allowed), ask again, go back; for a question: answer or skip |
| `Failed` | A step failed; its problem says why (`UNREACHABLE`, `KEY_REJECTED`, `RATE_LIMIT`, `NOT_FOUND`, `BAD_REPLY`, `NOT_READY`, `OTHER`). | Try again, go back |
| `Stopped` | The learner stopped the step. Nothing was kept. | Try again, go back |
| `Done` | Every step is finished. | (the run is over) |

The presenter changes the run only with **events**: `confirm`, `reject(reason)`, `again`, `back`, `stop`, and
`answer(text)` and `skip` for a follow-up question. An event that is not allowed in the current state is refused with
a message that names the state.

```
  start ---> Working ---> (must the learner confirm?) --yes--> Waiting --confirm--> next step ... ---> Done
               |   \                 |no                         |  reject / again: the same step runs again
               |    \                +-----> next step           |  back: the nearest earlier step waits again
             stop  the model fails
               |       \
               v        v
            Stopped   Failed   (again: the step runs again; back: an earlier step waits)
```

How a run fits the app:

- The module runs every model call on its one worker thread and hands each new state to a function the app gives it,
  which posts it to the main thread. A screen never handles a thread. A presenter numbers the runs it starts and drops
  a state that belongs to an older one.
- The app decides the model and the module runs what it is told. A model change applies from the next step; a call
  that is already running is never switched.
- **A run is saved as JSON** (`run.toJson()`) in its check-in's record, and resumed when the check-in's presenter is
  made again in the same run of the app (`AiReadWrite.resume`, after the terminate key). A run saved while `Working`
  resumes as "run this step again". A check-in that was not finished when the app ended is deleted at the next start,
  with its new phrases (`UnfinishedCheckIns.kt`; kept phrases stay), so a new run of the app shows "Start check-in",
  never "Continue check-in". A record saved by the first version of the app is shown as finished and never resumed.
- **Every model call is recorded with what made it**: the model, the prompt file and the workflow (Developer options
  shows these records in a debug build).
- The app words every problem itself (`ScreenProblem` and `ScreenProblemKind` in
  `core/.../controller/core/ScreenProblem.kt`), so the learner never sees an internal error text. A model that cannot
  be reached is never hidden.

### Safety

**Safety comes first, then accuracy**, in every prompt (then useful practice, then tone):

- Unsafe input is gently steered to the closest safe need, and the step explains it in a **safety note**. Real hard
  needs (a doctor, the police, an emergency) are helped, not refused.
- A result with a safety note **always waits** for the learner, and Gallito stays calm (`IDLE`).
- A session with a safety note in any step is **not** sent to the profile update. The profile keeps it only as
  `{id, date, safety_redirect: true}`; the note's text is never stored.
- The small model never writes a safety note and never decides that an input is safe. When it flags an input, is
  unsure, meets a language without templates or a text too long, or fails, it hands the step to the writer.

### Which model runs each step (`ModelChoices`)

A model is named by a short text (`ModelId`): `bert:<pack>` (the small model), `online:<provider>:<model>` (an online
writer), `phone:<file>` (Gemma on the phone) or `fake` (the Demo). The app's rule is in
`core/.../controller/core/ModelChoices.kt`, applied from what the learner chose in the setup and in Settings > AI
models:

1. **Every writing step runs on the chosen writer** (an online model with the learner's key, or Gemma on the phone).
   A step may have a model of its own (Settings has one row for each step). The phrase set follows the translation
   step unless it has its own.
2. When the writer is an online provider's **default model**, the translation and the profile update (and so the
   phrase set) run on that provider's **second model**. They write the most, and on a free tier the second model has
   an allowance of its own.
3. **The understanding step runs on the small model** when it is installed and its switch ("Small model first") is
   on; otherwise it runs on the writer.
4. **No writer chosen**: a debug build writes on the phone, never online: with Gemma when its file is installed and the
   phone can run it, and otherwise with the Demo. A saved key (even the build's test key) is not enough; an online model
   writes only when the learner or the developer chooses it in Settings. A release build has no default: the step says
   "not ready" and sends the learner to the setup.
5. **While "Use the internet" is off, an online model is not used**: offline means the small model and Gemma.

The model registry (`AI_architecture/.../ai/ModelRegistry.kt`) says why a model cannot run now (for example a missing file, no
key, or too little memory), and the screens word that reason. Each model declares the memory it needs
(`CatalogEntry.memoryNeededMb`, listed in `AI_models/README.md`), so a phone with less is told before anything is
downloaded.

When no model can write (a busy free model, a model out of reach, none ready), the check-in's problem page offers
"While we wait": a joke and three ready phrases for the learner's situation (`ReadyContent.kt` in the AI module), so
the wait is not lost; the run itself is kept and can be tried again.

## Saved data

### What the store keeps, and where

The **store**, `AppStore` (`core/.../model/app/AppStore.kt`), is the only writer of the learner's data. It keeps a few
JSON files in one private folder of the app (`files/data/` on the phone):

| File | What it holds |
|---|---|
| `profile.json` | The shared part of the profile: who the learner is, their places, their preferences. |
| `languages/<key>.json` | One file for each language the learner learns: its `target_language`, its sessions and its real uses (`languageKey` names the file, for example `spanish.json`). |
| `settings.json` | The app's settings (`AppSettings`), with the active language and the model choices. |
| `checkins/<id>.json` | One check-in each (`CheckInRecord`): the run's saved JSON, its time, how the words came, its language. |
| `phrases.json` | Every phrase (`PhraseItem`), with its versions, its status (new, kept, skipped, reported) and its review mark. |
| `days.json` | The days the learner said "Nothing today". |
| `ratings.json` | The optional ratings (1 to 4) of conversations and phrase sets. |

How it works:

- **Nothing unsaved outlives the app**. What a
  task holds in memory (the words typed in a box, a review round's position, the ticks of New phrases, a practice
  chat) lasts as long as the app's process: Settings opened in the middle comes back to the same step, and the
  terminate key asks before it drops it (`UnsavedProgress`). After a restart the app opens on its first screen with
  nothing of it. What the learner chose to save stays: kept phrases, review grades, ratings, the profile and the
  record of finished check-ins. A `resume.json` left by an earlier build (it brought unsaved progress back)
  is deleted when the store is made.
- **Memory is the truth.** The store reads every file once, at start, and answers from memory on the main thread. Each
  change updates memory first, then the changed file is written on the io thread: to a `.tmp` file that is then renamed,
  so a crash leaves the old file or the new one, never an empty one.
- **The profile is saved in two kinds of part** (the shared part and one part per language). The AI module sees one
  ordinary profile, the **view** of the active language (`store.profile`), put together from both. The fields are in
  [profile_fields.md](profile_fields.md); `target_language.language` is required, and the preferred language is English
  when not set.
- **The profile update only proposes additions** to lists that are allowed (`APPENDABLE` in
  `AI_architecture/.../ai/framework/ProfileMerge.kt`). The code checks and applies them; it never edits or deletes what the learner
  set. The store merges the update so that the learner's own changes made while it ran are kept.
- **A session can be removed** with what only it added (`removeSession`): deleting a check-in in My data removes its
  record, its phrases and its additions to the profile. The learner's own items are never touched.
- **A broken file is reported, never deleted.** The window offers "Start fresh", which moves the file aside as
  `<name>.broken`.
- A name the learner types holds only letters, spaces and `- '.`, at most 40 characters (`NameRules.kt`), because
  it goes into every prompt.
- "Export my data" (My data) writes one JSON file of everything the app holds (`Export.kt`) to a place the learner
  chooses on this phone. "Delete everything" empties the folder, forgets the learner's keys and starts the first launch
  again.

### What is never saved

- **No audio.** The phone turns speech into text; the text is all the app keeps.
- **No coordinates.** A place is a kind ("gym"), never an address or a position.
- **No API key in the data folder.** A key lives only in its own encrypted file (see "The keys" below), so an export
  never reaches it.
- **No unsafe topic in the profile**, and never addresses, names of other people or sensitive categories (health,
  religion, politics and the like).
- **Not the safety note's text**, not the answers to follow-up questions (they stay in the run), not the text typed in
  "Type it first" during a review round, and not the practice talk (leaving the practice and coming back starts it
  again).
- **Model attempts** (what was sent and what came back, for Developer options) are kept in memory in a debug build only,
  and never in a release build.

## Privacy: what leaves the phone

**The internet is optional.** The Settings switch **"Use the internet"** (`AppSettings.internetAllowed`, off by default)
decides whether the app may use it. Every feature works without a connection when the models are on the phone.

### Two modes

- **Offline** (the small model and Gemma on the phone): **nothing leaves the phone.** The only network use is a
  download the learner asked for, from `huggingface.co`, while "Use the internet" is on. The one exception is the
  setup's own download of the models the learner chose on its first page: the learner asked for it there, so it runs
  even while the switch is off, and the page says so (`AppServices.setupDownloads` is true only while the setup's
  downloads page is shown, and only `SetupPresenter` sets it).
- **Online** (a free online writer with the learner's own key): each writing step sends **one request** to the provider
  the learner chose, over https, and to no other address. The setup's key page says this in plain words before a key
  is typed.

In the setup, the answer to "Use the internet?" starts **on in a debug build and off in a release build** (on in any
build when the switch is already on; `initialInternet` in `SetupFacts.kt`), and is applied when the learner goes on. With "off" and no Gemma, the page says plainly that
the writing steps need the internet (a free online writer) or Gemma.

### What an online step sends

- the step's **prompt**;
- the **learner's words** and the earlier results of the run (the situation, the conversation, the translation), and a
  follow-up question with the learner's answer when there was one;
- a **short profile summary** (`profileSummary` in `AI_architecture/.../ai/framework/ProfileSummary.kt`): only the profile fields
  the steps use (who the learner is in broad terms, their languages and level, goals, difficulties, recurring places and
  schedule, roles of people around them, learning preferences) and the **last 5 sessions** in short form (`id`, `date`,
  `intended_message`, `issue_types`, `conversation_title`, `observations`, `safety_redirect`). The full list of fields
  is `KEPT_PATHS` in that file; the fields themselves are described in [profile_fields.md](profile_fields.md);
- the model name and the temperature (for Groq also `max_completion_tokens` 2048 and, for its gpt-oss models,
  `reasoning_effort` low: settings about the answer, nothing about the learner);
- the learner's **own key**, in one header.

Nothing else: never the full profile, and no analytics, crash report or phone identifier.

The providers are free tiers only, in one table (`AI_architecture/.../ai/llm/Providers.kt`). A host is compared exactly, the
address must be https, and a redirect is never followed, so the key is never passed on. One class opens a connection to
a provider: `UrlTransport`. A paid provider, a new provider or a new host is a product decision.

| Provider | Host | Models (default first) |
|---|---|---|
| Groq | `api.groq.com` | `openai/gpt-oss-120b`, `openai/gpt-oss-20b` |
| Google Gemini | `generativelanguage.googleapis.com` | `gemini-2.5-flash`, `gemini-2.0-flash` |
| OpenRouter (only `:free` models) | `openrouter.ai` | `meta-llama/llama-3.3-70b-instruct:free`, `google/gemma-3-27b-it:free` |

### Connecting a key

When the learner presses **Connect**, the app sends **one small GET request** to the provider's own address (a list of
models, or for OpenRouter the key's own record), with the key in a header and nothing about the learner, and keeps the
key only when the provider accepts it. Connecting needs "Use the internet" on: while it is off, the key page says so and
offers a button that turns it on. The page says in plain words what happened: an empty field, a key of the wrong shape,
a key the provider refused, no connection, a rate limit, or another answer.

### The keys

- **A key is the learner's.** It is typed by the learner in the app and kept **only on the phone, encrypted**
  (`EncryptedKeys.kt`, with an encryption key from the Android Keystore; `AndroidKeys.kt` gives it to the module). It is
  never logged and never written into a record, a message, a saved run or an export. "Forget" in Settings (asked
  first) and "Delete everything" remove it.
- **Test keys, debug builds only.** A debug build may carry the team's test keys, which Gradle reads from
  `~/.localingo/test_keys/<provider>.txt`, outside every repository. The app saves them into the key store at start
  (`core/.../controller/core/TestKeys.kt`); a key the learner typed is never replaced, and Settings says "Test key from
  this build". A test key only saves typing: an online writer is used only when it is chosen in Settings (the default
  writer is Gemma or the Demo). A **release build never carries one**. The key is plain text inside a debug APK, so **a
  debug APK is never shared**. To build one without them, set the Gradle property `localingo.testKeys` to `off`.

### Downloads

- Every model file the app can download is listed in the **catalog** (`AI_architecture/.../ai/framework/Catalog.kt`): an https
  address on `huggingface.co` only, pinned to a commit (never "main"), with its size and its SHA-256. A finished file is
  accepted only when both match (`registerDownloaded`). The files today: the small model, Gemma 4 E2B (about 2.6 GB) and Gemma 4 E4B (about 3.7 GB). The default of each
  step offline is the small model for understanding and Gemma 4 E2B for writing (`DEFAULT_MODELS`); the AI tests run
  on the same two files, kept in `AI_models/` (git ignores them).
- Hugging Face answers with a redirect to its own download servers, which the phone's download service follows; the app
  never names those addresses itself.
- Every download goes through one port, `Downloader`, behind a gate (`GatedDownloader.kt`): it refuses while "Use the
  internet" is off (except the setup's own download), for an address that is not on an allowed host, and when the phone
  has too little free space.
- **The APK carries no model.** Every model reaches the phone by a download the learner asked for.

### The other phone services

| Part | Where it runs | What leaves the phone |
|---|---|---|
| Speech to text (the microphone of the check-in and the practice) | Android's **on-device** recognizer only (`AndroidSpeechInput.kt`) | Nothing. When the phone lacks a language's speech pack, "Get the speech pack" (only while the switch is on) asks the phone's own speech service for it: a request for a language pack, no audio and no text. |
| "Hear it" (a phrase read aloud) | Android's text-to-speech, **installed offline voices only** (`AndroidSpeaker.kt`) | Nothing. A language with no offline voice has no "Hear it". |
| Notifications and the daily reminder | The phone's alarm clock (`AndroidNotifier.kt`, `ReminderReceiver.kt`) | Nothing. They say the same words every time, never what the learner wrote, a place or a phrase. |
| Vibration (the review round's answers) | The phone's vibrator (`AndroidHaptics.kt`), only as the answer to the learner's own tap, off with the switch "Vibration" | Nothing |
| Saved data | Private files of the app. Android's cloud backup is off in the manifest. | Nothing |
| "Export my data" | The phone's own file picker, offering places on this phone only (`AndroidDocumentSaver.kt`) | Nothing goes online. The file is the learner's from there. |

### How the rules are kept

- **The release asks for exactly five permissions**: INTERNET, POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED,
  RECORD_AUDIO and VIBRATE (`app/src/main/AndroidManifest.xml`). No build allows plain http. The microphone is asked
  for only at the first tap on a microphone, after the app's own question ("Use the microphone?", Continue or Not now);
  once refused for good, the line says it is off, with "Open settings".
- **Only two places use the network**: `UrlTransport` (the providers in their table) and the `Downloader` port (the
  hosts of the catalog). The app's own code names no other server.
- **One third-party library**: LiteRT-LM, which runs Gemma on the phone, used only in
  `app/.../view/platform/GemmaEngine.kt`. No library in `core` or in the AI module, and no analytics, crash reporting
  or advertising. The AI module's tests alone use kotlin.test and LiteRT-LM's desktop build; they never ship.
- **The Demo, the sample learners and Developer options exist in debug builds only.**

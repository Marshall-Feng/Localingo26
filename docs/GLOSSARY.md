# Glossary

The words Localingo uses for its own ideas, in the app and in the code. When the code names an idea, it uses the word
given here, everywhere. Read this first.

The tables follow the layers of the code: the app as the learner sees it, Gallito's moods, the AI module, the saved
data, Gallito's rig engine, the controller core, the phone services, the shared UI and Gallito's view, the app shell,
the features, and how the code is built. A word that v3 renamed says its old name in brackets ("Called ... before v3").
How the parts work together is in `HOW_THE_APP_WORKS.md`; the look of the app is in `DESIGN.md`.

## The app, as the learner sees it

| Word | What it means |
|---|---|
| learner | The person using the app to learn a language. |
| preferred language | The learner's own language. The app's explanations and the first draft of a practice conversation are written in it. English when not set. |
| check-in | The daily question "what did you try to say and couldn't?". The learner answers in their own words, and the app turns the answer into practice. |
| place | A place the learner goes again and again (the gym, the office). The app offers phrases for it. |
| phrase set | Three phrases for a goal, a role or a place of the learner, to practice before that moment comes again. |
| review | Going over kept phrases again, graded by the learner. |
| Today | The app's home and its only root: what is on for today. Every other screen opens from it; Review from its key at the top left, Settings from the key at the top right. |
| Demo | Scripted replies instead of a real model. Only in a debug build. |
| offline, online | Offline: the small model and Gemma on the phone; nothing leaves it. Online: a free online writer with the learner's own key; each writing step sends one request to that provider. |
| Use the internet (`AppSettings.internetAllowed`) | The Settings switch that lets the app use the internet; off by default in a release build. |
| Gallito | The app's mascot, a small animated rooster. He is decoration and never guilt-trips the learner. |
| theme, Look (`AppTheme`, `AppSettings.theme`) | The look of the app the learner chooses in Settings (Look): Clay (the default), Night, Galaxy, Comic or Notebook, or Match the phone (Clay while the phone is light, Night while it is dark). A theme changes colors, fonts and shapes; screens, words and Gallito stay the same. |
| settings key, quick sheet (`QuickSheetPresenter`, `QuickSheetView`) | The round key with the sliders at the top right of the screen, over the sky (hidden on Settings and its pages, the first launch and the setup); the top left of a pushed screen is its exit, the header's back key. On Today it opens Settings; on every other screen it opens the quick sheet over the screen, which stays as it was: Look, "Text, motion and voice" (the phone's own settings), "Hear it slower" and All settings, which opens Settings over the task (Back returns to it). |
| terminate key (`TerminatePresenter`, `TerminateView`, `UnsavedProgress`) | The round X key at the top left of the sky on a task's screens (check-in, new phrases, practice, a place's phrases, a review round). It ends the whole task and shows the tab it started from; when something only in memory would be lost it asks first: "Return to the main screen? All unsaved progress will be lost." The card's own back key goes one stage back instead. |
| Hear it slower (`AppSettings.hearItSlower`, `SlowerSpeaker`) | The switch that makes "Hear it" read at three quarters of the phone's own speed (off by default). In the quick sheet and in Settings > Reminder and sound. |
| Highlight key words (`AppSettings.highlights`) | The Look switch, on at first, that draws the marks: the words to notice in colors and lines. Off, every text is plain. |
| While we wait (`ReadyContent`) | What the check-in's problem page offers while no model can write: a joke under "While we wait" and three ready phrases for the situation. |
| microphone question | The app's own question before the phone's microphone permission: "Use the microphone?", Continue or Not now. Once refused for good, a line says the microphone is off, with "Open settings". |

## Gallito's moods

A mood is a short animation. The view chooses the mood; a presenter only gives facts.

| Mood | Used for |
|---|---|
| IDLE | Standing in his disc. Also for a safety note, a stopped step, a busy free model and a model out of reach: calm. |
| WAVE | A plain wave (for example "Nothing today"). |
| WELCOME | The first launch's hello: he drops into the disc, waves, then idles. |
| HAPPY, CHEER, CELEBRATE, JOY_TEARS | Good moments, from a smile up to happy tears. |
| THINKING, WORKING | A model step is running. |
| LISTENING, TALKING | Speech in practice. |
| SURPRISED, CONFUSED, SLEEPING | Short reactions and a long idle. |
| SAD, CRY | Only for Gallito's own trouble: a failed model step (not a busy free model or a model out of reach, which are calm), a model file that failed, a saved file that could not be read. CRY only after a step failed again after "Try again". Never about what the learner chose or did, and never on Today. |

## The AI module (AI_architecture/src/main/java/com/localingo/ai/)

| Word (code name) | What it means |
|---|---|
| AI module | The plain-Kotlin code that turns what the learner types into practice, step by step. |
| facade (`AiReadWrite`) | The one object of the AI module the app holds. It runs what the app tells it; it decides nothing. |
| workflow (`Workflow`) | A list of steps and who confirms each one. There are two: the check-in (`CHECK_IN`) and the phrase set (`PHRASE_SET`). |
| step (`StepId`, `StepDefinition`) | One model call with one job: `understand`, `conversation`, `translate`, `profile_update`, `phrase_set`. The table of steps is `STEP_TABLE`. |
| step data (`StepData`) | The names of what steps pass on: the input, the focus, the situation, the conversation, the translation, the profile, the phrases. (Called `Data` before v3.) |
| run (`Run`) | One pass of a workflow for one check-in or one phrase set. A run is a state machine. Its id is the id of the session in the profile. |
| state (`RunState`) | Where a run is: Working (a step runs), Waiting (a result waits for the learner), Failed, Stopped or Done. A screen draws the state. |
| event | What the learner does to a run: confirm, reject, again, back, stop; and answer or skip for a follow-up question. |
| result (`StepResult`) | What a step made: the situation, the conversation (`Talk`), the question, the translation, the profile change, the phrase set. |
| situation (`ContextIssue`) | What the understanding step found: what happened, what the learner wanted to say, and why they could not. |
| conversation (`Conversation`, `Turn`) | The practice conversation, written in the learner's preferred language. A turn is one line, said by "user" (the learner) or "partner". |
| translation (`Translation`) | The approved conversation in the target language, with the learner's main message in two versions (simple, fuller), 2 to 4 key phrases, grammar points and culture notes. |
| key phrase (`KeyPhrase`) | A reusable phrase of the translation, labeled with its job (function), tone and region. |
| tone | casual, neutral, polite or formal. Anything else is set to empty. |
| focus (`Focus`) | What a phrase set is for: a goal, a role or a place from the profile. |
| follow-up question (`FollowUp`) | One short question the understanding step may ask when it cannot tell the situation; at most 2 in a check-in, each skippable. |
| confirm (`WhoConfirms`) | Who confirms a step's result: LEARNER (always) or AUTO (nobody, unless there is a safety note or the learner stepped in). (Called `Confirm` before v3.) |
| stepped in | The learner rejected a result, ran a step again or went back. After that, every step of the run waits for the learner. |
| rejection (`Rejection`) | A result the learner turned down, with an optional reason. The next try is sent it and must be different. |
| safety note | A short note a step writes when it steered the learner to a safer need. A result with a safety note always waits, and the session is kept in the profile only as a date and a marker. |
| profile (`Profile`) | The learner's profile: one JSON object for one target language. The fields are in `docs/profile_fields.md`. |
| profile summary (`profileSummary`) | The short form of the profile that a writer is sent: only the parts the steps use and the last 5 sessions. |
| session | One finished check-in as the profile remembers it, in `history.sessions`. It can be removed with what only it added (`removeSession`). |
| addition (`Addition`) | One item the profile update proposes to add to an allowed list of the profile (`APPENDABLE`). The code checks and applies it. |
| repair (`Repair`) | Something the code put right by itself in a model's reply (a missing optional field, a tone that is not allowed). Only developer views show repairs. |
| call record (`CallRecord`) | One try of one model call: what was sent, what came back, which model and prompt. For developer views. |
| problem (`Problem`, `ProblemKind`) | Why a step failed, in a kind the app can word: UNREACHABLE, KEY_REJECTED, RATE_LIMIT, NOT_FOUND, BAD_REPLY, NOT_READY, OTHER. |
| rate limit | A free provider's "too many requests". A short wait (60 seconds or less) is counted down and the call is made once more. |
| writer (`Writer`) | A model that writes text: an online provider (`OnlineWriter`), Gemma on the phone (the app's `PhoneWriterFactory`), or the Demo (`DemoWriter`, whose replies are files of scripted replies). |
| prepared writer (`PreparedWriter`) | A writer made ready for one step: its prompt file and temperature, where it reports, how it knows the learner stopped. (Called `StepKit` before v3.) |
| small model, understander (`Understander`, `BertUnderstander`) | The small understanding model (BERT) on the phone. It may run the understanding step; it never writes and never decides about safety. When it cannot answer it hands over to a writer (`UnderstandingResult.HandOver`). |
| pack (`Pack`) | The small model's file, `model.lpack`: its sizes, its vocabulary and its weights in one file, downloaded from huggingface.co and read straight from the disk. |
| encoder (`TransformerEncoder`) | The small model itself: it turns a text into a meaning vector. |
| tokenizer, token (`Tokenizer`) | A token is a word or a piece of a word; the tokenizer turns a text into the numbers of its tokens. |
| meaning vector, cosine | A list of numbers that stands for the meaning of a text; the cosine of two vectors is near 1 when the texts mean nearly the same. |
| handover | The small model passes the understanding step to a writer: after a safety flag, when it is unsure, for a language without templates, a text too long, an engine failure or a rejection. |
| model id (`ModelId`) | Which model a step runs on, as text: `bert:<pack>`, `online:<provider>:<model>`, `phone:<file>` or `fake` (the Demo, `ModelId.Demo`). (Called `ModelRef` before v3; the Demo was `ModelRef.Fake`.) |
| model registry (`ModelRegistry`) | Knows which models can run and why not, and opens them. |
| catalog (`CATALOG`, `CatalogEntry`) | The model files the app can download, each with its address on huggingface.co, its size and its SHA-256. |
| provider (`Provider`, `PROVIDERS`) | A free online service that runs a writer: Groq, Google Gemini or OpenRouter (free models only). The one table of providers is `PROVIDERS`. |
| second model | A provider's second model in `PROVIDERS`. With the provider's default model as the writer, the translation and the profile update run on it, because a free tier gives it an allowance of its own. |
| transport (`UrlTransport`) | The one class of the AI module that opens a network connection: one https request at a time, no redirects, cancellable. |
| prompt folder (`PromptFolder`) | The folder of prompt files and the code that reads it. (Called `PromptBook` before v3.) |
| user message | What a step sends a writer besides the system prompt: "## " sections and, last, the reply template. |
| reply template | The last section of every user message: the reply's wording, the two languages, and a blank JSON reply. |
| saved run (`SavedRun`) | A run read back from its saved JSON, to show it without running it. |
| worker (`Worker`) | The one background thread that runs every model call, one at a time. |

## The saved data (core/src/main/java/com/localingo/model/app/)

| Word (code name) | What it means |
|---|---|
| store (`AppStore`) | Keeps everything the app saves, in a few JSON files in one folder. Memory is the truth; every change is written safely to disk on the io thread. |
| shared part, language part | The profile is saved in two kinds of file: one shared part (`profile.json`: who the learner is, places, preferences) and one part for each language (`languages/<key>.json`). |
| view | The one ordinary profile the AI module reads for one language, put together from the shared part and that language's part (`composeView`); a changed view is cut back (`splitView`). |
| language key (`languageKey`) | The name of a language's file: its name in lower case with other characters made "_" ("spanish", "chinese__mandarin_"). |
| active language | The language the screens show (`store.activeLanguage`). |
| profile edit (`ProfileEdit`) | One change the learner makes to their profile (a goal, a place, a real use, ...): a function from the old profile to a new one. |
| real use, win | The learner used a phrase in real life ("I used it"), in `history.real_world_wins`. |
| check-in record (`CheckInRecord`) | One check-in as saved: the saved run with its time, how the words came, its language. |
| phrase (`PhraseItem`) | One phrase of the learner, with its versions, status (new, kept, skipped, reported) and review mark. |
| draft | A phrase offered to the learner to keep (status NEW), made from a translation or a phrase set (`draftsFrom`, `draftsFromSet`). |
| card, review mark, box (`ReviewMark`) | Every kept phrase is a card of the spaced review; its mark is its box (1 to 5) and the day it is due. |
| rating (`RatingRecord`) | The optional answer (1 to 4) to "How well does this fit your life?" for a conversation or a phrase set. |
| nothing day | A day the learner said "Nothing today". |
| merge (`beginMerge`, `saveMerged`) | The store's way of saving a profile update without losing the learner's own changes made while it ran. |
| export (`exportOf`) | "Export my data": everything the app holds, as one JSON object the learner saves. |

## Gallito's rig engine (core/src/main/java/com/localingo/model/app/rig/)

| Word (code name) | What it means |
|---|---|
| rig, rig file (`RigComp`, `readRig`) | One of the designers' Gallito files (Lottie JSON from their Figma plugin), read as a rig: null layers are bones, shape layers are drawn parts. The files live in `app/src/main/res/raw/`. |
| bone, part (`RigLayer`) | A bone moves things and draws nothing; a part is drawn (its paths and fills), and moves with its bones. |
| channel | One property of a bone or a part, by name: "body_lean.r" (rotation, degrees), "root_move.p.y" (one axis of a position), "body_scale.s" (scale, percent), "arch_R.o" (opacity), "lids_R>lid_R_move.p" (a group inside a part). |
| pose (`Pose`) | Values for some channels; the rest come from the file. Poses can be mixed (`Pose.mix`). |
| clip (`sampleClip`) | One of the designers' files played as a pose at a frame, so it can move another file of the same rig. |
| rest pose (`restOf`) | The values at a file's first frame; every mood starts and ends on it, so moods chain without a seam. |
| frame (`RigEvaluator.frame`, `RigOp`) | The filled shapes to draw at one moment, bottom first, in canvas pixels. |
| reach (`Reach`) | Inverse kinematics: the body leans and the near wing turns, within limits, so the wing's tip touches a point. |
| guide (`GuidePlanner`, `GuideMotion`) | Gallito out of his disc, showing the learner a button: the planner finds where he stands without covering any text, the motion plays the flight, the tap and the calm wait. |
| depth split (`splitDepth`) | His parts drawn behind a button (clipped out of it) and the reaching wing drawn in front of it. |
| director (`GallitoDirector`) | Decides what Gallito does on the living stage while nothing else asks for him: a small idle, a perch show, an idle move, or dozing off. One thing at a time; a screen change and a hint always come first. |
| idle move (`IdleMoveChoice`; the app's `GallitoMove`) | Something he does by himself while the app is calm: a flight, a play on a card, the worm snack, a distraction. Each is its own file; a hint is not an idle move. |
| distraction (`Distraction`, `CritterMove`) | An idle move on his perch where something small catches his eye: a butterfly, a falling leaf, a ladybug on his comb, a soap bubble, his own tail. About 3 to 4.5 seconds; a touch ends it quickly. |
| critter (`CritterPaths`, `CritterPlace`, `CritterDrawing`) | The small thing a distraction is about, drawn by the app over him (not part of his clips), at the place the critter paths give for each frame of his clip. |
| dizzy stars (`DizzyStars`, `dizzyStars`) | The three little yellow stars that circle over his head while he is dizzy (the `dizzy` clip, after the tail chase or a three-tap spin). |
| worm snack (`BugMove`, `Worm`, `WormShape`) | The idle move where a little inchworm pops up behind his card and he stalks it, pecks it up, chews with full cheeks, gulps and hops home; a tap on the worm makes it dash away and he hops after it. At most once a day. |
| peck the glass (`KnockMove`) | The idle move where he knocks twice on the screen with his beak, as if it were a window, a small ring and a breath of fog at each knock, then tilts his head with interest; 1.4 seconds on his perch. |
| card tug (`TugMove`, `PartNudge`) | The idle move where he hops to a spot near his card's top corner, dives to it, takes its edge in his beak and pulls it up a little (at most 12 dp, through the card's animation matrix), then lets go and it springs back. A touch puts the corner back at once. |
| morning crow (`CrowMove`, `isMorningCrowHour`) | On the day's first open between 5:00 and 10:59, his first calm moment on the stage: a silent crow with his head back and beak wide open, a sun rising in a small bubble beside him. Once a day; none when the app opens straight into a task. |
| nightcap (`StageGallito.lateNight`, `isLateNight`) | Late at night (22:00 to 4:59 on the phone's clock) he wears a deep blue sleep cap with a pompom (a slumped cone), and yawns more. The cap is part of every clip, hidden; the app switches it on and his comb off. |
| reaction (`Reactions`) | Something Gallito does in answer to the learner, asked for by a screen or a touch (never the director): the wing-five, the confetti toss, taking notes, the welcome back, bringing the button in a hint, and his tap reactions. Each is a move of the stage, about 2 seconds or less. |
| wing-five (`WingFiveMove`) | A done page's celebration: he raises his wing and a tap on it is a high five; with no tap he gives himself one (a clap). |
| confetti toss (`ConfettiMove`, `Confetti`, `GoalConfetti`) | His throw of a handful of confetti when "I used it" reaches the week's real-use goal, at most once a week (the week is saved in the settings, `reaction_days`). |
| taking notes (`NotesMove`, `typingOnStage`) | A tiny notepad and pencil he holds on his perch while the learner types an answer; the pencil moves only while keys come in. |
| showcase (`ShowcaseMove`) | On Settings' Look page Gallito hops to the middle of his card's edge and carries two of the app's own keys or options on his open wings, a pair every 4.5 s, in the theme that is shown; a tap on him is a happy hop. Decoration only; still with the first pair when animations are removed. |
| welcome back (`WelcomeMove`, `WelcomeBack`) | His peek over his card and wave when the app comes back after 4 hours or more, once a day (the day is saved in the settings, `reaction_days`). |
| tap reaction (`TapMove`) | His answer to a tap on his body on his perch: a giggle, or after three quick taps a spin and a dizzy spell. |
| small idle (`SmallIdle`) | A short move on his perch between idle moves, every 5 to 10 seconds while the app is calm: a look to one side, a peck, a preen, a stroll along the card's top edge. |
| seated (`StageGallito.seat`, `StageGeometry.SEAT_DROP`) | On every screen but Today, where Gallito is small, he sits like a hen on a nest: drawn lower with his feet and the bottom of his body down in his card's top edge, to save room. He springs up for anything that needs his feet and sits down after it. |
| perch show (`PerchShow`, `PerchShows`) | One of six short moves he does on his perch in place of a small idle, at most every 40 seconds and only after 20 seconds without a touch: a yawn and stretch, a feather shake, a one-leg balance, nodding off and jolting awake, a sneeze that pops a feather loose, humming with music-note bubbles. Late at night every other one is the yawn. A touch or a change of mood ends it at once. |
| face layer (`GallitoFace`) | Gallito's face over whatever clip he plays: one expression at a time and random blinks, mixed over the clip by each face clip's fade (`face_hold`), so the clip keeps everything the face does not move. |
| face clip (`FaceClip`; `res/raw/gallito_face_<name>.json`) | An expression or a blink, written by the pipeline (`gallito3d/clips/face.py`): only the face channels it moves (lids, pupils, brows, cheeks, blush, the eyes' holders, the head's tilt), its fade, its still frame and, for one that holds or loops, the part it repeats. |
| expression (`GallitoExpression`) | A face clip played over a clip: squint, surprise, happy, wink, sleepy, listen, curious, puff, chew, mouthful (and the short ones of the flights). A screen asks for one with `expressOnStage`. |
| face rig | The face parts every clip carries, hidden at rest: brows (`brow_L`), cheeks (`cheek_L`, `crease_L`), blush (`blush_L`), the closed line and the happy arch, a holder bone for each eye (`eye_L`) and the top bone `head_tilt`. |
| flight (`FlightPlan`, `FlightMotion`; the app's `FlightMove`) | The playful idle move "swoop and loop": he takes off from his perch, swoops across the sky above his card, loops the loop and lands back, in about 3 seconds. A touch sends him straight home; a tap on him startles him first. |
| feathers (`Feathers`; the app's `FeatherPainter`) | The few feathers that fall from him (on a flight's takeoff, a fast turn, a surprise): they float down with a sway, land on his card's top edge and fade. Never more than three at once; none with "Remove animations". |

## The controller core (core/src/main/java/com/localingo/controller/core/)

| Word (code name) | What it means |
|---|---|
| app services (`AppServices`) | The one object that holds what the whole app shares: the saved data, the threads, the clock, the phone's services, the navigator, the AI module with the app's model choices, and one presenter for each route. |
| route (`Route`) | One screen of the app, as plain data, with a text key ("today", "place:gym") that reads back to the same route. |
| navigator (`Navigator`) | The back stack of routes: Today at the bottom, the screens opened from it on top. |
| route table (`newPresenterFor`) | Which presenter each route has. The app services make each presenter once and keep it. |
| runner (`Runner`, `Outcome`) | Where slow work runs: a model call on the model thread, a file write on the io thread, and the result back on the main thread. An outcome is a job's value (Ok) or the exception it threw (Failed). |
| main thread | The one thread that owns every presenter and the data in memory. It never waits. |
| model choices (`ModelChoices`) | The app's rule for which model each step runs on, from Settings; `applyChoices` tells the AI module. |
| screen problem (`ScreenProblem`, `ScreenProblemKind`) | Why a step failed, in the kinds a screen has words for (STOPPED, BUSY, BAD_REPLY, UNREACHABLE, KEY_REJECTED, NOT_FOUND, NOT_READY, UNEXPECTED). Made from the AI module's problem or an exception. |
| running steps (`RunningSteps`) | The model steps that run right now, by key, with the step and the seconds left of a rate-limit wait. Not saved. |
| open run (`OpenRun`, `RunPlace`) | Where an unfinished check-in is, for cards on other screens: WORKING, WAITING, NEEDS_RETRY or PAUSED. |
| downloader (`Downloader`, `GatedDownloader`, `DownloadRequest`, `DownloadStatus`) | The phone's download service, and the gate in front of it: only with the internet switch on (or the setup's own download), only from an allowed host, only with room for the file. |
| speech input, recognizer (`SpeechInput`) | Speech to text on the phone, for hold-to-talk. No audio is kept. |
| speech pack, pack offer (`PackOffer`, `matchSpeechPack`) | The recognizer's data for one language; a screen offers to get it in place of the mic. |
| voice capture (`VoiceCapture`, `Voice`) | One hold-to-talk for a presenter: idle, listening (with the text so far), or failed. |
| language tag (`languageTagFor`) | The code the phone's speech services use for a language and region, such as "es-MX". |
| speaker (`Speaker`) | The phone's text-to-speech ("Hear it"). |
| haptics (`Haptics`, `GatedHaptics`, `Haptic`) | The four short vibrations (TAP, SUCCESS, ERROR, CELEBRATE), played only as the answer to the learner's own action, and only while the switch "Vibration" is on. |
| notifier (`Notifier`) | The phone's notifications: "Practice ready" and the daily reminder. They never show the learner's words. |
| document saver (`DocumentSaver`) | Saves a file where the learner chooses ("Export my data"). |
| broken file (`moveAside`) | A saved file the app cannot read: it is moved aside as `<name>.broken`, never deleted. |
| rating prompt (`RatingPrompt`) | The optional question "How well does this fit your life?" for one conversation or phrase set. |
| Developer flags (`DevFlags`) | What Developer options ask for in a debug build: fail the next model call, make calls slow, or "say this" (a fixed sentence instead of the recognizer, `DevSpeechInput`). |
| Demo wrapper (`DevWriter`) | The Demo's writer behind the Developer flags. A real model is never wrapped. |
| phone writer (`PhoneWriterOpener`, `PhoneWriter`, `LanguageModelEngine`, `EngineOpener`) | The language model on the phone (Gemma): the opener gives the AI module one writer for each model file; the engine is the loaded model, filled in by the view. |
| attempt log (`AttemptLog`) | The last ten runs of a debug build, so Developer options can list their model calls and repairs. Memory only. |

## The phone services (app/src/main/java/com/localingo/view/platform/)

| Word (code name) | What it means |
|---|---|
| phone service | An Android class that fills in one of core's ports: `AndroidSpeaker`, `AndroidSpeechInput`, `AndroidNotifier`, `AndroidDownloader`, `AndroidHaptics`, `AndroidDocumentSaver`, `AndroidKeys`. |
| AI folders (`AiFolders`, `installAiFiles`) | Where the AI module's files live on the phone: the prompts and the small model's data copied out of the APK into the app's private folder, and the model files on the app's own shared storage (`modelsFolder`). |
| Gemma engine (`GemmaEngine`, `GemmaWriterFactory`) | The language model on the phone as LiteRT-LM runs it, and the factory that gives the AI module a writer for it. The only use of a third-party library. |
| offline voice | A text-to-speech voice installed on the phone that needs no network. "Hear it" uses only these. |
| reminder alarm (`ReminderReceiver`, `BootReceiver`) | The daily reminder's alarm, and the receiver that sets it again after a restart, an update or a change of the clock. |

## The shared UI and Gallito's view (app/src/main/java/com/localingo/view/ui/)

| Word (code name) | What it means |
|---|---|
| component | A small view the screens share: the page header (`AppHeader`), the step bar (`StepBar`), a row of buttons that stacks when a label does not fit (`ButtonRow`), a row of chips (`ChipRow`), a tag (`LabelChip`), a list row (`ItemRow`), a switch row (`SwitchRow`), the week strip (`WeekStrip`), the mic dock (`MicDock`), the rating question (`RatingBox`), the speech pack card (`SpeechPackBox`), the + sheet (`AddSheet`), the dialogs (`Dialogs`). |
| chip, tag | A chip is a small rounded button (a choice); a tag is a small label on a phrase (its tone, region, function or "new", a `PhraseLabel`), with no touch target. |
| close-up (`GallitoCloseUp`) | Gallito close to the screen: while the learner records with the mic dock (from when the phone listens until the stop) he first leaves the screen, then rises huge from the bottom to listen and the dock's buttons glide aside; for a big moment he comes face to face. |
| mic dock (`MicDock`) | The record button and its stop key: tap to start talking, tap again to stop (a screen reader's double tap does the same). The first tap asks the microphone question when needed. |
| marks (`MarkedText`, `TextMarks`) | The keyword highlights drawn over a text while "Highlight key words" is on: a new phrase (a solid line), a kept phrase (dotted), a word of the learned language in the learner's own text (slanted), and a button named in the app's words (pressed into the page). The words and their width never change. |
| big moment (`BigMoment`, `celebrate`) | A time Gallito celebrates face to face: the learner's first check-in, a week of check-ins kept (a finished check-in on each of the last seven days), and their first practice finished. Each comes once, never two on one day, never after a safety note; the day of each is saved in the settings (`big_moments`). Only a celebration: nothing counts toward one. |
| motion (`Motion`) | The app's three movements: the shared axis of a pushed screen, a chat bubble rising in. All follow "Remove animations". |
| display name (`languageDisplayName`) | How a saved language name (always the table's English name) is shown in the app language. |
| Gallito's player (`GallitoView`, `GallitoPlayer`, `RigDrawable`, `RigCanvas`) | The view that shows Gallito in a mood, the player that runs one file at a time on the framework's clock, the Drawable that draws one frame through the rig engine, and the painter of the shapes. |
| disc crop (`cropToDisc`) | The matrix that shows only the disc of an avatar file (a canvas 2 disc diameters wide). |
| still pose | The first frame of a mood (a one-shot's follow-up), shown when nothing may move: the view is hidden, "Remove animations" is on, or it is an old chat line. |
| one-shot | A mood that plays once and then settles into its follow-up mood (`WAVE`, `WELCOME`, `SURPRISED`). |
| avatar file, emotion file | Gallito's files that draw him in his own disc (`gallito_avatar_*`, `gallito_listen_avatar_*`), and the ones that draw only him (`gallito_emotion_*`, `gallito_loading_*`), behind which the view draws the disc. |
| "Remove animations" | The phone's accessibility setting; with it on, Gallito shows a still pose and every movement of the app ends at once. |
| design token | A named color, size or text style (`@color/accent`, `@dimen/gap_m`, `@style/Text.Title`); a layout names a token and never writes a value. |
| part style | A style of `widgets.xml` that makes a view one of the design's parts: `Button.Main`, `Card`, `Box`, `Chip`, ... |
| main button | The one terracotta button in view (`Button.Main`); a second choice is outlined, a quiet one a text button. |
| bubble line (`BubbleLine`, `TodayLine`, `chooseLine`) | What Gallito says in his bubble on Today while no task is in progress: a greeting (the time of day or the week, good news only), a hint for the next step, one of his fun facts or a fact about the language learned. One is picked at random each time Today shows, only among the lines that are true now (before the day's check-in only lines about the check-in), and never the one said last (saved as `AppSettings.bubbleLine`). |
| hint, guide layer, anchor (`GallitoHint`, `GallitoLayer`, `readScene`) | A screen's need-driven hint (10 seconds without a touch); the layer over every screen where Gallito lives and guides; the reading of the screen (the element, the texts to avoid) from the live views. |
| the stage's Gallito, perch, held (`StageGallito`, `StageFrame.perchPointInWindow`, `GallitoView.held`) | The one Gallito of the living stage, drawn on the layer: he stands on the shown screen's perch (a point on its card's top edge), plays its moods, idles, dozes and hops to the next screen. The screen's own GallitoView is held: it draws nothing and only says which mood is shown. |
| play, play element (`PlayMove`, `PlayElement`, `Screen.playElements`) | Gallito's plays with the cards, an idle move: he lands on a card's top edge with a "plop", leans over it from behind with his wings hanging over its front, or digs his head into it in a headstand. A play element is a part of the screen he may play on (a view, the plays it allows, its face color); his card's top edge always is one, and a screen may add its own. He plays only where his room is free of text. |

## The app shell (app/src/main/java/com/localingo/view/core/)

| Word (code name) | What it means |
|---|---|
| app (`App`) | The Android Application object: made once per process; it copies the AI files, makes the AI module and opens the saved data, then builds the app services. |
| window (`MainActivity`) | The app's only Activity: the screen container, the keys over the sky and Gallito's layer, the back gesture, the links from outside. |
| start problem | A saved file that cannot be read at start: the window shows "Close" or "Start fresh" (the file is moved aside). |
| notification entry (`NOTIFICATION_ENTRY`) | The non-exported alias of the window that the app's own notifications start; a release build opens a screen from outside only through it. |
| debug link | In a debug build, the extras "dev" and "route" of an intent (adb) that set Developer options or open a screen. Its `fail` makes the Demo's next call fail: `1` (the model cannot be reached), `busy` (a busy free model) or `wait` (a short rate limit that the step waits out). |
| app language (`AppLanguage`) | The language of the app's own words (English, Spanish, Chinese), applied to the window and to every word made outside it. |
| screen, shown screen (`Screen`, `ShownScreen`, `shown`) | A screen draws one state and calls its presenter's actions; a shown screen is a screen paired with its presenter for the host. |
| screen host (`ScreenHost`) | Shows the screen of the current route with the app's motion, and the keys over the sky that the route has (Review on Today, Settings, the terminate key). |
| screen factory (`ScreenFactory`) | Makes the screen of a route with its presenter. |
| system bars (`SystemBars`, `padBySystemBars`) | The status bar, the navigation bar and the keyboard, which the window's content is padded by (the app is drawn edge to edge). |

## The features (controller/<feature>/ and view/<feature>/)

| Word (code name) | What it means |
|---|---|
| check-in chat (`ChatItem`, `chatOf`) | The check-in drawn as a chat with Gallito: his lines, the learner's words, each situation and conversation card (turned down, current or approved), the translation, a problem. It is built again from the run every time. |
| input bar (`InputBar`) | What the learner can do now under the check-in's chat: type, answer a follow-up question, confirm, say what is different, recover from a problem, or go on when it is done. |
| flow step (`FlowStep`) | The four named steps the check-in's pages show in their header: Tell, Focus, Your talk, Practice. |
| focus page | The check-in's confirmation page of the situation ("Did I get it right?"). Not the phrase set's focus (`Focus`). |
| payoff (`Payoff`) | "Now you can say it": the sentence the learner could not say, in the target language, on the check-in's done page. |
| "Gallito will remember" (`rememberOf`) | The short facts the profile update added, listed on the check-in's done page (none after a safety note). |
| reason sheet (`ReasonPanel`) | The "Not quite" sheet: quick reasons as chips and a free text box. The place phrases use it too ("Different ones"). |
| visit | One time the learner goes through something that ends: a check-in's new phrases (it ends with a summary: added, skipped), or a place's phrases (`PlacePracticePresenter`, `PlacePage`: "What fits today?", the overview of a new set, the phrases one at a time, the end). |
| partner (`ScriptedPartner`) | Who plays the other person in the practice chat: the script of the approved translation, line by line. |
| tip (`TipKind`) | The soft answer to what the learner said in practice or typed in a rehearsal: the same words, close, or other words. Never "wrong". |
| rehearsal (`Rehearsal`) | Typing a phrase of a place quietly to try it. |
| quiet mode | The practice setting (on by default) that keeps the microphone away. |
| place choice (`PlaceChoice`) | What the learner says fits today at a place: one of their own interactions there, or the general one. |
| arrival (`Arrival`, `arrived`) | "The learner is at a place": the one way in that may offer practice there (today from Developer options). |
| round (`ReviewRoundPresenter`, `RoundSummary`) | One pass of the spaced review over at most ROUND_SIZE due cards; "Again" cards come back once at the end. |
| day panel (`DayDetail`) | What the learner did on the day they tapped in Today's week strip, in every language. |
| note, voice note | A check-in the learner spoke: the phone turns the voice into text (no audio is kept). My data lists them; its switch "Voice notes I record" allows the microphone. |
| My data | The screen that lists everything the app saved on this phone, with "See why" and delete for each, a switch for each data source, "Export my data" and "Delete everything". |
| data source | A kind of data the learner allows: check-ins (`check_ins`), the place profile (`location_profile`), voice notes (`voice_notes`), app activity (`app_activity`), in the profile's `meta.data_sources`. Check-ins and voice notes are on at first, the others off. |
| Developer options | The developers' screen of a debug build: the sample learners, the Demo's failures and waits, the model attempts, the prompts. The debug link (the app shell) sets the same things from a command. |
| sample learner | One of the fictional profiles a debug build carries (Alex, Daniel and Mei learn Spanish, Lin and Dara learn English, Jordan and Maya learn Mandarin Chinese; English, Spanish and Chinese only); loading one replaces the profile. |
| setup (`SetupPresenter`, `SetupPage`) | The pages "How should Gallito think?": the models, the internet question, the key page, the downloads, the end. |
| first launch, onboarding (`OnboardingPresenter`) | The welcome, the two languages, the goals and the role; the same pages add a language (`Route.AddLanguage`). |
| model file state (`ModelFileState`, `ModelFileKind`, `ModelFileDownloads`) | What Settings and the setup say about one model file, and the downloads behind it. |
| reason kind (`ReasonKind`) | Why a model cannot run now, as a kind the screens word. |
| language chip (`LanguagesPresenter`, `AppServices.languages`) | The one presenter of the languages: which one is active, switching, adding one. It lives as long as the process. |
| language line (`LanguageLine`) | One language the learner learns, as the lists show it: its name, short code and whether it is active. |
| removal question (`RemovalQuestion`, `LanguageCounts`) | The question before a language is removed, with the counts of what goes with it. |

## How the code is built

| Word | What it means |
|---|---|
| AI_architecture | The plain-Kotlin Gradle module of the AI module, with its tests. No Android code. |
| core | The plain-Kotlin Gradle module: the saved data, the presenters. It uses AI_architecture. No Android code. |
| app | The Android Gradle module: screens, layouts, words, phone services. |
| port | A small interface that core declares and app fills in, so plain-Kotlin code can reach a phone service (for example `Keys`). |
| state, presenter, screen, layout | The four parts of every screen: what is shown (plain data), what a tap does, what draws the state, and the XML layout. |

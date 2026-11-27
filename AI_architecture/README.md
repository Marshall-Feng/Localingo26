# AI_architecture

The AI module of Localingo (package `com.localingo.ai`): it turns what the learner types into practice, step by step,
with the learner confirming what matters. It is a Gradle module of its own (`:AI_architecture`), plain Kotlin with no
Android code, so it can be developed and tested without the app. `:core` depends on it and hands it on to `:app`.

![The AI workflows: the steps, the states and events of a run, safety, models and the profile](docs/workflow_chart.svg)

The chart is also a PNG: `docs/workflow_chart.png`. The full description is in `../docs/HOW_THE_APP_WORKS.md`
("The AI workflows").

## What is where

| Folder | What it holds |
|---|---|
| `src/main/java/com/localingo/ai/framework/` | the workflows and steps as tables, the run, prompts and replies, the profile, the catalog of models |
| `src/main/java/com/localingo/ai/bert/` | the small understanding model: an encoder engine in plain Kotlin |
| `src/main/java/com/localingo/ai/llm/` | the writers: online providers, the phone's model (a port), the Demo |
| `src/test/java/com/localingo/ai/workflows/` | fast tests: whole runs on the Demo (scripted replies) |
| `src/test/java/com/localingo/ai/models/` | model tests: the real small model and Gemma 4 E2B from `../AI_models/` |
| `src/test/java/com/localingo/ai/testkit/` | what the tests share: the files, the learners, the module, test writers |
| `src/test/resources/` | the tests' own fictional learner (Lin) and scripted replies |

The module's data stays where the app packs it: the prompts and the small model's labels in `app/src/main/assets/ai/`,
the Demo's replies and the sample learners in `app/src/debug/assets/ai/`. The tests read them there.

## Run the tests

```bash
./gradlew --offline :AI_architecture:test
```

In Android Studio: the run configuration **AI tests** (or **AI tests (fast)**), or the green arrow beside any test.
Every test is independent and offline. The fast tests take seconds; a model test is skipped, with its reason, when its
file is not in `AI_models/`, and takes minutes when it runs (Gemma runs on the computer's CPU, about half a minute per
call: on a Mac, LiteRT-LM's GPU backend breaks the replies; `-PaiGemmaBackend=GPU` tries it again). Only the fast ones:

```bash
./gradlew --offline :AI_architecture:test -PaiTests=fast
```

On a new computer, download the test libraries once (online):

```bash
./gradlew :AI_architecture:getTestLibraries
```

| Test | What it checks |
|---|---|
| `CheckInTest` | a whole check-in: what waits for the learner, what goes on by itself, the records |
| `SafetyTest` | unsafe words: a safety note that waits; the profile keeps only the date |
| `HarmfulWordsTest` | the safety guard: a reply that repeats the learner's insult is asked for once more; a second one goes on with a reminder |
| `DraftLanguageTest` | an English speaker's draft in the target language is asked for once more |
| `ChineseSpeakerLearnsEnglishTest` | Chinese for the situation, English for the practice |
| `RejectTwiceThenConfirmTest` | two "Not quite", then confirm; what each new call is sent |
| `StopBackAgainTest` | Stop, back and again |
| `RateLimitTest` | "too many requests": one countdown and retry, or a failure |
| `RepairTest` | a reply asked for again, a reply the code repairs, a reply that never works |
| `SavedRunTest` | a run saved and resumed after a restart |
| `ProfileUpdateTest` | the profile keeps nothing unsafe, whatever the writer proposes |
| `SaveWithoutWriterTest` | the last step saves the session even when its writer is busy, unreachable or not set |
| `ReadyContentTest` | the ready phrases and joke offered when no model can write; a failed step keeps everything |
| `PhraseSetTest` | three phrases for a place or a goal; "Different ones" |
| `SpanishAndJapaneseLearnersTest` | Mexican Spanish, Spain's Spanish, Japanese |
| `FollowUpQuestionTest` | a question answered or skipped |
| `WorkflowRulesTest`, `ModelManifestTest` | the tables' rules; `AI_models/manifest.json` agrees with the catalog |
| `SmallModelTest` (model) | the BERT pack answers, or hands over what is unsafe or unclear |

## Write a test

Start from `CheckInTest`: make the module with `TestModules.demo()`, start a run with `TestModules.checkIn`, wait with
`settle()`, move it with the run's events (`confirm`, `reject`, `again`, `back`, `stop`, `answer`, `skip`) and check
the state. To make a hard moment happen, wrap the Demo (`TestWriters.kt`); for a new story, add scripted replies to
`src/test/resources/demo/` (the first pair whose `match` text is in the user message answers). Learners are fictional.

## Rules

The rules of `../CLAUDE.md` hold here. In short: no Android and no library in the module's own code; one class reaches
the network (`UrlTransport`); prompts, `labels.json` and `templates.json` change only with approval; the tests
may use kotlin.test (JUnit 5) and LiteRT-LM's desktop build, and nothing they use ships in the app.

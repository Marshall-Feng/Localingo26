# Localingo

Localingo is an Android app for adult language learners. Each day it asks one question: "What did you try to say and
couldn't?". From the answer, and from the places the learner goes again and again, it makes practice that fits the
learner's real week: a short practice conversation, the phrases to say it, a practice chat and a spaced review.
Gallito, a small animated rooster, is the app's guide.

The app works offline (a small understanding model and Gemma on the phone) or with a free online model and the
learner's own key. The internet is optional: nothing leaves the phone unless the learner turns it on.

## Open and run

1. Install Android Studio (it brings the Java runtime) and, in its SDK Manager, the Android SDK platform 37.
2. Open this folder in Android Studio and wait for the Gradle sync (the first sync downloads Gradle's own files).
3. Press Run. The app needs Android 12 or later (a phone or an emulator).

To run Gemma (the model on the phone) on the emulator, give the virtual device at least 8 GB of RAM: in Android
Studio, Device Manager > the device > Edit > Advanced > RAM. With too little, the app refuses Gemma ("needs about 3.5 GB
of memory") and writes with the Demo or the free online model instead (each model's memory need is in
`AI_models/README.md`).

A debug build with no model chosen writes with the **Demo**: scripted replies instead of a real model, so every screen
can be tried with no key and no download. The Demo answers the check-in sentence "At the gym I wanted to ask if anyone
was using the squat rack, but I couldn't find the words." (the check-in offers it); any other text gets a short default
reply. The Demo, the sample learners and Developer options exist only in a debug build.

## Where things are

| Folder | What it holds |
|---|---|
| `AI_architecture/` | The AI module (`com.localingo.ai`): plain Kotlin, no Android, with its own tests, its workflow chart and its guide (`AI_architecture/README.md`) |
| `AI_models/` | The local models the AI tests run on, the app's default models (the files are not in git; `AI_models/README.md` lists them) |
| `core/` | Plain Kotlin, no Android: the saved data and Gallito's rig engine (`com.localingo.model`), the presenters and screen states (`com.localingo.controller`) |
| `app/` | The Android app: screens, shared UI, phone services (`com.localingo.view`), layouts and words in English, Spanish and Chinese (`app/src/main/res`), the prompts (`app/src/main/assets/ai`), and the Demo's replies and the sample learners for debug builds (`app/src/debug/assets/ai`) |
| `docs/` | The documents (below) |

Every screen has the same four parts: a state (what is shown), a presenter (what a tap does), a screen (draws the
state) and a layout.

## Test the AI module

The AI steps are tested without the app, offline (`AI_architecture/README.md`; in Android Studio the run configuration
"AI tests"):

```bash
./gradlew --offline :AI_architecture:test
```

## Documents

- `docs/GLOSSARY.md`: the app's own words, and the name of each in the code. Read it first.
- `docs/HOW_THE_APP_WORKS.md`: the screens, the AI steps and their states, the saved data, and what leaves the phone.
- `AI_architecture/README.md`: the AI module, its workflow chart and its tests.
- `docs/DESIGN.md`: colors, text styles and Gallito's rules.
- `docs/profile_fields.md`: the fields of the learner's profile.
- `CLAUDE.md`: a short map of the modules, the build and test commands, and the project's constraints.

## Working as a teammate

- Work on a branch and open a pull request; nothing goes to `main` directly.
- **Never commit a key.** A provider key is typed by the learner in the app and kept only on the phone, encrypted. The
  team's test keys for debug builds and the release signing key live outside the repository (`~/.localingo/`), and
  `.gitignore` refuses key, keystore and model files.
- A debug APK may carry the team's test keys, so a debug APK is never shared. To build one without them (it then uses
  the Demo), set the Gradle property `localingo.testKeys` to `off`, for example
  `./gradlew assembleDebug -Plocalingo.testKeys=off`.
- Model files are downloaded by the app (from huggingface.co, each checked by its size and SHA-256); they are never
  part of the repository. The AI tests' local copies live in `AI_models/`, which git ignores.
- A new library, a new online provider or a new network host is a product decision.

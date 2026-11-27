# Localingo

An Android app (Kotlin) for adult language learners. It asks one daily question ("What did you try to say and
couldn't?"), learns the learner's recurring places, and uses language models to make practice that fits the learner's
week. Gallito, an animated rooster, is the guide. `docs/GLOSSARY.md` explains the app's own words.

## Modules

| Path | What it is |
|---|---|
| `AI_architecture/` | Gradle module `:AI_architecture`, package `com.localingo.ai`: the AI workflow in plain Kotlin (no Android). Tests in `src/test`; guide and chart in its `README.md`. |
| `core/` | Plain Kotlin (no Android): saved data and Gallito's rig engine (`com.localingo.model`), presenters and screen states (`com.localingo.controller`). Depends on `:AI_architecture`. |
| `app/` | The Android app (`com.localingo.view`), resources, prompts and small-model data (`src/main/assets/ai`), and debug-only Demo replies and sample learners (`src/debug/assets/ai`). Depends on `:core`. |
| `gallito3d/` | Not in the APK: Gallito's 3D model and the Python pipeline that writes his clips into `app/src/main/res/raw`. Change clips there, not in `res/raw` (see its `README.md`). |
| `AI_models/` | Local model files for the AI tests (git-ignored; `README.md` and `manifest.json` list them). |

Only `app/` imports `android.*`. `core` declares small interfaces (ports) for phone services, and `app` implements them.

Each screen has four parts: a state (plain data), a presenter (handles input), a screen (draws the state) and a
layout XML. Its words live in `res/values/strings_<feature>.xml`, with Spanish in `values-es/` and Chinese in
`values-zh/`.

## Build and test

- Open the root folder in Android Studio and run `app`. The app needs Android 12 or later.
- Debug build without provider test keys (it writes with the Demo): `./gradlew :app:assembleDebug -Plocalingo.testKeys=off`
- AI tests: `./gradlew :AI_architecture:test`. Use `-PaiTests=fast` to skip the tests that need local model files.
- Gallito's clips: `python3 gallito3d/build.py`. It rewrites the files in `app/src/main/res/raw`.

## Things to know

- Debug builds only: the Demo (scripted model replies), the sample learners and Developer options.
- Provider keys are typed by the learner and stored encrypted on the phone. Never commit a key.
  - Release signing reads `~/.localingo/keystore.properties`, or the file named by `LOCALINGO_KEYSTORE_PROPERTIES`.
  - A debug build may read test keys from `~/.localingo/test_keys/<provider>.txt`, or the folder named by `LOCALINGO_TEST_KEYS_DIR`.
- Network:
  - The internet is optional; offline, the small model and Gemma run on the phone.
  - Online, a writing step sends one request to the provider the learner chose (Groq, Google Gemini, OpenRouter).
  - Model downloads come from huggingface.co and are checked by size and SHA-256.
  - Only `UrlTransport` opens connections.
- The release asks for INTERNET, POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED, RECORD_AUDIO and VIBRATE.
- The only third-party library in the app is LiteRT-LM, which runs Gemma on the phone. The AI tests also use
  kotlin.test (JUnit 5) and LiteRT-LM's desktop build.
- Colors, sizes and text styles are theme tokens (`res/values/`, `docs/DESIGN.md`). Gallito's clips do not change with the theme.
- Supported languages, as app language, the learner's own language and the target language: English, Spanish and Chinese (Mandarin, Simplified).

## Documents

`docs/GLOSSARY.md` (terms), `docs/HOW_THE_APP_WORKS.md` (screens, AI steps, saved data, what leaves the phone),
`docs/SCREEN_FLOW.md`, `docs/DESIGN.md`, `docs/profile_fields.md`, `AI_architecture/README.md`, `gallito3d/README.md`.

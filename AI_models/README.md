# AI_models

The local models of the AI module. The tests in `AI_architecture/` run on them, and they are the app's default models
offline: the same files the phone downloads. Git ignores the model files; this README and `manifest.json` (the same
list, for the tests) are committed.

| File | Step | Size | SHA-256 | License | Source (huggingface.co) |
|---|---|---|---|---|---|
| `model.lpack` | understand (the small model) | 123,382,784 bytes | `7f9d05c3...91673e6` | MIT (based on intfloat/multilingual-e5-small) | `mdfeng/localingo-multilingual-e5-small-lpack` at commit `96b9752` |
| `gemma-4-E2B-it.litertlm` | conversation, translate, profile update, phrase set (and understand after a handover) | 2,588,147,712 bytes | `18193810...139a63c` | Apache-2.0 | `litert-community/gemma-4-E2B-it-litert-lm` at commit `1caa527` |
| `gemma-4-E4B-it.litertlm` (optional) | the same steps, to measure the larger Gemma: `-PaiGemmaModel=gemma-4-e4b` | 3,659,530,240 bytes | `0b2a8980...145bd52e0` | Apache-2.0 | `litert-community/gemma-4-E4B-it-litert-lm` at commit `e6a3892` |

The full addresses and checksums are in `manifest.json`; they are the catalog's own (`Catalog.kt`), and a test checks
that the two agree.

## Models measured, not in the app

Three small models were measured for the conversation and the translation. They are not in the app's catalog, so the
app never offers them. `manifest.json` lists them under `review_files` (each with a "removed" note), and a test checks
that each is pinned to a commit with its size and SHA-256.

| File | Size | SHA-256 | License | Source (huggingface.co) |
|---|---|---|---|---|
| `Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm` | 977,184,032 bytes | `2a72330b...1fc5de8` | Apache-2.0 | `litert-community/Qwen3-1.7B` at commit `c421cc3` |
| `LFM2.5-1.2B-Instruct_int4.litertlm` | 736,015,744 bytes | `e904729a...0e29425b` | LFM Open License v1.0: free only below 10 million USD of yearly revenue | `litert-community/LFM2.5-1.2B-Instruct` at commit `a63c1f2` |
| `Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm` | 343,490,560 bytes | `bf1aba9c...2ce83e0` | Apache-2.0 | `litert-community/Qwen3-0.6B` at commit `8d42ab5` |

The bench that ran them is `StepBench` (`AI_architecture/src/test/java/com/localingo/ai/prototype/`); it runs only
with `LOCALINGO_BENCH=1`, and it skips a model whose file is missing.

## Get the files

From the project folder (about 2.7 GB for the two default files; E4B is 3.7 GB more, and its address is in
`manifest.json`):

```bash
curl -L -o AI_models/model.lpack "https://huggingface.co/mdfeng/localingo-multilingual-e5-small-lpack/resolve/96b975209f2d093eac24d9d6efba02a33981cbaa/model.lpack"
```

```bash
curl -L -o AI_models/gemma-4-E2B-it.litertlm "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/1caa527c1e88b55f046fcd8d2b4265606680663d/gemma-4-E2B-it.litertlm"
```

The tests check each file by its size and SHA-256 the first time (the app's own check) and leave a `.verified` note
beside it. A test whose file is missing is skipped, with its name.

## What runs them

- `model.lpack`: the module's own Kotlin engine (`bert/`). Nothing to install.
- `gemma-4-E2B-it.litertlm`: LiteRT-LM, the app's engine. On a computer the tests use its desktop build
  (`litertlm-jvm`, a test-only library). No other app is needed, on the phone or here.

## Memory on the phone and the emulator

Each model of the catalog declares the phone memory it needs in all, when it is added (`memoryNeededMb` of its entry
in `AI_architecture/.../framework/Catalog.kt`, also `memory_needed_mb` in `manifest.json`), and the app offers a model
only on a phone with at least that much. The numbers are the model's published
peak while it writes on a phone's CPU, plus 1.5 GB for Android and the app:

| Model | Declared need | Phones that run it |
|---|---|---|
| `model.lpack` (small model) | 300 MB | every phone |
| `gemma-4-E2B-it.litertlm` | 3,300 MB (1.7 GB peak + 1.5 GB) | sold as 4 GB and up (Android reports about 3.6 GB) |
| `gemma-4-E4B-it.litertlm` | 4,900 MB (3.3 GB peak + 1.5 GB) | sold as 6 GB and up (Android reports about 5.5 GB) |

A new model gets its number when it is added; a measured number replaces a published one.

**To run Gemma on the emulator, give the virtual device at least 8 GB of RAM** (Android Studio: Device Manager > the
device > Edit > Advanced > RAM). The default of 2 GB refuses Gemma, and 8 GB leaves room for the emulator itself
.

How the app lets a learner see and manage the models on the phone is an open question for the team.

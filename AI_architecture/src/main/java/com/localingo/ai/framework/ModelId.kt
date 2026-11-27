package com.localingo.ai.framework

// ModelId.kt
//
// What this file does: it names a model the app may choose for a step (ModelId). A ModelId is a small value that can be
// saved in settings as text: "bert:<pack>", "online:<provider>:<model>", "phone:<file>" or "fake" (the Demo).
//
// How it fits: the app decides which model each step runs on and tells the facade (AiReadWrite.setModel); the module
// only runs what it is told. ModelRegistry turns a ModelId into something that runs (an understander or a writer) when
// a step starts, and lists every ModelId it knows with the reason one cannot run (ModelInfo.kt).

/**
 * A model the app may choose for a step. [text] is the form saved in settings and shown in records. A "sealed"
 * interface has a fixed list of kinds, the four classes below, so code that looks at a ModelId can handle every kind.
 */
sealed interface ModelId {
    val text: String

    /** The small understanding model (BERT) of the pack [packId]. Only the understanding step can use it. */
    data class Bert(val packId: String) : ModelId {
        override val text: String
            get() {
                return "bert:$packId"
            }
    }

    /** An online provider ([provider] is its key, for example "groq") with one of its [model]s and the learner's key. */
    data class Online(val provider: String, val model: String) : ModelId {
        override val text: String
            get() {
                return "online:$provider:$model"
            }
    }

    /** The language model on the phone, from the downloaded file of the catalog entry [sourceId]. */
    data class Phone(val sourceId: String) : ModelId {
        override val text: String
            get() {
                return "phone:$sourceId"
            }
    }

    /**
     * The Demo: scripted replies, no model, no key, no network. Only a debug build offers it. Its saved text is "fake",
     * as it has always been.
     */
    data object Demo : ModelId {
        override val text: String
            get() {
                return "fake"
            }
    }

    companion object {
        /** The ModelId that [text] stands for (the form of [ModelId.text]), or null when it is not one. */
        fun parse(text: String): ModelId? {
            if (text == "fake") {
                return Demo
            }
            // At most three parts: an online model's own name may contain ":" (it stays in the third part).
            val parts = text.split(":", limit = 3)
            if (parts.size == 2 && parts[0] == "bert" && parts[1].isNotBlank()) {
                return Bert(parts[1])
            }
            if (parts.size == 2 && parts[0] == "phone" && parts[1].isNotBlank()) {
                return Phone(parts[1])
            }
            if (parts.size == 3 && parts[0] == "online" && parts[1].isNotBlank() && parts[2].isNotBlank()) {
                return Online(parts[1], parts[2])
            }
            return null
        }
    }
}

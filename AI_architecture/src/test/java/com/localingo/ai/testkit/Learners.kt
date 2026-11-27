package com.localingo.ai.testkit

// Learners.kt
//
// What this file does: it reads the fictional learners the tests use, each as the profile the AI module is given.
// Two are the debug build's sample learners (Alex, Daniel); Mei (a Chinese speaker who learns Spanish), Sam (an English
// speaker who learns Japanese) and Lin (a Chinese speaker who learns English) are the tests' own. A debug build carries
// its own Mei and Lin, whose profiles are written in their own language (Chinese); the tests keep the copies they were
// written for, so their inputs never change with the samples. Sam left the app's samples when the app offered only
// English, Spanish and Chinese; the tests keep him for a script without spaces. Every one is
// invented: no real person's data is in a test.
//
// How it fits: a test asks for a learner by name (for example Learners.alex) and starts a run for them through
// TestModules. The files are in app/src/debug/assets/ai/samples/ and AI_architecture/src/test/resources/learners/.

import com.localingo.ai.framework.Profile
import java.io.File

/** The fictional learners of the tests. Each call reads the file again, so a test may change its copy freely. */
object Learners {

    /** Alex: speaks English, learns Mexican Spanish (A2), works as a line cook in a campus dining hall. */
    fun alex(): Profile {
        return read(File(ProjectFiles.appSamples, "alex_es_a2.json"))
    }

    /** Daniel: speaks English, learns the Puerto Rican Spanish of his family (a heritage speaker, B1). */
    fun daniel(): Profile {
        return read(File(ProjectFiles.appSamples, "daniel_es_heritage.json"))
    }

    /** Mei: speaks Mandarin Chinese, learns the Spanish of Spain (B1) during an exchange year. */
    fun mei(): Profile {
        return read(File(ProjectFiles.testLearners, "mei_es_b1.json"))
    }

    /** Sam: speaks English, learns Japanese (A1) in Tokyo. */
    fun sam(): Profile {
        return read(File(ProjectFiles.testLearners, "sam_ja_a1.json"))
    }

    /** Lin: speaks Mandarin Chinese, learns Canadian English (A2) in Vancouver. */
    fun lin(): Profile {
        return read(File(ProjectFiles.testLearners, "lin_en_a2.json"))
    }

    // Reads the profile in [file]. Throws when the file is missing or is not a profile, naming the file.
    private fun read(file: File): Profile {
        if (!file.isFile) {
            throw IllegalStateException("the learner file ${file.path} is missing")
        }
        return Profile.fromJson(file.readText(Charsets.UTF_8))
    }
}

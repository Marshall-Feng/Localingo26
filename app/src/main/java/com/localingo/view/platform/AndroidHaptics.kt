package com.localingo.view.platform

// AndroidHaptics.kt
//
// What this file does: it is the phone's vibrator for short feedback to the learner's own actions (a tap, a right
// answer, a wrong one, a finished round). The controller says WHICH pattern (Haptic); this file decides HOW IT FEELS,
// in one table (effectFor, a "when" with no "else", so a new pattern does not compile until it is given a feel). It
// uses the framework's Vibrator and VibrationEffect, no library. Each pattern is made, in this order, of (1)
// composition primitives when the motor supports them (crisp, tuned by the phone's maker), else (2) a predefined
// effect, else (3) a short waveform that every vibrator can play. The attributes say "touch feedback", so the phone's
// own setting for touch feedback and its intensity apply, as for any app's taps. A new play cancels the one that is
// still running, so feedback never queues up. All the numbers below are starting values, to be tuned on a real phone:
// the emulator's vibrator gives no feel.
//
// How it fits: this fills in the controller's Haptics port. The app services put the switch "Vibration" in front of it
// (GatedHaptics), so this class never reads the switch, and it is called only as the answer to the learner's action on
// a screen that is shown.

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.localingo.controller.core.Haptic
import com.localingo.controller.core.HapticSupport
import com.localingo.controller.core.Haptics

// The composition primitives of VibrationEffect.Composition, by the names the table below uses.
private const val P_CLICK: Int = VibrationEffect.Composition.PRIMITIVE_CLICK
private const val P_TICK: Int = VibrationEffect.Composition.PRIMITIVE_TICK
private const val P_LOW_TICK: Int = VibrationEffect.Composition.PRIMITIVE_LOW_TICK
private const val P_THUD: Int = VibrationEffect.Composition.PRIMITIVE_THUD
private const val P_SLOW_RISE: Int = VibrationEffect.Composition.PRIMITIVE_SLOW_RISE

// The repeat index of a waveform that plays once.
private const val NO_REPEAT: Int = -1

/** The phone's vibrator. */
class AndroidHaptics(context: Context) : Haptics {

    // The phone's main vibrator (the app needs Android 12 at least, so the manager is there); null only when the phone
    // gives none, which is the same as having no vibrator.
    private val vibrator: Vibrator? = mainVibrator(context)

    // One step of a composed pattern: a [primitive], how strong it is ([scale], 0 to 1), and the pause in milliseconds
    // before it ([delayMs], counted from the end of the one before).
    private class Step(val primitive: Int, val scale: Float, val delayMs: Int = 0)

    // Whether the phone has a vibrator, asked once: the phone's vibrator does not change while the app runs.
    private val hasVibrator: Boolean = vibratorExists()

    // Whether the motor plays the composed patterns, asked the first time it is needed and then kept (asking is a call
    // to the phone's vibrator service). Null until then.
    private var richAnswer: Boolean? = null

    // The phone's default vibrator, or null.
    private fun mainVibrator(context: Context): Vibrator? {
        val manager = context.applicationContext.getSystemService(VibratorManager::class.java)
        if (manager == null) {
            return null
        }
        return manager.defaultVibrator
    }

    // True when there is a vibrator and it says it can vibrate.
    private fun vibratorExists(): Boolean {
        val current = vibrator
        if (current == null) {
            return false
        }
        return current.hasVibrator()
    }

    // True when the motor is "rich": the table needs these primitives in the composed form; THUD has a fallback made of
    // two LOW_TICKs, so the motor is rich when it has THUD or LOW_TICK.
    private fun isRich(): Boolean {
        val known = richAnswer
        if (known != null) {
            return known
        }
        val rich = hasVibrator && has(P_TICK, P_CLICK, P_SLOW_RISE) && (has(P_THUD) || has(P_LOW_TICK))
        richAnswer = rich
        return rich
    }

    override fun support(): HapticSupport {
        if (!hasVibrator) {
            return HapticSupport.NONE
        }
        if (isRich()) {
            return HapticSupport.RICH
        }
        return HapticSupport.BASIC
    }

    override fun play(pattern: Haptic) {
        val current = vibrator
        if (current == null || !hasVibrator) {
            return
        }
        val effect = effectFor(pattern)
        // A new feedback replaces the one that is still running.
        current.cancel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android 13 and later: the usage "touch", so the phone's touch feedback setting and its intensity apply.
            current.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
        } else {
            // Android 12 has no such usage in the public API; "sonification" (user interface feedback) is the nearest
            // class of the audio attributes it accepts. That form is deprecated; "Suppress" keeps the compiler quiet.
            val builder = AudioAttributes.Builder()
            builder.setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            builder.setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            @Suppress("DEPRECATION")
            current.vibrate(effect, builder.build())
        }
    }

    // The table of patterns: how each one feels. One "when" over Haptic with no "else".
    private fun effectFor(pattern: Haptic): VibrationEffect {
        return when (pattern) {
            Haptic.TAP -> tapEffect()
            Haptic.SUCCESS -> successEffect()
            Haptic.ERROR -> errorEffect()
            Haptic.CELEBRATE -> celebrateEffect()
        }
    }

    // A light tick: a choice or a press.
    private fun tapEffect(): VibrationEffect {
        if (has(P_TICK)) {
            return compose(listOf(Step(P_TICK, 0.5f)))
        }
        if (predefined(VibrationEffect.EFFECT_TICK)) {
            return VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
        }
        // A waveform is pairs of (pause, pulse) in milliseconds. 10 ms is the shortest pulse that most motors still
        // make felt.
        return VibrationEffect.createWaveform(longArrayOf(0, 10), NO_REPEAT)
    }

    // A crisp double tick, rising: the second click is stronger and 60 ms after the first.
    private fun successEffect(): VibrationEffect {
        if (has(P_CLICK)) {
            return compose(listOf(Step(P_CLICK, 0.5f), Step(P_CLICK, 1.0f, 60)))
        }
        if (predefined(VibrationEffect.EFFECT_DOUBLE_CLICK)) {
            return VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK)
        }
        // 20 ms, a 60 ms pause, 30 ms.
        return VibrationEffect.createWaveform(longArrayOf(0, 20, 60, 30), NO_REPEAT)
    }

    // One heavier, low buzz, short and soft: a thud at 0.8; with no THUD, two low ticks at full strength, 80 ms apart.
    private fun errorEffect(): VibrationEffect {
        if (has(P_THUD)) {
            return compose(listOf(Step(P_THUD, 0.8f)))
        }
        if (has(P_LOW_TICK)) {
            return compose(listOf(Step(P_LOW_TICK, 1.0f), Step(P_LOW_TICK, 1.0f, 80)))
        }
        if (predefined(VibrationEffect.EFFECT_HEAVY_CLICK)) {
            return VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
        }
        // Two 60 ms pulses with an 80 ms pause: heavier than a tap, still short.
        return VibrationEffect.createWaveform(longArrayOf(0, 60, 80, 60), NO_REPEAT)
    }

    // A short rising pattern that ends in taps: a slow rise, then three clicks 80 ms apart (1.0, 0.8, 1.0).
    private fun celebrateEffect(): VibrationEffect {
        if (has(P_SLOW_RISE, P_CLICK)) {
            return compose(
                listOf(
                    Step(P_SLOW_RISE, 0.6f),
                    Step(P_CLICK, 1.0f, 80),
                    Step(P_CLICK, 0.8f, 80),
                    Step(P_CLICK, 1.0f, 80),
                ),
            )
        }
        // Predefined effects cannot be chained, so three 30 ms taps, 100 ms apart from start to start.
        return VibrationEffect.createWaveform(longArrayOf(0, 30, 70, 30, 70, 30), NO_REPEAT)
    }

    // True when the motor can play every one of [primitives] ("vararg": the caller lists one or more numbers).
    private fun has(vararg primitives: Int): Boolean {
        val current = vibrator
        if (current == null) {
            return false
        }
        // "*" passes the list on as separate numbers, as the framework's function wants them.
        return current.areAllPrimitivesSupported(*primitives)
    }

    // True when the phone says it plays the predefined [effect]. An answer of "unknown" is treated as no, so the
    // waveform is used.
    private fun predefined(effect: Int): Boolean {
        val current = vibrator
        if (current == null) {
            return false
        }
        // One answer for each effect asked about; no answer (or no list) counts as no. "IntArray?" lets the code test
        // for a missing list, as before, although Android says it always gives one.
        val answers: IntArray? = current.areEffectsSupported(effect)
        if (answers == null || answers.isEmpty()) {
            return false
        }
        return answers[0] == Vibrator.VIBRATION_EFFECT_SUPPORT_YES
    }

    // A composition of the primitives of [steps], one after the other.
    private fun compose(steps: List<Step>): VibrationEffect {
        val composition = VibrationEffect.startComposition()
        for (step in steps) {
            composition.addPrimitive(step.primitive, step.scale, step.delayMs)
        }
        return composition.compose()
    }
}

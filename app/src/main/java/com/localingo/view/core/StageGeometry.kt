package com.localingo.view.core

// StageGeometry.kt
//
// What this file does: it holds the measures of the living stage in one place: how much sky a screen's card leaves
// above it (where Gallito stands, and where the Clay shelf's top edge is), how far a card is from the window's edges,
// and how long a change takes. They come from the design reference: a tall stage on
// Today for a big Gallito, as in the original design, and the full stage on every other screen. The sizes themselves
// are the style work's tokens in dimens.xml (stage_tile_top_hero, stage_tile_top, stage_card_margin).
//
// Gallito's perch is here too: on Today he is big (about 240 dp, as in the original design) and stands left of the
// middle, with his question in a bubble beside him; on every other screen he is 164 dp when he stands and sits there
// drawn bigger, about 177 dp. He never
// stands under a key of the sky:
// the settings key is at the top right of every screen that has it, and a task's screens have the terminate key at the
// top left; so on a task's screens he stands in the middle, and on every other screen at the left. My data shows no
// Gallito (an app rule: he is away while the learner looks at their saved data).
//
// On a phone shorter than the emulator's (914 dp, where approved the stage) the sky and Gallito keep the share
// of the screen they have there: both scale with the phone's height. On a 640 dp phone Today's sky is about 210 dp and Gallito about 168 dp; elsewhere the sky is
// about 130 dp and Gallito about 115 dp standing, 124 dp seated. Taller phones keep the full sizes. Text and keys never
// scale with it: only the sky and Gallito do.
//
// How it fits: ScreenHost places the cards and moves the scene's shelf with these; StageScene and StageFrame move in
// step with CHANGE_MS; StageFrame stands Gallito on the perch.

import android.content.res.Resources
import com.localingo.R
import com.localingo.controller.core.Route
import com.localingo.controller.quick.terminateKeyShownOn

/** The measures of the living stage: sizes from dimens.xml, Gallito's perch in dp, the change in milliseconds. */
object StageGeometry {
    /** How long a change of screen takes (the cards, the shelf and the scene move together). */
    const val CHANGE_MS: Long = 420L

    /**
     * Gallito's size on Today and on the other screens on a phone at least REFERENCE_HEIGHT_DP tall: the diameter of
     * the disc he would have, in dp (perchFor scales it on a shorter phone).
     */
    const val HERO_GALLITO_DP: Float = 240f

    // On the other screens GALLITO_DP is his size when he stands (for a move, a walk, the hop): standing he is 172 dp
    // from the card's top edge to his comb's top, 184 dp with his nightcap, inside the 185 dp sky (stage_tile_top).
    const val GALLITO_DP: Float = 164f

    /**
     * How much lower he is drawn when he sits, in perch sizes (the diameter of his disc, as he is drawn seated): on
     * every perch but Today's he sits like a hen on a nest, his feet and the bottom of his body down in the card's top
     * edge. Measured on his 3D model: his body's
     * bottom is 87 canvas pixels above his feet, and he sinks 20 more into the edge (107 of the full-body canvas's 1000
     * pixels, which is 1.5441 perch sizes wide).
     */
    const val SEAT_DROP: Float = 0.165f

    /**
     * How much bigger he is drawn when he sits, as a share of his size: about 177 dp at GALLITO_DP, so the top of his comb is 156 dp above the
     * card's top edge, where it was when he stood at 150 dp. He grows a little as he settles (a hen fluffing up on her
     * nest) and is back to his size as he stands up.
     */
    const val SEAT_GROWTH: Float = 0.08f

    /**
     * Where he stands on the card's top edge, as a fraction of the card's width from its left edge: on Today, on every screen without the terminate key
     * (left, away from the settings key) and on a task's screens (the middle, between the terminate key at the top left
     * and the settings key at the top right).
     */
    const val HERO_PERCH_X: Float = 0.50f
    const val TAB_PERCH_X: Float = 0.24f
    const val PERCH_X: Float = 0.50f

    /**
     * Where his middle may be when he walks on the card's top edge while idle, as fractions of the card's width. On
     * Today he is big and stands between two keys, so he only shifts a little around the middle; on a screen without
     * the terminate key he stays in the left half, clear of the settings key at the right; on a task's screen he stays
     * near the middle, clear of both keys.
     */
    const val HERO_WALK_FROM: Float = 0.46f
    const val HERO_WALK_TO: Float = 0.54f
    const val TAB_WALK_FROM: Float = 0.15f
    const val TAB_WALK_TO: Float = 0.45f
    const val WALK_FROM: Float = 0.38f
    const val WALK_TO: Float = 0.62f

    /** The height of the phone the stage was approved on, in dp: on a phone this tall or taller nothing scales. */
    const val REFERENCE_HEIGHT_DP: Float = 914f

    /** The smallest the sky and Gallito get on a very short screen, as a share of their full size. */
    const val SMALLEST_SCALE: Float = 0.6f

    /**
     * How much the sky and Gallito are scaled on this phone, from [resources]: the phone's height over
     * REFERENCE_HEIGHT_DP, at most 1 (a tall phone keeps the full sizes) and at least SMALLEST_SCALE.
     */
    fun scaleFor(resources: Resources): Float {
        val height = resources.configuration.screenHeightDp.toFloat()
        // Before Android knows the screen's size, the full sizes are used.
        if (height <= 0f) {
            return 1f
        }
        var scale = height / REFERENCE_HEIGHT_DP
        if (scale > 1f) {
            scale = 1f
        }
        if (scale < SMALLEST_SCALE) {
            scale = SMALLEST_SCALE
        }
        return scale
    }

    /** True on a phone shorter than the one the stage was approved on (the sky and Gallito are scaled there). */
    fun isShortPhone(resources: Resources): Boolean {
        return scaleFor(resources) < 1f
    }

    /**
     * How far the card of the screen of [route] is from the top of the screen container, in pixels of [resources]:
     * the sky above it (Today's is taller, for a big Gallito and his own speech bubble), scaled with the phone's height.
     */
    fun cardTopFor(route: Route, resources: Resources): Int {
        var sky = resources.getDimension(R.dimen.stage_tile_top)
        if (route == Route.Today) {
            sky = resources.getDimension(R.dimen.stage_tile_top_hero)
            // On a short phone Today's sky is a little lower (still room for big Gallito with his nightcap), so its
            // card keeps the places on its first page.
            if (isShortPhone(resources)) {
                sky = resources.getDimension(R.dimen.stage_tile_top_hero_short)
            }
        }
        val scaled = sky * scaleFor(resources)
        return scaled.toInt()
    }

    /** How far a card is from the sides of the window and from the tab bar, in pixels of [resources]. */
    fun cardMargin(resources: Resources): Int {
        return resources.getDimensionPixelSize(R.dimen.stage_card_margin)
    }

    /**
     * Gallito's perch on the screen of [route], or null when he is not on that screen (My data). His size is scaled
     * with the phone's height, read from [resources].
     */
    fun perchFor(route: Route, resources: Resources): Perch? {
        if (route == Route.MyData) {
            return null
        }
        val scale = scaleFor(resources)
        if (route == Route.Today) {
            return Perch(HERO_PERCH_X, HERO_GALLITO_DP * scale, true, HERO_WALK_FROM, HERO_WALK_TO)
        }
        // A task's screen has the terminate key at the top left of the sky: he stands in the middle. Every other screen
        // has at most the settings key, at the top right: he stands at the left.
        if (terminateKeyShownOn(route)) {
            return Perch(PERCH_X, GALLITO_DP * scale, false, WALK_FROM, WALK_TO)
        }
        return Perch(TAB_PERCH_X, GALLITO_DP * scale, false, TAB_WALK_FROM, TAB_WALK_TO)
    }
}

/**
 * Where Gallito stands on a screen's card: at [x] (a fraction of the card's width) on its top edge, [sizeDp] big (the
 * diameter of the disc he would have). [speaks] is true on Today, where he is big and stands, and his question is in
 * the box at the top of Today's card.
 * When idle he may walk on the edge from [walkFrom] to [walkTo] (fractions of the card's width).
 */
class Perch(val x: Float, val sizeDp: Float, val speaks: Boolean, val walkFrom: Float, val walkTo: Float)

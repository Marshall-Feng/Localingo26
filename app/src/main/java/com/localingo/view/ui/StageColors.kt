package com.localingo.view.ui

// StageColors.kt
//
// What this file does: it holds the colors of the living stage's scene at one hour of the day: the sky, the sun, the
// clay clouds, the shelf, the ground and the little things on the shelf. There are three sets, morning, day and
// evening, read from colors.xml ("The living stage"); the white clouds, the pot, the leaves and the books are the same
// in all three.
//
// How it fits: StageSceneDrawable asks for the set of the phone's hour and draws with it.

import android.content.Context
import com.localingo.R

/**
 * The colors of the scene at one hour, as color values: the sky (top, middle, low), the sun, the clouds and their
 * ledges, the shelf (rim, front, ledge), the ground, and the things on the shelf.
 */
class StageColors(
    val skyTop: Int,
    val skyMid: Int,
    val skyLow: Int,
    val sun: Int,
    val cloud: Int,
    val cloudLedge: Int,
    val shelfRim: Int,
    val shelf: Int,
    val shelfLedge: Int,
    val ground: Int,
    val pot: Int,
    val potRim: Int,
    val leaf: Int,
    val leafDark: Int,
    val bookBottom: Int,
    val bookMiddle: Int,
    val bookTop: Int,
) {
    /** The three sets of colors, read from colors.xml with [context]. An "object" has one instance. */
    companion object {
        /** The morning's colors (5 to 10 o'clock): a peach sky. */
        fun morning(context: Context): StageColors {
            return make(context, R.color.stage_morning_sky_top, R.color.stage_morning_sky_mid,
                R.color.stage_morning_sky_low, R.color.stage_morning_sun, R.color.stage_morning_cloud_ledge,
                R.color.stage_morning_shelf_rim, R.color.stage_morning_shelf, R.color.stage_morning_shelf_ledge,
                R.color.stage_morning_ground)
        }

        /** The day's colors (11 to 16 o'clock): a pale blue sky. */
        fun day(context: Context): StageColors {
            return make(context, R.color.stage_day_sky_top, R.color.stage_day_sky_mid, R.color.stage_day_sky_low,
                R.color.stage_day_sun, R.color.stage_day_cloud_ledge, R.color.stage_day_shelf_rim,
                R.color.stage_day_shelf, R.color.stage_day_shelf_ledge, R.color.stage_day_ground)
        }

        /** The evening's colors (17 to 4 o'clock): an apricot sky. */
        fun evening(context: Context): StageColors {
            return make(context, R.color.stage_evening_sky_top, R.color.stage_evening_sky_mid,
                R.color.stage_evening_sky_low, R.color.stage_evening_sun, R.color.stage_evening_cloud_ledge,
                R.color.stage_evening_shelf_rim, R.color.stage_evening_shelf, R.color.stage_evening_shelf_ledge,
                R.color.stage_evening_ground)
        }

        // One set from the hour's own colors (given by their resource names) and the colors that stay the same at
        // every hour: the white clouds, the pot, the leaves and the books (blue, yellow and terracotta, the app's own).
        private fun make(
            context: Context,
            skyTop: Int,
            skyMid: Int,
            skyLow: Int,
            sun: Int,
            cloudLedge: Int,
            shelfRim: Int,
            shelf: Int,
            shelfLedge: Int,
            ground: Int,
        ): StageColors {
            return StageColors(
                skyTop = context.getColor(skyTop),
                skyMid = context.getColor(skyMid),
                skyLow = context.getColor(skyLow),
                sun = context.getColor(sun),
                cloud = context.getColor(R.color.card),
                cloudLedge = context.getColor(cloudLedge),
                shelfRim = context.getColor(shelfRim),
                shelf = context.getColor(shelf),
                shelfLedge = context.getColor(shelfLedge),
                ground = context.getColor(ground),
                pot = context.getColor(R.color.stage_pot),
                potRim = context.getColor(R.color.stage_pot_rim),
                leaf = context.getColor(R.color.stage_leaf),
                leafDark = context.getColor(R.color.stage_leaf_dark),
                bookBottom = context.getColor(R.color.gallito_disc),
                bookMiddle = context.getColor(R.color.goal),
                bookTop = context.getColor(R.color.accent),
            )
        }
    }
}

package com.localingo.view.ui

// TileHead.kt
//
// What this file does: it is the head of a Settings or My data tile (row_settings_tile.xml): the group's small icon
// and its title. The title stands beside the icon; when a word of the title does not fit on a line there, the icon
// goes above the title, which then has the tile's whole width, so a word is never broken in two (the language walk,
//: "Idio-ma de la app", "Estoy apren diendo"). The title is not hyphenated. Chinese, which breaks a line
// between any two characters, keeps the icon beside its title. When even the whole width is too narrow for a word,
// it says so (wordCut), and its TileGrid gives the tile a whole row.
//
// How it fits: row_settings_tile.xml puts the icon (group_icon) and the title (group_title) in it; SettingsScreen.kt
// and MyDataScreen.kt fill them as before. It only decides where the icon stands, each time the tile is measured.

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R

/**
 * The icon and the title of a tile, the title beside the icon or under it. "@JvmOverloads" makes the two constructors
 * Android uses (with and without [attrs], the attributes of a layout).
 */
class TileHead @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    /**
     * True when, at the last measure, a word of the title was too long for its line even with the icon above it: the
     * tile needs more width (TileGrid then gives it a whole row).
     */
    var wordCut: Boolean = false
        private set

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        wordCut = false
        // First the title beside the icon, as the tiles are designed.
        placeTitle(true)
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        // A word too long for its line there: the icon goes above and the title takes the whole width.
        val title = findViewById<TextView>(R.id.group_title)
        if (title != null && breaksInsideAWord(title)) {
            placeTitle(false)
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            // Still too long ("aprendiendo" on a narrow tile): the tile needs a wider place.
            if (breaksInsideAWord(title)) {
                wordCut = true
            }
        }
    }

    // Puts the title [beside] the icon (true) or under it (false). Only the fields of the layout parameters change, so
    // the measure under way is not asked for again.
    private fun placeTitle(beside: Boolean) {
        val title = findViewById<TextView>(R.id.group_title)
        if (title == null) {
            return
        }
        val params = title.layoutParams as LayoutParams
        if (beside) {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            params.width = 0
            params.weight = 1f
            params.marginStart = resources.getDimensionPixelSize(R.dimen.gap_s)
            params.topMargin = 0
        } else {
            orientation = VERTICAL
            gravity = Gravity.START
            params.width = LayoutParams.MATCH_PARENT
            params.weight = 0f
            params.marginStart = 0
            params.topMargin = resources.getDimensionPixelSize(R.dimen.gap_xs)
        }
    }

    // True when a line of [title], as it was just measured, ends inside a word: the word was too long for the line.
    // A line that ends at a space, or between two Chinese characters, ends between words.
    private fun breaksInsideAWord(title: TextView): Boolean {
        val layout = title.layout
        if (layout == null) {
            return false
        }
        val text = title.text
        for (line in 0 until layout.lineCount - 1) {
            val end = layout.getLineEnd(line)
            if (end <= 0 || end >= text.length) {
                continue
            }
            val before = text[end - 1]
            val after = text[end]
            // After a space or a hyphen of the words themselves ("Wi-Fi") a line may end.
            if (before.isWhitespace() || after.isWhitespace() || before == '-') {
                continue
            }
            if (Character.isIdeographic(before.code) || Character.isIdeographic(after.code)) {
                continue
            }
            return true
        }
        return false
    }
}

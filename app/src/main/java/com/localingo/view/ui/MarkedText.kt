package com.localingo.view.ui

// MarkedText.kt
//
// What this file does: it draws the keyword highlights of a text: it asks the core for the
// marks of a text and lays a color and a line over each one. A new phrase of this talk gets its color and a solid line
// under it, a phrase the learner keeps its color and a dotted line, a word of the language being learned inside the
// learner's own language its color and a slant (a dashed line in Chinese and Japanese, which are not slanted), and so
// does a keyword of the learned language in its own text (a question word, "you", "not"). Every mark keeps the text's
// width: no bold, no other font, no added letter, so a line never wraps longer. A screen reader reads the same words.
//
// The app's own words get one more mark, by hand: where a string names a button or a switch, its words are wrapped in
// <annotation mark="key"> in the string file, and appText draws them as a mention pressed into the page: the key's words color on the theme's pale key color, with a darker band
// along its top like a field, in the corners of that theme's key. Real keys stand up on a ledge; a mention sits lower
// than the text, so it reads as the name of a key and never as a key to press.
//
// How it fits: a screen calls targetText or ownText with the Highlights of its state (null when the learner turned
// "Highlight key words" off, and then the text comes back as it is) and puts the result in a TextView; it calls
// appText for a string that may name a key. The marks come from TextMarks.kt in core; the colors are the theme's mark_*
// colors, read through the screen's own (themed) context.

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.Annotation
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.style.CharacterStyle
import android.text.style.ForegroundColorSpan
import android.text.style.LineBackgroundSpan
import android.util.TypedValue
import com.localingo.R
import com.localingo.model.app.Highlights
import com.localingo.model.app.MarkRole
import com.localingo.model.app.TextMark
import com.localingo.model.app.ownLanguageMarks
import com.localingo.model.app.targetMarks
import com.localingo.view.core.App

/**
 * [text], written in the language being learned, with its marks drawn in, for a TextView of a screen with [context].
 * [isItem]: the text is itself one phrase (a phrase card), so only a kept phrase inside it is marked. With no
 * [highlights] (the switch is off) the text comes back as it is.
 */
fun targetText(context: Context, text: String, highlights: Highlights?, isItem: Boolean): CharSequence {
    if (highlights == null) {
        return text
    }
    return withMarks(context, text, targetMarks(text, highlights, isItem))
}

/**
 * [text], written in the learner's own language (a meaning, a tip, what Gallito understood), with the words of the
 * language being learned marked in it. With no [highlights] the text comes back as it is.
 */
fun ownText(context: Context, text: String, highlights: Highlights?): CharSequence {
    if (highlights == null) {
        return text
    }
    return withMarks(context, text, ownLanguageMarks(text, highlights))
}

/**
 * [whole], an app text that holds [part] (for example the line to say in quotes), with the marks of [part] (in the
 * language being learned) drawn where [part] sits in it. With no [highlights], or when [part] is not in [whole], the
 * text comes back as it is.
 */
fun targetTextInside(context: Context, whole: String, part: String, highlights: Highlights?): CharSequence {
    if (highlights == null || part.isEmpty()) {
        return whole
    }
    val at = whole.indexOf(part)
    if (at < 0) {
        return whole
    }
    // The marks of the part alone, moved to where the part starts.
    val moved = ArrayList<TextMark>()
    for (mark in targetMarks(part, highlights, false)) {
        moved.add(TextMark(mark.start + at, mark.end + at, mark.role))
    }
    return withMarks(context, whole, moved)
}

/**
 * [whole], an app text that holds [part] (a tip after "Tip: "), with the marks of [part] (in the learner's own language)
 * drawn where [part] sits in it. With no [highlights], or when [part] is not in [whole], the text comes back as it is.
 */
fun ownTextInside(context: Context, whole: String, part: String, highlights: Highlights?): CharSequence {
    if (highlights == null || part.isEmpty()) {
        return whole
    }
    val at = whole.indexOf(part)
    if (at < 0) {
        return whole
    }
    val moved = ArrayList<TextMark>()
    for (mark in ownLanguageMarks(part, highlights)) {
        moved.add(TextMark(mark.start + at, mark.end + at, mark.role))
    }
    return withMarks(context, whole, moved)
}

/**
 * [text] (a way to say a line, its pronunciation) slanted, so it never reads as the meaning under it; as it is when the
 * keyword colors are off ([highlights] null).
 */
fun slantedText(text: String, highlights: Highlights?): CharSequence {
    if (highlights == null || text.isEmpty()) {
        return text
    }
    val slanted = SpannableString(text)
    slanted.setSpan(SlantSpan(), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    return slanted
}

// [text] with a color and a line (or a slant) over each of [marks].
private fun withMarks(context: Context, text: String, marks: List<TextMark>): CharSequence {
    if (marks.isEmpty()) {
        return text
    }
    val density = context.resources.displayMetrics.density
    val marked = SpannableString(text)
    for (mark in marks) {
        // 1. The mark's color, from the learner's theme.
        val colorName = when (mark.role) {
            MarkRole.NEW_PHRASE -> R.color.mark_new
            MarkRole.KNOWN_PHRASE -> R.color.mark_known
            MarkRole.LANGUAGE_WORD -> R.color.mark_word
            // A keyword of the learned language (a question word, "you", "not") in that language's text.
            MarkRole.KEYWORD -> R.color.mark_word
        }
        val color = context.getColor(colorName)
        marked.setSpan(ForegroundColorSpan(color), mark.start, mark.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

        // 2. The cue that is not a color: a solid or dotted line, or a slant (a dashed line for Chinese and Japanese).
        val cue: Any = when (mark.role) {
            MarkRole.NEW_PHRASE -> MarkLineSpan(color, LineKind.SOLID, density)
            MarkRole.KNOWN_PHRASE -> MarkLineSpan(color, LineKind.DOTTED, density)
            MarkRole.LANGUAGE_WORD, MarkRole.KEYWORD -> {
                if (hasChineseOrJapanese(text.substring(mark.start, mark.end))) {
                    MarkLineSpan(color, LineKind.DASHED, density)
                } else {
                    SlantSpan()
                }
            }
        }
        marked.setSpan(cue, mark.start, mark.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    return marked
}

// True when [text] has a Chinese character or Japanese kana.
private fun hasChineseOrJapanese(text: String): Boolean {
    var index = 0
    while (index < text.length) {
        val codePoint = text.codePointAt(index)
        val script = Character.UnicodeScript.of(codePoint)
        if (script == Character.UnicodeScript.HAN || script == Character.UnicodeScript.HIRAGANA ||
            script == Character.UnicodeScript.KATAKANA) {
            return true
        }
        index = index + Character.charCount(codePoint)
    }
    return false
}

/** The three kinds of line under a mark. */
enum class LineKind { SOLID, DOTTED, DASHED }

/**
 * A line of [color] under the letters of its span, of the [kind] given, sized for a screen of [density] (pixels per
 * dp). It is drawn behind the text, line by line, so a mark that wraps gets a line on each of its lines; it measures the
 * letters with the TextView's own paint, so it fits text that is written left to right in one size.
 */
class MarkLineSpan(color: Int, kind: LineKind, private val density: Float) : LineBackgroundSpan {

    // The pen of the line: its color, its thickness and its pattern.
    private val pen: Paint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        pen.color = color
        pen.style = Paint.Style.STROKE
        when (kind) {
            LineKind.SOLID -> {
                pen.strokeWidth = 2f * density
            }
            LineKind.DOTTED -> {
                // Round dots: a very short dash with round ends, every 4 dp.
                pen.strokeWidth = 2f * density
                pen.strokeCap = Paint.Cap.ROUND
                pen.pathEffect = DashPathEffect(floatArrayOf(0.1f, 4f * density), 0f)
            }
            LineKind.DASHED -> {
                pen.strokeWidth = 1.5f * density
                pen.pathEffect = DashPathEffect(floatArrayOf(4f * density, 3f * density), 0f)
            }
        }
    }

    override fun drawBackground(
        canvas: Canvas,
        paint: Paint,
        left: Int,
        right: Int,
        top: Int,
        baseline: Int,
        bottom: Int,
        text: CharSequence,
        start: Int,
        end: Int,
        lineNumber: Int,
    ) {
        if (text !is Spanned) {
            return
        }
        // 1. The part of the mark that is on this line of the text.
        var from = text.getSpanStart(this)
        var to = text.getSpanEnd(this)
        if (from < start) {
            from = start
        }
        if (to > end) {
            to = end
        }
        // A space where the line wraps is not underlined.
        while (to > from && Character.isWhitespace(text[to - 1])) {
            to = to - 1
        }
        if (from >= to) {
            return
        }
        // 2. Where those letters are on the line, measured from the line's start, and the line 3 dp under the baseline.
        val startX = left + paint.measureText(text, start, from)
        val endX = left + paint.measureText(text, start, to)
        val lineY = baseline + 3f * density
        canvas.drawLine(startX, lineY, endX, lineY, pen)
    }
}

/**
 * Slanted letters, for a word of the language being learned inside the learner's own language. Only the drawing is
 * slanted, so the letters keep their width.
 */
class SlantSpan : CharacterStyle() {
    override fun updateDrawState(paint: TextPaint) {
        paint.textSkewX = -0.22f
    }
}

/**
 * The app's words of the string [resourceId], in the words of [context], with every button or switch the string names
 * (its <annotation mark="key"> in the string file) drawn as a mention. With "Highlight key words" off, the words come
 * back with no mark; the words themselves never change.
 */
fun appText(context: Context, resourceId: Int): CharSequence {
    val words = context.getText(resourceId)
    if (!highlightsOn(context) || words !is Spanned) {
        return words.toString()
    }
    // 1. Every annotation of the string that marks a key.
    val annotations = words.getSpans(0, words.length, Annotation::class.java)
    val marked = SpannableString(words.toString())
    val color = context.getColor(R.color.mark_key)
    val fill = context.getColor(R.color.accent_soft)
    val band = context.getColor(R.color.mark_key_band)
    val density = context.resources.displayMetrics.density
    for (annotation in annotations) {
        if (annotation.key != "mark" || annotation.value != "key") {
            continue
        }
        val start = words.getSpanStart(annotation)
        val end = words.getSpanEnd(annotation)
        // 2. Its color, and the sunk label behind it.
        marked.setSpan(ForegroundColorSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        marked.setSpan(MentionSpan(fill, band, keyCornerOf(context), density), start, end,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    return marked
}

// True while the learner's "Highlight key words" is on (and when the app's data is not open yet, its default).
private fun highlightsOn(context: Context): Boolean {
    val app = context.applicationContext
    if (app is App) {
        val services = app.services
        if (services != null) {
            return services.store.settings.highlights
        }
    }
    return true
}

// The corner of the theme's keys in pixels (keyCornerA), or 0 when the theme sets none.
private fun keyCornerOf(context: Context): Float {
    val value = TypedValue()
    if (!context.theme.resolveAttribute(R.attr.keyCornerA, value, true)) {
        return 0f
    }
    return value.getDimension(context.resources.displayMetrics)
}

/**
 * A label sunk into the page behind the letters of its span: [fill] (the theme's pale key color) with a band of [band]
 * along its top, like a field, in the corners of the theme's keys ([keyCorner], pixels; the label uses as much of it as
 * its height allows), sized for a screen of [density]. Drawn behind the text on each line, reaching 2 dp past the
 * letters into the spaces beside them, so the text keeps its width.
 */
class MentionSpan(
    fill: Int,
    band: Int,
    private val keyCorner: Float,
    private val density: Float,
) : LineBackgroundSpan {

    // The pens of the label and of its band.
    private val fillPen: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bandPen: Paint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        fillPen.color = fill
        fillPen.style = Paint.Style.FILL
        bandPen.color = band
        bandPen.style = Paint.Style.FILL
    }

    override fun drawBackground(
        canvas: Canvas,
        paint: Paint,
        left: Int,
        right: Int,
        top: Int,
        baseline: Int,
        bottom: Int,
        text: CharSequence,
        start: Int,
        end: Int,
        lineNumber: Int,
    ) {
        if (text !is Spanned) {
            return
        }
        // 1. The part of the mention on this line, without a space where the line wraps.
        var from = text.getSpanStart(this)
        var to = text.getSpanEnd(this)
        if (from < start) {
            from = start
        }
        if (to > end) {
            to = end
        }
        while (to > from && Character.isWhitespace(text[to - 1])) {
            to = to - 1
        }
        if (from >= to) {
            return
        }
        // 2. The label: from the top of the letters to just under the baseline, 2 dp past the letters on each side.
        val outside = 2f * density
        val box = RectF(
            left + paint.measureText(text, start, from) - outside,
            baseline + paint.ascent(),
            left + paint.measureText(text, start, to) + outside,
            baseline + paint.descent(),
        )
        var corner = keyCorner * 0.45f
        if (corner > box.height() / 2f) {
            corner = box.height() / 2f
        }
        canvas.drawRoundRect(box, corner, corner, fillPen)

        // 3. The darker band along its top, 2 dp, kept inside the label's corners: the label looks pressed in.
        canvas.save()
        val shape = Path()
        shape.addRoundRect(box, corner, corner, Path.Direction.CW)
        canvas.clipPath(shape)
        canvas.drawRect(box.left, box.top, box.right, box.top + 2f * density, bandPen)
        canvas.restore()
    }
}

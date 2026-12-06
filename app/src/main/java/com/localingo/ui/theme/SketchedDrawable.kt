package com.localingo.ui.theme

// ui/theme/SketchedDrawable.kt
//
// Theme plumbing: how Compose reads the XML themes; treat as a black box. A page never needs to open ui/theme/: it
// reads its text styles with rememberAppText(), a color with colorResource(R.color.<name>), and draws with the
// parts of ui/ (ClayKey, Card, Chip, ...). Every color, font and shape itself lives in res/values/theme_*.xml.
//
// What this file does: it draws another drawable (a key, a card, a chip) and then sketches over it by hand, the look of
// the Notebook theme: a slightly wobbly ink outline drawn twice (a firm line and a light pencil line beside it), and
// pencil hatching in the band at the bottom where other themes draw a ledge. Its second kind, "underline" (a
// hand-drawn wavy line under a quiet key's words), is Notebook's quiet key (notebook_quiet.xml). The wobble is the same
// every time for a part of the same size (it comes from a fixed seed), so nothing shimmers. The ink is the theme's
// text color.
//
// How it fits: Notebook's drawables (res/drawable/notebook_*.xml) are written as this class around the usual drawables
// (bg_button_*, bg_card, bg_chip, ...); the Notebook theme (theme_notebook.xml) names them in its shape attributes
// (keyMainBackground, cardBackground, ...), so the other themes never use it. Compose paints them through
// ThemeDrawables.kt. Android makes it from the XML (a drawable class of the app, named by its full name), so it has an
// empty constructor and reads its values in inflate.

import android.content.res.Resources
import android.content.res.TypedArray
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import com.localingo.R
import org.xmlpull.v1.XmlPullParser
import java.util.Random
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** A drawable that draws the drawable inside it, then a hand-drawn outline and pencil hatching (or an underline). */
class SketchedDrawable : Drawable(), Drawable.Callback {

    // The drawable inside, what to sketch (KIND_OUTLINE or KIND_UNDERLINE), the corner of the outline and the height of
    // the bottom band that is hatched, in pixels.
    private var inside: Drawable? = null
    private var kind: Int = KIND_OUTLINE
    private var corner: Float = 0f
    private var band: Float = 0f

    // One dp in pixels, and the ink (the theme's text color).
    private var dp: Float = 1f
    private var ink: Int = Color.BLACK

    // The pens: the firm line, the light pencil line, and the hatching.
    private val firmPen: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pencilPen: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hatchPen: Paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // The shapes, made again when the size changes (so painting makes no new objects).
    private val firmPath: Path = Path()
    private val pencilPath: Path = Path()
    private val hatchPath: Path = Path()

    // Whether the part can be used now (a part that cannot is sketched lighter).
    private var enabled: Boolean = true

    // Every pen draws lines (not filled shapes) with round ends and round corners, as a pen on paper does.
    init {
        val pens: List<Paint> = listOf(firmPen, pencilPen, hatchPen)
        for (pen in pens) {
            pen.style = Paint.Style.STROKE
            pen.strokeCap = Paint.Cap.ROUND
            pen.strokeJoin = Paint.Join.ROUND
        }
    }

    /**
     * Reads the drawable inside (android:drawable), the kind (app:sketch), the outline's corner (app:sketchCorner) and
     * the hatched band (app:sketchBand) from the XML; the ink comes from the theme [theme] when it is given, else later
     * (applyTheme).
     */
    override fun inflate(resources: Resources, parser: XmlPullParser, attrs: AttributeSet, theme: Resources.Theme?) {
        super.inflate(resources, parser, attrs, theme)
        dp = resources.displayMetrics.density
        // The values as the XML writes them, resolved through the theme when there is one.
        val values: TypedArray
        if (theme != null) {
            values = theme.obtainStyledAttributes(attrs, R.styleable.SketchedDrawable, 0, 0)
        } else {
            values = resources.obtainAttributes(attrs, R.styleable.SketchedDrawable)
        }
        try {
            kind = values.getInt(R.styleable.SketchedDrawable_sketch, KIND_OUTLINE)
            corner = values.getDimension(R.styleable.SketchedDrawable_sketchCorner, 0f)
            band = values.getDimension(R.styleable.SketchedDrawable_sketchBand, 0f)
            val child: Drawable? = values.getDrawable(R.styleable.SketchedDrawable_android_drawable)
            if (child != null) {
                child.callback = this
                inside = child
            }
        } finally {
            values.recycle()
        }
        if (theme != null) {
            readInk(theme)
        }
    }

    // The ink is the theme's text color: read from [theme] (the attribute "text" of attrs_colors.xml).
    private fun readInk(theme: Resources.Theme) {
        val values: TypedArray = theme.obtainStyledAttributes(intArrayOf(R.attr.text))
        try {
            ink = values.getColor(0, Color.BLACK)
        } finally {
            values.recycle()
        }
        setPens()
    }

    // The pens' colors and widths: the firm line strong, the pencil line light, the hatching in between; all lighter for
    // a part that cannot be used.
    private fun setPens() {
        var firm: Int = 235
        var pencil: Int = 110
        var hatch: Int = 130
        if (!enabled) {
            firm = 90
            pencil = 40
            hatch = 50
        }
        firmPen.color = withAlpha(ink, firm)
        firmPen.strokeWidth = 1.6f * dp
        pencilPen.color = withAlpha(ink, pencil)
        pencilPen.strokeWidth = 0.9f * dp
        hatchPen.color = withAlpha(ink, hatch)
        hatchPen.strokeWidth = 1f * dp
    }

    // [color] with its opacity set to [alpha] (0 to 255): the low 24 bits are the color, the top 8 its opacity.
    private fun withAlpha(color: Int, alpha: Int): Int {
        return (color and 0x00FFFFFF) or (alpha shl 24)
    }

    // Android may make the drawable first without a theme and give it the theme afterwards: the ink and the colors of
    // the drawable inside come from it.
    override fun canApplyTheme(): Boolean {
        return true
    }

    override fun applyTheme(theme: Resources.Theme) {
        super.applyTheme(theme)
        readInk(theme)
        val child: Drawable? = inside
        if (child != null && child.canApplyTheme()) {
            child.applyTheme(theme)
        }
    }

    // The drawable inside fills the bounds; the sketch's shapes are made again for the new size.
    override fun onBoundsChange(bounds: Rect) {
        val child: Drawable? = inside
        if (child != null) {
            child.bounds = bounds
        }
        makeShapes(bounds)
    }

    // Makes the outline (twice, with two seeds), the hatching and the underline for [box].
    private fun makeShapes(box: Rect) {
        firmPath.reset()
        pencilPath.reset()
        hatchPath.reset()
        if (box.isEmpty) {
            return
        }
        // The same size gives the same wobble, so a part looks the same every time it is drawn.
        val seed: Long = box.width().toLong() * 7919L + box.height().toLong()
        val left: Float = box.left + 1.5f * dp
        val top: Float = box.top + 1.5f * dp
        val right: Float = box.right - 1.5f * dp
        if (kind == KIND_UNDERLINE) {
            // A wavy line under the words, a little shorter than the button.
            val y: Float = box.bottom - 10f * dp
            wavyLine(firmPath, left + 14f * dp, right - 14f * dp, y, Random(seed))
            return
        }
        // The outline goes around the face (the part above the band).
        val bottom: Float = box.bottom - band - 1f * dp
        wobblyBox(firmPath, left, top, right, bottom, 0f, Random(seed))
        wobblyBox(pencilPath, left, top, right, bottom, 0.7f * dp, Random(seed + 1))
        // The hatching: short slanted strokes in the band under the face, from a little after the corner to the end.
        if (band > 0f) {
            val bandTop: Float = bottom
            val bandBottom: Float = box.bottom - 0.5f * dp
            var x: Float = left + min(corner, (bottom - top) / 2f) / 2f
            while (x < right) {
                hatchPath.moveTo(x, bandBottom)
                hatchPath.lineTo(x + (bandBottom - bandTop), bandTop)
                x = x + 3.5f * dp
            }
        }
    }

    // Makes [path] a rounded box from ([left], [top]) to ([right], [bottom]), its sides drawn as a few short strokes
    // that each move a little sideways ([random]), moved by [shift] to the right and down (the pencil line beside the
    // firm one). It ends a little past where it began, as a hand does.
    private fun wobblyBox(path: Path, left: Float, top: Float, right: Float, bottom: Float, shift: Float, random: Random) {
        val round: Float = min(corner, min(right - left, bottom - top) / 2f)
        val boxLeft: Float = left + shift
        val boxTop: Float = top + shift
        val boxRight: Float = right + shift
        val boxBottom: Float = bottom + shift
        path.moveTo(boxLeft + round, boxTop + jitter(random))
        wobblySide(path, boxLeft + round, boxTop, boxRight - round, boxTop, random)
        path.quadTo(boxRight, boxTop, boxRight + jitter(random), boxTop + round)
        wobblySide(path, boxRight, boxTop + round, boxRight, boxBottom - round, random)
        path.quadTo(boxRight, boxBottom, boxRight - round, boxBottom + jitter(random))
        wobblySide(path, boxRight - round, boxBottom, boxLeft + round, boxBottom, random)
        path.quadTo(boxLeft, boxBottom, boxLeft + jitter(random), boxBottom - round)
        wobblySide(path, boxLeft, boxBottom - round, boxLeft, boxTop + round, random)
        path.quadTo(boxLeft, boxTop, boxLeft + round + 4f * dp, boxTop + jitter(random))
    }

    // Adds a straight side from ([fromX], [fromY]) to ([toX], [toY]) to [path] as strokes about 9 dp long, each end
    // moved a little sideways at random.
    private fun wobblySide(path: Path, fromX: Float, fromY: Float, toX: Float, toY: Float, random: Random) {
        val length: Float = max(abs(toX - fromX), abs(toY - fromY))
        val steps: Int = max(2, (length / (9f * dp)).toInt())
        for (step in 1..steps) {
            val share: Float = step.toFloat() / steps
            var x: Float = fromX + (toX - fromX) * share
            var y: Float = fromY + (toY - fromY) * share
            // Sideways is across the side: up and down on a level side, left and right on an upright one.
            if (fromY == toY) {
                y = y + jitter(random)
            } else {
                x = x + jitter(random)
            }
            path.lineTo(x, y)
        }
    }

    // A small sideways move, at most about 0.7 dp either way.
    private fun jitter(random: Random): Float {
        return (random.nextFloat() - 0.5f) * 1.4f * dp
    }

    // Makes [path] a gentle wave from [fromX] to [toX] around the height [y], as a quick pen line.
    private fun wavyLine(path: Path, fromX: Float, toX: Float, y: Float, random: Random) {
        if (toX <= fromX) {
            return
        }
        path.moveTo(fromX, y + jitter(random))
        val waveLength: Float = 14f * dp
        var x: Float = fromX
        var up: Boolean = true
        while (x < toX) {
            val nextX: Float = min(x + waveLength, toX)
            var bend: Float = 1.6f * dp
            if (!up) {
                bend = -bend
            }
            path.quadTo((x + nextX) / 2f, y - bend, nextX, y + jitter(random) / 2f)
            x = nextX
            up = !up
        }
    }

    /** Draws the drawable inside, then the hatching and the two outlines (or the underline). */
    override fun draw(canvas: Canvas) {
        val child: Drawable? = inside
        if (child != null) {
            child.draw(canvas)
        }
        canvas.drawPath(hatchPath, hatchPen)
        canvas.drawPath(pencilPath, pencilPen)
        canvas.drawPath(firmPath, firmPen)
    }

    /** The shape of the part, from the drawable inside. Compose draws no shadow from it; Android may still ask. */
    override fun getOutline(outline: Outline) {
        val child: Drawable? = inside
        if (child != null) {
            child.getOutline(outline)
        }
    }

    // The state goes to the drawable inside; a part that cannot be used is sketched lighter.
    override fun isStateful(): Boolean {
        return true
    }

    override fun onStateChange(state: IntArray): Boolean {
        var nowEnabled: Boolean = false
        for (entry in state) {
            if (entry == android.R.attr.state_enabled) {
                nowEnabled = true
            }
        }
        var changed: Boolean = false
        if (nowEnabled != enabled) {
            enabled = nowEnabled
            setPens()
            changed = true
        }
        val child: Drawable? = inside
        if (child != null && child.setState(state)) {
            changed = true
        }
        return changed
    }

    override fun jumpToCurrentState() {
        val child: Drawable? = inside
        if (child != null) {
            child.jumpToCurrentState()
        }
    }

    /** The padding of the drawable inside (the parts of ui/ set their own room inside, so Compose never asks). */
    override fun getPadding(padding: Rect): Boolean {
        val child: Drawable? = inside
        if (child == null) {
            return false
        }
        return child.getPadding(padding)
    }

    override fun getIntrinsicWidth(): Int {
        val child: Drawable? = inside
        if (child == null) {
            return -1
        }
        return child.intrinsicWidth
    }

    override fun getIntrinsicHeight(): Int {
        val child: Drawable? = inside
        if (child == null) {
            return -1
        }
        return child.intrinsicHeight
    }

    override fun setAlpha(alpha: Int) {
        val child: Drawable? = inside
        if (child != null) {
            child.alpha = alpha
        }
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        val child: Drawable? = inside
        if (child != null) {
            child.colorFilter = colorFilter
        }
    }

    @Deprecated("Deprecated in Android; kept because Drawable still asks for it.")
    override fun getOpacity(): Int {
        return PixelFormat.TRANSLUCENT
    }

    override fun mutate(): Drawable {
        val child: Drawable? = inside
        if (child != null) {
            child.mutate()
        }
        return this
    }

    // The drawable inside asks to be drawn again (a state change): this one is drawn again.
    override fun invalidateDrawable(who: Drawable) {
        invalidateSelf()
    }

    override fun scheduleDrawable(who: Drawable, what: Runnable, time: Long) {
        scheduleSelf(what, time)
    }

    override fun unscheduleDrawable(who: Drawable, what: Runnable) {
        unscheduleSelf(what)
    }

    // The two kinds of sketch, the values of app:sketch (attrs_shapes.xml).
    private companion object {
        const val KIND_OUTLINE: Int = 0
        const val KIND_UNDERLINE: Int = 1
    }
}

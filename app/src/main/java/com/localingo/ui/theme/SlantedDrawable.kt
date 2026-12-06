package com.localingo.ui.theme

// ui/theme/SlantedDrawable.kt
//
// Theme plumbing: how Compose reads the XML themes; treat as a black box. A page never needs to open ui/theme/: it
// reads its text styles with rememberAppText(), a color with colorResource(R.color.<name>), and draws with the
// parts of ui/ (ClayKey, Card, Chip, ...). Every color, font and shape itself lives in res/values/theme_*.xml.
//
// What this file does: it draws another drawable (a key: its face, its ledge, its states) leaning forward, as a
// parallelogram, the look of the Comic theme's keys. The lean is the same at any width, because it is a share of the
// key's height (slant 0.18: the top edge sits 18 percent of the height to the right of the bottom edge). The key is made
// narrower by that lean, so the slanted shape stays inside the key's box and nothing is cut. Only the drawable leans:
// ClayKey draws the key's words over it, upright.
//
// How it fits: Comic's key drawables (res/drawable/comic_key_*.xml) are written as this class around the usual key
// drawables, with app:slant; the Comic theme (theme_comic.xml) names them in its key attributes (keyMainBackground,
// ...); ClayKey paints them through ThemeDrawables.kt. Android makes it from the XML (a drawable class of the app,
// named by its full name), so it has an empty constructor and reads its two values in inflate.

import android.content.res.Resources
import android.content.res.TypedArray
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import com.localingo.R
import org.xmlpull.v1.XmlPullParser

/** A drawable that draws the drawable inside it leaning forward by [slant] (a share of its height). */
class SlantedDrawable : Drawable(), Drawable.Callback {

    // The drawable that is drawn leaning (a key's state list), and how far it leans.
    private var inside: Drawable? = null
    private var slant: Float = 0f

    /**
     * Reads the drawable inside (android:drawable) and the lean (app:slant) from the XML. The theme [theme] resolves the
     * colors of the drawable inside; it is given when a themed context reads the drawable (ThemeDrawables.kt).
     */
    override fun inflate(resources: Resources, parser: XmlPullParser, attrs: AttributeSet, theme: Resources.Theme?) {
        super.inflate(resources, parser, attrs, theme)
        // The values as the XML writes them, resolved through the theme when there is one.
        val values: TypedArray
        if (theme != null) {
            values = theme.obtainStyledAttributes(attrs, R.styleable.SlantedDrawable, 0, 0)
        } else {
            values = resources.obtainAttributes(attrs, R.styleable.SlantedDrawable)
        }
        try {
            slant = values.getFloat(R.styleable.SlantedDrawable_slant, 0f)
            val child: Drawable? = values.getDrawable(R.styleable.SlantedDrawable_android_drawable)
            if (child != null) {
                child.callback = this
                inside = child
            }
        } finally {
            values.recycle()
        }
    }

    // Android may make the drawable first without a theme and give it the theme afterwards (applyTheme); the colors of
    // the key inside come from the theme, so the theme is passed on to it, or they would stay unresolved.
    override fun canApplyTheme(): Boolean {
        val child: Drawable? = inside
        if (child == null) {
            return false
        }
        return child.canApplyTheme()
    }

    override fun applyTheme(theme: Resources.Theme) {
        super.applyTheme(theme)
        val child: Drawable? = inside
        if (child != null && child.canApplyTheme()) {
            child.applyTheme(theme)
        }
    }

    // How far, in pixels, the top edge leans to the right of the bottom edge, for a height of [height].
    private fun leanOf(height: Int): Float {
        return height * slant
    }

    // The drawable inside fills the bounds, made narrower by the lean on each side, so the leaning shape stays inside.
    override fun onBoundsChange(bounds: Rect) {
        val child: Drawable? = inside
        if (child == null) {
            return
        }
        val half: Int = (leanOf(bounds.height()) / 2f).toInt()
        child.setBounds(bounds.left + half, bounds.top, bounds.right - half, bounds.bottom)
    }

    /** Draws the drawable inside, leaning: a skew around the middle of the bounds. */
    override fun draw(canvas: Canvas) {
        val child: Drawable? = inside
        if (child == null) {
            return
        }
        val box: Rect = bounds
        val middleX: Float = box.exactCenterX()
        val middleY: Float = box.exactCenterY()
        // The skew moves each row to the right by its distance above the middle times the slant: the top leans right.
        canvas.save()
        canvas.translate(middleX, middleY)
        canvas.skew(-slant, 0f)
        canvas.translate(-middleX, -middleY)
        child.draw(canvas)
        canvas.restore()
    }

    /**
     * The key's outline, the same parallelogram as the key. Compose draws no shadow from it; it is kept because Android
     * may ask a drawable for its outline.
     */
    override fun getOutline(outline: Outline) {
        val box: Rect = bounds
        if (box.isEmpty) {
            return
        }
        val lean: Float = leanOf(box.height())
        val shape: Path = Path()
        shape.moveTo(box.left + lean, box.top.toFloat())
        shape.lineTo(box.right.toFloat(), box.top.toFloat())
        shape.lineTo(box.right - lean, box.bottom.toFloat())
        shape.lineTo(box.left.toFloat(), box.bottom.toFloat())
        shape.close()
        outline.setPath(shape)
        outline.alpha = 1f
    }

    // The state (pressed, cannot be used) goes to the drawable inside, which picks its look from it.
    override fun isStateful(): Boolean {
        val child: Drawable? = inside
        if (child == null) {
            return false
        }
        return child.isStateful
    }

    override fun onStateChange(state: IntArray): Boolean {
        val child: Drawable? = inside
        if (child == null) {
            return false
        }
        return child.setState(state)
    }

    override fun jumpToCurrentState() {
        val child: Drawable? = inside
        if (child != null) {
            child.jumpToCurrentState()
        }
    }

    /** The padding of the drawable inside (ClayKey sets its own room inside, so Compose never asks for it). */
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
}

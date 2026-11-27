package com.localingo.view.ui

// StageSceneDrawable.kt
//
// What this file does: it paints the one scene that every screen floats over (the chosen design "C. Living stage" and
// its scene "Clay shelf"): a sky with a clay sun and clay clouds, and a sand shelf made of the same clay as
// the app's keys, with a pot and some books on it, and the ground under the shelf. It only paints: where the shelf's
// top edge is and how far the scene has slid sideways are given to it, and the colors follow the phone's clock
// (morning, day, evening). The things on the shelf slide at full speed and the clouds at half speed, and both repeat,
// so a slide never shows an edge; the sun is far away and stays put.
//
// How it fits: StageScene (view/core) sets it as its background and owns the motion: on every change of screen it
// calls setStageLine (the shown card's top edge, where Gallito stands) and setSlide, and refreshTimeOfDay when the
// scene is shown again. The colors are in StageColors.kt and colors.xml, the sizes in dimens.xml ("The living stage");
// the drawing's own small measures (where a cloud or a book sits) are at the end of this file.
//
// Each learner theme paints its own kind of scene (the theme's sceneKind): Clay's as above; Night's moon and stars;
// Galaxy's ringed planet, stars and a soft glow; Comic's starburst sun, black outlines and halftone dots; Notebook's
// lined paper with a red margin, a doodled sun, outlined clouds and a ruler for a shelf. Nothing in it moves by itself.

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.util.TypedValue
import com.localingo.R
import java.util.Calendar

/** The scene, painted with the resources of [context]. */
class StageSceneDrawable(private val context: Context) : Drawable() {

    // The colors of the hour (morning, day or evening), chosen in refreshTimeOfDay.
    private var colors: StageColors = StageColors.morning(context)

    // One pen for the sky (its gradient is made when the size or the hour changes) and one for everything else.
    private val skyPen: Paint = Paint()
    private val fillPen: Paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // The theme's kind of scene (SCENE_CLAY and the others, below), and the pens and colors only some kinds use: a pen
    // for lines (outlines, rules, a ring), one for Galaxy's soft glow, the line color (the theme's text: black in Comic,
    // ink in Notebook, light in the dark themes, where it draws the stars), and two accents.
    private val kind: Int = sceneKindOf(context)
    private val linePen: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPen: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lineColor: Int = context.getColor(R.color.text)
    private val accentColor: Int = context.getColor(R.color.accent)
    private val accentStrongColor: Int = context.getColor(R.color.accent_strong)
    private val dangerColor: Int = context.getColor(R.color.danger)

    // Reused shapes, so that painting makes no new objects.
    private val box: RectF = RectF()
    private val path: Path = Path()

    // The sizes of the stage, from dimens.xml, in pixels.
    private val shelfRim: Float = context.resources.getDimension(R.dimen.stage_shelf_rim)
    private val shelfFront: Float = context.resources.getDimension(R.dimen.stage_shelf_front)
    private val shelfLedge: Float = context.resources.getDimension(R.dimen.stage_shelf_ledge)
    private val pattern: Float = context.resources.getDimension(R.dimen.stage_pattern)
    private val dp: Float = context.resources.displayMetrics.density

    // Where the shelf's top edge is, from the top of this drawable, in pixels. Until it is given, it is where a card's
    // top is on most screens (stage_tile_top).
    private var stageLine: Float = context.resources.getDimension(R.dimen.stage_tile_top)

    // How far the scene has slid to the left, in pixels (the things on the shelf move this much; the clouds half of it).
    private var slide: Float = 0f

    init {
        linePen.style = Paint.Style.STROKE
        linePen.strokeJoin = Paint.Join.ROUND
        linePen.strokeCap = Paint.Cap.ROUND
        refreshTimeOfDay()
    }

    // The kind of scene of the theme of [context] (its sceneKind; Clay's when the theme has none).
    private fun sceneKindOf(context: Context): Int {
        val value = TypedValue()
        if (context.theme.resolveAttribute(R.attr.sceneKind, value, true)) {
            return value.data
        }
        return SCENE_CLAY
    }

    // True for the kinds that outline their shapes in the line color (Comic and Notebook).
    private fun outlined(): Boolean {
        return kind == SCENE_COMIC || kind == SCENE_NOTEBOOK
    }

    /** Puts the shelf's top edge at [px] pixels from the top of this drawable (the shown card's top edge). */
    fun setStageLine(px: Float) {
        stageLine = px
        makeGlow()
        invalidateSelf()
    }

    /** Slides the scene [px] pixels to the left: the things on the shelf by [px], the clouds by half; the sun stays. */
    fun setSlide(px: Float) {
        slide = px
        invalidateSelf()
    }

    /**
     * Takes the colors for the hour of the phone's clock: morning from 5 to 10 o'clock, day from 11 to 16, evening from
     * 17 to 4 (the evening's colors last through the night). Each theme has its own three sets.
     */
    fun refreshTimeOfDay() {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (hour >= 5 && hour <= 10) {
            colors = StageColors.morning(context)
        } else if (hour >= 11 && hour <= 16) {
            colors = StageColors.day(context)
        } else {
            colors = StageColors.evening(context)
        }
        makeSky()
        invalidateSelf()
    }

    // When the drawable gets its size, the sky gets its gradient.
    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        makeSky()
    }

    // The sky: its top color at the top, the middle color 14 percent of the way down, and the low color from 30
    // percent down (behind the shelf and the cards).
    private fun makeSky() {
        val area = bounds
        if (area.height() <= 0) {
            return
        }
        val skyColors = intArrayOf(colors.skyTop, colors.skyMid, colors.skyLow)
        val stops = floatArrayOf(0f, 0.14f, 0.30f)
        val top = area.top.toFloat()
        skyPen.shader = LinearGradient(0f, top, 0f, area.bottom.toFloat(), skyColors, stops, Shader.TileMode.CLAMP)
        makeGlow()
    }

    // Galaxy's soft glow: the accent fading out from a point in the sky away from the sun, made again when the size or
    // the shelf changes (so painting makes no new objects).
    private fun makeGlow() {
        if (kind != SCENE_GALAXY) {
            return
        }
        val area = bounds
        if (area.width() <= 0) {
            return
        }
        val glow = intArrayOf(withAlpha(accentColor, 90), withAlpha(accentColor, 0))
        val middleX = area.width() * 0.28f
        val middleY = stageLine * 0.55f
        glowPen.shader = RadialGradient(middleX, middleY, 150f * dp, glow, null, Shader.TileMode.CLAMP)
    }

    // [color] with its opacity set to [alpha] (0 to 255): the low 24 bits are the color, the top 8 its opacity.
    private fun withAlpha(color: Int, alpha: Int): Int {
        return (color and 0x00FFFFFF) or (alpha shl 24)
    }

    override fun draw(canvas: Canvas) {
        val area = bounds
        canvas.save()
        canvas.translate(area.left.toFloat(), area.top.toFloat())
        val width = area.width().toFloat()
        val height = area.height().toFloat()

        // The sky and the sun, which stays put; then the clay clouds, which slide at half speed and repeat every
        // pattern.
        canvas.drawRect(0f, 0f, width, height, skyPen)
        drawSkyDetails(canvas, width)
        drawSun(canvas, width)
        val cloudSlide = slide / 2f
        var x = -(cloudSlide % pattern) - pattern
        while (x < width + pattern) {
            drawClouds(canvas, x)
            x = x + pattern
        }

        // The shelf, then the ground under it (behind the cards).
        drawShelf(canvas, width, height)

        // The pot and the books on the shelf, which slide at full speed and repeat every pattern.
        x = -(slide % pattern) - pattern
        while (x < width + pattern) {
            drawPot(canvas, x)
            drawBooks(canvas, x)
            x = x + pattern
        }
        canvas.restore()
    }

    // What some kinds paint on the sky before the sun: Galaxy's glow and stars, Night's stars, Comic's halftone dots,
    // Notebook's ruled lines and red margin. They stay put, like the sun, and stop above the shelf.
    private fun drawSkyDetails(canvas: Canvas, width: Float) {
        val skyBottom = stageLine - 24f * dp
        if (kind == SCENE_GALAXY) {
            canvas.drawRect(0f, 0f, width, stageLine, glowPen)
        }
        if (kind == SCENE_NIGHT || kind == SCENE_GALAXY) {
            fillPen.color = lineColor
            for (index in STARS.indices) {
                val star = STARS[index]
                val starY = star[1] * dp
                if (starY > skyBottom) {
                    continue
                }
                // Every third star is a little bigger.
                var radius = 1.1f * dp
                if (index % 3 == 0) {
                    radius = 1.7f * dp
                }
                canvas.drawCircle(width * star[0], starY, radius, fillPen)
            }
        }
        if (kind == SCENE_COMIC) {
            // A corner of halftone dots, top left, in the line color at a low opacity.
            fillPen.color = withAlpha(lineColor, 40)
            val step = 9f * dp
            var y = step / 2f
            while (y < 120f * dp && y < skyBottom) {
                var x = step / 2f
                while (x < width * 0.42f) {
                    canvas.drawCircle(x, y, 1.6f * dp, fillPen)
                    x = x + step
                }
                y = y + step
            }
        }
        if (kind == SCENE_NOTEBOOK) {
            // Ruled lines every 26 dp in a pale accent, and a red margin line near the left edge.
            linePen.strokeWidth = 1f * dp
            linePen.color = withAlpha(accentColor, 50)
            var y = 44f * dp
            while (y < stageLine - 16f * dp) {
                canvas.drawLine(0f, y, width, y, linePen)
                y = y + 26f * dp
            }
            linePen.strokeWidth = 1.5f * dp
            linePen.color = withAlpha(dangerColor, 110)
            canvas.drawLine(44f * dp, 0f, 44f * dp, stageLine - 16f * dp, linePen)
        }
    }

    // The sun of the kind, at a fixed part of the scene's [width]: a clay disc on a small ledge (Clay); a crescent moon
    // (Night); a planet with a ring (Galaxy); a starburst with a black outline (Comic); a doodled sun with rays
    // (Notebook).
    private fun drawSun(canvas: Canvas, width: Float) {
        val middleX = width * SUN_X
        val middleY = SUN_Y * dp
        val radius = SUN_RADIUS * dp
        if (kind == SCENE_NIGHT) {
            // The moon: a disc, then the sky painted over most of it from a little up and to the right.
            fillPen.color = colors.sun
            canvas.drawCircle(middleX, middleY, radius, fillPen)
            canvas.drawCircle(middleX + 0.45f * radius, middleY - 0.35f * radius, 0.92f * radius, skyPen)
            return
        }
        if (kind == SCENE_GALAXY) {
            fillPen.color = colors.sun
            canvas.drawCircle(middleX, middleY, radius, fillPen)
            // The ring: a flat oval around the planet, turned a little.
            linePen.strokeWidth = 2.5f * dp
            linePen.color = accentStrongColor
            canvas.save()
            canvas.rotate(-18f, middleX, middleY)
            box.set(middleX - 1.9f * radius, middleY - 0.45f * radius, middleX + 1.9f * radius, middleY + 0.45f * radius)
            canvas.drawOval(box, linePen)
            canvas.restore()
            return
        }
        if (kind == SCENE_COMIC) {
            // A starburst: 24 points, every other one farther out.
            path.reset()
            for (index in 0 until 24) {
                val angle = Math.PI * 2.0 * index / 24.0
                var reach = radius * 1.45f
                if (index % 2 == 1) {
                    reach = radius
                }
                val pointX = middleX + (Math.cos(angle) * reach).toFloat()
                val pointY = middleY + (Math.sin(angle) * reach).toFloat()
                if (index == 0) {
                    path.moveTo(pointX, pointY)
                } else {
                    path.lineTo(pointX, pointY)
                }
            }
            path.close()
            fillPen.color = colors.sun
            canvas.drawPath(path, fillPen)
            linePen.strokeWidth = 2.5f * dp
            linePen.color = lineColor
            canvas.drawPath(path, linePen)
            return
        }
        if (kind == SCENE_NOTEBOOK) {
            // A doodled sun: an outlined disc and nine short rays.
            fillPen.color = colors.sun
            canvas.drawCircle(middleX, middleY, radius, fillPen)
            linePen.strokeWidth = 2f * dp
            linePen.color = lineColor
            canvas.drawCircle(middleX, middleY, radius, linePen)
            for (index in 0 until 9) {
                val angle = Math.PI * 2.0 * index / 9.0 + 0.2
                val cos = Math.cos(angle).toFloat()
                val sin = Math.sin(angle).toFloat()
                canvas.drawLine(middleX + cos * radius * 1.3f, middleY + sin * radius * 1.3f,
                    middleX + cos * radius * 1.75f, middleY + sin * radius * 1.75f, linePen)
            }
            return
        }
        fillPen.color = colors.shelfLedge
        canvas.drawCircle(middleX, middleY + LEDGE * dp, radius, fillPen)
        fillPen.color = colors.sun
        canvas.drawCircle(middleX, middleY, radius, fillPen)
    }

    // The two clay clouds of one pattern starting at [left]: white pills on their own ledges.
    private fun drawClouds(canvas: Canvas, left: Float) {
        drawCloud(canvas, left + 50f * dp, 72f * dp, 92f * dp, 26f * dp)
        drawCloud(canvas, left + 230f * dp, 52f * dp, 70f * dp, 22f * dp)
    }

    // One clay cloud: a pill [cloudWidth] by [cloudHeight] at ([left], [top]), on a ledge just under it.
    private fun drawCloud(canvas: Canvas, left: Float, top: Float, cloudWidth: Float, cloudHeight: Float) {
        val round = cloudHeight / 2f
        // An outlined cloud (Comic, Notebook) has no ledge: its line gives it its edge.
        if (!outlined()) {
            fillPen.color = colors.cloudLedge
            box.set(left, top + LEDGE * dp, left + cloudWidth, top + LEDGE * dp + cloudHeight)
            canvas.drawRoundRect(box, round, round, fillPen)
        }
        fillPen.color = colors.cloud
        box.set(left, top, left + cloudWidth, top + cloudHeight)
        canvas.drawRoundRect(box, round, round, fillPen)
        if (outlined()) {
            outline()
            canvas.drawRoundRect(box, round, round, linePen)
        }
    }

    // Sets the line pen for an outline: the line color, 2.5 dp in Comic and 2 dp in Notebook.
    private fun outline() {
        linePen.color = lineColor
        if (kind == SCENE_COMIC) {
            linePen.strokeWidth = 2.5f * dp
        } else {
            linePen.strokeWidth = 2f * dp
        }
    }

    // The shelf from its top edge down: the lit rim, the front, the ledge, then the ground to the bottom.
    private fun drawShelf(canvas: Canvas, width: Float, height: Float) {
        var top = stageLine
        fillPen.color = colors.shelfRim
        canvas.drawRect(0f, top, width, top + shelfRim, fillPen)
        top = top + shelfRim
        fillPen.color = colors.shelf
        canvas.drawRect(0f, top, width, top + shelfFront, fillPen)
        if (kind == SCENE_NOTEBOOK) {
            // The shelf is a wooden ruler: a tick every 8 dp, a longer one every 40 dp.
            linePen.strokeWidth = 1f * dp
            linePen.color = withAlpha(lineColor, 150)
            var x = 6f * dp
            var count = 0
            while (x < width) {
                var tick = 4f * dp
                if (count % 5 == 0) {
                    tick = 7f * dp
                }
                canvas.drawLine(x, top, x, top + tick, linePen)
                x = x + 8f * dp
                count = count + 1
            }
        }
        top = top + shelfFront
        fillPen.color = colors.shelfLedge
        canvas.drawRect(0f, top, width, top + shelfLedge, fillPen)
        top = top + shelfLedge
        fillPen.color = colors.ground
        canvas.drawRect(0f, top, width, height, fillPen)
    }

    // The clay pot of one pattern, near its left end, standing on the shelf: the pot, its rim and two leaves.
    private fun drawPot(canvas: Canvas, left: Float) {
        val bottom = stageLine
        path.reset()
        path.moveTo(left + 16f * dp, bottom)
        path.lineTo(left + 20f * dp, bottom - 22f * dp)
        path.lineTo(left + 44f * dp, bottom - 22f * dp)
        path.lineTo(left + 48f * dp, bottom)
        path.close()
        fillPen.color = colors.pot
        canvas.drawPath(path, fillPen)
        if (outlined()) {
            outline()
            canvas.drawPath(path, linePen)
        }
        fillPen.color = colors.potRim
        box.set(left + 18f * dp, bottom - 26f * dp, left + 46f * dp, bottom - 20f * dp)
        canvas.drawRoundRect(box, 3f * dp, 3f * dp, fillPen)
        if (outlined()) {
            canvas.drawRoundRect(box, 3f * dp, 3f * dp, linePen)
        }
        drawLeaf(canvas, left + 26f * dp, bottom - 36f * dp, 7f * dp, 12f * dp, -20f, colors.leaf)
        drawLeaf(canvas, left + 38f * dp, bottom - 38f * dp, 7f * dp, 13f * dp, 18f, colors.leafDark)
    }

    // One leaf: an oval around ([middleX], [middleY]), [halfWidth] by [halfHeight], turned by [degrees], in [color].
    private fun drawLeaf(
        canvas: Canvas,
        middleX: Float,
        middleY: Float,
        halfWidth: Float,
        halfHeight: Float,
        degrees: Float,
        color: Int,
    ) {
        canvas.save()
        canvas.rotate(degrees, middleX, middleY)
        fillPen.color = color
        box.set(middleX - halfWidth, middleY - halfHeight, middleX + halfWidth, middleY + halfHeight)
        canvas.drawOval(box, fillPen)
        if (outlined()) {
            outline()
            canvas.drawOval(box, linePen)
        }
        canvas.restore()
    }

    // The three books of one pattern, near its right end, stacked on the shelf: blue, yellow, terracotta.
    private fun drawBooks(canvas: Canvas, left: Float) {
        val bottom = stageLine
        val round = 3f * dp
        fillPen.color = colors.bookBottom
        box.set(left + 356f * dp, bottom - 12f * dp, left + 400f * dp, bottom)
        canvas.drawRoundRect(box, round, round, fillPen)
        outlineBook(canvas, round)
        fillPen.color = colors.bookMiddle
        box.set(left + 360f * dp, bottom - 23f * dp, left + 398f * dp, bottom - 12f * dp)
        canvas.drawRoundRect(box, round, round, fillPen)
        outlineBook(canvas, round)
        fillPen.color = colors.bookTop
        box.set(left + 354f * dp, bottom - 33f * dp, left + 396f * dp, bottom - 23f * dp)
        canvas.drawRoundRect(box, round, round, fillPen)
        outlineBook(canvas, round)
    }

    // The outline of the book just drawn in [box] (Comic, Notebook), with corners of [round].
    private fun outlineBook(canvas: Canvas, round: Float) {
        if (outlined()) {
            outline()
            canvas.drawRoundRect(box, round, round, linePen)
        }
    }

    // The scene covers everything behind it, and it keeps its own colors: these three are what Android asks of every
    // drawable.
    override fun getOpacity(): Int {
        return PixelFormat.OPAQUE
    }

    override fun setAlpha(alpha: Int) {
        fillPen.alpha = alpha
        skyPen.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPen.colorFilter = colorFilter
        skyPen.colorFilter = colorFilter
        invalidateSelf()
    }

    // The drawing's own small measures: where the sun is (a part of the width, and dp from the top), its radius (dp),
    // and the depth of the ledge under the sun and the clouds (dp).
    private companion object {
        const val SUN_X: Float = 0.80f
        const val SUN_Y: Float = 83f
        const val SUN_RADIUS: Float = 22f
        const val LEDGE: Float = 4f

        // The kinds of scene, the values of the theme attribute sceneKind (attrs_shapes.xml).
        const val SCENE_CLAY: Int = 0
        const val SCENE_NIGHT: Int = 1
        const val SCENE_GALAXY: Int = 2
        const val SCENE_COMIC: Int = 3
        const val SCENE_NOTEBOOK: Int = 4

        // Where the stars of Night and Galaxy are: a part of the scene's width, and dp from the top.
        val STARS: List<FloatArray> = listOf(
            floatArrayOf(0.07f, 46f), floatArrayOf(0.18f, 92f), floatArrayOf(0.30f, 38f), floatArrayOf(0.41f, 120f),
            floatArrayOf(0.50f, 64f), floatArrayOf(0.61f, 30f), floatArrayOf(0.69f, 112f), floatArrayOf(0.92f, 132f),
            floatArrayOf(0.14f, 150f), floatArrayOf(0.57f, 160f), floatArrayOf(0.35f, 182f), floatArrayOf(0.95f, 40f),
            floatArrayOf(0.76f, 170f), floatArrayOf(0.04f, 206f), floatArrayOf(0.86f, 220f), floatArrayOf(0.24f, 236f),
        )
    }
}

package com.localingo.ui

// StageScene.kt
//
// What this file does: it draws the living stage's scene, the picture behind every card: a sky that fades from blue
// at the top to cream at the shelf, two white clouds on a darker ledge, the sun at the top right, the shelf that runs
// across the window behind the shown card's top edge, a potted plant at the shelf's left end, three flat books at its
// right end, and the ground under the shelf. Each theme paints its own kind of sky (the theme's sceneKind): Clay's
// clay sun; Night's crescent moon and stars; Galaxy's ringed planet, stars and a soft glow; Comic's starburst sun,
// black outlines and halftone dots; Notebook's ruled paper with a red margin, a doodled sun, outlined clouds and a
// ruler for a shelf. Nothing in it moves by itself or flashes. It is decoration: a screen reader skips it and it takes
// no touch. The colors are the theme's (the old app's "day" colors of each theme); the shapes and their sizes are the
// old app's (its StageSceneDrawable.kt).
//
// How it fits: StageFrame draws it behind the sky keys and the cards, and tells it where the shelf's top edge is now
// (the shown card's top edge, which moves when the screen changes).

import android.content.Context
import android.content.res.TypedArray
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import com.localingo.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Where the sun is: its middle at SUN_ALONG of the width and SUN_TOP_DP from the top, SUN_RADIUS_DP wide each way.
private const val SUN_ALONG: Float = 0.80f
private const val SUN_TOP_DP: Float = 83f
private const val SUN_RADIUS_DP: Float = 22f

// How far a cloud's or the sun's darker ledge sits under it.
private const val LEDGE_DP: Float = 4f

// How far down the sky's colors change: the middle color at 14 percent of the window, the low color at 30 percent.
private const val SKY_MIDDLE_AT: Float = 0.14f
private const val SKY_LOW_AT: Float = 0.30f

// The kinds of scene, the values of the theme attribute sceneKind (res/values/attrs_shapes.xml).
private const val SCENE_CLAY: Int = 0
private const val SCENE_NIGHT: Int = 1
private const val SCENE_GALAXY: Int = 2
private const val SCENE_COMIC: Int = 3
private const val SCENE_NOTEBOOK: Int = 4

// The sky's details stop this far above the shelf, so nothing touches the shelf or the things on it.
private const val SKY_DETAILS_END_DP: Float = 24f

/** One star of Night and Galaxy: [along] is a part of the window's width, [topDp] its distance from the top in dp. */
private class Star(val along: Float, val topDp: Float)

// Where the stars of Night and Galaxy are (the old app's places). They stay still.
private val STARS: List<Star> = listOf(
    Star(along = 0.07f, topDp = 46f),
    Star(along = 0.18f, topDp = 92f),
    Star(along = 0.30f, topDp = 38f),
    Star(along = 0.41f, topDp = 120f),
    Star(along = 0.50f, topDp = 64f),
    Star(along = 0.61f, topDp = 30f),
    Star(along = 0.69f, topDp = 112f),
    Star(along = 0.92f, topDp = 132f),
    Star(along = 0.14f, topDp = 150f),
    Star(along = 0.57f, topDp = 160f),
    Star(along = 0.35f, topDp = 182f),
    Star(along = 0.95f, topDp = 40f),
    Star(along = 0.76f, topDp = 170f),
    Star(along = 0.04f, topDp = 206f),
    Star(along = 0.86f, topDp = 220f),
    Star(along = 0.24f, topDp = 236f),
)

/** The colors of the scene in the page's theme. */
private class SceneColors(
    val skyTop: Color,
    val skyMiddle: Color,
    val skyLow: Color,
    val sun: Color,
    val cloud: Color,
    val cloudLedge: Color,
    val shelfRim: Color,
    val shelf: Color,
    val shelfLedge: Color,
    val ground: Color,
    val pot: Color,
    val potRim: Color,
    val leaf: Color,
    val leafDark: Color,
    val bookBottom: Color,
    val bookMiddle: Color,
    val bookTop: Color,
    // The theme's text color: the outlines of Comic and Notebook, and the stars of Night and Galaxy.
    val line: Color,
    val accent: Color,
    val accentStrong: Color,
    val danger: Color,
)

/** The three parts of the shelf, from top to bottom, in pixels. */
private class ShelfSizes(val rim: Float, val front: Float, val ledge: Float)

/**
 * The line around the shapes of Comic and Notebook. [shown] is false in the other themes (their shapes have a ledge
 * instead); [style] is the line's width and its round ends.
 */
private class Outline(val shown: Boolean, val color: Color, val style: Stroke)

/**
 * The scene, filling its box, placed by [modifier]. [shelfTop] is where the shelf's top edge is, from the top of the
 * box (the shown card's top edge). Gives back nothing; draws only.
 */
@Composable
fun StageScene(shelfTop: Dp, modifier: Modifier = Modifier) {
    // The theme's kind of scene, read once for each theme (the scene is drawn again on every frame of a screen change).
    val context: Context = LocalContext.current
    val kind: Int = remember(context) { readSceneKind(context) }
    val colors: SceneColors = SceneColors(
        skyTop = colorResource(R.color.stage_day_sky_top),
        skyMiddle = colorResource(R.color.stage_day_sky_mid),
        skyLow = colorResource(R.color.stage_day_sky_low),
        sun = colorResource(R.color.stage_day_sun),
        cloud = colorResource(R.color.card),
        cloudLedge = colorResource(R.color.stage_day_cloud_ledge),
        shelfRim = colorResource(R.color.stage_day_shelf_rim),
        shelf = colorResource(R.color.stage_day_shelf),
        shelfLedge = colorResource(R.color.stage_day_shelf_ledge),
        ground = colorResource(R.color.stage_day_ground),
        pot = colorResource(R.color.stage_pot),
        potRim = colorResource(R.color.stage_pot_rim),
        leaf = colorResource(R.color.stage_leaf),
        leafDark = colorResource(R.color.stage_leaf_dark),
        bookBottom = colorResource(R.color.gallito_disc),
        bookMiddle = colorResource(R.color.goal),
        bookTop = colorResource(R.color.accent),
        line = colorResource(R.color.text),
        accent = colorResource(R.color.accent),
        accentStrong = colorResource(R.color.accent_strong),
        danger = colorResource(R.color.danger),
    )
    val rim: Dp = dimensionResource(R.dimen.stage_shelf_rim)
    val front: Dp = dimensionResource(R.dimen.stage_shelf_front)
    val ledge: Dp = dimensionResource(R.dimen.stage_shelf_ledge)

    Canvas(
        modifier = modifier
            // The scene fills the window, behind the status bar too.
            .fillMaxSize()
            // Nothing in it for a screen reader.
            .clearAndSetSemantics {},
    ) {
        val shelf: ShelfSizes = ShelfSizes(rim = rim.toPx(), front = front.toPx(), ledge = ledge.toPx())
        val shelfTopPixels: Float = shelfTop.toPx()
        val outline: Outline = outlineOf(this, kind, colors)
        val sky: Brush = skyBrush(this, colors)

        // The sky first, with the theme's details on it (stars, a glow, dots or ruled lines).
        drawRect(brush = sky)
        drawSkyDetails(this, kind, colors, shelfTopPixels)

        // The theme's sun, then the clouds.
        when (kind) {
            SCENE_NIGHT -> drawMoon(this, colors, sky)
            SCENE_GALAXY -> drawPlanet(this, colors)
            SCENE_COMIC -> drawStarburstSun(this, colors, outline)
            SCENE_NOTEBOOK -> drawDoodledSun(this, colors, outline)
            else -> drawClaySun(this, colors)
        }
        drawCloud(this, colors, outline, left = 50f, top = 72f, width = 92f, height = 26f)
        drawCloud(this, colors, outline, left = 230f, top = 52f, width = 70f, height = 22f)

        // The shelf and the ground over the sky's bottom (Notebook's shelf is a ruler), then the pot and the books
        // standing on the shelf.
        drawShelf(this, colors, shelfTopPixels, shelf)
        if (kind == SCENE_NOTEBOOK) {
            drawRulerTicks(this, colors, shelfTopPixels + shelf.rim)
        }
        drawPot(this, colors, outline, shelfTopPixels)
        drawBooks(this, colors, outline, shelfTopPixels)
    }
}

/**
 * Reads the kind of scene of [context]'s theme (its sceneKind: SCENE_CLAY, SCENE_NIGHT, ...). Gives back SCENE_CLAY
 * when the theme does not set it.
 */
private fun readSceneKind(context: Context): Int {
    val wanted: IntArray = intArrayOf(R.attr.sceneKind)
    val values: TypedArray = context.obtainStyledAttributes(wanted)
    val kind: Int = values.getInt(0, SCENE_CLAY)
    values.recycle()
    return kind
}

// The outline of the [kind]'s shapes: a line in the theme's text color, 2.5 dp wide in Comic and 2 dp in Notebook;
// none in the other themes.
private fun outlineOf(scope: DrawScope, kind: Int, colors: SceneColors): Outline {
    var widthDp: Float = 2f
    if (kind == SCENE_COMIC) {
        widthDp = 2.5f
    }
    val style: Stroke = Stroke(width = widthDp * scope.density, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val shown: Boolean = kind == SCENE_COMIC || kind == SCENE_NOTEBOOK
    return Outline(shown = shown, color = colors.line, style = style)
}

// The sky's paint over the whole box: a gradient from the top color through the middle color to the low color, which
// then stays down to the bottom. The moon uses it too, to paint the sky back over most of its disc.
private fun skyBrush(scope: DrawScope, colors: SceneColors): Brush {
    return Brush.verticalGradient(
        0f to colors.skyTop,
        SKY_MIDDLE_AT to colors.skyMiddle,
        SKY_LOW_AT to colors.skyLow,
        startY = 0f,
        endY = scope.size.height,
    )
}

// What some themes paint on the sky before the sun: Galaxy's glow and stars, Night's stars, Comic's halftone dots,
// Notebook's ruled lines and red margin. They stay put, and stop above the shelf at [shelfTop].
private fun drawSkyDetails(scope: DrawScope, kind: Int, colors: SceneColors, shelfTop: Float) {
    if (kind == SCENE_GALAXY) {
        drawGlow(scope, colors, shelfTop)
    }
    if (kind == SCENE_NIGHT || kind == SCENE_GALAXY) {
        drawStars(scope, colors, shelfTop)
    }
    if (kind == SCENE_COMIC) {
        drawHalftoneDots(scope, colors, shelfTop)
    }
    if (kind == SCENE_NOTEBOOK) {
        drawRuledPaper(scope, colors, shelfTop)
    }
}

// Galaxy's soft glow: the accent color fading out from a point in the sky to the left of the planet, above the shelf.
private fun drawGlow(scope: DrawScope, colors: SceneColors, shelfTop: Float) {
    val middle: Offset = Offset(x = scope.size.width * 0.28f, y = shelfTop * 0.55f)
    val glow: Brush = Brush.radialGradient(
        colors = listOf(colors.accent.copy(alpha = 90f / 255f), colors.accent.copy(alpha = 0f)),
        center = middle,
        radius = 150f * scope.density,
    )
    scope.drawRect(brush = glow, topLeft = Offset(0f, 0f), size = Size(scope.size.width, shelfTop))
}

// The still stars of Night and Galaxy, small dots in the theme's text color; every third one a little bigger. A star
// that would be too near the shelf is left out.
private fun drawStars(scope: DrawScope, colors: SceneColors, shelfTop: Float) {
    val pixelsPerDp: Float = scope.density
    val skyBottom: Float = shelfTop - SKY_DETAILS_END_DP * pixelsPerDp
    for (index in STARS.indices) {
        val star: Star = STARS[index]
        val starY: Float = star.topDp * pixelsPerDp
        if (starY > skyBottom) {
            continue
        }
        var radiusDp: Float = 1.1f
        if (index % 3 == 0) {
            radiusDp = 1.7f
        }
        val middle: Offset = Offset(x = scope.size.width * star.along, y = starY)
        scope.drawCircle(color = colors.line, radius = radiusDp * pixelsPerDp, center = middle)
    }
}

// Comic's corner of halftone dots at the top left: a dot every 9 dp, in the text color at a low opacity.
private fun drawHalftoneDots(scope: DrawScope, colors: SceneColors, shelfTop: Float) {
    val pixelsPerDp: Float = scope.density
    val skyBottom: Float = shelfTop - SKY_DETAILS_END_DP * pixelsPerDp
    val step: Float = 9f * pixelsPerDp
    val dot: Color = colors.line.copy(alpha = 40f / 255f)
    var y: Float = step / 2f
    while (y < 120f * pixelsPerDp && y < skyBottom) {
        var x: Float = step / 2f
        while (x < scope.size.width * 0.42f) {
            scope.drawCircle(color = dot, radius = 1.6f * pixelsPerDp, center = Offset(x, y))
            x = x + step
        }
        y = y + step
    }
}

// Notebook's paper: ruled lines every 26 dp in a pale accent color, and a red margin line near the left edge, down to
// a little above the shelf.
private fun drawRuledPaper(scope: DrawScope, colors: SceneColors, shelfTop: Float) {
    val pixelsPerDp: Float = scope.density
    val paperBottom: Float = shelfTop - 16f * pixelsPerDp
    // The ruled lines across the whole width.
    val rule: Color = colors.accent.copy(alpha = 50f / 255f)
    var y: Float = 44f * pixelsPerDp
    while (y < paperBottom) {
        scope.drawLine(
            color = rule,
            start = Offset(0f, y),
            end = Offset(scope.size.width, y),
            strokeWidth = pixelsPerDp,
        )
        y = y + 26f * pixelsPerDp
    }
    // The red margin line.
    val margin: Color = colors.danger.copy(alpha = 110f / 255f)
    val marginX: Float = 44f * pixelsPerDp
    scope.drawLine(
        color = margin,
        start = Offset(marginX, 0f),
        end = Offset(marginX, paperBottom),
        strokeWidth = 1.5f * pixelsPerDp,
    )
}

// The middle of the sun (or the moon, the planet) at the top right, in pixels.
private fun sunMiddle(scope: DrawScope): Offset {
    return Offset(x = scope.size.width * SUN_ALONG, y = SUN_TOP_DP * scope.density)
}

// Clay's sun: a disc at the top right, with its ledge (a disc of the shelf's dark color) just under it.
private fun drawClaySun(scope: DrawScope, colors: SceneColors) {
    val middle: Offset = sunMiddle(scope)
    val radius: Float = SUN_RADIUS_DP * scope.density
    val ledgeMiddle: Offset = Offset(x = middle.x, y = middle.y + LEDGE_DP * scope.density)
    scope.drawCircle(color = colors.shelfLedge, radius = radius, center = ledgeMiddle)
    scope.drawCircle(color = colors.sun, radius = radius, center = middle)
}

// Night's crescent moon: a disc, then the [sky] painted back over most of it from a little up and to the right, so
// only a thin crescent on its lower left stays.
private fun drawMoon(scope: DrawScope, colors: SceneColors, sky: Brush) {
    val middle: Offset = sunMiddle(scope)
    val radius: Float = SUN_RADIUS_DP * scope.density
    scope.drawCircle(color = colors.sun, radius = radius, center = middle)
    val shadowMiddle: Offset = Offset(x = middle.x + 0.45f * radius, y = middle.y - 0.35f * radius)
    scope.drawCircle(brush = sky, radius = 0.92f * radius, center = shadowMiddle)
}

// Galaxy's planet: a disc with a flat ring around it, turned a little, in the strong accent color.
private fun drawPlanet(scope: DrawScope, colors: SceneColors) {
    val middle: Offset = sunMiddle(scope)
    val radius: Float = SUN_RADIUS_DP * scope.density
    scope.drawCircle(color = colors.sun, radius = radius, center = middle)
    val ringTopLeft: Offset = Offset(x = middle.x - 1.9f * radius, y = middle.y - 0.45f * radius)
    val ringSize: Size = Size(width = 3.8f * radius, height = 0.9f * radius)
    val ring: Stroke = Stroke(width = 2.5f * scope.density, cap = StrokeCap.Round, join = StrokeJoin.Round)
    scope.rotate(degrees = -18f, pivot = middle) {
        drawOval(color = colors.accentStrong, topLeft = ringTopLeft, size = ringSize, style = ring)
    }
}

// Comic's sun: a starburst of 24 points, every other one farther out, filled with the sun's color and outlined.
private fun drawStarburstSun(scope: DrawScope, colors: SceneColors, outline: Outline) {
    val middle: Offset = sunMiddle(scope)
    val radius: Float = SUN_RADIUS_DP * scope.density
    val burst: Path = Path()
    for (index in 0 until 24) {
        // The angle of this point around the middle, and how far out it reaches.
        val angle: Double = PI * 2.0 * index / 24.0
        var reach: Float = radius * 1.45f
        if (index % 2 == 1) {
            reach = radius
        }
        val pointX: Float = middle.x + cos(angle).toFloat() * reach
        val pointY: Float = middle.y + sin(angle).toFloat() * reach
        if (index == 0) {
            burst.moveTo(pointX, pointY)
        } else {
            burst.lineTo(pointX, pointY)
        }
    }
    burst.close()
    scope.drawPath(path = burst, color = colors.sun)
    scope.drawPath(path = burst, color = outline.color, style = outline.style)
}

// Notebook's sun: an outlined disc with nine short rays around it, as if doodled in the margin.
private fun drawDoodledSun(scope: DrawScope, colors: SceneColors, outline: Outline) {
    val middle: Offset = sunMiddle(scope)
    val radius: Float = SUN_RADIUS_DP * scope.density
    scope.drawCircle(color = colors.sun, radius = radius, center = middle)
    scope.drawCircle(color = outline.color, radius = radius, center = middle, style = outline.style)
    for (index in 0 until 9) {
        // Each ray points away from the middle, from 1.3 to 1.75 radii out.
        val angle: Double = PI * 2.0 * index / 9.0 + 0.2
        val along: Float = cos(angle).toFloat()
        val across: Float = sin(angle).toFloat()
        val start: Offset = Offset(x = middle.x + along * radius * 1.3f, y = middle.y + across * radius * 1.3f)
        val end: Offset = Offset(x = middle.x + along * radius * 1.75f, y = middle.y + across * radius * 1.75f)
        scope.drawLine(
            color = outline.color,
            start = start,
            end = end,
            strokeWidth = outline.style.width,
            cap = StrokeCap.Round,
        )
    }
}

// One cloud: a white pill on a darker pill just under it, or, in an outlined theme, a white pill with a line around
// it. The measures are in dp from the box's top left corner.
private fun drawCloud(
    scope: DrawScope,
    colors: SceneColors,
    outline: Outline,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
) {
    val pixelsPerDp: Float = scope.density
    val size: Size = Size(width = width * pixelsPerDp, height = height * pixelsPerDp)
    val round: CornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
    val topLeft: Offset = Offset(x = left * pixelsPerDp, y = top * pixelsPerDp)
    // The ledge, only when the cloud has no outline (the line gives it its edge).
    if (!outline.shown) {
        val ledgeTopLeft: Offset = Offset(x = topLeft.x, y = (top + LEDGE_DP) * pixelsPerDp)
        scope.drawRoundRect(color = colors.cloudLedge, topLeft = ledgeTopLeft, size = size, cornerRadius = round)
    }
    scope.drawRoundRect(color = colors.cloud, topLeft = topLeft, size = size, cornerRadius = round)
    if (outline.shown) {
        scope.drawRoundRect(
            color = outline.color,
            topLeft = topLeft,
            size = size,
            cornerRadius = round,
            style = outline.style,
        )
    }
}

// The shelf across the whole width from [shelfTop] down: its light rim, its front and its dark ledge; then the ground
// down to the bottom.
private fun drawShelf(scope: DrawScope, colors: SceneColors, shelfTop: Float, shelf: ShelfSizes) {
    val width: Float = scope.size.width
    var top: Float = shelfTop
    scope.drawRect(color = colors.shelfRim, topLeft = Offset(0f, top), size = Size(width, shelf.rim))
    top = top + shelf.rim
    scope.drawRect(color = colors.shelf, topLeft = Offset(0f, top), size = Size(width, shelf.front))
    top = top + shelf.front
    scope.drawRect(color = colors.shelfLedge, topLeft = Offset(0f, top), size = Size(width, shelf.ledge))
    top = top + shelf.ledge
    scope.drawRect(color = colors.ground, topLeft = Offset(0f, top), size = Size(width, scope.size.height - top))
}

// Notebook's shelf is a wooden ruler: from the top of its front ([frontTop]) hangs a tick every 8 dp, and every fifth
// tick is longer.
private fun drawRulerTicks(scope: DrawScope, colors: SceneColors, frontTop: Float) {
    val pixelsPerDp: Float = scope.density
    val tickColor: Color = colors.line.copy(alpha = 150f / 255f)
    var x: Float = 6f * pixelsPerDp
    var count: Int = 0
    while (x < scope.size.width) {
        var tickDp: Float = 4f
        if (count % 5 == 0) {
            tickDp = 7f
        }
        val end: Offset = Offset(x, frontTop + tickDp * pixelsPerDp)
        scope.drawLine(color = tickColor, start = Offset(x, frontTop), end = end, strokeWidth = pixelsPerDp)
        x = x + 8f * pixelsPerDp
        count = count + 1
    }
}

// The potted plant at the shelf's left end, standing on [shelfTop]: a pot that narrows to its foot, its rim, and two
// oval leaves leaning apart. In an outlined theme each part has its line.
private fun drawPot(scope: DrawScope, colors: SceneColors, outline: Outline, shelfTop: Float) {
    val pixelsPerDp: Float = scope.density
    // The pot: a shape with four corners, wider at the top.
    val pot: Path = Path()
    pot.moveTo(16f * pixelsPerDp, shelfTop)
    pot.lineTo(20f * pixelsPerDp, shelfTop - 22f * pixelsPerDp)
    pot.lineTo(44f * pixelsPerDp, shelfTop - 22f * pixelsPerDp)
    pot.lineTo(48f * pixelsPerDp, shelfTop)
    pot.close()
    scope.drawPath(path = pot, color = colors.pot)
    if (outline.shown) {
        scope.drawPath(path = pot, color = outline.color, style = outline.style)
    }
    // Its rim, a little wider than its top.
    val rimTopLeft: Offset = Offset(x = 18f * pixelsPerDp, y = shelfTop - 26f * pixelsPerDp)
    val rimSize: Size = Size(width = 28f * pixelsPerDp, height = 6f * pixelsPerDp)
    val rimRound: CornerRadius = CornerRadius(3f * pixelsPerDp, 3f * pixelsPerDp)
    scope.drawRoundRect(color = colors.potRim, topLeft = rimTopLeft, size = rimSize, cornerRadius = rimRound)
    if (outline.shown) {
        scope.drawRoundRect(
            color = outline.color,
            topLeft = rimTopLeft,
            size = rimSize,
            cornerRadius = rimRound,
            style = outline.style,
        )
    }
    // The two leaves.
    val shelfTopDp: Float = shelfTop / pixelsPerDp
    drawLeaf(scope, outline, middleX = 26f, middleY = shelfTopDp - 36f, halfWidth = 7f, halfHeight = 12f, degrees = -20f, color = colors.leaf)
    drawLeaf(scope, outline, middleX = 38f, middleY = shelfTopDp - 38f, halfWidth = 7f, halfHeight = 13f, degrees = 18f, color = colors.leafDark)
}

// One leaf: an oval around its middle ([middleX], [middleY], in dp), [halfWidth] and [halfHeight] each way, turned by
// [degrees]; outlined in an outlined theme.
private fun drawLeaf(
    scope: DrawScope,
    outline: Outline,
    middleX: Float,
    middleY: Float,
    halfWidth: Float,
    halfHeight: Float,
    degrees: Float,
    color: Color,
) {
    val pixelsPerDp: Float = scope.density
    val middle: Offset = Offset(x = middleX * pixelsPerDp, y = middleY * pixelsPerDp)
    val topLeft: Offset = Offset(x = middle.x - halfWidth * pixelsPerDp, y = middle.y - halfHeight * pixelsPerDp)
    val size: Size = Size(width = 2f * halfWidth * pixelsPerDp, height = 2f * halfHeight * pixelsPerDp)
    scope.rotate(degrees = degrees, pivot = middle) {
        drawOval(color = color, topLeft = topLeft, size = size)
        if (outline.shown) {
            drawOval(color = outline.color, topLeft = topLeft, size = size, style = outline.style)
        }
    }
}

// The three flat books at the shelf's right end, standing on [shelfTop]: the bottom one, the middle one and the top
// one, each a little shifted. Their places are the old app's, measured from a 412 dp wide window's left edge, so on
// another width they keep their distance from the right edge.
private fun drawBooks(scope: DrawScope, colors: SceneColors, outline: Outline, shelfTop: Float) {
    val pixelsPerDp: Float = scope.density
    val shift: Float = scope.size.width - 412f * pixelsPerDp
    val round: CornerRadius = CornerRadius(3f * pixelsPerDp, 3f * pixelsPerDp)
    drawBook(scope, colors.bookBottom, outline, shift, round, left = 356f, top = 12f, right = 400f, bottom = 0f, shelfTop = shelfTop)
    drawBook(scope, colors.bookMiddle, outline, shift, round, left = 360f, top = 23f, right = 398f, bottom = 12f, shelfTop = shelfTop)
    drawBook(scope, colors.bookTop, outline, shift, round, left = 354f, top = 33f, right = 396f, bottom = 23f, shelfTop = shelfTop)
}

// One book: a rounded box from [left] to [right] (dp from the left, then moved by [shift] pixels) and from [top] to
// [bottom] (dp above [shelfTop]); outlined in an outlined theme.
private fun drawBook(
    scope: DrawScope,
    color: Color,
    outline: Outline,
    shift: Float,
    round: CornerRadius,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    shelfTop: Float,
) {
    val pixelsPerDp: Float = scope.density
    val topLeft: Offset = Offset(x = shift + left * pixelsPerDp, y = shelfTop - top * pixelsPerDp)
    val size: Size = Size(width = (right - left) * pixelsPerDp, height = (top - bottom) * pixelsPerDp)
    scope.drawRoundRect(color = color, topLeft = topLeft, size = size, cornerRadius = round)
    if (outline.shown) {
        scope.drawRoundRect(
            color = outline.color,
            topLeft = topLeft,
            size = size,
            cornerRadius = round,
            style = outline.style,
        )
    }
}

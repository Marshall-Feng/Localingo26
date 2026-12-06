package com.localingo.gallito

// HeldParts.kt
//
// What this file does: it makes the pictures of the two parts a page gives Gallito to hold (GallitoHolds), and draws
// them on his open wings. A part is one of the page's own composables (for example its main key), so it is drawn in
// the page's theme; it is drawn into a picture (a Compose GraphicsLayer) and never where it is put: it is put far
// outside the page, takes no room there, no touch or keyboard focus can reach it and a screen reader never meets it.
// While the page shows GallitoHolds, the page's stage keeps the two pictures; when it leaves, the stage lets them go.
// At every frame Gallito's layer draws the pictures over him, at the tray points the actor found
// (player/ShowcaseHold.kt), as much of them as shows then (they grow in as his wings come up).
//
// How it fits: GallitoHolds (Gallito.kt) calls HeldPictures; GallitoDrawing.kt tells the actor whether the stage holds
// parts and calls drawHeldParts after drawing him.

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.localingo.gallito.player.GallitoActor
import com.localingo.gallito.player.TrayPlaces

// How far outside the page the parts are put (left and up), so no touch ever reaches them.
private val OUT_OF_SIGHT: Dp = (-10000).dp

/** The pictures of the two parts Gallito holds: [left] on his wing at the screen's left, [right] on the other. */
internal class HeldParts(val left: GraphicsLayer, val right: GraphicsLayer)

/**
 * Draws [left] and [right] into two pictures and gives them to [stage] while this is shown (another stage given, or
 * this leaving, takes them back). Takes no room and draws nothing where it is put. Gives back nothing.
 */
@Composable
internal fun HeldPictures(stage: GallitoStage, left: @Composable () -> Unit, right: @Composable () -> Unit) {
    val leftPicture: GraphicsLayer = rememberGraphicsLayer()
    val rightPicture: GraphicsLayer = rememberGraphicsLayer()

    // A DisposableEffect is needed here: while this is shown its stage keeps the two pictures (Gallito holds them),
    // and when it leaves or is given another stage, that stage lets them go (he puts the parts away).
    DisposableEffect(
        stage,
        effect = {
            val parts = HeldParts(leftPicture, rightPicture)
            stage.held = parts
            onDispose({
                if (stage.held === parts) {
                    stage.held = null
                }
            })
        },
    )

    Box(
        modifier = Modifier
            // No room on the page.
            .size(0.dp)
            // Nothing in it is read out by a screen reader: the parts are only pictures.
            .clearAndSetSemantics({}),
    ) {
        PartPicture(picture = leftPicture, content = left)
        PartPicture(picture = rightPicture, content = right)
    }
}

// The part [content] at its own size, far outside the page, drawn only into [picture].
@Composable
private fun PartPicture(picture: GraphicsLayer, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            // Its own size, however small the room it is put in.
            .wrapContentSize(align = Alignment.TopStart, unbounded = true)
            // Far outside the page, so no touch ever reaches it.
            .offset(x = OUT_OF_SIGHT, y = OUT_OF_SIGHT)
            // A keyboard never moves its focus onto the part (a key or a chip inside takes this as its own).
            .focusProperties({ canFocus = false })
            // Drawn into its picture each time it is drawn (a new theme draws it again), and never where it is.
            .drawWithContent({ picture.record(block = { this@drawWithContent.drawContent() }) }),
    ) {
        content()
    }
}

/**
 * Draws the parts [stage] holds over Gallito with [scope], at the tray points [actor] found for the frame it just drew
 * (nothing while he holds none). Gives back nothing.
 */
internal fun drawHeldParts(stage: GallitoStage, actor: GallitoActor, scope: DrawScope) {
    val held = stage.held
    val trays: TrayPlaces = actor.trays
    if (held == null || trays.amount <= 0f) {
        return
    }
    drawPart(scope, held.left, trays.leftX, trays.leftY, trays.leftTilt, trays.leftClear, -1f, trays)
    drawPart(scope, held.right, trays.rightX, trays.rightY, trays.rightTilt, trays.rightClear, 1f, trays)
}

// Draws [picture] with [scope] standing on the tray point ([x], [y]) by the middle of its bottom edge, tilted [tilt]
// degrees, at the size [trays] says; on the side [side] (-1 the screen's left, 1 its right), moved out until its inner
// edge is past [clear] (his body).
private fun drawPart(
    scope: DrawScope,
    picture: GraphicsLayer,
    x: Float,
    y: Float,
    tilt: Float,
    clear: Float,
    side: Float,
    trays: TrayPlaces,
) {
    // A picture whose part has left the page (its composable is gone) is not drawn.
    if (picture.isReleased) {
        return
    }
    val width = picture.size.width.toFloat()
    val height = picture.size.height.toFloat()
    if (width <= 0f || height <= 0f) {
        return
    }
    // A wide part moves out, away from him, until its inner edge clears his body (never over his face).
    var middleX = x
    val innerEdge = middleX - side * width * trays.scale / 2f
    if (side * (innerEdge - clear) < 0f) {
        middleX = middleX + (clear - innerEdge)
    }
    // As much of it as shows now (it grows from the tray point), level on his wing.
    val drawnScale = trays.scale * trays.amount
    scope.withTransform(
        transformBlock = {
            translate(left = middleX, top = y)
            rotate(degrees = tilt, pivot = Offset.Zero)
            scale(scaleX = drawnScale, scaleY = drawnScale, pivot = Offset.Zero)
            translate(left = -width / 2f, top = -height)
        },
        drawBlock = {
            drawLayer(picture)
        },
    )
}

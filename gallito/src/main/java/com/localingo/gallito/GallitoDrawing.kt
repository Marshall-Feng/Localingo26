package com.localingo.gallito

// GallitoDrawing.kt
//
// What this file does: it turns what Compose knows (the size of his box, or where the page's perch and hint key are)
// into the places his life works with (a PerchSpot and a key box, in the pixels of the canvas he is drawn on), then
// lets his life move on and draw him. In his own box he stands on the box's floor, as big as fits, and his hint peeks
// over the box's bottom edge. On a page he stands on the top edge of the perch box, the size the page asked for, and
// his hint peeks from behind the hint key, smaller (HINT_HEIGHT_DP, the old app's size); the parts the page gives him
// to hold (GallitoHolds) are drawn over him, on his wings. It also watches the page's touches without keeping them.
//
// How it fits: Gallito and GallitoPage (Gallito.kt) call drawInBox, drawOnPage and watchTouches; the boxes come from
// the marks of PlaceMarks.kt, the parts he holds from HeldParts.kt; the life is GallitoActor (player/). The measures
// of the stage view (STAGE_WIDTH, ...) are the engine's (engine/StagePlacement.kt).

import android.graphics.RectF
import android.os.SystemClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import com.localingo.gallito.engine.STAGE_FEET
import com.localingo.gallito.engine.STAGE_HEIGHT
import com.localingo.gallito.engine.STAGE_WIDTH
import com.localingo.gallito.engine.STANDING_HEIGHT
import com.localingo.gallito.player.GallitoActor
import com.localingo.gallito.player.PerchSpot

// How far his feet sink into the edge he stands on, in dp, so they touch it.
private const val FEET_SINK_DP: Float = 2.5f

// How far he may stroll each way from his place on the perch, as a part of the perch box's width.
private const val WALK_SPAN: Float = 0.12f

// How tall he is in a hint on a page (behind a key, or beside a small one), from his feet to his comb, in dp: as small
// as the old app's peek (about 62 dp of him shows over the key: the old one showed 68 on Today, 57 on a task page),
// whatever his size on the perch.
private const val HINT_HEIGHT_DP: Float = 118f

/**
 * Draws Gallito in his own box with [scope] (the box's drawing), in [mood]: he stands on the box's floor, as big as
 * fits the box. [actor] is his life. Gives back nothing.
 */
internal fun drawInBox(actor: GallitoActor, mood: GallitoMood, scope: DrawScope) {
    val width = scope.size.width
    val height = scope.size.height
    // His size: the stage view (STAGE_WIDTH by STAGE_HEIGHT of his sizes) as big as fits the box, in its middle.
    val sizePx = minOf(width / STAGE_WIDTH, height / STAGE_HEIGHT)
    if (sizePx <= 0f) {
        return
    }
    val viewTop = (height - STAGE_HEIGHT * sizePx) / 2f
    val feetX = width / 2f
    val feetY = viewTop + STAGE_FEET * sizePx
    // He stands in the middle of the floor and does not stroll; his room is the box. The place never changes.
    val floor = RectF(0f, feetY, width, height + sizePx)
    val spot = PerchSpot(feetX, feetY, sizePx, feetX, feetX, floor, 0f, 0)
    actor.setPerch(spot)
    // His hint peeks over the box's bottom edge, in its middle (the "key" is under the box).
    val underTheBox = RectF(0f, height, width, height + STANDING_HEIGHT * sizePx)
    actor.setHintKey(underTheBox, 0f, 0.5f, 0)
    drawActor(actor, mood, scope)
}

/**
 * Draws Gallito on a page with [scope] (the drawing of his layer over the page), in [mood]: on the top edge of the box
 * marked as his perch, peeking from behind the hint key in a hint. [stage] is the page's stage. Gives back nothing.
 */
internal fun drawOnPage(stage: GallitoStage, mood: GallitoMood, scope: DrawScope) {
    val actor = stage.actor
    val page = stage.page
    if (actor == null || page == null || !page.isAttached) {
        return
    }
    // The perch: where the marked box is on the page now; none when no box is marked.
    val perchBox = boxOnPage(page, stage.perch)
    if (perchBox == null) {
        actor.setPerch(null)
    } else {
        // His size (a disc diameter) from how tall the page wants him: the height in dp, turned into pixels.
        val heightPx = stage.perchHeight.value * scope.density
        val sizePx = heightPx / STANDING_HEIGHT
        val sink = FEET_SINK_DP * scope.density
        // His size in a hint: the old app's small peek, never bigger than on his perch.
        val hintSizePx = minOf(sizePx, HINT_HEIGHT_DP * scope.density / STANDING_HEIGHT)
        val feetX = perchBox.left + stage.perchAlong * perchBox.width
        // He may stroll a little each way, never past the box's ends.
        var walkLeft = feetX - WALK_SPAN * perchBox.width
        var walkRight = feetX + WALK_SPAN * perchBox.width
        if (walkLeft < perchBox.left) {
            walkLeft = perchBox.left
        }
        if (walkRight > perchBox.right) {
            walkRight = perchBox.right
        }
        val edge = RectF(perchBox.left, perchBox.top, perchBox.right, perchBox.bottom)
        val feetY = perchBox.top + sink
        val spot = PerchSpot(feetX, feetY, sizePx, walkLeft, walkRight, edge, 0f, stage.perchNumber, hintSizePx)
        actor.setPerch(spot)
    }
    // The hint key: where the marked key is now, only while all of it is on the page.
    val keyBox = boxOnPage(page, stage.key)
    if (keyBox == null || keyBox.top < 0f || keyBox.bottom > scope.size.height) {
        actor.setHintKey(null, 0f, stage.keyAlong, stage.keyNumber)
    } else {
        // Its corners are taken as round as they can be (half its height), so he never peeks at a corner.
        val radius = minOf(keyBox.width, keyBox.height) / 2f
        val key = RectF(keyBox.left, keyBox.top, keyBox.right, keyBox.bottom)
        actor.setHintKey(key, radius, stage.keyAlong, stage.keyNumber)
    }
    // The page's size: listening, he comes close at its bottom left (player/CloseUpMove.kt).
    actor.setPage(scope.size.width, scope.size.height, scope.density)
    // Whether the page gives him parts to hold now (Settings' Look).
    actor.holdsParts = stage.held != null
    drawActor(actor, mood, scope)
    // The parts he holds, over him on his wings, cut at the page's sides like him.
    scope.clipRect(
        left = 0f,
        top = 0f,
        right = scope.size.width,
        bottom = scope.size.height,
        block = { drawHeldParts(stage, actor, this) },
    )
}

/**
 * Watches the touches of the page in [scope] without keeping any: each new touch tells [stage]'s Gallito the learner is
 * there. The "Initial" pass sees a touch before the page's own parts, which still get it. Never ends by itself.
 */
internal suspend fun watchTouches(scope: PointerInputScope, stage: GallitoStage) {
    scope.awaitPointerEventScope({
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val actor = stage.actor
            if (event.type == PointerEventType.Press && actor != null) {
                actor.touched(SystemClock.uptimeMillis())
            }
        }
    })
}

// Lets [actor] move on to now and draw him in [mood] on the canvas of [scope], cut at its sides (he never draws over
// what is around his box or page).
private fun drawActor(actor: GallitoActor, mood: GallitoMood, scope: DrawScope) {
    actor.wantedMood = mood
    val now = SystemClock.uptimeMillis()
    val animated = animationsOn()
    scope.drawIntoCanvas({ canvas ->
        val native = canvas.nativeCanvas
        native.save()
        native.clipRect(0f, 0f, scope.size.width, scope.size.height)
        actor.draw(native, now, animated)
        native.restore()
    })
}

// Where the box [box] is on [page] now (page pixels), or null when there is no box or it is not on the page. The box
// may be a line with no height (a card marks its top edge so): its two corners are carried onto the page one by one.
// (Compose's localBoundingBoxOf gives an empty rectangle at the page's corner for such a line, which once put his
// perch at the top left of the window.) A part of the box that a scroll has moved out of sight still counts.
private fun boxOnPage(page: LayoutCoordinates, box: LayoutCoordinates?): Rect? {
    if (box == null || !box.isAttached) {
        return null
    }
    // A box in another window (a dialog, a popup) is not on the page.
    if (box.findRootCoordinates() !== page.findRootCoordinates()) {
        return null
    }
    // Its top left and bottom right corners, in its own pixels, then where each one is on the page (a moving card's
    // offset and a layer's scale are taken in).
    val bottomRight = Offset(box.size.width.toFloat(), box.size.height.toFloat())
    val topLeftOnPage = page.localPositionOf(box, Offset.Zero)
    val bottomRightOnPage = page.localPositionOf(box, bottomRight)
    return Rect(topLeftOnPage, bottomRightOnPage)
}

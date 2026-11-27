package com.localingo.view.core

// CritterDrawing.kt
//
// What this file does: it draws the critters of Gallito's distractions, each as a small drawing at its place (core
// CritterPlace): the sunny yellow butterfly with flapping wings, the autumn leaf, the ladybug (its shell lifting and
// its see-through wings buzzing when it flies), and the soap bubble (gently wobbling, then a ring and eight drops when
// it pops). It draws in canvas pixels of his full-body clips: the caller has placed the canvas as his clip is placed,
// so a critter lands exactly where his eyes look.
//
// How it fits: CritterMove calls one of the draw functions from drawExtras, after Gallito is drawn. The colors are
// the theme tokens gallito_critter_* (attrs_colors.xml). Nothing here flashes: the wings and the bubble only move.

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.localingo.R
import com.localingo.model.app.rig.CritterPlace
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

// The bubble's radius, in canvas pixels.
private const val BUBBLE_RADIUS: Float = 44f

// The ladybug is drawn this much bigger than its shapes below (it reads at phone size).
private const val LADYBUG_SCALE: Float = 1.3f

// How much room around its place a critter may take, in canvas pixels (for fading it as a whole).
private const val ROOM: Float = 160f

/** Draws the critters, with their colors read once from [context]. */
class CritterDrawing(context: Context) {

    // The butterfly.
    private val butterflyUpper: Paint = fill(context.getColor(R.color.gallito_critter_butterfly_upper))
    private val butterflyLower: Paint = fill(context.getColor(R.color.gallito_critter_butterfly_lower))
    private val butterflyEdge: Paint = stroke(context.getColor(R.color.gallito_critter_butterfly_edge), 3f)
    private val ink: Paint = fill(context.getColor(R.color.gallito_critter_ink))
    private val inkLine: Paint = stroke(context.getColor(R.color.gallito_critter_ink), 2.5f)
    private val spot: Paint = fill(context.getColor(R.color.gallito_critter_white))
    private val upperWing: Path = Path()
    private val lowerWing: Path = Path()
    private val antennae: Path = Path()

    // The leaf.
    private val leafFill: Paint = fill(context.getColor(R.color.gallito_critter_leaf))
    private val leafEdge: Paint = stroke(context.getColor(R.color.gallito_critter_leaf_vein), 3f)
    private val leafVeinLine: Paint = stroke(context.getColor(R.color.gallito_critter_leaf_vein), 2.5f)
    private val leafStemLine: Paint = stroke(context.getColor(R.color.gallito_critter_leaf_stem), 4f)
    private val leafShape: Path = Path()
    private val leafVeins: Path = Path()
    private val leafStem: Path = Path()

    // The ladybug.
    private val shellFill: Paint = fill(context.getColor(R.color.gallito_critter_ladybug_shell))
    private val shellEdge: Paint = stroke(context.getColor(R.color.gallito_critter_ladybug_edge), 2.5f)
    private val black: Paint = fill(context.getColor(R.color.gallito_critter_ladybug_black))
    private val legLine: Paint = stroke(context.getColor(R.color.gallito_critter_ladybug_black), 2.5f)
    private val shine: Paint = stroke(context.getColor(R.color.gallito_critter_white), 2.5f)
    private val glint: Paint = fill(context.getColor(R.color.gallito_critter_white))
    private val wingFill: Paint = fill(context.getColor(R.color.gallito_critter_ladybug_wing))
    private val wingEdge: Paint = stroke(context.getColor(R.color.gallito_critter_ladybug_wing_edge), 1.5f)
    private val shell: Path = Path()
    private val legs: Path = Path()
    private val shellShine: Path = Path()

    // The bubble.
    private val bubbleFill: Paint = fill(context.getColor(R.color.gallito_critter_bubble_inside))
    private val bubbleRim: Paint = stroke(context.getColor(R.color.gallito_critter_bubble_blue), 6.5f)
    private val burstRing: Paint = stroke(context.getColor(R.color.gallito_critter_bubble_blue), 5f)
    private val bubbleShine: Paint = stroke(context.getColor(R.color.gallito_critter_white), 7f)
    private val bubbleGlint: Paint = fill(context.getColor(R.color.gallito_critter_white))
    private val dropFill: Paint = fill(context.getColor(R.color.gallito_critter_bubble_drop))
    private val dropEdge: Paint = stroke(context.getColor(R.color.gallito_critter_bubble_blue), 2.5f)
    private val bubbleShinePath: Path = Path()

    private val oval: RectF = RectF()

    init {
        // The butterfly's left wings (the right ones are their mirror), its feelers; it faces up.
        upperWing.moveTo(0f, -4f)
        upperWing.cubicTo(-14f, -40f, -58f, -52f, -54f, -18f)
        upperWing.cubicTo(-52f, -2f, -24f, 4f, 0f, 0f)
        upperWing.close()
        lowerWing.moveTo(0f, 2f)
        lowerWing.cubicTo(-20f, 6f, -40f, 20f, -30f, 36f)
        lowerWing.cubicTo(-20f, 46f, -4f, 26f, 0f, 8f)
        lowerWing.close()
        antennae.moveTo(-2f, -16f)
        antennae.cubicTo(-6f, -28f, -12f, -34f, -16f, -36f)
        antennae.moveTo(2f, -16f)
        antennae.cubicTo(6f, -28f, 12f, -34f, 16f, -36f)

        // The leaf, its middle at (0, 0), its stem to the left.
        leafShape.moveTo(-47f, 0f)
        leafShape.cubicTo(-26f, -25f, 24f, -25f, 47f, 0f)
        leafShape.cubicTo(24f, 25f, -26f, 25f, -47f, 0f)
        leafShape.close()
        leafVeins.moveTo(-46f, 0f)
        leafVeins.lineTo(40f, 0f)
        leafVeins.moveTo(-16f, 0f)
        leafVeins.lineTo(-4f, -12f)
        leafVeins.moveTo(-16f, 0f)
        leafVeins.lineTo(-4f, 12f)
        leafVeins.moveTo(10f, 0f)
        leafVeins.lineTo(22f, -10f)
        leafVeins.moveTo(10f, 0f)
        leafVeins.lineTo(22f, 10f)
        leafStem.moveTo(-47f, 0f)
        leafStem.lineTo(-60f, -4f)

        // The ladybug seen from the side, its feet at (0, 0), its head to the right: a round shell over three legs.
        oval.set(-21f, -20f, 21f, 20f)
        shell.moveTo(-21f, 0f)
        shell.arcTo(oval, 180f, 180f)
        shell.close()
        legs.moveTo(-12f, 0f)
        legs.lineTo(-15f, 5f)
        legs.moveTo(-2f, 0f)
        legs.lineTo(-3f, 6f)
        legs.moveTo(8f, 0f)
        legs.lineTo(10f, 5f)
        shellShine.moveTo(-14f, -13f)
        shellShine.quadTo(-9f, -18.5f, -2f, -18f)

        // The bubble's rim goes from pink through blue to violet across it; inside it is clear, lighter at the edge.
        bubbleRim.shader = LinearGradient(-BUBBLE_RADIUS, -BUBBLE_RADIUS, BUBBLE_RADIUS, BUBBLE_RADIUS,
            intArrayOf(context.getColor(R.color.gallito_critter_bubble_pink),
                context.getColor(R.color.gallito_critter_bubble_blue),
                context.getColor(R.color.gallito_critter_bubble_violet)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        burstRing.shader = bubbleRim.shader
        bubbleFill.shader = RadialGradient(-7f, -8.8f, 52.8f,
            intArrayOf(context.getColor(R.color.gallito_critter_bubble_inside),
                context.getColor(R.color.gallito_critter_bubble_light),
                context.getColor(R.color.gallito_critter_bubble_edge)),
            floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
        // Its shine: an arc of a circle 33 pixels round, at its top left.
        oval.set(-33f, -33f, 33f, 33f)
        bubbleShinePath.arcTo(oval, 205f, 51f, true)
    }

    /**
     * Draws the butterfly at [place] at frame [frame] of its clip, as much as [shown] (0 to 1). Its wings flap a
     * little under four times a second.
     */
    fun drawButterfly(canvas: Canvas, place: CritterPlace, frame: Double, shown: Float) {
        if (shown <= 0f) {
            return
        }
        begin(canvas, place, shown)
        val flap = (0.28 + 0.72 * abs(cos(PI * frame / 8.0))).toFloat()
        // The wings on both sides, each squeezed toward the body by the flap.
        for (mirror in floatArrayOf(1f, -1f)) {
            canvas.save()
            canvas.scale(flap * mirror, 1f)
            canvas.drawPath(upperWing, butterflyUpper)
            canvas.drawPath(upperWing, butterflyEdge)
            canvas.drawPath(lowerWing, butterflyLower)
            canvas.drawPath(lowerWing, butterflyEdge)
            spot.alpha = 217
            canvas.drawCircle(-34f, -24f, 5f, spot)
            canvas.restore()
        }
        // The body and its feelers.
        oval.set(-5.5f, 4f - 22f, 5.5f, 4f + 22f)
        canvas.drawOval(oval, ink)
        canvas.drawPath(antennae, inkLine)
        canvas.drawCircle(-16f, -36f, 3f, ink)
        canvas.drawCircle(16f, -36f, 3f, ink)
        canvas.restore()
    }

    /** Draws the leaf at [place] (its middle), as much as [shown] (0 to 1). */
    fun drawLeaf(canvas: Canvas, place: CritterPlace, shown: Float) {
        if (shown <= 0f) {
            return
        }
        begin(canvas, place, shown)
        canvas.drawPath(leafStem, leafStemLine)
        canvas.drawPath(leafShape, leafFill)
        canvas.drawPath(leafShape, leafEdge)
        canvas.drawPath(leafVeins, leafVeinLine)
        canvas.restore()
    }

    /**
     * Draws the ladybug at [place] (its feet) at frame [frame] of its clip, as much as [shown] (0 to 1); place.extra
     * says how open its wings are (0 closed under its shell, 1 flying: the shell lifts and the see-through wings buzz).
     */
    fun drawLadybug(canvas: Canvas, place: CritterPlace, frame: Double, shown: Float) {
        if (shown <= 0f) {
            return
        }
        begin(canvas, place, shown)
        canvas.scale(LADYBUG_SCALE, LADYBUG_SCALE)
        val open = place.extra.toFloat()
        // Its see-through wings, behind the shell, only while they are open.
        if (open > 0f) {
            val buzz = (10.0 * sin(2.0 * PI * frame / 6.0)).toFloat()
            wingFill.alpha = (191f * open).toInt()
            wingEdge.alpha = (255f * open).toInt()
            drawWing(canvas, -10f, -26f, -28f - buzz)
            drawWing(canvas, 6f, -28f, 22f + buzz)
        }
        canvas.drawPath(legs, legLine)
        canvas.drawCircle(20f, -6f, 8f, black)
        canvas.drawCircle(23f, -8f, 2f, glint)
        // The shell, lifting at the front as the wings open.
        canvas.save()
        canvas.rotate(-16f * open, -20f, 0f)
        canvas.drawPath(shell, shellFill)
        canvas.drawPath(shell, shellEdge)
        canvas.drawCircle(-9f, -8f, 4f, black)
        canvas.drawCircle(3f, -14f, 3.5f, black)
        canvas.drawCircle(11f, -5f, 3.5f, black)
        shine.alpha = 179
        canvas.drawPath(shellShine, shine)
        canvas.restore()
        canvas.restore()
    }

    /**
     * Draws the soap bubble at [place] (its middle) at frame [frame] of its clip, as much as [shown] (0 to 1);
     * place.shown is 1 until it pops, and place.extra is how far the burst has gone after the pop (0 to 1).
     */
    fun drawBubble(canvas: Canvas, place: CritterPlace, frame: Double, shown: Float) {
        if (shown <= 0f) {
            return
        }
        val x = place.x.toFloat()
        val y = place.y.toFloat()
        if (place.shown > 0.0) {
            // Whole: a clear ball with a colored rim and a shine, gently wobbling.
            val wobble = sin(2.0 * PI * frame / 40.0).toFloat()
            canvas.saveLayerAlpha(x - ROOM, y - ROOM, x + ROOM, y + ROOM, (255f * shown).toInt())
            canvas.translate(x, y)
            canvas.scale(1f + 0.035f * wobble, 1f - 0.035f * wobble)
            canvas.drawCircle(0f, 0f, BUBBLE_RADIUS, bubbleFill)
            canvas.drawCircle(0f, 0f, BUBBLE_RADIUS, bubbleRim)
            bubbleShine.alpha = 242
            canvas.drawPath(bubbleShinePath, bubbleShine)
            bubbleGlint.alpha = 230
            canvas.drawCircle(22f, 20f, 5f, bubbleGlint)
            canvas.restore()
            return
        }
        // Popped: a ring that grows and fades, and eight drops that fly out and fade.
        val burst = place.extra.toFloat()
        if (burst <= 0f || burst >= 1f) {
            return
        }
        canvas.saveLayerAlpha(x - ROOM, y - ROOM, x + ROOM, y + ROOM, (255f * shown).toInt())
        canvas.translate(x, y)
        val ringAlpha = 0.9f - 1.6f * burst
        if (ringAlpha > 0f) {
            burstRing.alpha = (255f * ringAlpha).toInt()
            canvas.drawCircle(0f, 0f, BUBBLE_RADIUS * (1f + 0.45f * burst), burstRing)
        }
        val reach = BUBBLE_RADIUS + 52f * sqrt(burst)
        val radius = 8f * (1f - 0.5f * burst)
        dropFill.alpha = (255f * (1f - burst)).toInt()
        dropEdge.alpha = (255f * (1f - burst)).toInt()
        for (index in 0 until 8) {
            val angle = Math.toRadians(index * 45.0 + 20.0)
            val dropX = (cos(angle) * reach).toFloat()
            val dropY = (sin(angle) * reach).toFloat() + 14f * burst * burst
            canvas.drawCircle(dropX, dropY, radius, dropFill)
            canvas.drawCircle(dropX, dropY, radius, dropEdge)
        }
        canvas.restore()
    }

    // Starts drawing a critter at [place]: a layer faded to [shown] round it, moved to its place and turned by its
    // turn. The caller ends it with canvas.restore().
    private fun begin(canvas: Canvas, place: CritterPlace, shown: Float) {
        val x = place.x.toFloat()
        val y = place.y.toFloat()
        canvas.saveLayerAlpha(x - ROOM, y - ROOM, x + ROOM, y + ROOM, (255f * shown).toInt())
        canvas.translate(x, y)
        canvas.rotate(place.turn.toFloat())
    }

    // One see-through wing of the ladybug: an oval round ([x], [y]), turned by [turn] degrees about the shell's top.
    private fun drawWing(canvas: Canvas, x: Float, y: Float, turn: Float) {
        canvas.save()
        canvas.rotate(turn, 0f, -14f)
        oval.set(x - 18f, y - 8f, x + 18f, y + 8f)
        canvas.drawOval(oval, wingFill)
        canvas.drawOval(oval, wingEdge)
        canvas.restore()
    }

    // A paint that fills with [color], with smooth edges.
    private fun fill(color: Int): Paint {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.FILL
        paint.color = color
        return paint
    }

    // A paint that draws round-ended lines [width] canvas pixels wide in [color], with smooth edges.
    private fun stroke(color: Int, width: Float): Paint {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.STROKE
        paint.color = color
        paint.strokeWidth = width
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        return paint
    }
}

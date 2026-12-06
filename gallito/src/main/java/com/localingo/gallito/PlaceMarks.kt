package com.localingo.gallito

// PlaceMarks.kt
//
// What this file does: it holds the two marks a page puts on its boxes: the perch (the box Gallito stands on) and the
// hint key (the key his hint points at). Each mark is a small Compose modifier node that hears from Compose whenever
// its box is placed or moves (onGloballyPositioned) and tells the page's GallitoStage; when its box leaves the page
// (onDetach), it tells the stage too. The stage keeps Compose's own live coordinates of the box, so the drawing always
// finds the box where it is now. Each node is also told apart from the others: a new perch box is a new place, and he
// hops there; the same box moving (a scroll) only carries him along; a new hint key (another step's) ends a peek
// behind the last one. A box whose mark is given another stage (a page leaving the window's one Gallito gets a stage
// nobody draws) stops being the old stage's perch or key at once.
//
// How it fits: gallitoPerch and gallitoHintKey (Gallito.kt) add these marks; GallitoDrawing.kt reads what the stage
// keeps. A "ModifierNodeElement" is how Compose makes and updates a modifier node: create makes the node, update gives
// an existing node new values, and equals tells Compose when nothing changed.

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.unit.Dp

/** The perch mark's values: the page's [stage], where along the box he stands ([along]) and how tall he is there. */
internal class PerchElement(
    val stage: GallitoStage,
    val along: Float,
    val height: Dp,
) : ModifierNodeElement<PerchNode>() {

    override fun create(): PerchNode {
        return PerchNode(stage, along, height)
    }

    override fun update(node: PerchNode) {
        // A box that is given another stage (a page that leaves the window's Gallito) is no perch of the old one any
        // more.
        if (node.stage !== stage) {
            node.leaveStage()
        }
        node.stage = stage
        node.along = along
        node.height = height
    }

    override fun equals(other: Any?): Boolean {
        if (other !is PerchElement) {
            return false
        }
        return other.stage === stage && other.along == along && other.height == height
    }

    override fun hashCode(): Int {
        var hash = stage.hashCode()
        hash = 31 * hash + along.hashCode()
        hash = 31 * hash + height.hashCode()
        return hash
    }
}

/** The perch mark on one box: it tells [stage] where the box is, and that he stands on it. */
internal class PerchNode(
    var stage: GallitoStage,
    var along: Float,
    var height: Dp,
) : Modifier.Node(), GlobalPositionAwareModifierNode {

    // The box was placed or moved: it is the perch now (a box the stage did not have before is a new place).
    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (stage.perchOwner !== this) {
            stage.perchOwner = this
            stage.perchNumber = stage.perchNumber + 1
        }
        stage.perch = coordinates
        stage.perchAlong = along
        stage.perchHeight = height
        stage.boxesMoved.intValue = stage.boxesMoved.intValue + 1
    }

    // The box left the page: when it was the perch, there is none until another box reports.
    override fun onDetach() {
        leaveStage()
    }

    // When this box is its stage's perch, the stage has none until another box reports.
    fun leaveStage() {
        if (stage.perchOwner === this) {
            stage.perchOwner = null
            stage.perch = null
            stage.boxesMoved.intValue = stage.boxesMoved.intValue + 1
        }
    }
}

/** The hint key mark's values: the page's [stage], and where along the key he likes to peek ([along]). */
internal class HintKeyElement(
    val stage: GallitoStage,
    val along: Float,
) : ModifierNodeElement<HintKeyNode>() {

    override fun create(): HintKeyNode {
        return HintKeyNode(stage, along)
    }

    override fun update(node: HintKeyNode) {
        // A key that is given another stage (a page that leaves the window's Gallito) is no hint key of the old one
        // any more.
        if (node.stage !== stage) {
            node.leaveStage()
        }
        node.stage = stage
        node.along = along
    }

    override fun equals(other: Any?): Boolean {
        if (other !is HintKeyElement) {
            return false
        }
        return other.stage === stage && other.along == along
    }

    override fun hashCode(): Int {
        return 31 * stage.hashCode() + along.hashCode()
    }
}

/** The hint key mark on one key: it tells [stage] where the key is. */
internal class HintKeyNode(
    var stage: GallitoStage,
    var along: Float,
) : Modifier.Node(), GlobalPositionAwareModifierNode {

    // The key was placed or moved: it is the hint key now (a key the stage did not have before is a new key).
    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (stage.keyOwner !== this) {
            stage.keyOwner = this
            stage.keyNumber = stage.keyNumber + 1
        }
        stage.key = coordinates
        stage.keyAlong = along
        stage.boxesMoved.intValue = stage.boxesMoved.intValue + 1
    }

    // The key left the page: when it was the hint key, there is none until another key reports.
    override fun onDetach() {
        leaveStage()
    }

    // When this key is its stage's hint key, the stage has none until another key reports.
    fun leaveStage() {
        if (stage.keyOwner === this) {
            stage.keyOwner = null
            stage.key = null
            stage.boxesMoved.intValue = stage.boxesMoved.intValue + 1
        }
    }
}

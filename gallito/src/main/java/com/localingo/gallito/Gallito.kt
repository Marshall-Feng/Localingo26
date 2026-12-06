package com.localingo.gallito

// Gallito.kt
//
// What this file does: it is the whole public API of the gallito module, for Compose pages. Gallito is the app's
// mascot, a small animated rooster drawn by the module's own rig engine. He is decoration: a screen reader never sees
// him, he takes no touch, nothing of him flashes, and with the phone's animations removed he stands still. The page
// never says how he moves; it only says his mood and where he may stand.
//
// The API, in full:
//
//   enum class GallitoMood { IDLE, THINKING, LISTENING, TALKING, JOY, HINT, SURPRISE }
//
//   Gallito(mood, modifier)                     him in a box of his own (give the box a size, about 4 wide to 3 high)
//
//   rememberGallitoStage(): GallitoStage        what a page remembers about him (one per page)
//   GallitoPage(stage, mood, modifier) { ... }  a page with him living on it: he is drawn over the page's content
//   Modifier.gallitoPerch(stage, along, height) the box he stands on: its top edge, at [along] of its width (0 left,
//                                               1 right), [height] tall; a new perch box makes him hop there (the box
//                                               may be a line with no height, such as a card's top edge)
//   Modifier.gallitoHintKey(stage, along)       the key his hint points at: in the HINT mood he flies off and peeks
//                                               out from behind this key, small, near [along] of its width; beside a
//                                               round or small key he stands instead
//   GallitoHolds(stage, left, right)            two parts of the page he holds on his open wings while he is calm
//                                               (Settings' Look: a sample of each key); they take no room where they
//                                               are written, take no touch and are never read out
//
//   readGallitoAhead(context)                   starts reading his calm (IDLE) clip in the background, as the app
//                                               starts, so he can be on the first page's first frame
//   gallitoReady(): Boolean                     true once that clip is read
//
//   GALLITO_HOP_MS                              how long his hop onto a new perch takes until he has landed; a mood
//                                               asked for while he hops shows from then on (a new perch on the same
//                                               edge, a new step of a card, is a quicker hop)
//
// An example page:
//
//   val gallito = rememberGallitoStage()
//   GallitoPage(stage = gallito, mood = GallitoMood.TALKING, modifier = Modifier.fillMaxSize()) {
//       Column {
//           Spacer(modifier = Modifier.height(140.dp))                // room above the card for him to stand in
//           QuestionCard(modifier = Modifier.gallitoPerch(gallito))   // he stands on the card's top edge
//           MainKey(modifier = Modifier.gallitoHintKey(gallito))      // with mood HINT he peeks from behind it
//       }
//   }
//
// and him in a box: Gallito(mood = GallitoMood.LISTENING, modifier = Modifier.size(120.dp, 90.dp)).
//
// A new mood starts at once, from the pose he has (the engine blends the change in about a tenth of a second); only on
// the way back to calm does the mood that leaves play its end part first.
//
// A new perch box makes him hop there. Onto a new card he hops in GALLITO_HOP_MS, takes his new size early when he
// shrinks, and never goes below the card's top edge: a card that rises under him lifts him with it, and he never
// covers its words. A new perch box on the same edge as the last one (a new step of the same card, in place or along
// it: give the perch box a key of the step) is the old app's quicker step hop: he has landed in about 0.58 seconds,
// and a mood asked for shows about 0.63 seconds after the step changed.
//
// The moods: IDLE (calm; he has a little life of his own: blinks, looks, pecks, strolls, and after a long quiet time
// he dozes until a touch on the page or a new mood), THINKING (a model works), LISTENING (the learner speaks: see
// below), TALKING (he asks or says something), JOY (a step is done), HINT (he shows the key that moves the task on;
// the page decides when: on a page he peeks from behind the marked key, small as in the old app (about 60 dp of him over the key);
// at a round or small key, which cannot hide him, he hops down and stands by it, small: on its right when the card has
// room there, else on top of it; then he hops back; in his box he peeks up over the box's bottom edge; with no key
// marked he stays on his perch with a curious look; when the key leaves or a new perch is marked while he peeks,
// he ducks behind the key and comes up on his perch quickly, in about 0.7 seconds, never with a jump (when the new
// perch is a new page's card that rises from below over the key, he steps up onto the key instead and hops onto the
// card's edge, small at first, riding it up as it rises); a JOY asked while
// he peeks, the learner's tap on that key, sends him home the same quick way, landed in about 0.55 seconds, and his
// joy goes on there from its jump, which is at its highest about 0.9 seconds after the tap), and SURPRISE (a short
// mind-blown moment, then he settles). There is no sad mood here: Gallito is never sad about what the learner
// chose or did.
//
// LISTENING on a page is his close-up (the old app's): from whatever he did he takes off and flies up out of the top
// of the page (from beside the record key he flies out past its right edge, across none of the card's words), then
// rises huge from below its bottom edge at its bottom left (in about 0.45 seconds, with a small
// overshoot), tilted a little, listening, while the page dims a little behind him. When the mood leaves LISTENING he
// springs back onto his perch (landed in about 0.45 seconds), and the new mood begins there. His close-up has the
// same place and size on every phone: from the page's bottom left he reaches 243 dp across and 233 dp up, cut by the
// page's left and bottom edges; he is narrower higher up (above 180 dp up at most 181 dp across, above 200 dp up at
// most 158 dp, above 220 dp up at most 116 dp), and as he arrives he is for a moment about 19 dp higher. A page keeps
// its record key and the words he hears clear of him. He still takes no touch and is never read out. In his own box
// (Gallito) he listens on his floor.
//
// A mark goes where the box's edges are in the modifier chain: after a padding, the box inside the padding. The page
// keeps room above the perch box for him (he stands about [height] tall over its top edge), a little free room above
// a wide hint key near its right end (his head shows over it), and room beside a round or small one (or over it).
//
// How it fits: the app's pages call these functions and nothing else of the module. Inside, GallitoActor
// (player/GallitoActor.kt) is his life on a perch, PeekMove his hint, and the engine (engine/) reads and draws the
// clips of res/raw; HeldParts.kt draws the parts he holds. Gallito v2 (his redrawn clips, read ahead in the
// background) came in behind this file: the API stayed the same.

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.localingo.gallito.engine.ClipFiles
import com.localingo.gallito.player.GallitoActor
import com.localingo.gallito.player.clipsToPlay

/**
 * How long Gallito's hop onto a new perch (a new page or step) takes until he has landed and stands in his own shape
 * again, in milliseconds (frame 81 of his hop clip, which he plays from frame 18, at 60 frames a second). A mood the
 * page asks for while he hops shows from then on, so a page that wants a short mood seen on a new perch counts its
 * time from then. Coming from a hint (from behind a key) he is on the new perch sooner, in about 0.7 seconds. A new
 * perch on the same edge (a new step of the same card) is quicker: landed in about 0.58 seconds, a mood shown from
 * about 0.63 seconds.
 */
const val GALLITO_HOP_MS: Long = 1050L

/** Gallito's moods: what a page or a box asks him to show. */
enum class GallitoMood {
    IDLE,
    THINKING,
    LISTENING,
    TALKING,
    JOY,
    HINT,
    SURPRISE,
}

/**
 * Shows Gallito in a box of his own, in [mood]. The [modifier] gives the box its size (about 4 wide to 3 high fits
 * him best: he stands on the box's floor and is as big as fits). Gives back nothing; draws only.
 */
@Composable
fun Gallito(mood: GallitoMood, modifier: Modifier = Modifier) {
    // His life, made once for this box; the clock that moves him on at every frame.
    val context = LocalContext.current
    val actor = remember { GallitoActor(context) }
    val clock = rememberGallitoClock()
    // A box with no meaning for a screen reader (no semantics) and no touch: he is drawn inside it, cut at its sides.
    Spacer(
        modifier = modifier
            .clipToBounds()
            .drawBehind {
                // Reading the clock here makes Compose draw him again at every tick of it.
                clock.longValue
                drawInBox(actor, mood, this)
            },
    )
}

/**
 * What a page remembers about its Gallito: his life, the box he stands on and the key his hint points at. Make one
 * per page with rememberGallitoStage and pass it to GallitoPage, gallitoPerch and gallitoHintKey.
 */
class GallitoStage internal constructor() {

    // His life, made by GallitoPage the first time it draws.
    internal var actor: GallitoActor? = null

    // The page's own place, the perch box's and the hint key's, as Compose reports them (live: they always say where
    // the box is now); the node that reported each one, so a new box is told from a moved one.
    internal var page: LayoutCoordinates? = null
    internal var perch: LayoutCoordinates? = null
    internal var perchOwner: Any? = null
    internal var key: LayoutCoordinates? = null
    internal var keyOwner: Any? = null

    // Where along the perch he stands and how tall he is there; where along the key he likes to peek.
    internal var perchAlong: Float = 0.5f
    internal var perchHeight: Dp = 120.dp
    internal var keyAlong: Float = 0.8f

    // Which perch this is: a new perch box takes the next number, and he hops to it. Which hint key this is: a new key
    // takes the next number (a peek behind the last key then ends: that key has left).
    internal var perchNumber: Int = 0
    internal var keyNumber: Int = 0

    // Counts every report of a box, so the page draws him again when a box moves (also with animations removed).
    internal val boxesMoved = mutableIntStateOf(0)

    // The pictures of the parts the page gives him to hold now (GallitoHolds), or null when it gives him none.
    internal var held: HeldParts? = null
}

/** Takes nothing; gives back the stage of this page, made once and kept while the page is shown. */
@Composable
fun rememberGallitoStage(): GallitoStage {
    return remember { GallitoStage() }
}

/**
 * A page with Gallito living on it: [content] is the page, and he is drawn over it, standing on the box marked with
 * gallitoPerch, in [mood]. [stage] is the page's stage (rememberGallitoStage). Every touch reaches the page; a touch
 * only tells him the learner is there (a sleeping Gallito wakes). Gives back nothing.
 */
@Composable
fun GallitoPage(
    stage: GallitoStage,
    mood: GallitoMood,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // His life, made once for this stage; the clock that moves him on at every frame.
    val context = LocalContext.current
    if (stage.actor == null) {
        stage.actor = GallitoActor(context)
    }
    val clock = rememberGallitoClock()
    Box(
        modifier = modifier
            // The page's own place, to find the perch and the key on it.
            .onGloballyPositioned({ coordinates -> stage.page = coordinates })
            // Every touch is seen first here and left alone, so it still reaches the page.
            .pointerInput(stage, { watchTouches(this, stage) })
    ) {
        // The page first.
        content()
        // Then Gallito over it, on a layer of his own the size of the page: only this layer is drawn again at each
        // tick, not the page. It has no meaning for a screen reader and takes no touch.
        Spacer(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer()
                .drawBehind {
                    // Reading the clock and the count of box reports here makes Compose draw him again whenever one
                    // of them changes.
                    clock.longValue
                    stage.boxesMoved.intValue
                    drawOnPage(stage, mood, this)
                },
        )
    }
}

/**
 * Marks the box Gallito stands on: he stands on its top edge at [along] of its width (0 its left, 1 its right, 0.5 its
 * middle), [height] tall from his feet to his comb. Leave room above the box for him. [stage] is the page's stage.
 * When another box becomes the perch (a new page), he hops there. Gives back the modifier with the mark added.
 */
fun Modifier.gallitoPerch(stage: GallitoStage, along: Float = 0.5f, height: Dp = 120.dp): Modifier {
    return this.then(PerchElement(stage, along, height))
}

/**
 * Marks the key Gallito's hint points at: in the HINT mood he flies off his perch and peeks out from behind this key,
 * small, near [along] of its width (0 its left, 1 its right; away from the key's centered words by default), with a
 * little free room above it. A round or small key (a record key, a pencil) cannot hide him: there he stands by it, on
 * its right when the card has room, else on top of it. [stage] is the page's stage. Gives back the modifier with the
 * mark added.
 */
fun Modifier.gallitoHintKey(stage: GallitoStage, along: Float = 0.8f): Modifier {
    return this.then(HintKeyElement(stage, along))
}

/**
 * Gives Gallito two parts of the page to hold on his open wings while this is shown and he is calm on his perch
 * (Settings' Look shows a sample of each key so): [left] on his wing at the screen's left, [right] on the other, each
 * at its own size (a little bigger or smaller with him), level on the wing, never over his body. They are drawn in
 * the page's theme, over him, and grow in as his wings come up; when this leaves, his wings come down. Written in
 * the page anywhere (after the perch box is best), it takes no room there, and the parts take no touch and are never
 * read out. [stage] is the page's stage. Gives back nothing.
 */
@Composable
fun GallitoHolds(stage: GallitoStage, left: @Composable () -> Unit, right: @Composable () -> Unit) {
    HeldPictures(stage = stage, left = left, right = right)
}

/**
 * Starts reading Gallito's calm (IDLE) clip in the background, the clip every page shows him in first. A clip takes a
 * moment to read, and he is not drawn until it is read, so the app calls this once as it starts (its activity's
 * onCreate), before its first page is drawn: he is then there sooner, or at once. His other clips are read later, as
 * before (when he is first drawn). Takes the context that gives res/raw; gives back nothing at once (gallitoReady says
 * when the clip is read).
 */
fun readGallitoAhead(context: Context) {
    ClipFiles.readAhead(context, clipsToPlay(GallitoMood.IDLE), true)
}

/**
 * Takes nothing; gives back true once Gallito's calm (IDLE) clip is read (or its reading failed), so a page drawn now
 * shows him on its first frame. readGallitoAhead starts the reading.
 */
fun gallitoReady(): Boolean {
    val clips: IntArray = clipsToPlay(GallitoMood.IDLE)
    for (clip in clips) {
        if (!ClipFiles.isReady(clip)) {
            return false
        }
    }
    return true
}

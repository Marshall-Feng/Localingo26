package com.localingo.settings

// PlaceProfileStep.kt
//
// What this file does: it draws Settings > Place profile (the old app's Place profile): the header (caption
// "Settings", title "Place profile") and a card with the switch "Save places" and what it keeps, then, under a thin
// line, that only the kind of place is used, never the exact location. Once the switch is on, "Your places" shows the
// gym (a label, not a key), or "Add a place" before a place is saved (it opens "Where you are"). Turning the switch on
// first asks the app's question "Place cards?" (a QuestionDialog over the window). The step is short, so it is drawn
// larger when the card has room (CardZoom.kt).
//
// How it fits: SettingsPage shows it on its PLACE_PROFILE step, keeps whether the question is open, says what each tap
// does, and gives it Gallito's stage: his hint stands on the switch. Task 2 starts here (from the notification
// "1 new card" or Today's "Add a place"). Task 2's look reuses its parts: PlaceLabel shows a saved place.

import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.localingo.R
import com.localingo.gallito.GallitoStage
import com.localingo.gallito.gallitoHintKey
import com.localingo.ui.AddChip
import com.localingo.ui.AppHeader
import com.localingo.ui.Card
import com.localingo.ui.CardDivider
import com.localingo.ui.KeyKind
import com.localingo.ui.QuestionDialog
import com.localingo.ui.cardZoom
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.drawableBehind
import com.localingo.ui.theme.rememberAppText
import com.localingo.ui.theme.rememberThemeDrawable

// How much larger the place profile is drawn (the old app's zoom for it).
private const val PLACE_PROFILE_ZOOM: Float = 1.3f

/**
 * The place profile. [gallito] is the window's Gallito stage (the switch marks his hint on it). [cardsOn] says
 * whether the switch is on, [placeSaved] whether the gym ([placeName]) is saved, and [asking] whether the question
 * "Place cards?" is open. A tap on the switch runs [onSwitch] with the new value; the question's keys run [onTurnOn]
 * and [onNotNow]; "Add a place" runs [onAddPlace]; the back key runs [onBack]. Gives back nothing.
 */
@Composable
fun PlaceProfileStep(
    gallito: GallitoStage,
    cardsOn: Boolean,
    placeSaved: Boolean,
    placeName: String,
    asking: Boolean,
    onSwitch: (Boolean) -> Unit,
    onTurnOn: () -> Unit,
    onNotNow: () -> Unit,
    onAddPlace: () -> Unit,
    onBack: () -> Unit,
) {
    val text: AppTextStyles = rememberAppText()

    Column(
        modifier = Modifier
            .fillMaxSize()
            // The whole step drawn larger, or smaller when it does not fit the card.
            .cardZoom(largest = PLACE_PROFILE_ZOOM),
    ) {
        AppHeader(
            title = stringResource(R.string.place_profile_title),
            caption = stringResource(R.string.settings_title),
            onBack = onBack,
        )
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))

        // The card of the switch: "Save places" and what it keeps, then, under a thin line, what is never used.
        Card(modifier = Modifier.fillMaxWidth()) {
            SwitchRow(
                title = stringResource(R.string.place_save_title),
                line = stringResource(R.string.place_save_description),
                on = cardsOn,
                onChange = onSwitch,
                // Gallito's hint marks the switch itself: it is small, so he hops onto it (there is no room on its
                // right), clear of the title in every language.
                switchModifier = Modifier.gallitoHintKey(stage = gallito),
            )
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
            CardDivider()
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
            BasicText(text = stringResource(R.string.place_exact_line), style = text.bodySoft)
        }

        // Once the switch is on: the learner's places, or "Add a place" before one is saved.
        if (cardsOn) {
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_l)))
            BasicText(
                text = stringResource(R.string.place_yours_title),
                style = text.cardTitle,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
            if (placeSaved) {
                PlaceLabel(placeName = placeName)
            } else {
                AddChip(words = stringResource(R.string.today_add_place), onTap = onAddPlace)
            }
        }
    }

    // The question, over the whole window while it is open: "Not now", then "Turn on".
    if (asking) {
        QuestionDialog(
            title = stringResource(R.string.place_cards_title),
            words = stringResource(R.string.place_cards_body),
            noWords = stringResource(R.string.place_notify_not_now),
            yesWords = stringResource(R.string.place_cards_turn_on),
            yesKind = KeyKind.MAIN,
            onNo = onNotNow,
            onYes = onTurnOn,
        )
    }
}

/**
 * A saved place, shown as a label (not a key: nothing happens on a tap) with its [placeName] ("gym"), in the chip's
 * look. Gives back nothing.
 */
@Composable
fun PlaceLabel(placeName: String) {
    val text: AppTextStyles = rememberAppText()
    val chip: Drawable = rememberThemeDrawable(R.attr.chipBackground)
    Row(
        modifier = Modifier
            // At least 48 dp high, as a chip.
            .heightIn(min = dimensionResource(R.dimen.size_touch))
            // The chip's face.
            .drawableBehind(chip)
            // The room inside, which keeps the words off the ledge.
            .padding(
                start = dimensionResource(R.dimen.gap_l),
                end = dimensionResource(R.dimen.gap_l),
                top = dimensionResource(R.dimen.chip_padding_top),
                bottom = dimensionResource(R.dimen.chip_padding_bottom),
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(text = placeName, style = text.body)
    }
}

package com.localingo.settings

// WhereYouAreStep.kt
//
// What this file does: it draws Settings > Where you are, the simulated arrival at the gym (a new step, drawn in the
// old app's look of the place profile and the Focus rows): the header (caption "Settings", title "Where you are"), a
// card with the pin in a pale terracotta disc and "At the gym", what is simulated (there is no GPS), a thin line and
// what is kept (only the kind of place), and the main key "Save this place" at the card's bottom. The step is short,
// so it is drawn larger when the card has room (CardZoom.kt).
//
// How it fits: SettingsPage shows it on its WHERE_YOU_ARE step (after "Turn on" in the place profile's question) and
// gives it Gallito's stage: his hint peeks out over "Save this place". "Save this place" runs onSave: back to Today,
// where the gym's chip and its notification wait.

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.gallito.GallitoStage
import com.localingo.gallito.gallitoHintKey
import com.localingo.ui.AppHeader
import com.localingo.ui.Card
import com.localingo.ui.CardDivider
import com.localingo.ui.ClayKey
import com.localingo.ui.IconRow
import com.localingo.ui.KeyKind
import com.localingo.ui.cardZoom
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

// How much larger the step is drawn (the place profile's zoom).
private const val WHERE_ZOOM: Float = 1.3f

// Where along the main key Gallito's hint peeks out: near its right end, away from its centered words.
private const val HINT_ALONG: Float = 0.85f

/**
 * Where you are, at the place [placeName] ("gym"). [gallito] is the window's Gallito stage (the main key marks his
 * hint on it). "Save this place" runs [onSave]; the back key runs [onBack]. Gives back nothing.
 */
@Composable
fun WhereYouAreStep(gallito: GallitoStage, placeName: String, onSave: () -> Unit, onBack: () -> Unit) {
    val text: AppTextStyles = rememberAppText()
    val atPlace: String = stringResource(R.string.today_chip_place_named, placeName)

    Column(
        modifier = Modifier
            .fillMaxSize()
            // The whole step drawn larger, or smaller when it does not fit the card.
            .cardZoom(largest = WHERE_ZOOM),
    ) {
        AppHeader(
            title = stringResource(R.string.place_where_title),
            caption = stringResource(R.string.settings_title),
            onBack = onBack,
        )
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))

        // The card of the place: the pin and "At the gym", what is simulated, a thin line, what is kept.
        Card(modifier = Modifier.fillMaxWidth()) {
            IconRow(icon = R.drawable.ic_place, words = atPlace, wordsStyle = text.cardTitle)
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
            BasicText(text = stringResource(R.string.place_where_simulated), style = text.body)
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
            CardDivider()
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
            BasicText(text = stringResource(R.string.place_exact_line), style = text.smallSoft)
        }

        // The room that is left, then the one main key at the bottom: it saves the gym. Gallito's hint peeks out
        // from behind it.
        Spacer(modifier = Modifier.weight(1f))
        ClayKey(
            words = stringResource(R.string.place_where_save),
            kind = KeyKind.MAIN,
            onTap = onSave,
            modifier = Modifier
                .fillMaxWidth()
                .gallitoHintKey(stage = gallito, along = HINT_ALONG),
        )
    }
}

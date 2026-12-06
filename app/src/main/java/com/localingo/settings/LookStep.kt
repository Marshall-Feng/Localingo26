package com.localingo.settings

// LookStep.kt
//
// What this file does: it draws Settings > Look (the old app's Look): the header (caption "Settings", title "Look"),
// the five themes as tiles, two side by side, each drawn in its own theme so the learner sees a look before choosing
// it, and under them a card with the switch "Match the phone" (Clay while the phone is light, Night while it is dark).
// The chosen theme's tile has a check; a tap changes the look of the whole app at once. Turning "Match the phone" off
// goes back to Clay, the default. The step is short, so it is drawn a fifth larger when the card has room
// (CardZoom.kt). Gallito, in the middle of the card's top edge, holds two sample keys on his open wings, as in the old
// app: the main key "Next" and the goal chip "Travel", drawn in the chosen look, so a new look shows at once on real
// keys. They are only pictures: no touch, no keyboard focus, never read out.
//
// How it fits: SettingsPage shows it on its LOOK step and says what each tap does. The tiles are OptionTile.kt, the
// switch SwitchRow.kt; the sample keys are ClayKey.kt and Chip.kt, given to Gallito with the gallito module's
// GallitoHolds.

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.gallito.GallitoHolds
import com.localingo.gallito.GallitoStage
import com.localingo.ui.AppHeader
import com.localingo.ui.Card
import com.localingo.ui.ChoiceChip
import com.localingo.ui.ClayKey
import com.localingo.ui.KeyKind
import com.localingo.ui.cardZoom
import com.localingo.ui.theme.AppTheme
import com.localingo.ui.theme.FIVE_THEMES
import com.localingo.ui.theme.ThemeChoice
import com.localingo.ui.theme.themeNameOf

// How much larger the Look step is drawn (the old app's zoom for it).
private const val LOOK_ZOOM: Float = 1.2f

/**
 * Settings > Look, with the [chosen] look; a theme tile's tap and the switch run [onChoose] with the new look. The
 * back key runs [onBack]. [gallito] is the stage the sample keys are given to (Gallito holds them while this step is
 * the shown one). Gives back nothing.
 */
@Composable
fun LookStep(gallito: GallitoStage, chosen: ThemeChoice, onChoose: (ThemeChoice) -> Unit, onBack: () -> Unit) {
    // The two sample keys Gallito holds, in the look shown now: the main key on his left wing, the goal chip on his
    // right. They take no room here, and a tap on them does nothing (no touch reaches them anyway).
    GallitoHolds(
        stage = gallito,
        left = {
            ClayKey(words = stringResource(R.string.look_sample_next), kind = KeyKind.MAIN, onTap = {})
        },
        right = {
            ChoiceChip(words = stringResource(R.string.look_sample_travel), chosen = false, onTap = {})
        },
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            // The whole step drawn a fifth larger, or smaller when it does not fit the card.
            .cardZoom(largest = LOOK_ZOOM),
    ) {
        AppHeader(
            title = stringResource(R.string.settings_group_look),
            caption = stringResource(R.string.settings_title),
            onBack = onBack,
        )
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))

        // The five themes are one choice: selectableGroup tells a screen reader that the tiles inside are the answers
        // of one question.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
        ) {
            // Two to a row: the first and second, the third and fourth, then the fifth alone.
            var index: Int = 0
            while (index < FIVE_THEMES.size) {
                val left: ThemeChoice = FIVE_THEMES[index]
                Row(modifier = Modifier.fillMaxWidth()) {
                    ThemeTile(choice = left, chosen = chosen, onChoose = onChoose, modifier = Modifier.weight(1f))
                    Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_s)))
                    // The right tile, or an empty place of the same width after the last theme.
                    if (index + 1 < FIVE_THEMES.size) {
                        val right: ThemeChoice = FIVE_THEMES[index + 1]
                        ThemeTile(choice = right, chosen = chosen, onChoose = onChoose, modifier = Modifier.weight(1f))
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
                Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
                index = index + 2
            }
        }
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))

        // "Match the phone", a switch in a card: on, the look follows the phone; off, back to Clay.
        Card(modifier = Modifier.fillMaxWidth()) {
            SwitchRow(
                title = stringResource(themeNameOf(ThemeChoice.MATCH_PHONE)),
                line = stringResource(R.string.theme_match_phone_line),
                on = chosen == ThemeChoice.MATCH_PHONE,
                onChange = { on: Boolean ->
                    if (on) {
                        onChoose(ThemeChoice.MATCH_PHONE)
                    } else {
                        onChoose(ThemeChoice.CLAY)
                    }
                },
            )
        }
    }
}

// The tile of the theme [choice], drawn in that theme, placed by [modifier]; checked when it is the [chosen] look. A
// tap runs [onChoose] with [choice].
@Composable
private fun ThemeTile(choice: ThemeChoice, chosen: ThemeChoice, onChoose: (ThemeChoice) -> Unit, modifier: Modifier) {
    AppTheme(choice = choice) {
        OptionTile(
            name = stringResource(themeNameOf(choice)),
            line = null,
            chosen = chosen == choice,
            onTap = { onChoose(choice) },
            modifier = modifier,
        )
    }
}

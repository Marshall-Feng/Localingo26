package com.localingo.settings

// SettingsMainStep.kt
//
// What this file does: it draws Settings' first step (the old app's Settings): the header "Settings" and two tiles side
// by side: "Look" with the name of the theme in use, and "Place profile" with "On" or "Off". A tap on a tile opens its
// step. Gallito stands at the card's tab corner, by the header.
//
// How it fits: SettingsPage shows it on its MAIN step and says what each tap does. The tiles are SettingsTile.kt.

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.ui.AppHeader
import com.localingo.ui.theme.ThemeChoice
import com.localingo.ui.theme.themeNameOf

/**
 * Settings' first step. [chosen] is the look in use and [placeCardsOn] whether the place profile is on. The tiles
 * run [onOpenLook] and [onOpenPlaceProfile]; the back key runs [onBack]. Gives back nothing.
 */
@Composable
fun SettingsMainStep(
    chosen: ThemeChoice,
    placeCardsOn: Boolean,
    onOpenLook: () -> Unit,
    onOpenPlaceProfile: () -> Unit,
    onBack: () -> Unit,
) {
    // The place profile tile's line: whether it is on.
    var placeLine: String = stringResource(R.string.settings_off)
    if (placeCardsOn) {
        placeLine = stringResource(R.string.settings_on)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        AppHeader(title = stringResource(R.string.settings_title), onBack = onBack)
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
        // The two tiles side by side, as wide as each other.
        Row(modifier = Modifier.fillMaxWidth()) {
            SettingsTile(
                icon = R.drawable.ic_palette,
                name = stringResource(R.string.settings_group_look),
                line = stringResource(themeNameOf(chosen)),
                onTap = onOpenLook,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_s)))
            SettingsTile(
                icon = R.drawable.ic_place,
                name = stringResource(R.string.place_profile_title),
                line = placeLine,
                onTap = onOpenPlaceProfile,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

package com.localingo.task2

// NewCardNotice.kt
//
// What this file does: it draws the in-app notification "1 new card" on Today, drawn like the phone's own
// notification of the old app: a white card with the app's badge (a speech bubble on a terracotta disc) at its start,
// "Localingo", "1 new card" and its line in the middle, and a round close key at its end. It is drawn by the app
// itself, inside its own window, so it needs no permission. It has two lines:
//  - before the learner has a place: "Phrases for the places you go" (it opens Settings > Place profile);
//  - once the gym is saved (the simulated arrival): "At the gym? What fits today?" (it opens the visit).
// A tap anywhere on it opens its card; the round close key puts it away. It also says when it has come: a moment
// after Today appears with a card waiting (rememberNoticeArrived).
//
// How it fits: TodayPage shows it in the place of Gallito's bubble while a card waits (the bubble fades out and the
// notice slides down into its place); MainActivity says when a card waits and what a tap does. Task 2 starts from
// it, as the storyboard starts from the phone's notification.

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.localingo.R
import com.localingo.ui.Card
import com.localingo.ui.Icon
import com.localingo.ui.RoundKey
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText
import kotlinx.coroutines.delay

// How long Today waits before the notification comes, in milliseconds: Today is seen first, then the notification.
private const val ARRIVE_DELAY_MS: Long = 900L

/**
 * Takes whether a card waits ([waiting]); gives back whether the notification has come: ARRIVE_DELAY_MS after a card
 * starts waiting, and at once false when it no longer waits.
 */
@Composable
fun rememberNoticeArrived(waiting: Boolean): Boolean {
    val arrived: MutableState<Boolean> = remember { mutableStateOf(false) }
    // Each time "waiting" changes: wait a moment before the notification comes; it goes at once.
    LaunchedEffect(waiting) {
        if (waiting) {
            delay(ARRIVE_DELAY_MS)
            arrived.value = true
        } else {
            arrived.value = false
        }
    }
    return arrived.value
}

/**
 * The card of the notification, as wide as its place, placed by [modifier]. [atPlace] says whether the gym is saved
 * (its line asks what fits today). A tap on it runs [onOpen]; the close key runs [onDismiss]. Gives back nothing.
 */
@Composable
fun NewCardNotice(atPlace: Boolean, onOpen: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val text: AppTextStyles = rememberAppText()

    // The line under the title: the gym's question once the gym is saved, else the offer of place cards.
    var line: String = stringResource(R.string.notice_place_cards)
    if (atPlace) {
        val gym: String = stringResource(R.string.place_gym)
        line = stringResource(R.string.place_at, gym) + " " + stringResource(R.string.place_fits)
    }

    // A tap anywhere on the card opens it; the card moves with no ripple, like the app's other cards.
    val touches: MutableInteractionSource = remember { MutableInteractionSource() }
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(interactionSource = touches, indication = null, role = Role.Button, onClick = onOpen),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // The app's badge: a speech bubble on a terracotta disc.
            Box(
                modifier = Modifier
                    .size(dimensionResource(R.dimen.notice_badge))
                    .background(color = colorResource(R.color.accent), shape = CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(id = R.drawable.ic_notice, color = colorResource(R.color.on_accent))
            }
            Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_m)))

            // The app's name, the title and the line.
            Column(modifier = Modifier.weight(1f)) {
                BasicText(text = stringResource(R.string.app_name), style = text.caption)
                BasicText(text = stringResource(R.string.notice_new_card), style = text.bodyBold)
                BasicText(text = line, style = text.smallSoft)
            }
            Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_s)))

            // The close key: it puts the notification away without opening it.
            RoundKey(
                icon = R.drawable.ic_close,
                description = stringResource(R.string.notice_dismiss),
                onTap = onDismiss,
            )
        }
    }
}

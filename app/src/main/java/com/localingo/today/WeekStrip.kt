package com.localingo.today

// WeekStrip.kt
//
// What this file does: it draws the seven days of the shown week on Today, Monday first, with an arrow on each side
// above them to go to the previous or the next week. Each day is a letter over a disc (day_circle), with a little room
// under the disc for a dot. The disc's color says which day it is: today is terracotta, a day with a real use of a
// phrase is yellow, a day with a check-in is the pale terracotta, any other day is white with a thin line. What
// happened on a day is also shown by a shape, so it never rests on color alone (and today's terracotta stays whatever
// happened):
//  - a day with a check-in shows a check mark on its disc instead of its number;
//  - a day with a real use of a phrase has a small yellow dot under its disc.
// Every day also has a spoken description for a screen reader (the day's name, "today" for today, and what happened).
// The days open nothing; only the two arrows can be tapped.
//
// How it fits: TodayPage draws it with the days of weekOf (ThisWeek.kt) and holds which week is shown; the arrows
// tell it through onPreviousWeek and onNextWeek. The discs are the drawables bg_day_today, bg_day_used, bg_day_done
// and bg_day_none, in the page's theme; the check mark is the theme's (ic_check_circle_filled). It is the old app's
// week strip, with the check mark, the dot and the week arrows added.

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.localingo.R
import com.localingo.ui.Icon
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.drawableBehind
import com.localingo.ui.theme.rememberAppText
import com.localingo.ui.theme.rememberDrawable
import java.util.Locale

/**
 * The week strip: the seven [days] side by side, as wide as [modifier] allows, under two arrows that call
 * [onPreviousWeek] and [onNextWeek]. Gives back nothing.
 */
@Composable
fun WeekStrip(
    days: List<DayMark>,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val text: AppTextStyles = rememberAppText()
    // The four discs, in the page's theme.
    val today: Drawable = rememberDrawable(R.drawable.bg_day_today)
    val used: Drawable = rememberDrawable(R.drawable.bg_day_used)
    val done: Drawable = rememberDrawable(R.drawable.bg_day_done)
    val none: Drawable = rememberDrawable(R.drawable.bg_day_none)

    Column(modifier = modifier.fillMaxWidth()) {
        // The two week arrows, one at each end.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WeekArrow(symbol = "‹", description = stringResource(R.string.ui_week_previous), onTap = onPreviousWeek)
            Spacer(modifier = Modifier.weight(1f))
            WeekArrow(symbol = "›", description = stringResource(R.string.ui_week_next), onTap = onNextWeek)
        }

        // The seven days. (Plain Modifier here: [modifier] was already used by the Column.)
        Row(modifier = Modifier.fillMaxWidth()) {
            for (day in days) {
                // The disc's color: today wins over the other marks; a real use wins over a check-in. (The check
                // mark and the dot show the marks on today too.)
                var disc: Drawable = none
                if (day.today) {
                    disc = today
                } else if (day.used) {
                    disc = used
                } else if (day.checkedIn) {
                    disc = done
                }
                Day(
                    day = day,
                    disc = disc,
                    text = text,
                    // The seven days share the width equally.
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

// One arrow of the strip: the [symbol] in a 48 dp touch target, spoken as [description], calling [onTap]. Gives back
// nothing.
@Composable
private fun WeekArrow(symbol: String, description: String, onTap: () -> Unit) {
    val text: AppTextStyles = rememberAppText()
    Box(
        modifier = Modifier
            // The smallest comfortable touch target.
            .size(48.dp)
            .clickable(onClickLabel = description, onClick = onTap)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text = symbol, style = text.smallBold.copy(color = colorResource(R.color.text)))
    }
}

// One [day]: its narrow letter over its [disc] (with the day's number, or a check mark after a check-in), and under
// the disc a dot after a real use, in the [text] styles, placed by [modifier]. A screen reader hears one description
// for the whole day.
@Composable
private fun Day(day: DayMark, disc: Drawable, text: AppTextStyles, modifier: Modifier) {
    val description: String = spokenDay(LocalContext.current, day)
    // The narrow day name ("M", "T", ...) in the phone's language; today's is terracotta and bold.
    var letterStyle: TextStyle = text.caption
    // The day's number (or its check mark) is bold; on today's terracotta disc it is in the color made for text on the
    // accent.
    var numberColor: Color = colorResource(R.color.text)
    if (day.today) {
        letterStyle = text.captionBold.copy(color = colorResource(R.color.accent_strong))
        numberColor = colorResource(R.color.on_accent)
    }
    val numberStyle: TextStyle = text.smallBold.copy(color = numberColor)
    Column(
        modifier = modifier
            // The letter, the disc and the dot are one thing for a screen reader, which hears the day's description.
            .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = day.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Locale.getDefault()),
            style = letterStyle,
        )
        Box(
            modifier = Modifier
                // gap_s under the letter.
                .padding(top = dimensionResource(R.dimen.gap_s))
                // The disc's size, day_circle.
                .size(dimensionResource(R.dimen.day_circle))
                // The disc of the day's mark.
                .drawableBehind(disc),
            contentAlignment = Alignment.Center,
        ) {
            // A check mark after a check-in, else the day's number.
            if (day.checkedIn) {
                Icon(id = R.drawable.ic_check_circle_filled, color = numberColor)
            } else {
                BasicText(text = day.date.dayOfMonth.toString(), style = numberStyle)
            }
        }

        // The room under the disc is always kept, so the strip keeps its height when a dot appears.
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xs)))
        if (day.used) {
            UseDot()
        } else {
            Spacer(modifier = Modifier.size(dimensionResource(R.dimen.size_day_dot)))
        }
    }
}

// The small dot under a day with a real use of a phrase: yellow with a darker rim, the colors of the real-use goal's
// bar. Gives back nothing.
@Composable
private fun UseDot() {
    Box(
        modifier = Modifier
            // The dot's size, size_day_dot (8 dp).
            .size(dimensionResource(R.dimen.size_day_dot))
            // The goal's yellow, in a circle.
            .background(color = colorResource(R.color.goal), shape = CircleShape)
            // A thin darker rim, so the dot shows on a white card too.
            .border(
                width = dimensionResource(R.dimen.border),
                color = colorResource(R.color.goal_ledge),
                shape = CircleShape,
            ),
    )
}

// The day's spoken description in [context]'s language, built one part at a time from the day's name ("Monday"):
// "today" for today, then "checked in" after a check-in and "used a phrase" after a real use; a day before or after
// today with neither gets "nothing yet". Each of these words is a pattern that adds its part after the words so far
// (", today"), so the parts follow one another: "Monday, today, checked in, used a phrase".
private fun spokenDay(context: Context, day: DayMark): String {
    var spoken: String = day.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault())
    if (day.today) {
        spoken = context.getString(R.string.ui_day_today, spoken)
    }
    if (day.checkedIn) {
        spoken = context.getString(R.string.ui_day_checked_in, spoken)
    }
    if (day.used) {
        spoken = context.getString(R.string.ui_day_used, spoken)
    }
    if (!day.today && !day.checkedIn && !day.used) {
        spoken = context.getString(R.string.ui_day_nothing, spoken)
    }
    return spoken
}

package com.localingo.settings

// NotificationsStep.kt
//
// it draws Settings > Notifications: the header (caption "Settings", title "Notifications"), a
// card with the switch "Daily reminder", and, once the switch is on, a tile with the reminder time that opens the
// phone's time picker. When the phone has blocked notifications for the app, a line says so and a key opens the
// phone's settings for the app.
//
// SettingsPage shows it on its NOTIFICATIONS step. MainActivity keeps the values, asks for the
// permission and schedules the reminder (CheckInWorker.kt).

import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.ui.AppHeader
import com.localingo.ui.Card
import com.localingo.ui.ClayKey
import com.localingo.ui.KeyKind
import com.localingo.ui.cardZoom
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText
import java.util.Calendar
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import com.localingo.ui.ChoiceChip

// How much larger the step is drawn when the card has room.
private const val NOTIFICATIONS_ZOOM: Float = 1.2f

/**
 * Settings > Notifications. [on] says whether the daily reminder is on, [blocked] whether the phone refused the
 * permission, and [hour] and [minute] (24-hour) are the reminder time. The switch runs [onSwitch] with the new value;
 * a time chosen in the picker runs [onPickTime]; the key for a blocked permission runs [onOpenPhoneSettings]; the back
 * key runs [onBack]. Gives back nothing.
 */
@Composable
fun NotificationsStep(
    on: Boolean,
    blocked: Boolean,
    hour: Int,
    minute: Int,
    onSwitch: (Boolean) -> Unit,
    onPickTime: (Int, Int) -> Unit,
    onOpenPhoneSettings: () -> Unit,
    onBack: () -> Unit,
) {
    val text: AppTextStyles = rememberAppText()
    val context: Context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .cardZoom(largest = NOTIFICATIONS_ZOOM),
    ) {
        AppHeader(
            title = stringResource(R.string.settings_notifications_title),
            caption = stringResource(R.string.settings_title),
            onBack = onBack,
        )
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))

        Card(modifier = Modifier.fillMaxWidth()) {
            SwitchRow(
                title = stringResource(R.string.notif_switch_title),
                line = stringResource(R.string.notif_switch_line),
                on = on,
                onChange = onSwitch,
            )
        }

        // The phone said no: say so, and offer the phone's own settings for the app.
        if (blocked && !on) {
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
            BasicText(text = stringResource(R.string.notif_blocked_line), style = text.bodySoft)
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
            ClayKey(
                words = stringResource(R.string.notif_open_settings),
                kind = KeyKind.MAIN,
                onTap = onOpenPhoneSettings,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Once the reminder is on: the time, which opens the phone's time picker.
        if (on) {
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_l)))
            BasicText(text = stringResource(R.string.notif_time_title), style = text.cardTitle)
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
            TimeChoices(context = context, hour = hour, minute = minute, onPickTime = onPickTime)
        }
    }
}

private fun showTimePicker(context: Context, hour: Int, minute: Int, onPicked: (Int, Int) -> Unit) {
    TimePickerDialog(
        context,
        android.R.style.Theme_Holo_Light_Dialog_NoActionBar,
        TimePickerDialog.OnTimeSetListener { _, pickedHour: Int, pickedMinute: Int -> onPicked(pickedHour, pickedMinute) },
        hour,
        minute,
        DateFormat.is24HourFormat(context),
    ).show()
}

// The time as the phone writes it ("9:00 AM" or "09:00").
private fun formatTime(context: Context, hour: Int, minute: Int): String {
    val calendar: Calendar = Calendar.getInstance()
    calendar.set(Calendar.HOUR_OF_DAY, hour)
    calendar.set(Calendar.MINUTE, minute)
    return DateFormat.getTimeFormat(context).format(calendar.time)
}


// Four ready-made times in two rows, and "Other time", which opens the spinner. The chosen one has its chip checked.
@Composable
private fun TimeChoices(context: Context, hour: Int, minute: Int, onPickTime: (Int, Int) -> Unit) {
    val presets: List<Pair<Int, Int>> = listOf(8 to 0, 12 to 0, 18 to 0, 21 to 0)
    var isPreset: Boolean = false
    for (preset in presets) {
        if (preset.first == hour && preset.second == minute) {
            isPreset = true
        }
    }

    var otherWords: String = stringResource(R.string.notif_other_time)
    if (!isPreset) {
        otherWords = formatTime(context, hour, minute)
    }

    Column {
        Row {
            PresetChip(context, presets[0], hour, minute, onPickTime)
            Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_s)))
            PresetChip(context, presets[1], hour, minute, onPickTime)
        }
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
        Row {
            PresetChip(context, presets[2], hour, minute, onPickTime)
            Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_s)))
            PresetChip(context, presets[3], hour, minute, onPickTime)
        }
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
        ChoiceChip(
            words = otherWords,
            chosen = !isPreset,
            onTap = { showTimePicker(context, hour, minute, onPickTime) },
        )
    }
}

@Composable
private fun PresetChip(
    context: Context,
    time: Pair<Int, Int>,
    hour: Int,
    minute: Int,
    onPickTime: (Int, Int) -> Unit,
) {
    ChoiceChip(
        words = formatTime(context, time.first, time.second),
        chosen = time.first == hour && time.second == minute,
        onTap = { onPickTime(time.first, time.second) },
    )
}
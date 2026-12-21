package com.decoapps.mealieapp.wear.ui.mealplan

import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// The only Android/JVM-specific date code of the watch UI.

/** "lun 21 dic" / "Mon, Dec 21". */
fun LocalDate.watchDayText(locale: Locale = Locale.getDefault()): String =
    DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale)
        .format(toJavaLocalDate())

/** "21 dic" / "Dec 21". */
fun LocalDate.watchShortText(locale: Locale = Locale.getDefault()): String =
    DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "dMMM"), locale)
        .format(toJavaLocalDate())

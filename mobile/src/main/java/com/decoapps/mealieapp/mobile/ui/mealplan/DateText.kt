package com.decoapps.mealieapp.mobile.ui.mealplan

import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

// The only Android/JVM-specific part of the planner UI: localized date text.
// On iOS this file is the one to replace (e.g. with NSDateFormatter).

/** "lunedì 21 dicembre" / "Monday, December 21", capitalized. */
fun LocalDate.dayTitle(locale: Locale = Locale.getDefault()): String =
    DateTimeFormatter.ofPattern(skeleton(locale, "EEEEdMMMM"), locale)
        .format(toJavaLocalDate())
        .replaceFirstChar { it.titlecase(locale) }

/** "21 dic" / "Dec 21". */
fun LocalDate.shortText(locale: Locale = Locale.getDefault()): String =
    DateTimeFormatter.ofPattern(skeleton(locale, "dMMM"), locale).format(toJavaLocalDate())

/** "21/12/26": compact date for chips. */
fun LocalDate.numericText(locale: Locale = Locale.getDefault()): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(locale).format(toJavaLocalDate())

fun rangeText(start: LocalDate, end: LocalDate): String = "${start.shortText()} – ${end.shortText()}"

/** Best localized pattern for the fields in [skeleton] (e.g. day before month in Italian). */
private fun skeleton(locale: Locale, skeleton: String): String =
    android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton)

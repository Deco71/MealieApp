package com.decoapps.mealieapp.shared.recipe

import com.decoapps.mealieapp.shared.api.model.Recipe
import com.decoapps.mealieapp.shared.api.model.RecipeIngredient
import com.decoapps.mealieapp.shared.api.model.RecipeStep
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.round

// Pure Kotlin: how a recipe is shown on the phone and the watch. Reusable on iOS.

/** Ingredients under an optional section title ("For the dough"). */
data class IngredientSection(val title: String?, val ingredients: List<RecipeIngredient>)

/** A step with its number, counted across sections as Mealie does. */
data class NumberedStep(val number: Int, val step: RecipeStep)

data class StepSection(val title: String?, val steps: List<NumberedStep>)

/** In Mealie a title on an ingredient starts a new section with it. */
fun ingredientSections(ingredients: List<RecipeIngredient>): List<IngredientSection> =
    sections(ingredients, { it.title }) { title, items -> IngredientSection(title, items) }

fun stepSections(steps: List<RecipeStep>): List<StepSection> {
    val numbered = steps.mapIndexed { index, step -> NumberedStep(index + 1, step) }
    return sections(numbered, { it.step.title }) { title, items -> StepSection(title, items) }
}

private fun <T, S> sections(items: List<T>, title: (T) -> String?, make: (String?, List<T>) -> S): List<S> {
    val result = mutableListOf<S>()
    var currentTitle: String? = null
    var current = mutableListOf<T>()
    items.forEach { item ->
        val itemTitle = title(item)?.takeIf { it.isNotBlank() }
        if (itemTitle != null && (current.isNotEmpty() || currentTitle != null)) {
            result += make(currentTitle, current)
            current = mutableListOf()
        }
        if (itemTitle != null) currentTitle = itemTitle
        current += item
    }
    if (current.isNotEmpty() || currentTitle != null) result += make(currentTitle, current)
    return result
}

/**
 * The ingredient as text, with its quantity multiplied by [scale].
 * Mealie's own text is used when nothing is scaled; ingredients without a
 * quantity (free text) cannot be scaled and stay as they are.
 */
fun RecipeIngredient.text(scale: Double = 1.0): String {
    val amount = quantity?.takeIf { it > 0 }
    if (amount == null || scale == 1.0) {
        display.takeIf { it.isNotBlank() }?.let { return it }
    }
    val scaled = amount?.times(scale)
    val parts = buildList {
        scaled?.let { add(formatQuantity(it)) }
        unit?.let { u ->
            val plural = scaled != null && scaled > 1
            add(
                when {
                    u.useAbbreviation && u.abbreviation.isNotBlank() -> u.abbreviation
                    plural && !u.pluralName.isNullOrBlank() -> u.pluralName
                    else -> u.name
                },
            )
        }
        food?.let { f -> add(if (scaled != null && scaled > 1 && !f.pluralName.isNullOrBlank()) f.pluralName else f.name) }
        note?.takeIf { it.isNotBlank() }?.let { add(it) }
    }
    return parts.joinToString(" ").ifBlank { originalText ?: display }
}

private val FRACTIONS = listOf(0.25 to "¼", 1.0 / 3 to "⅓", 0.5 to "½", 2.0 / 3 to "⅔", 0.75 to "¾")

/** 1.5 -> "1½", 0.333 -> "⅓", 2.4 -> "2.4", 3.0 -> "3", 53.33 -> "53" (big amounts need no fractions). */
fun formatQuantity(value: Double): String {
    if (value >= 10) return round(value).toLong().toString()
    val whole = floor(value)
    val fraction = value - whole
    if (fraction < 0.02) return whole.toLong().toString()
    if (fraction > 0.98) return (whole + 1).toLong().toString()
    FRACTIONS.firstOrNull { abs(it.first - fraction) < 0.02 }?.let { (_, symbol) ->
        return if (whole > 0) "${whole.toLong()}$symbol" else symbol
    }
    val rounded = round(value * 100) / 100
    return rounded.toString().trimEnd('0').trimEnd('.')
}

/**
 * Parses what a user types as a quantity: "2", "1.5", "1,5", "1/2", "1 1/2", "½".
 * Null when blank or not a number.
 */
fun parseQuantity(text: String): Double? {
    var t = text.trim().replace(',', '.')
    if (t.isEmpty()) return null
    FRACTIONS.forEach { (value, symbol) ->
        if (t.endsWith(symbol)) {
            val whole = t.removeSuffix(symbol).trim()
            return (if (whole.isEmpty()) 0.0 else whole.toDoubleOrNull() ?: return null) + value
        }
    }
    val parts = t.split(Regex("\\s+"))
    return when (parts.size) {
        1 -> parts[0].toFraction()
        2 -> {
            val whole = parts[0].toDoubleOrNull() ?: return null
            val fraction = parts[1].toFraction() ?: return null
            whole + fraction
        }
        else -> null
    }
}

private fun String.toFraction(): Double? {
    if ('/' !in this) return toDoubleOrNull()
    val (a, b) = split('/', limit = 2).map { it.toDoubleOrNull() ?: return null }
    return if (b == 0.0) null else a / b
}

/** "1 h 30 min", "45 min". */
fun formatDuration(seconds: Int): String {
    val minutes = (seconds + 59) / 60
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h > 0 && m > 0 -> "$h h $m min"
        h > 0 -> "$h h"
        else -> "$m min"
    }
}

/** The recipe's times: seconds when Mealie has them, else the old free text. Null when unknown. */
data class RecipeTimes(val total: String?, val prep: String?, val cook: String?) {
    val isEmpty get() = total == null && prep == null && cook == null
}

private fun time(seconds: Int?, text: String?) =
    seconds?.takeIf { it > 0 }?.let(::formatDuration) ?: text?.takeIf { it.isNotBlank() }

fun Recipe.times() = RecipeTimes(time(totalTimeSeconds, totalTime), time(prepTimeSeconds, prepTime), time(performTimeSeconds, performTime))

fun RecipeSummary.times() = RecipeTimes(time(totalTimeSeconds, totalTime), time(prepTimeSeconds, prepTime), time(performTimeSeconds, performTime))

/**
 * Servings for the scaler: Mealie's servings, or the yield quantity, or 0 when
 * unknown (then the scaler works as a plain multiplier).
 */
fun Recipe.baseServings(): Double = recipeServings.takeIf { it > 0 } ?: recipeYieldQuantity.takeIf { it > 0 } ?: 0.0

/**
 * Markdown (as used in Mealie's descriptions, steps and notes) as plain text,
 * for places that cannot render it (the watch).
 */
fun markdownToPlainText(markdown: String): String = markdown
    .replace(Regex("!\\[[^]]*]\\([^)]*\\)"), "")
    .replace(Regex("\\[([^]]+)]\\([^)]*\\)"), "$1")
    .replace(Regex("<[^>]+>"), "")
    .replace(Regex("(?m)^\\s{0,3}#{1,6}\\s*"), "")
    .replace(Regex("(?m)^\\s*[-*+]\\s+"), "• ")
    .replace(Regex("(\\*\\*|__|~~|`)"), "")
    .replace(Regex("(?<![\\w*])[*_](?=\\S)([^*_]+)(?<=\\S)[*_](?![\\w*])"), "$1")
    .replace(Regex("\\n{3,}"), "\n\n")
    .trim()

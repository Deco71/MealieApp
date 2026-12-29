package com.decoapps.mealieapp.shared.recipe

import com.decoapps.mealieapp.shared.api.OrganizerKind
import com.decoapps.mealieapp.shared.api.toggled
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What the recipe editor changes, built from the recipe's raw JSON and written
 * back into it with [applyTo]. Everything the editor does not show (ids,
 * references, nutrition, settings, fields of newer Mealie versions) is kept
 * as the server sent it.
 *
 * Mealie marks a section by putting its title on the section's first
 * ingredient or step; here a section is a row of its own, which is easier to
 * edit. Pure Kotlin, no Android: an iOS app can reuse it.
 */
data class RecipeDraft(
    val name: String,
    val description: String,
    val servings: String,
    val yieldQuantity: String,
    val yieldText: String,
    val totalTime: TimeField,
    val prepTime: TimeField,
    val performTime: TimeField,
    val ingredients: List<IngredientRow>,
    val steps: List<StepRow>,
    val notes: List<NoteRow>,
    /** Categories, tags and tools, as raw JSON. */
    val organizers: Map<OrganizerKind, List<JsonObject>> = emptyMap(),
) {
    /** A section title, or one ingredient. [unit] and [food] are raw JSON as Mealie sends them. */
    data class IngredientRow(
        val key: Long = nextKey(),
        val isSection: Boolean = false,
        val title: String = "",
        val quantity: String = "",
        val unit: JsonObject? = null,
        val food: JsonObject? = null,
        val note: String = "",
        internal val raw: JsonObject? = null,
    )

    data class StepRow(
        val key: Long = nextKey(),
        val isSection: Boolean = false,
        val title: String = "",
        val text: String = "",
        internal val raw: JsonObject? = null,
    )

    data class NoteRow(
        val key: Long = nextKey(),
        val title: String = "",
        val text: String = "",
        internal val raw: JsonObject? = null,
    )

    /** A time as hours and minutes, as typed. */
    data class TimeField(val hours: String = "", val minutes: String = "") {
        val seconds: Int get() = ((hours.trim().toIntOrNull() ?: 0) * 60 + (minutes.trim().toIntOrNull() ?: 0)) * 60

        companion object {
            fun of(seconds: Int): TimeField {
                val totalMinutes = (seconds + 59) / 60
                val h = totalMinutes / 60
                val m = totalMinutes % 60
                return TimeField(if (h > 0) h.toString() else "", if (m > 0) m.toString() else "")
            }
        }
    }

    /** Number of a field as typed, null when blank or not a number. */
    val servingsValue get() = parseQuantity(servings)

    val isNameValid get() = name.isNotBlank()

    /** Writes the draft into [recipe] (the raw JSON it was made from) and returns what to PUT. */
    fun applyTo(recipe: JsonObject): JsonObject {
        val fields = recipe.toMutableMap()
        fields["name"] = JsonPrimitive(name.trim())
        fields["description"] = JsonPrimitive(description.trim())
        fields["recipeServings"] = JsonPrimitive(parseQuantity(servings) ?: 0.0)
        fields["recipeYieldQuantity"] = JsonPrimitive(parseQuantity(yieldQuantity) ?: 0.0)
        fields["recipeYield"] = JsonPrimitive(yieldText.trim())
        applyTime(fields, recipe, "totalTime", totalTime)
        applyTime(fields, recipe, "prepTime", prepTime)
        applyTime(fields, recipe, "performTime", performTime)
        fields["recipeIngredient"] = JsonArray(ingredientsJson())
        fields["recipeInstructions"] = JsonArray(stepsJson())
        fields["notes"] = JsonArray(
            notes.filter { it.title.isNotBlank() || it.text.isNotBlank() }.map { note ->
                note.raw.with("title" to JsonPrimitive(note.title.trim()), "text" to JsonPrimitive(note.text.trim()))
            },
        )
        organizers.forEach { (kind, chosen) ->
            if (chosen != recipe.objects(kind.field)) fields[kind.field] = JsonArray(chosen)
        }
        return JsonObject(fields)
    }

    fun organizersOf(kind: OrganizerKind) = organizers[kind].orEmpty()

    /** Adds [item], or takes it away if it is there. */
    fun toggled(kind: OrganizerKind, item: JsonObject) = copy(organizers = organizers + (kind to organizersOf(kind).toggled(item)))

    private fun ingredientsJson(): List<JsonObject> {
        var section: String? = null
        return ingredients.mapNotNull { row ->
            if (row.isSection) {
                section = row.title.trim()
                return@mapNotNull null
            }
            val oldQuantity = row.raw?.number("quantity")
            val typed = parseQuantity(row.quantity)
            val quantity = if (oldQuantity != null && typed != null && abs(oldQuantity - typed) < 0.005) oldQuantity else typed ?: 0.0
            row.raw.with(
                "title" to JsonPrimitive(section.orEmpty()),
                "quantity" to JsonPrimitive(quantity),
                "unit" to (row.unit ?: JsonNull),
                "food" to (row.food ?: JsonNull),
                "note" to JsonPrimitive(row.note.trim()),
            ).also { section = null }
                // Mealie writes this text from the fields above; an old one would be wrong.
                .minus("display").let(::JsonObject)
        }
    }

    private fun stepsJson(): List<JsonObject> {
        var section: String? = null
        return steps.mapNotNull { row ->
            if (row.isSection) {
                section = row.title.trim()
                return@mapNotNull null
            }
            row.raw.with("title" to JsonPrimitive(section.orEmpty()), "text" to JsonPrimitive(row.text.trim()))
                .also { section = null }
        }
    }

    companion object {
        private var lastKey = 0L

        /** Keys tell rows apart in lists (moving, deleting); they are never sent. */
        fun nextKey(): Long = ++lastKey

        /** The draft of a recipe, from its raw JSON (GET /api/recipes/{slug}). */
        fun from(recipe: JsonObject): RecipeDraft = RecipeDraft(
            name = recipe.text("name"),
            description = recipe.text("description"),
            servings = recipe.number("recipeServings")?.takeIf { it > 0 }?.let(::formatPlain).orEmpty(),
            yieldQuantity = recipe.number("recipeYieldQuantity")?.takeIf { it > 0 }?.let(::formatPlain).orEmpty(),
            yieldText = recipe.text("recipeYield"),
            totalTime = timeOf(recipe, "totalTime"),
            prepTime = timeOf(recipe, "prepTime"),
            performTime = timeOf(recipe, "performTime"),
            ingredients = recipe.objects("recipeIngredient").flatMap { item ->
                val row = IngredientRow(
                    quantity = item.number("quantity")?.takeIf { it > 0 }?.let(::formatPlain).orEmpty(),
                    unit = item["unit"] as? JsonObject,
                    food = item["food"] as? JsonObject,
                    note = item.text("note").ifBlank {
                        // Unparsed ingredients only have their original text.
                        if (item["food"] !is JsonObject && item["unit"] !is JsonObject && item.number("quantity").let { it == null || it == 0.0 }) {
                            item.text("display").ifBlank { item.text("originalText") }
                        } else {
                            ""
                        }
                    },
                    raw = item,
                )
                sectionThen(item.text("title"), row) { IngredientRow(isSection = true, title = it) }
            },
            steps = recipe.objects("recipeInstructions").flatMap { item ->
                sectionThen(item.text("title"), StepRow(text = item.text("text"), raw = item)) { StepRow(isSection = true, title = it) }
            },
            notes = recipe.objects("notes").map { NoteRow(title = it.text("title"), text = it.text("text"), raw = it) },
            organizers = OrganizerKind.entries.associateWith { recipe.objects(it.field) },
        )

        private fun <T> sectionThen(title: String, row: T, section: (String) -> T): List<T> =
            if (title.isBlank()) listOf(row) else listOf(section(title), row)

        private fun timeOf(recipe: JsonObject, field: String): TimeField {
            val seconds = (recipe["${field}Seconds"] as? JsonPrimitive)?.intOrNull
            if (seconds != null && seconds > 0) return TimeField.of(seconds)
            return parseLegacyDuration(recipe.text(field))?.let(TimeField::of) ?: TimeField()
        }

        /**
         * Mealie writes a time in seconds when the recipe has that field (newer
         * versions read it first) and as text otherwise. Untouched times stay as
         * they were.
         */
        private fun applyTime(fields: MutableMap<String, JsonElement>, recipe: JsonObject, field: String, time: TimeField) {
            if (time.seconds == timeOf(recipe, field).seconds) return
            val secondsKey = "${field}Seconds"
            if (secondsKey in recipe) {
                fields[secondsKey] = if (time.seconds > 0) JsonPrimitive(time.seconds) else JsonNull
                fields[field] = JsonNull
            } else {
                fields[field] = if (time.seconds > 0) JsonPrimitive(formatDuration(time.seconds)) else JsonNull
            }
        }
    }
}

/**
 * Reads the free-text times of older recipes when they are simple:
 * "1 h 30 min", "1h30m", "1h30", "1.5 hours", "45 min", "PT1H30M", "90".
 * Null otherwise: better no time than a wrong one.
 */
fun parseLegacyDuration(text: String): Int? {
    val t = text.trim().lowercase()
    if (t.isEmpty()) return null
    t.toIntOrNull()?.let { return it * 60 }
    Regex("^pt(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?$").matchEntire(t)?.let { m ->
        val (h, min, s) = m.destructured
        return (h.toIntOrNull() ?: 0) * 3600 + (min.toIntOrNull() ?: 0) * 60 + (s.toIntOrNull() ?: 0)
    }
    val parts = DURATION_PART.findAll(t).toList()
    if (parts.isEmpty()) return null
    val seconds = parts.sumOf { m ->
        val value = m.groupValues[1].replace(',', '.').toDouble()
        val hours = m.groupValues[2].startsWith("h") || m.groupValues[2].startsWith("or")
        value * if (hours) 3600 else 60
    }
    // "1h30": minutes without a unit after the hours.
    val minutes = MINUTES_AFTER_HOURS.find(t)?.groupValues?.get(1)?.toInt() ?: 0
    return (seconds + minutes * 60).roundToInt()
}

/** A number with its unit. Not the lower half of a fraction, and no letter right after the unit ("months"). */
private val DURATION_PART =
    Regex("(?<![\\d.,/])(\\d+(?:[.,]\\d+)?)\\s*(hours|hour|hrs|hr|h|ora|ore|minutes|minute|minuto|minuti|mins|min|m)(?![a-z])")

private val MINUTES_AFTER_HOURS = Regex("\\d\\s*(?:hours|hour|hrs|hr|h|ora|ore)\\s*(\\d{1,2})$")

/** 2.0 -> "2", 1.5 -> "1.5": a number as typed in a field. */
private fun formatPlain(value: Double): String {
    val rounded = kotlin.math.round(value * 1000) / 1000
    return if (rounded == kotlin.math.floor(rounded)) rounded.toLong().toString() else rounded.toString()
}

private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull.orEmpty()

private fun JsonObject.number(key: String) = (this[key] as? JsonPrimitive)?.doubleOrNull

private fun JsonObject.objects(key: String) = (this[key] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()

/** [this] (or an empty object, for new rows) with [values] set. */
private fun JsonObject?.with(vararg values: Pair<String, JsonElement>): JsonObject =
    JsonObject(orEmpty() + values)


package com.decoapps.mealieapp.shared.api

import com.decoapps.mealieapp.shared.api.model.MealPlanEntry
import com.decoapps.mealieapp.shared.api.model.MealPlanEntryCreate
import com.decoapps.mealieapp.shared.api.model.MealPlanReorderDay
import com.decoapps.mealieapp.shared.api.model.Page
import com.decoapps.mealieapp.shared.api.model.RandomMealPlanEntryCreate
import io.ktor.client.call.body
import io.ktor.client.request.parameter
import io.ktor.http.HttpMethod
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonObject

class MealPlansApi internal constructor(private val client: MealieClient) {

    /** One page of entries between [start] and [end] (inclusive), sorted by date. */
    suspend fun list(
        start: LocalDate? = null,
        end: LocalDate? = null,
        page: Int = 1,
        perPage: Int = 100,
        includeWeekEntries: Boolean = true,
    ): Page<MealPlanEntry> = client.call(HttpMethod.Get, BASE) {
        start?.let { parameter("start_date", it.toString()) }
        end?.let { parameter("end_date", it.toString()) }
        parameter("include_week_entries", includeWeekEntries)
        parameter("page", page)
        parameter("perPage", perPage)
    }.body()

    /** All entries between [start] and [end], following pages. */
    suspend fun listAll(start: LocalDate, end: LocalDate): List<MealPlanEntry> {
        val entries = mutableListOf<MealPlanEntry>()
        var page = 1
        do {
            val result = list(start, end, page)
            entries += result.items
            page++
        } while (result.hasNext)
        return entries
    }

    /** Today's entries, by the server's time zone. */
    suspend fun today(): List<MealPlanEntry> = client.call(HttpMethod.Get, "$BASE/today").body()

    suspend fun get(id: Int): MealPlanEntry = client.call(HttpMethod.Get, "$BASE/$id").body()

    suspend fun create(entry: MealPlanEntryCreate): MealPlanEntry =
        client.callWithBody(HttpMethod.Post, BASE, entry).body()

    /**
     * Adds a random recipe, chosen by Mealie with the household's meal plan rules.
     * Throws [MealieNotFoundException] when no recipe matches the rules.
     */
    suspend fun random(entry: RandomMealPlanEntryCreate): MealPlanEntry =
        client.callWithBody(HttpMethod.Post, "$BASE/random", entry).body()

    /** Sets the order of entries within each given day; an entry listed under another day moves there. */
    suspend fun reorder(days: List<MealPlanReorderDay>) {
        client.callWithBody(HttpMethod.Put, "$BASE/reorder", days)
    }

    /** Changes an entry; [transform] edits Mealie's raw JSON, keeping the fields it does not touch. */
    suspend fun update(id: Int, transform: (JsonObject) -> JsonObject): MealPlanEntry =
        client.modify("$BASE/$id", transform).body()

    suspend fun delete(id: Int) {
        client.call(HttpMethod.Delete, "$BASE/$id")
    }

    private companion object {
        const val BASE = "api/households/mealplans"
    }
}

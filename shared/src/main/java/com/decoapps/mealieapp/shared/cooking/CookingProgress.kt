package com.decoapps.mealieapp.shared.cooking

import com.decoapps.mealieapp.shared.api.model.Recipe
import com.decoapps.mealieapp.shared.recipe.text
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/**
 * How far the user is in cooking a recipe: ticked ingredients and done steps.
 * Phone and watch share it, so ticking on one shows on the other.
 * Pure Kotlin: the sync itself is platform code ([CookingSync]).
 */
@Serializable
data class CookingProgress(
    val recipeId: String,
    /** Ties the indexes below to this exact list of ingredients and steps (see [cookingFingerprint]). */
    val fingerprint: String,
    val checkedIngredients: Set<Int> = emptySet(),
    val doneSteps: Set<Int> = emptySet(),
    /** The watch moved past its ingredient page. */
    val ingredientsDone: Boolean = false,
    /** Epoch milliseconds of the change; the newest copy wins. */
    val updatedAt: Long = 0,
) {
    val isEmpty get() = checkedIngredients.isEmpty() && doneSteps.isEmpty() && !ingredientsDone

    fun toggleIngredient(index: Int) = copy(checkedIngredients = checkedIngredients.toggle(index))

    fun toggleStep(index: Int) = copy(doneSteps = doneSteps.toggle(index))

    fun reset() = copy(checkedIngredients = emptySet(), doneSteps = emptySet(), ingredientsDone = false)

    companion object {
        fun start(recipe: Recipe) = CookingProgress(recipe.id, recipe.cookingFingerprint())
    }
}

private fun Set<Int>.toggle(value: Int) = if (value in this) this - value else this + value

/**
 * A short hash of the ingredients and steps. Progress saved for another
 * version of the recipe (edited in the meantime) has other indexes and is
 * dropped. FNV-1a, so every platform computes the same value.
 */
fun Recipe.cookingFingerprint(): String {
    var hash = -0x340d631b7bdddcdbL // FNV offset basis
    fun add(text: String) {
        (text + "\u0000").encodeToByteArray().forEach { byte ->
            hash = (hash xor (byte.toLong() and 0xff)) * 0x100000001b3L
        }
    }
    recipeIngredient.forEach { add(it.text()) }
    add("|")
    recipeInstructions.forEach { add(it.text) }
    return hash.toULong().toString(16)
}

/**
 * The watch shows a recipe as pages: ingredients first, then one page per step,
 * then a last "done" page. Leaving a page forward marks it done; going back
 * marks it not done again.
 */
object CookingPages {

    fun pageCount(stepCount: Int) = stepCount + 2

    /** The page to show for [progress]: the first one that is not done. */
    fun pageOf(progress: CookingProgress, stepCount: Int): Int {
        if (!progress.ingredientsDone && progress.doneSteps.isEmpty()) return 0
        val firstOpen = (0 until stepCount).firstOrNull { it !in progress.doneSteps } ?: stepCount
        return firstOpen + 1
    }

    /** The user swiped from page [from] to page [to]. */
    fun moved(progress: CookingProgress, from: Int, to: Int): CookingProgress {
        var p = progress
        if (to > from) {
            for (page in from until to) p = p.setPageDone(page, true)
        } else {
            for (page in to until from) p = p.setPageDone(page, false)
        }
        return p
    }

    private fun CookingProgress.setPageDone(page: Int, done: Boolean): CookingProgress = when (page) {
        0 -> copy(ingredientsDone = done)
        else -> {
            val step = page - 1
            copy(doneSteps = if (done) doneSteps + step else doneSteps - step)
        }
    }
}

/** Keeps [CookingProgress] in step between devices. */
interface CookingSync {
    /** The latest progress another device saved for [recipeId], now and on every change. */
    fun observe(recipeId: String): Flow<CookingProgress>

    /** Saves [progress] for the other devices. */
    suspend fun publish(progress: CookingProgress)

    /** No other device: used by tests and previews. */
    object None : CookingSync {
        override fun observe(recipeId: String): Flow<CookingProgress> = kotlinx.coroutines.flow.emptyFlow()
        override suspend fun publish(progress: CookingProgress) = Unit
    }
}

/** What phone and watch agree on to open and share a recipe. */
object CookingProtocol {
    /** Data Layer path of a recipe's progress: one item per device, newest wins. */
    const val PATH_PREFIX = "/mealie/cooking/"

    /** Declared by the watch app (wear.xml), so the phone knows where it can send a recipe. */
    const val WATCH_CAPABILITY = "mealie_watch_v1"

    /** Deep link that opens a recipe on the watch: mealieapp://recipe/{slug}. */
    const val SCHEME = "mealieapp"
    const val HOST_RECIPE = "recipe"

    /** Progress older than this is from another day's cooking and is not restored. */
    const val STALE_AFTER_MS = 12 * 60 * 60 * 1000L

    fun path(recipeId: String) = PATH_PREFIX + recipeId
}

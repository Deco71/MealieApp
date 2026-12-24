package com.decoapps.mealieapp.wear.ui.home

import android.content.Context
import androidx.core.content.edit

/** Remembers the page the user was on, for the next time the app opens. */
class HomePageStore(context: Context) {
    private val preferences = context.getSharedPreferences("home", Context.MODE_PRIVATE)

    var page: HomePage
        get() = HomePage.entries.getOrElse(preferences.getInt(PAGE, 0)) { HomePage.MEAL_PLAN }
        set(value) = preferences.edit { putInt(PAGE, value.ordinal) }

    private companion object {
        const val PAGE = "page"
    }
}

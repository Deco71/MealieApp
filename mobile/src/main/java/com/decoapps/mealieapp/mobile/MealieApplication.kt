package com.decoapps.mealieapp.mobile

import android.app.Application
import com.decoapps.mealieapp.mobile.data.AppContainer

class MealieApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

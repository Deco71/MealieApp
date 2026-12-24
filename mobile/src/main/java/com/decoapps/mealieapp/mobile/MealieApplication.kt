package com.decoapps.mealieapp.mobile

import android.app.Application
import com.decoapps.mealieapp.mobile.data.AppContainer
import com.decoapps.mealieapp.shared.shopping.ShoppingHost
import kotlinx.coroutines.flow.first

class MealieApplication : Application(), ShoppingHost {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override suspend fun shoppingRepository() =
        container.sessionStore.session.first()?.let { container.shopping(container.client(it)) }
}

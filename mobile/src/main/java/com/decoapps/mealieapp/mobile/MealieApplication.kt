package com.decoapps.mealieapp.mobile

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.decoapps.mealieapp.mobile.data.AppContainer
import com.decoapps.mealieapp.shared.shopping.ShoppingHost
import kotlinx.coroutines.flow.first

class MealieApplication : Application(), SingletonImageLoader.Factory, ShoppingHost {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    /** Coil's own network client would not know the certificate the user approved. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { container.imageCalls })) }
            .build()

    override suspend fun shoppingRepository() =
        container.sessionStore.session.first()?.let { container.shopping(container.client(it)) }
}

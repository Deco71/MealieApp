package com.decoapps.mealieapp.shared.shopping

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** The Application of each app, which knows where its shopping list is. */
interface ShoppingHost {
    /** Null when there is no server (signed out). */
    suspend fun shoppingRepository(): ShoppingRepository?
}

/** Sends the ticks made without a connection, also after the app is closed. */
class ShoppingSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repository = (applicationContext as ShoppingHost).shoppingRepository() ?: return Result.success()
        return if (repository.flush()) Result.success() else Result.retry()
    }

    companion object {
        /** [needsInternet] is for the phone: the watch needs the phone instead, which only trying can tell. */
        fun schedule(context: Context, needsInternet: Boolean) {
            val network = if (needsInternet) NetworkType.CONNECTED else NetworkType.NOT_REQUIRED
            val request = OneTimeWorkRequestBuilder<ShoppingSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
                .setInitialDelay(FIRST_RETRY_SECONDS, TimeUnit.SECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, FIRST_RETRY_SECONDS, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("shopping-ticks", ExistingWorkPolicy.KEEP, request)
        }

        private const val FIRST_RETRY_SECONDS = 30L
    }
}

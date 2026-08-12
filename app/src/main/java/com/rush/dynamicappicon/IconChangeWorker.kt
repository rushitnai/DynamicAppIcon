package com.rush.dynamicappicon

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * DataStore extension used for the single source of truth about the
 * currently-active icon variant. Kept as an app-scoped singleton via the
 * property delegate.
 */
val Context.iconDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "icon_prefs"
)

object IconPrefs {
    val ACTIVE_VARIANT = stringPreferencesKey("active_variant")

    suspend fun read(context: Context): IconManager.IconVariant {
        val prefs = context.iconDataStore.data.first()
        val stored = prefs[ACTIVE_VARIANT] ?: return IconManager.IconVariant.DEFAULT
        return runCatching { IconManager.IconVariant.valueOf(stored) }
            .getOrDefault(IconManager.IconVariant.DEFAULT)
    }

    suspend fun write(context: Context, variant: IconManager.IconVariant) {
        context.iconDataStore.edit { it[ACTIVE_VARIANT] = variant.name }
    }
}

/**
 * Background worker that cycles the app icon automatically.
 * Configured to run approximately every 15 minutes.
 */
class IconChangeWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val ctx = applicationContext

            // 1. Read the current variant from the durable store.
            val current = IconPrefs.read(ctx)

            // 2. Compute the next variant in the cycle.
            val next = IconManager.IconVariant.next(current)

            Log.i(TAG, "Rotating icon: $current -> $next")

            // 3. Apply the icon change via PackageManager.
            val ok = IconManager.applyIcon(ctx, next)
            if (!ok) {
                // Transient PM failures are rare but possible; retry with
                // WorkManager's exponential backoff rather than swallowing.
                return Result.retry()
            }

            // 4. Persist the new state AFTER a successful apply so we never
            //    end up with DataStore and PackageManager disagreeing.
            IconPrefs.write(ctx, next)

            Result.success()
        } catch (t: Throwable) {
            Log.e(TAG, "IconChangeWorker failed", t)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "IconChangeWorker"
        const val WORK_NAME = "icon_rotation_worker"

        /**
         * Call once from Application.onCreate() (or a bootstrap Initializer)
         * to ensure the rotation is scheduled.
         */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<IconChangeWorker>(
                15, TimeUnit.MINUTES
            )
                // Initial delay prevents the worker from firing immediately on startup.
                // If it runs while the app is in the foreground, disabling the launch
                // alias will cause Android to kill the app process.
                .setInitialDelay(15, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                // KEEP so a re-launch doesn't reset the interval clock;
                // switch to UPDATE if you change the interval in a release.
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}

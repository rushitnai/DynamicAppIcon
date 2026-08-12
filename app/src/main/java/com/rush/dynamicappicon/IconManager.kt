package com.rush.dynamicappicon

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log

/**
 * Utility for switching launcher icons dynamically.
 *
 * Note: Android generally kills the app process when disabling an active launcher component
 * (even with DONT_KILL_APP). To minimize this, we rely on the manifest's default 
 * `android:enabled="false"` state for aliases, using `STATE_DEFAULT` to safely turn them 
 * off without triggering a force-kill.
 */
object IconManager {

    private const val TAG = "IconManager"
    private const val PACKAGE_PREFIX = "com.rush.dynamicappicon"

    /**
     * The set of alias variants. The [componentName] must match the
     * android:name attribute of the corresponding <activity-alias>.
     */
    enum class IconVariant(val componentName: String) {
        DEFAULT(".DefaultIcon"),
        DIWALI(".DiwaliIcon"),
        INDEPENDENCE(".IndependenceIcon");

        /** Fully-qualified class name required by ComponentName. */
        fun fullyQualifiedName(): String = "$PACKAGE_PREFIX$componentName"

        companion object {
            /** Ordered cycle used by the scheduler. */
            val cycle: List<IconVariant> = listOf(DEFAULT, DIWALI, INDEPENDENCE)

            fun next(current: IconVariant): IconVariant {
                val idx = cycle.indexOf(current)
                return cycle[(idx + 1) % cycle.size]
            }
        }
    }

    /**
     * Activate [target] and neutralize every other variant.
     *
     * Safe to call from any thread; the underlying PackageManager APIs are
     * synchronous but lightweight. Idempotent: calling with the currently
     * active variant is a no-op.
     *
     * @return true if the switch succeeded, false if a component lookup failed.
     */
    @Synchronized
    fun applyIcon(context: Context, target: IconVariant): Boolean {
        val pm = context.packageManager
        val appContext = context.applicationContext

        return try {
            IconVariant.cycle.forEach { variant ->
                val component = ComponentName(appContext, variant.fullyQualifiedName())

                val desiredState = if (variant == target) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else if (variant == IconVariant.DEFAULT) {
                    // DefaultIcon is enabled by default in the manifest. 
                    // Using STATE_DEFAULT here would leave it enabled, so we must 
                    // explicitly use STATE_DISABLED (which forces an app restart).
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                } else {
                    // Other aliases are disabled by default. Setting them to 
                    // STATE_DEFAULT turns them off safely without killing the app.
                    PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                }

                // Only update components whose state is actually changing
                // to minimize PackageManager churn.
                val currentState = pm.getComponentEnabledSetting(component)
                if (currentState != desiredState) {
                    pm.setComponentEnabledSetting(
                        component,
                        desiredState,
                        PackageManager.DONT_KILL_APP
                    )
                    Log.d(
                        TAG,
                        "Set ${variant.name} -> ${stateName(desiredState)} " +
                            "(was ${stateName(currentState)})"
                    )
                }
            }
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to apply icon variant=$target", t)
            false
        }
    }

    /**
     * Queries PackageManager directly to find the active variant.
     * Prefer using persisted state (DataStore) instead; use this only as a fallback.
     */
    fun queryActiveIcon(context: Context): IconVariant {
        val pm = context.packageManager
        val appContext = context.applicationContext
        IconVariant.cycle.forEach { variant ->
            val component = ComponentName(appContext, variant.fullyQualifiedName())
            if (pm.getComponentEnabledSetting(component) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            ) {
                return variant
            }
        }
        // Nothing explicitly enabled means the manifest default wins.
        return IconVariant.DEFAULT
    }

    private fun stateName(state: Int): String = when (state) {
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> "DEFAULT"
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> "ENABLED"
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> "DISABLED"
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER -> "DISABLED_USER"
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED -> "DISABLED_UNTIL_USED"
        else -> "UNKNOWN($state)"
    }
}

package io.emontis.shouter

import android.app.Application
import android.app.UiModeManager
import android.content.Context

class ShouterApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        // The system keeps the app's night mode itself; this only repairs it when it got lost, after a
        // restore from a backup for example, and changes nothing when it is set already
        applyAppearance(this, Store.data.value.settings.appearance)
    }
}

/**
 * Light or dark for this app alone, whatever the system's mode: the system switches the app's
 * configuration, so the resources of values-night, the system bars and isSystemInDarkTheme() all
 * follow, and the activities are recreated in the new mode.
 */
fun applyAppearance(context: Context, appearance: Appearance) {
    context.getSystemService(UiModeManager::class.java).setApplicationNightMode(
        when (appearance) {
            Appearance.AUTO -> UiModeManager.MODE_NIGHT_AUTO
            Appearance.LIGHT -> UiModeManager.MODE_NIGHT_NO
            Appearance.DARK -> UiModeManager.MODE_NIGHT_YES
        },
    )
}

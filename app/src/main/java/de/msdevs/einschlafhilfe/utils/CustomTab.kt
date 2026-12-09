package de.msdevs.einschlafhilfe.utils

import android.app.Activity
import android.content.ActivityNotFoundException
import android.graphics.Color
import android.widget.Toast
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import de.msdevs.einschlafhilfe.R

class CustomTab {
    fun openCustomTab(activity: Activity, url: String?) {
        if (url.isNullOrBlank()) return

        val params = CustomTabColorSchemeParams.Builder()
            .setToolbarColor(ContextCompat.getColor(activity, R.color.colorPrimary))
            .setNavigationBarColor(Color.TRANSPARENT)
            .build()

        val customTabsIntent = CustomTabsIntent.Builder()
            .setDefaultColorSchemeParams(params)
            .build()

        try {
            customTabsIntent.launchUrl(activity, url.toUri())
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(activity, R.string.no_app_found, Toast.LENGTH_SHORT).show()
        }
    }
}
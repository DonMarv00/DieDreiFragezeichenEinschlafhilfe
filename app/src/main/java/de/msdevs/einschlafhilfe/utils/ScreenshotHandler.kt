package de.msdevs.einschlafhilfe.utils

import android.app.Activity
import android.content.pm.ApplicationInfo
import android.view.WindowManager


object ScreenshotHandler {

    fun disableScreenshots(activity: Activity) {
        val debugBuild = (activity.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (debugBuild) return
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}
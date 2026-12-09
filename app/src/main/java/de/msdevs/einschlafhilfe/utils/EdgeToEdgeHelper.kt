package de.msdevs.einschlafhilfe.utils

import android.app.Activity
import android.content.Context
import android.view.View
import androidx.preference.PreferenceManager
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding

/**
 * Edge-to-Edge für Screens mit Toolbar + Inhalt (Filter, Einstellungen).
 *
 * Hintergrund, Statusleisten-Platzhalter und Toolbar gehen immer bis an den Rand,
 * auch unter die Kamera. Liegt die Kamera seitlich (Querformat), wird nur das eingerückt,
 * was sie tatsächlich verdecken würde:
 *  - Kamera auf Höhe der Toolbar  -> nur Toolbar-Inhalt (Back-Icon / Menü) rückt ein
 *  - Kamera auf Höhe des Inhalts  -> nur der Inhalt (Liste) rückt ein
 *  - Kamera im Statusleisten-Bereich -> nichts rückt ein
 */
object EdgeToEdgeHelper {

    /** Preference: true = Kamera-Aussparung ignorieren (standardmäßig aus). */
    const val PREF_IGNORE_CUTOUT = "ignore_cutout"

    fun ignoreCutout(context: Context): Boolean =
        PreferenceManager.getDefaultSharedPreferences(context).getBoolean(PREF_IGNORE_CUTOUT, false)

    fun applyToolbarScreen(root: View, placeholder: View?, toolbar: View, content: View) {
        (root.context as? Activity)?.window?.let {
            WindowCompat.getInsetsController(it, it.decorView).isAppearanceLightStatusBars = false
        }

        // Ausgangs-Paddings merken, damit wiederholte Insets-Durchläufe nicht aufaddieren
        val tbLeft0 = toolbar.paddingLeft
        val tbRight0 = toolbar.paddingRight
        val cLeft0 = content.paddingLeft
        val cRight0 = content.paddingRight

        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            // Nur Systemleisten, OHNE Kamera -> Layout läuft unter die Kamera durch
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())

            placeholder?.let {
                it.updateLayoutParams { height = bars.top }
                it.visibility = View.VISIBLE
            }
            v.updatePadding(left = bars.left, right = bars.right, bottom = bars.bottom)

            val tbHeight = toolbar.layoutParams.height.takeIf { it > 0 } ?: toolbar.height
            // Einstellung "Kamera ignorieren": nichts einrücken, Layout beginnt direkt am Rand
            val shift = if (ignoreCutout(v.context)) Shift()
            else cutoutShift(insets, v, bars.left, bars.right, bars.top, bars.top + tbHeight)

            toolbar.updatePadding(left = tbLeft0 + shift.toolbarLeft, right = tbRight0 + shift.toolbarRight)
            content.updatePadding(left = cLeft0 + shift.contentLeft, right = cRight0 + shift.contentRight)

            WindowInsetsCompat.CONSUMED
        }
    }

    private class Shift {
        var toolbarLeft = 0
        var toolbarRight = 0
        var contentLeft = 0
        var contentRight = 0
    }

    private fun cutoutShift(
        insets: WindowInsetsCompat,
        root: View,
        padLeft: Int,
        padRight: Int,
        toolbarTop: Int,
        toolbarBottom: Int
    ): Shift {
        val shift = Shift()
        val cutout = insets.displayCutout ?: return shift

        // Was die seitliche Navigationsleiste (Root-Padding) schon abdeckt, nicht doppelt einrücken
        val extraLeft = (cutout.safeInsetLeft - padLeft).coerceAtLeast(0)
        val extraRight = (cutout.safeInsetRight - padRight).coerceAtLeast(0)
        if (extraLeft == 0 && extraRight == 0) return shift

        val width = root.rootView.width.takeIf { it > 0 } ?: root.resources.displayMetrics.widthPixels

        for (rect in cutout.boundingRects) {
            val links = rect.centerX() < width / 2
            val extra = if (links) extraLeft else extraRight
            if (extra == 0) continue

            val trifftToolbar = rect.top < toolbarBottom && rect.bottom > toolbarTop
            val trifftInhalt = rect.bottom > toolbarBottom

            if (links) {
                if (trifftToolbar) shift.toolbarLeft = extra
                if (trifftInhalt) shift.contentLeft = extra
            } else {
                if (trifftToolbar) shift.toolbarRight = extra
                if (trifftInhalt) shift.contentRight = extra
            }
        }
        return shift
    }
}
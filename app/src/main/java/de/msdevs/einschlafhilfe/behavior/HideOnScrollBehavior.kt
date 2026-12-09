package de.msdevs.einschlafhilfe.behavior

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.ViewCompat
import androidx.preference.PreferenceManager

/**
 * Schiebt die View beim Runterscrollen aus dem Bild und beim Hochscrollen wieder rein.
 *
 * Reagiert auf onNestedPreScroll (die *gewünschte* Scrollbewegung), nicht auf das,
 * was der ScrollView tatsächlich verbraucht. Dadurch verschwinden die FABs im Hochformat
 * schon, während das AppBarLayout/Cover einklappt – und nicht erst danach.
 */
class HideOnScrollBehavior(context: Context, attrs: AttributeSet?) :
    CoordinatorLayout.Behavior<View>(context, attrs) {

    private var hidden = false

    override fun onStartNestedScroll(
        coordinatorLayout: CoordinatorLayout,
        child: View,
        directTargetChild: View,
        target: View,
        axes: Int,
        type: Int
    ): Boolean {
        val enabled = isEnabled(child.context)
        if (!enabled) {
            slideUp(child)
            return false
        }
        return axes and ViewCompat.SCROLL_AXIS_VERTICAL != 0
    }

    override fun onNestedPreScroll(
        coordinatorLayout: CoordinatorLayout,
        child: View,
        target: View,
        dx: Int,
        dy: Int,
        consumed: IntArray,
        type: Int
    ) {
        when {
            dy > 0 -> slideDown(child)
            dy < 0 -> slideUp(child)
        }
    }

    private fun slideDown(child: View) {
        if (hidden) return
        hidden = true
        // Um Höhe + unteren Abstand verschieben (inkl. Navigationsleiste, die per Insets im Margin steckt)
        val bottomMargin = (child.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin ?: 0
        child.animate().cancel()
        child.animate()
            .translationY((child.height + bottomMargin).toFloat())
            .setInterpolator(AccelerateInterpolator())
            .setDuration(175)
            .start()
    }

    private fun slideUp(child: View) {
        if (!hidden) return
        hidden = false
        child.animate().cancel()
        child.animate()
            .translationY(0f)
            .setInterpolator(DecelerateInterpolator())
            .setDuration(225)
            .start()
    }

    companion object {
        const val PREF_KEY = "fab_hide_on_scroll"

        fun isEnabled(context: Context): Boolean =
            PreferenceManager.getDefaultSharedPreferences(context).getBoolean(PREF_KEY, true)
    }
}
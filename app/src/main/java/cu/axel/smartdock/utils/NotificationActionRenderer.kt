package cu.axel.smartdock.utils

import android.app.Notification
import android.app.PendingIntent.CanceledException
import android.content.Context
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.drawable.Drawable
import android.service.notification.StatusBarNotification
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import cu.axel.smartdock.R

object NotificationActionRenderer {
    fun renderActions(
        context: Context,
        sbn: StatusBarNotification,
        actionsLayout: LinearLayout,
        textView: TextView,
        actionsHeight: Int,
        onStandardActionInvoked: (() -> Unit)? = null
    ) {
        val notification = sbn.notification
        val actions = notification.actions
        actionsLayout.removeAllViews()
        if (actions == null) return

        val actionLayoutParams = LinearLayout.LayoutParams(0, actionsHeight).apply {
            weight = 1f
        }
        if (AppUtils.isMediaNotification(notification)) {
            for (action in actions) {
                val drawable = loadActionIcon(context, sbn.packageName, action) ?: continue
                val actionIv = ImageView(context)
                drawable.mutate().setColorFilter(Color.WHITE, PorterDuff.Mode.SRC_ATOP)
                actionIv.setImageDrawable(drawable)
                actionIv.setOnClickListener {
                    try {
                        action.actionIntent?.send()
                    } catch (_: CanceledException) {
                    }
                }
                textView.isSingleLine = true
                actionsLayout.addView(actionIv, actionLayoutParams)
            }
        } else {
            for (action in actions) {
                val actionTv = TextView(context)
                actionTv.setTextColor(context.getColor(R.color.action))
                actionTv.isSingleLine = true
                actionTv.text = action.title
                actionTv.setOnClickListener {
                    try {
                        action.actionIntent?.send()
                        onStandardActionInvoked?.invoke()
                    } catch (_: CanceledException) {
                    }
                }
                actionsLayout.addView(actionTv, actionLayoutParams)
            }
        }
    }

    private fun loadActionIcon(
        context: Context,
        packageName: String,
        action: Notification.Action
    ): Drawable? {
        runCatching { action.getIcon()?.loadDrawable(context) }.getOrNull()?.let { return it }
        @Suppress("DEPRECATION")
        val legacyIcon = action.icon
        if (legacyIcon == 0) return null
        return runCatching {
            val resources = context.packageManager.getResourcesForApplication(packageName)
            @Suppress("DEPRECATION")
            resources.getDrawable(legacyIcon)
        }.getOrNull()
    }
}

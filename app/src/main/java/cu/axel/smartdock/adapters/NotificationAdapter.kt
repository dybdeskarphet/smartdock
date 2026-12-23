package cu.axel.smartdock.adapters

import android.app.Notification
import android.app.PendingIntent.CanceledException
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.PorterDuff
import android.service.notification.StatusBarNotification
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import cu.axel.smartdock.R
import cu.axel.smartdock.utils.AppUtils
import cu.axel.smartdock.utils.ColorUtils
import cu.axel.smartdock.utils.NotificationActionRenderer
import cu.axel.smartdock.utils.Utils

class NotificationAdapter(
    private val context: Context,
    private var notifications: Array<StatusBarNotification>,
    private val listener: OnNotificationClickListener
) : RecyclerView.Adapter<NotificationAdapter.ViewHolder>() {
    private var sharedPreferences: SharedPreferences =
        PreferenceManager.getDefaultSharedPreferences(context)
    private val actionsHeight = Utils.dpToPx(context, 20)

    interface OnNotificationClickListener {
        fun onNotificationClicked(notification: StatusBarNotification, item: View)
        fun onNotificationLongClicked(notification: StatusBarNotification, item: View)
        fun onNotificationCancelClicked(notification: StatusBarNotification, item: View)
    }

    override fun onCreateViewHolder(parent: ViewGroup, arg1: Int): ViewHolder {
        val itemLayoutView = LayoutInflater.from(parent.context).inflate(
            R.layout.notification_entry, parent, false
        )
        return ViewHolder(itemLayoutView)
    }

    override fun onBindViewHolder(viewHolder: ViewHolder, position: Int) {
        val sbn = notifications[position]
        val notification = sbn.notification
        val extras = notification.extras
        NotificationActionRenderer.renderActions(
            context = context,
            sbn = sbn,
            actionsLayout = viewHolder.notifActionsLayout,
            textView = viewHolder.notifText,
            actionsHeight = actionsHeight
        )
        var notificationTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        if (notificationTitle.isNullOrEmpty()) notificationTitle =
            AppUtils.getPackageLabel(context, sbn.packageName)
        val notificationText = extras.getCharSequence(Notification.EXTRA_TEXT)
        val progress = extras.getInt(Notification.EXTRA_PROGRESS)
        val formattedProgress = if (progress != 0) " $progress%" else ""
        viewHolder.notifTitle.text = notificationTitle + formattedProgress
        viewHolder.notifText.text = notificationText
        if (sbn.isClearable) {
            viewHolder.notifCancelBtn.visibility = View.VISIBLE
            viewHolder.notifCancelBtn.isEnabled = true
            viewHolder.notifCancelBtn.alpha = 1f
            viewHolder.notifCancelBtn.setOnClickListener { view ->
                listener.onNotificationCancelClicked(sbn, view)
            }
        } else {
            viewHolder.notifCancelBtn.visibility = View.INVISIBLE
            viewHolder.notifCancelBtn.isEnabled = false
            viewHolder.notifCancelBtn.alpha = 0f
            viewHolder.notifCancelBtn.setOnClickListener(null)
        }

        if (AppUtils.isMediaNotification(notification) && notification.getLargeIcon() != null) {
            val padding = Utils.dpToPx(context, 0)
            viewHolder.notifIcon.setPadding(padding, padding, padding, padding)
            viewHolder.notifIcon.setImageIcon(notification.getLargeIcon())
        } else {
            viewHolder.notifIcon.setBackgroundResource(R.drawable.circle)
            ColorUtils.applySecondaryColor(
                context, sharedPreferences,
                viewHolder.notifIcon
            )
            val padding = Utils.dpToPx(context, 14)
            viewHolder.notifIcon.setPadding(padding, padding, padding, padding)
            val smallIcon = notification.smallIcon
            if (smallIcon != null) {
                smallIcon.setTint(Color.WHITE)
                viewHolder.notifIcon.setImageIcon(smallIcon)
            } else {
                viewHolder.notifIcon.setImageDrawable(AppUtils.getAppIcon(context, sbn.packageName))
            }
        }

        viewHolder.bind(sbn, listener)
    }

    override fun getItemCount(): Int {
        return notifications.size
    }

    fun updateNotifications(newNotifications: Array<StatusBarNotification>) {
        val oldNotifications = notifications
        val diffResult = DiffUtil.calculateDiff(
            NotificationDiffCallback(oldNotifications, newNotifications)
        )
        notifications = newNotifications
        diffResult.dispatchUpdatesTo(this)
    }

    private class NotificationDiffCallback(
        private val oldList: Array<StatusBarNotification>,
        private val newList: Array<StatusBarNotification>
    ) : DiffUtil.Callback() {
        override fun getOldListSize(): Int = oldList.size
        override fun getNewListSize(): Int = newList.size

        override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
            return oldList[oldItemPosition].key == newList[newItemPosition].key
        }

        override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
            val old = oldList[oldItemPosition]
            val new = newList[newItemPosition]
            val oldNotif = old.notification
            val newNotif = new.notification
            val oldExtras = oldNotif.extras
            val newExtras = newNotif.extras
            if (old.packageName != new.packageName ||
                old.isClearable != new.isClearable ||
                old.postTime != new.postTime ||
                oldNotif.`when` != newNotif.`when` ||
                oldNotif.contentIntent != newNotif.contentIntent ||
                oldNotif.smallIcon !== newNotif.smallIcon ||
                oldNotif.getLargeIcon() !== newNotif.getLargeIcon() ||
                oldExtras?.getCharSequence(Notification.EXTRA_TITLE)?.toString() !=
                newExtras?.getCharSequence(Notification.EXTRA_TITLE)?.toString() ||
                oldExtras?.getCharSequence(Notification.EXTRA_TEXT)?.toString() !=
                newExtras?.getCharSequence(Notification.EXTRA_TEXT)?.toString() ||
                oldExtras?.getInt(Notification.EXTRA_PROGRESS) !=
                newExtras?.getInt(Notification.EXTRA_PROGRESS)
            ) {
                return false
            }
            val oldActions = oldNotif.actions
            val newActions = newNotif.actions
            if ((oldActions?.size ?: 0) != (newActions?.size ?: 0)) return false
            if (oldActions != null && newActions != null) {
                for (i in oldActions.indices) {
                    val oldAction = oldActions[i]
                    val newAction = newActions[i]
                    if (oldAction.title?.toString() != newAction.title?.toString() ||
                        oldAction.actionIntent != newAction.actionIntent
                    ) {
                        return false
                    }
                }
            }
            return true
        }
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        var notifIcon: ImageView = itemView.findViewById(R.id.notification_icon_iv)
        var notifCancelBtn: ImageView = itemView.findViewById(R.id.notification_close_btn)
        var notifTitle: TextView = itemView.findViewById(R.id.notification_title_tv)
        var notifText: TextView = itemView.findViewById(R.id.notification_text_tv)
        var notifActionsLayout: LinearLayout = itemView.findViewById(R.id.notification_actions_layout)

        fun bind(notification: StatusBarNotification, listener: OnNotificationClickListener) {
            itemView.setOnClickListener { view ->
                listener.onNotificationClicked(notification, view)
            }
            itemView.setOnLongClickListener { view ->
                listener.onNotificationLongClicked(notification, view)
                true
            }
        }
    }
}
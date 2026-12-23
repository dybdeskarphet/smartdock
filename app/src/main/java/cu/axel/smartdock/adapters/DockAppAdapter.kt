package cu.axel.smartdock.adapters

import android.content.Context
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.widget.TooltipCompat
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import cu.axel.smartdock.R
import cu.axel.smartdock.models.DockApp
import cu.axel.smartdock.utils.AppUtils
import cu.axel.smartdock.utils.ColorUtils
import cu.axel.smartdock.utils.IconPackUtils
import cu.axel.smartdock.utils.Utils

class DockAppAdapter(
    private val context: Context,
    private var apps: ArrayList<DockApp>,
    private val listener: OnDockAppClickListener,
    private val iconPackUtils: IconPackUtils?,
    private val iconSizeDp: Int = 40,
    private val iconTopMarginDp: Int = 8
) : RecyclerView.Adapter<DockAppAdapter.ViewHolder>() {
    private var iconBackground = 0
    private val iconPadding: Int
    private val iconTheming: Boolean
    private val tintIndicators: Boolean
    private var lastCurrentApp: String = AppUtils.currentApp

    interface OnDockAppClickListener {
        fun onDockAppClicked(app: DockApp, view: View)
        fun onDockAppLongClicked(app: DockApp, view: View)
        fun onDockAppMiddleClicked(app: DockApp, view: View) {}
    }

    init {
        val sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)
        iconTheming = sharedPreferences.getString("icon_pack", "") != ""
        iconPadding =
            Utils.dpToPx(context, sharedPreferences.getString("icon_padding", "5")!!.toInt())
        tintIndicators = sharedPreferences.getBoolean("tint_indicators", false)
        when (sharedPreferences.getString("icon_shape", "circle")) {
            "circle" -> iconBackground = R.drawable.circle
            "round_rect" -> iconBackground = R.drawable.round_square
            "default" -> iconBackground = -1
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, arg1: Int): ViewHolder {
        val itemLayoutView =
            LayoutInflater.from(parent.context).inflate(R.layout.app_task_entry, null)
        val holder = ViewHolder(itemLayoutView)
        val iconPx = Utils.dpToPx(context, iconSizeDp)
        holder.iconIv.layoutParams.width = iconPx
        holder.iconIv.layoutParams.height = iconPx
        val containerParams = (holder.iconIv.parent as? View)?.layoutParams
        if (containerParams is ViewGroup.MarginLayoutParams) {
            containerParams.topMargin = Utils.dpToPx(context, iconTopMarginDp)
        }
        return holder
    }

    override fun onBindViewHolder(viewHolder: ViewHolder, position: Int) {
        val app = apps[position]
        val size = app.tasks.size
        if (size > 0) {
            if (tintIndicators)
                ColorUtils.applyColor(
                    viewHolder.runningIndicator,
                    ColorUtils.manipulateColor(
                        ColorUtils.getDrawableDominantColor(app.icon, "dock:${app.packageName}"),
                        2f
                    )
                )

            viewHolder.runningIndicator.alpha = if (app.tasks[0].id != -1) 1f else 0f
            val targetIndicatorWidth =
                Utils.dpToPx(context, if (app.packageName == AppUtils.currentApp) 16 else 8)
            if (viewHolder.runningIndicator.layoutParams.width != targetIndicatorWidth) {
                viewHolder.runningIndicator.layoutParams.width = targetIndicatorWidth
                viewHolder.runningIndicator.requestLayout()
            }

            if (size > 1) {
                viewHolder.taskCounter.text = size.toString()
                viewHolder.taskCounter.alpha = 1f
            } else
                viewHolder.taskCounter.alpha = 0f
        } else {
            viewHolder.runningIndicator.alpha = 0f
            viewHolder.taskCounter.alpha = 0f
        }
        if (iconPackUtils != null)
            viewHolder.iconIv.setImageDrawable(iconPackUtils.getAppThemedIcon(app.packageName))
        else
            viewHolder.iconIv.setImageDrawable(app.icon)
        if (iconBackground != -1) {
            viewHolder.iconIv.setPadding(iconPadding, iconPadding, iconPadding, iconPadding)
            viewHolder.iconIv.setBackgroundResource(iconBackground)
            ColorUtils.applyColor(
                viewHolder.iconIv,
                ColorUtils.getDrawableDominantColor(
                    viewHolder.iconIv.drawable,
                    "dock_bg:${app.packageName}"
                )
            )
        }
        TooltipCompat.setTooltipText(viewHolder.itemView, app.name)
        viewHolder.itemView.contentDescription = app.name
        viewHolder.bind(app, listener)
    }

    override fun getItemCount(): Int {
        return apps.size
    }

    fun getAppAt(index: Int): DockApp? = apps.getOrNull(index)

    fun updateApps(newApps: ArrayList<DockApp>) {
        val oldApps = apps
        val oldCurrentApp = lastCurrentApp
        val newCurrentApp = AppUtils.currentApp
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = oldApps.size
            override fun getNewListSize(): Int = newApps.size

            override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                return oldApps[oldItemPosition].packageName == newApps[newItemPosition].packageName
            }

            override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                val oldItem = oldApps[oldItemPosition]
                val newItem = newApps[newItemPosition]
                if (oldItem.packageName != newItem.packageName) return false
                if (oldItem.tasks.size != newItem.tasks.size) return false
                for (i in oldItem.tasks.indices) {
                    if (oldItem.tasks[i].id != newItem.tasks[i].id) return false
                }
                val wasCurrent = oldItem.packageName == oldCurrentApp
                val isCurrent = newItem.packageName == newCurrentApp
                return wasCurrent == isCurrent
            }
        })
        apps = newApps
        lastCurrentApp = newCurrentApp
        diff.dispatchUpdatesTo(this)
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        var iconIv: ImageView = itemView.findViewById(R.id.icon_iv)
        var taskCounter: TextView = itemView.findViewById(R.id.task_count_badge)
        var runningIndicator: View = itemView.findViewById(R.id.running_indicator)

        fun bind(app: DockApp, listener: OnDockAppClickListener) {
            itemView.setOnClickListener { view -> listener.onDockAppClicked(app, view) }
            itemView.setOnLongClickListener { view ->
                listener.onDockAppLongClicked(app, view)
                true
            }
            itemView.setOnTouchListener { view, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN &&
                    (event.buttonState and MotionEvent.BUTTON_SECONDARY) != 0
                ) {
                    listener.onDockAppLongClicked(app, view)
                    return@setOnTouchListener true
                }
                if (event.actionMasked == MotionEvent.ACTION_DOWN &&
                    (event.buttonState and MotionEvent.BUTTON_TERTIARY) != 0
                ) {
                    listener.onDockAppMiddleClicked(app, view)
                    return@setOnTouchListener true
                }
                false
            }
        }
    }
}
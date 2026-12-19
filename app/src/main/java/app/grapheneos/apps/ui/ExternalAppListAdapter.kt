package app.grapheneos.apps.ui

import android.graphics.drawable.Drawable
import android.text.format.Formatter
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import app.grapheneos.apps.R
import app.grapheneos.apps.core.DeviceApkItem
import app.grapheneos.apps.core.TrackedReleaseItem
import com.bumptech.glide.Glide
import com.google.android.material.button.MaterialButton

sealed class ExternalRow {
    data class GitHubRow(val item: TrackedReleaseItem) : ExternalRow()
    data class DeviceRow(val item: DeviceApkItem) : ExternalRow()
}

class ExternalAppListAdapter(
    private val onActionClick: (ExternalRow) -> Unit,
    private val onDeleteClick: (TrackedReleaseItem) -> Unit,
) : RecyclerView.Adapter<ExternalAppListAdapter.ViewHolder>() {

    private var rows: List<ExternalRow> = emptyList()

    fun submitList(newRows: List<ExternalRow>) {
        rows = newRows
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_external_app, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(rows[position])
    }

    override fun getItemCount(): Int = rows.size

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val appIcon: ImageView = itemView.findViewById(R.id.app_icon)
        private val appTitle: TextView = itemView.findViewById(R.id.app_title)
        private val appSubtitle: TextView = itemView.findViewById(R.id.app_subtitle)
        private val deleteButton: ImageButton = itemView.findViewById(R.id.delete_button)
        private val actionButton: MaterialButton = itemView.findViewById(R.id.action_button)

        fun bind(row: ExternalRow) {
            val ctx = itemView.context
            when (row) {
                is ExternalRow.GitHubRow -> {
                    val item = row.item
                    when {
                        item.iconDrawable != null -> {
                            Glide.with(appIcon).clear(appIcon)
                            appIcon.setImageDrawable(item.iconDrawable)
                        }
                        item.iconUrl != null -> {
                            Glide.with(appIcon)
                                .load(item.iconUrl)
                                .placeholder(R.drawable.ic_placeholder_app_icon)
                                .error(R.drawable.ic_placeholder_app_icon)
                                .circleCrop()
                                .into(appIcon)
                        }
                        else -> {
                            Glide.with(appIcon).clear(appIcon)
                            appIcon.setImageResource(R.drawable.ic_placeholder_app_icon)
                        }
                    }
                    appTitle.text = item.title
                    appSubtitle.text = buildString {
                        append(item.sourceUrl)
                        if (item.latestVersion != null) {
                            append(" • ${item.latestVersion}")
                        }
                        if (item.installedVersion != null) {
                            append(" (installed: ${item.installedVersion})")
                        }
                        if (item.error != null) {
                            append("\n${item.error}")
                        }
                    }
                    deleteButton.isVisible = !item.isDefault
                    deleteButton.setOnClickListener { onDeleteClick(item) }
                    actionButton.isEnabled = !item.isBusy && item.downloadUrl != null
                    actionButton.text = when {
                        item.isBusy -> ctx.getString(R.string.downloading)
                        item.installedVersion != null -> ctx.getString(R.string.update)
                        else -> ctx.getString(R.string.install)
                    }
                    actionButton.setOnClickListener { onActionClick(row) }
                }

                is ExternalRow.DeviceRow -> {
                    val item = row.item
                    val icon: Drawable? = item.icon
                    Glide.with(appIcon).clear(appIcon)
                    if (icon != null) {
                        appIcon.setImageDrawable(icon)
                    } else {
                        appIcon.setImageResource(R.drawable.ic_placeholder_app_icon)
                    }
                    appTitle.text = item.title
                    val sizeStr = Formatter.formatShortFileSize(ctx, item.sizeBytes)
                    val splitInfo = if (item.apkFiles.size > 1) " • ${item.apkFiles.size} splits" else ""
                    appSubtitle.text = "${item.packageName} • ${item.versionName} • $sizeStr$splitInfo (${item.sourceLabel})"
                    deleteButton.visibility = View.GONE
                    actionButton.isEnabled = !item.isInstalling
                    actionButton.text = if (item.isInstalling) {
                        ctx.getString(R.string.installing)
                    } else {
                        ctx.getString(R.string.install)
                    }
                    actionButton.setOnClickListener { onActionClick(row) }
                }
            }
        }
    }
}

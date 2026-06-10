package com.drowsiness.detector.ui.history

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.drowsiness.detector.R
import com.drowsiness.detector.data.DetectionEvent
import java.text.SimpleDateFormat
import java.util.*

/**
 * RecyclerView adapter for detection event history items.
 * Uses DiffUtil for efficient list updates.
 */
class HistoryAdapter : ListAdapter<DetectionEvent, HistoryAdapter.EventViewHolder>(EventDiffCallback()) {

    private val dateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
    private val timeFormat = SimpleDateFormat("hh:mm:ss a", Locale.getDefault())

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EventViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_history, parent, false)
        return EventViewHolder(view)
    }

    override fun onBindViewHolder(holder: EventViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class EventViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val iconView: ImageView = itemView.findViewById(R.id.eventIcon)
        private val typeText: TextView = itemView.findViewById(R.id.eventType)
        private val dateText: TextView = itemView.findViewById(R.id.eventDate)
        private val timeText: TextView = itemView.findViewById(R.id.eventTime)
        private val durationText: TextView = itemView.findViewById(R.id.eventDuration)
        private val scoresText: TextView = itemView.findViewById(R.id.eventScores)
        private val emailBadge: TextView = itemView.findViewById(R.id.emailBadge)

        fun bind(event: DetectionEvent) {
            val date = Date(event.timestamp)

            typeText.text = event.type
            dateText.text = dateFormat.format(date)
            timeText.text = timeFormat.format(date)

            // Duration
            durationText.text = if (event.durationSeconds > 0) {
                "${event.durationSeconds}s"
            } else {
                "< 1s"
            }

            // Scores
            scoresText.text = String.format(
                "Eye: %.2f  |  Mouth: %.2f",
                event.eyeScore, event.mouthScore
            )

            // Icon & color based on type
            if (event.type == "DROWSY") {
                iconView.setImageResource(R.drawable.ic_drowsy)
                typeText.setTextColor(itemView.context.getColor(R.color.alert_red))
            } else {
                iconView.setImageResource(R.drawable.ic_yawn)
                typeText.setTextColor(itemView.context.getColor(R.color.alert_orange))
            }

            // Email badge
            emailBadge.visibility = if (event.emailSent) View.VISIBLE else View.GONE
        }
    }

    class EventDiffCallback : DiffUtil.ItemCallback<DetectionEvent>() {
        override fun areItemsTheSame(oldItem: DetectionEvent, newItem: DetectionEvent): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: DetectionEvent, newItem: DetectionEvent): Boolean {
            return oldItem == newItem
        }
    }
}

package com.echo.yatra.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.echo.yatra.R
import com.echo.yatra.model.SpotChatResponse
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class HistoryAdapter(
    private val historyList: MutableList<SpotChatResponse>,
    private val onUnsaveClick: (SpotChatResponse, Int) -> Unit
) : RecyclerView.Adapter<HistoryAdapter.HistoryViewHolder>() {

    class HistoryViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val layoutDateSeparator: LinearLayout = itemView.findViewById(R.id.layoutDateSeparator)
        val tvDateHeader: TextView = itemView.findViewById(R.id.tvDateHeader)
        val tvDestination: TextView = itemView.findViewById(R.id.tvDestination)
        val tvUserMessage: TextView = itemView.findViewById(R.id.tvUserMessage)
        val tvSpotResponse: TextView = itemView.findViewById(R.id.tvSpotResponse)
        val btnUnsave: ImageView = itemView.findViewById(R.id.btnUnsave)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HistoryViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_chat_history, parent, false)
        return HistoryViewHolder(view)
    }

    override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
        val chat = historyList[position]
        
        // Date separator logic
        val currentDate = chat.createdAt?.let { parseDate(it) }
        val prevDate = if (position > 0) historyList[position - 1].createdAt?.let { parseDate(it) } else null

        if (currentDate != null && (position == 0 || !isSameDay(currentDate, prevDate))) {
            holder.layoutDateSeparator.visibility = View.VISIBLE
            holder.tvDateHeader.text = formatDateHeader(currentDate)
        } else if (currentDate == null && position == 0) {
            holder.layoutDateSeparator.visibility = View.VISIBLE
            holder.tvDateHeader.text = "Today"
        } else {
            holder.layoutDateSeparator.visibility = View.GONE
        }
        
        if (!chat.destination.isNullOrBlank()) {
            if (chat.mode == "offline") {
                holder.tvDestination.text = "⚡ Offline SPOT • ${chat.destination}"
                holder.tvDestination.setTextColor(android.graphics.Color.parseColor("#38BDF8"))
            } else {
                holder.tvDestination.text = chat.destination
                holder.tvDestination.setTextColor(android.graphics.Color.parseColor("#63D1CC"))
            }
            holder.tvDestination.visibility = View.VISIBLE
        } else if (chat.mode == "offline") {
            holder.tvDestination.text = "⚡ Offline SPOT"
            holder.tvDestination.setTextColor(android.graphics.Color.parseColor("#38BDF8"))
            holder.tvDestination.visibility = View.VISIBLE
        } else {
            holder.tvDestination.visibility = View.GONE
        }
        
        holder.tvUserMessage.text = chat.userMessage
        holder.tvSpotResponse.text = chat.spotResponse
        
        holder.btnUnsave.setOnClickListener {
            onUnsaveClick(chat, position)
        }
    }

    override fun getItemCount(): Int = historyList.size

    private fun parseDate(dateStr: String): Date? {
        try {
            if (dateStr.toLongOrNull() != null) {
                return Date(dateStr.toLong())
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                return try {
                    val instant = java.time.format.DateTimeFormatter.ISO_DATE_TIME.parse(dateStr, java.time.Instant::from)
                    Date.from(instant)
                } catch (e: Exception) {
                    val cleanStr = dateStr.substringBefore(".").substringBefore("+").substringBefore("Z")
                    val local = java.time.LocalDateTime.parse(cleanStr)
                    Date.from(local.atZone(java.time.ZoneId.systemDefault()).toInstant())
                }
            } else {
                val cleanStr = dateStr.substringBefore(".").substringBefore("+").substringBefore("Z")
                val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault())
                return format.parse(cleanStr)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }
    }

    private fun isSameDay(date1: Date?, date2: Date?): Boolean {
        if (date1 == null || date2 == null) return false
        val cal1 = Calendar.getInstance().apply { time = date1 }
        val cal2 = Calendar.getInstance().apply { time = date2 }
        return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) &&
                cal1.get(Calendar.DAY_OF_YEAR) == cal2.get(Calendar.DAY_OF_YEAR)
    }

    private fun formatDateHeader(date: Date): String {
        val now = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val target = Calendar.getInstance().apply {
            time = date
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val diffMillis = now.timeInMillis - target.timeInMillis
        val diffDays = (diffMillis / (1000 * 60 * 60 * 24)).toInt()

        return when {
            diffDays == 0 -> "Today"
            diffDays == 1 -> "Yesterday"
            else -> SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(date)
        }
    }
}

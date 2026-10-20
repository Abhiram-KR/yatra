package com.echo.yatra

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import java.util.Calendar

class RangeCalendarAdapter(
    private val days: List<CalendarDayModel>,
    private val onDateSelected: (CalendarDayModel) -> Unit
) : RecyclerView.Adapter<RangeCalendarAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvDay: TextView = view.findViewById(R.id.tvDay)
        val viewRangeBackground: View = view.findViewById(R.id.viewRangeBackground)
        val viewTodaySquare: View = view.findViewById(R.id.viewTodaySquare)
        val viewSelectionCircle: View = view.findViewById(R.id.viewSelectionCircle)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_calendar_day, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val day = days[position]
        holder.tvDay.text = day.dayNumber
        
        if (day.dayNumber.isEmpty()) {
            holder.itemView.visibility = View.INVISIBLE
            return
        } else {
            holder.itemView.visibility = View.VISIBLE
        }

        // Reset views
        holder.viewRangeBackground.visibility = View.GONE
        holder.viewTodaySquare.visibility = View.GONE
        holder.viewSelectionCircle.visibility = View.GONE
        holder.itemView.alpha = 1.0f
        holder.tvDay.setTypeface(null, android.graphics.Typeface.NORMAL)
        holder.tvDay.setTextColor(ContextCompat.getColor(holder.itemView.context, R.color.black))

        // Visual handling for already passed dates (disabled/muted)
        if (day.isPastDate) {
            holder.tvDay.setTextColor(ContextCompat.getColor(holder.itemView.context, R.color.text_hint))
            holder.itemView.alpha = 0.35f
            holder.itemView.setOnClickListener {
                onDateSelected(day)
            }
            return
        }

        // Distinct square shape for current day
        if (day.isToday) {
            holder.viewTodaySquare.visibility = View.VISIBLE
            holder.tvDay.setTypeface(null, android.graphics.Typeface.BOLD)
        }

        if (day.isSelected) {
            holder.viewSelectionCircle.visibility = View.VISIBLE
            holder.tvDay.setTextColor(ContextCompat.getColor(holder.itemView.context, R.color.white))
            
            if (day.isRangeStart && day.isWithinRange) {
                holder.viewRangeBackground.visibility = View.VISIBLE
                holder.viewRangeBackground.setBackgroundResource(R.drawable.bg_calendar_range_start)
            } else if (day.isRangeEnd && day.isWithinRange) {
                holder.viewRangeBackground.visibility = View.VISIBLE
                holder.viewRangeBackground.setBackgroundResource(R.drawable.bg_calendar_range_end)
            }
        } else if (day.isWithinRange) {
            holder.viewRangeBackground.visibility = View.VISIBLE
            holder.viewRangeBackground.setBackgroundResource(R.drawable.bg_calendar_range_mid)
            holder.tvDay.setTextColor(ContextCompat.getColor(holder.itemView.context, R.color.black))
        } else if (day.isToday) {
            holder.tvDay.setTextColor(ContextCompat.getColor(holder.itemView.context, R.color.primary_yellow))
        }

        holder.itemView.setOnClickListener {
            onDateSelected(day)
        }
    }

    override fun getItemCount() = days.size
}

package com.echo.yatra.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.echo.yatra.R
import com.echo.yatra.TravelModel

enum class SuggestionType {
    DATABASE,
    SPOT_AI
}

data class SearchSuggestion(
    val title: String,
    val subtitle: String,
    val type: SuggestionType,
    val travelModel: TravelModel? = null
)

class SearchSuggestionAdapter(
    private var items: List<SearchSuggestion>,
    private val onItemClick: (SearchSuggestion) -> Unit
) : RecyclerView.Adapter<SearchSuggestionAdapter.SuggestionViewHolder>() {

    class SuggestionViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivIcon: ImageView = view.findViewById(R.id.ivSuggestionIcon)
        val tvTitle: TextView = view.findViewById(R.id.tvSuggestionTitle)
        val tvSubtitle: TextView = view.findViewById(R.id.tvSuggestionSubtitle)
        val tvBadge: TextView = view.findViewById(R.id.tvSuggestionBadge)
        val divider: View = view.findViewById(R.id.suggestionDivider)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SuggestionViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_search_suggestion, parent, false)
        return SuggestionViewHolder(view)
    }

    override fun onBindViewHolder(holder: SuggestionViewHolder, position: Int) {
        val item = items[position]
        val context = holder.itemView.context

        holder.tvTitle.text = item.title
        holder.tvSubtitle.text = item.subtitle

        if (item.type == SuggestionType.DATABASE) {
            holder.ivIcon.setImageResource(R.drawable.ic_pin_outline)
            holder.ivIcon.setColorFilter(ContextCompat.getColor(context, R.color.primary_yellow))
            holder.tvBadge.text = "Database"
            holder.tvBadge.setTextColor(ContextCompat.getColor(context, R.color.primary_yellow))
        } else {
            holder.ivIcon.setImageResource(R.drawable.ic_spot_ai)
            holder.ivIcon.setColorFilter(ContextCompat.getColor(context, R.color.primary_yellow))
            holder.tvBadge.text = "Spot AI"
            holder.tvBadge.setTextColor(ContextCompat.getColor(context, R.color.primary_yellow))
        }

        // Hide divider on last item
        holder.divider.visibility = if (position == items.size - 1) View.GONE else View.VISIBLE

        holder.itemView.setOnClickListener {
            onItemClick(item)
        }
    }

    override fun getItemCount(): Int = items.size

    fun updateData(newItems: List<SearchSuggestion>) {
        items = newItems
        notifyDataSetChanged()
    }
}

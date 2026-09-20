package com.echo.yatra

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.echo.yatra.utils.ImageUtils

class DestinationAdapter(
    private var destinationList: List<TravelModel>,
    private val onItemClick: (TravelModel) -> Unit
) : RecyclerView.Adapter<DestinationAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivDestination: ImageView = view.findViewById(R.id.ivDestination)
        val tvDestinationName: TextView = view.findViewById(R.id.tvDestinationName)
        val tvDestinationLocation: TextView = view.findViewById(R.id.tvDestinationLocation)
        val tvDestinationRating: TextView = view.findViewById(R.id.tvDestinationRating)
        val tvDestinationPrice: TextView = view.findViewById(R.id.tvDestinationPrice)
        val btnFavourite: ImageView? = view.findViewById(R.id.btnFavourite)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_destination_card, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val dest = destinationList[position]
        val context = holder.itemView.context

        holder.tvDestinationName.text = dest.place
        holder.tvDestinationLocation.text = dest.location
        holder.tvDestinationRating.text = dest.rating
        holder.tvDestinationPrice.text = dest.price

        val isPinned = PinnedLocationManager.isPinned(context, dest.place)
        dest.isPinned = isPinned

        holder.btnFavourite?.let { favBtn ->
            if (isPinned) {
                favBtn.setImageResource(R.drawable.ic_pin_filled)
                favBtn.setColorFilter(android.graphics.Color.parseColor("#FFC833"))
            } else {
                favBtn.setImageResource(R.drawable.ic_pin_outline)
                favBtn.setColorFilter(android.graphics.Color.WHITE)
            }

            favBtn.setOnClickListener {
                favBtn.animate().scaleX(1.25f).scaleY(1.25f).setDuration(120).withEndAction {
                    favBtn.animate().scaleX(1.0f).scaleY(1.0f).setDuration(120).start()
                }.start()

                PinnedLocationManager.togglePin(context, dest) { newPinned ->
                    if (newPinned) {
                        favBtn.setImageResource(R.drawable.ic_pin_filled)
                        favBtn.setColorFilter(android.graphics.Color.parseColor("#FFC833"))
                        android.widget.Toast.makeText(context, "📌 Pinned ${dest.place} to Travel History", android.widget.Toast.LENGTH_SHORT).show()
                    } else {
                        favBtn.setImageResource(R.drawable.ic_pin_outline)
                        favBtn.setColorFilter(android.graphics.Color.WHITE)
                        android.widget.Toast.makeText(context, "Unpinned ${dest.place}", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        
        ImageUtils.loadDestinationImage(holder.ivDestination, dest.image)
        
        holder.itemView.setOnClickListener { onItemClick(dest) }
    }

    override fun getItemCount() = destinationList.size

    fun updateList(newList: List<TravelModel>) {
        destinationList = newList
        notifyDataSetChanged()
    }
}

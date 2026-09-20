package com.echo.yatra

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.echo.yatra.utils.ImageUtils

class TravelAdapter(
    private val travelList: ArrayList<TravelModel>,
    private val onItemClick: ((TravelModel) -> Unit)? = null,
    private val onPinToggle: ((TravelModel, Boolean) -> Unit)? = null
) : RecyclerView.Adapter<TravelAdapter.TravelViewHolder>() {

    class TravelViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val image: ImageView = itemView.findViewById(R.id.imgPlace)
        val place: TextView = itemView.findViewById(R.id.txtPlace)
        val location: TextView = itemView.findViewById(R.id.txtLocation)
        val rating: TextView = itemView.findViewById(R.id.txtRating)
        val price: TextView = itemView.findViewById(R.id.txtPrice)
        val favourite: ImageView = itemView.findViewById(R.id.btnFavourite)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TravelViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_travel, parent, false)
        return TravelViewHolder(view)
    }

    override fun getItemCount(): Int = travelList.size

    override fun onBindViewHolder(holder: TravelViewHolder, position: Int) {
        val travel = travelList[position]
        val context = holder.itemView.context
        
        ImageUtils.loadDestinationImage(holder.image, travel.image)
        
        holder.place.text = travel.place
        holder.location.text = travel.location
        holder.rating.text = travel.rating
        holder.price.text = travel.price

        // Bind pinned state
        val isPinned = PinnedLocationManager.isPinned(context, travel.place)
        travel.isPinned = isPinned

        if (isPinned) {
            holder.favourite.setImageResource(R.drawable.ic_pin_filled)
            holder.favourite.setColorFilter(Color.parseColor("#FFC833"))
        } else {
            holder.favourite.setImageResource(R.drawable.ic_pin_outline)
            holder.favourite.setColorFilter(Color.WHITE)
        }

        holder.favourite.setOnClickListener {
            // Animate scale pop
            holder.favourite.animate().scaleX(1.25f).scaleY(1.25f).setDuration(120).withEndAction {
                holder.favourite.animate().scaleX(1.0f).scaleY(1.0f).setDuration(120).start()
            }.start()

            PinnedLocationManager.togglePin(context, travel) { newPinned ->
                if (newPinned) {
                    holder.favourite.setImageResource(R.drawable.ic_pin_filled)
                    holder.favourite.setColorFilter(Color.parseColor("#FFC833"))
                    Toast.makeText(context, "📌 Pinned ${travel.place} to Travel History", Toast.LENGTH_SHORT).show()
                } else {
                    holder.favourite.setImageResource(R.drawable.ic_pin_outline)
                    holder.favourite.setColorFilter(Color.WHITE)
                    Toast.makeText(context, "Unpinned ${travel.place}", Toast.LENGTH_SHORT).show()
                }
                onPinToggle?.invoke(travel, newPinned)
            }
        }

        holder.itemView.setOnClickListener {
            onItemClick?.invoke(travel)
        }
    }
}
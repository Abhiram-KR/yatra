package com.echo.yatra

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class TravelAdapter(
    private val travelList: ArrayList<TravelModel>
) : RecyclerView.Adapter<TravelAdapter.TravelViewHolder>() {

    class TravelViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {

        val image: ImageView = itemView.findViewById(R.id.imgPlace)
        val place: TextView = itemView.findViewById(R.id.txtPlace)
        val location: TextView = itemView.findViewById(R.id.txtLocation)
        val rating: TextView = itemView.findViewById(R.id.txtRating)
        val price: TextView = itemView.findViewById(R.id.txtPrice)
        val favourite: ImageButton = itemView.findViewById(R.id.btnFavourite)

    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TravelViewHolder {

        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_travel, parent, false)

        return TravelViewHolder(view)
    }

    override fun getItemCount(): Int {
        return travelList.size
    }

    override fun onBindViewHolder(holder: TravelViewHolder, position: Int) {

        val travel = travelList[position]

        holder.image.setImageResource(travel.image)
        holder.place.text = travel.place
        holder.location.text = travel.location
        holder.rating.text = travel.rating
        holder.price.text = travel.price

    }
}
package com.echo.yatra

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.RecyclerView
import com.echo.yatra.utils.ImageUtils
import com.echo.yatra.utils.LocaleHelper
import com.echo.yatra.utils.MarqueeTextView
import com.echo.yatra.utils.TranslationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

class TravelAdapter(
    private val travelList: ArrayList<TravelModel>,
    private val onItemClick: ((TravelModel) -> Unit)? = null,
    private val onPinToggle: ((TravelModel, Boolean) -> Unit)? = null
) : RecyclerView.Adapter<TravelAdapter.TravelViewHolder>() {

    class TravelViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val image: ImageView = itemView.findViewById(R.id.imgPlace)
        val place: MarqueeTextView = itemView.findViewById(R.id.txtPlace)
        val location: MarqueeTextView = itemView.findViewById(R.id.txtLocation)
        val rating: TextView = itemView.findViewById(R.id.txtRating)
        val price: MarqueeTextView = itemView.findViewById(R.id.txtPrice)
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
        val currentLang = LocaleHelper.getLanguage(context)
        val isTranslateMode = currentLang != "en"

        ImageUtils.loadDestinationImage(holder.image, travel.image)

        holder.place.setTranslateMode(isTranslateMode)
        holder.location.setTranslateMode(isTranslateMode)
        holder.price.setTranslateMode(isTranslateMode)

        if (isTranslateMode) {
            // Translate place name
            val boundPlace = travel.place
            val translatedPlace = TranslationHelper.getOrTranslate(
                context,
                boundPlace,
                currentLang,
                CoroutineScope(Dispatchers.Main)
            ) { result ->
                if (holder.bindingAdapterPosition == position && travelList.getOrNull(position)?.place == boundPlace) {
                    holder.place.text = result
                    holder.place.setTranslateMode(true)
                }
            }
            holder.place.text = translatedPlace

            // Translate location
            val boundLoc = travel.location
            val translatedLoc = TranslationHelper.getOrTranslate(
                context,
                boundLoc,
                currentLang,
                CoroutineScope(Dispatchers.Main)
            ) { result ->
                if (holder.bindingAdapterPosition == position && travelList.getOrNull(position)?.location == boundLoc) {
                    holder.location.text = result
                    holder.location.setTranslateMode(true)
                }
            }
            holder.location.text = translatedLoc

            // Format / translate price prefix
            val priceStr = travel.price
            val localizedPrice = if (priceStr.startsWith("Rs.")) {
                when (currentLang) {
                    "ml" -> priceStr.replace("Rs.", "രൂപ")
                    "hi" -> priceStr.replace("Rs.", "रु.")
                    "ta" -> priceStr.replace("Rs.", "ரூ.")
                    "te" -> priceStr.replace("Rs.", "రూ.")
                    "kn" -> priceStr.replace("Rs.", "ರೂ.")
                    "bn" -> priceStr.replace("Rs.", "টাকা")
                    else -> priceStr
                }
            } else priceStr
            holder.price.text = localizedPrice
        } else {
            holder.place.text = travel.place
            holder.location.text = travel.location
            holder.price.text = travel.price
        }

        holder.rating.text = travel.rating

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
package com.echo.yatra

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.echo.yatra.utils.ImageUtils
import com.echo.yatra.utils.LocaleHelper
import com.echo.yatra.utils.MarqueeTextView
import com.echo.yatra.utils.TranslationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

class DestinationAdapter(
    private var destinationList: List<TravelModel>,
    private val onItemClick: (TravelModel) -> Unit
) : RecyclerView.Adapter<DestinationAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivDestination: ImageView = view.findViewById(R.id.ivDestination)
        val tvDestinationName: MarqueeTextView = view.findViewById(R.id.tvDestinationName)
        val tvDestinationLocation: MarqueeTextView = view.findViewById(R.id.tvDestinationLocation)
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
        val currentLang = LocaleHelper.getLanguage(context)
        val isTranslateMode = currentLang != "en"

        ImageUtils.loadDestinationImage(holder.ivDestination, dest.image)

        holder.tvDestinationName.setTranslateMode(isTranslateMode)
        holder.tvDestinationLocation.setTranslateMode(isTranslateMode)

        if (isTranslateMode) {
            val scope = CoroutineScope(Dispatchers.Main)
            val boundPlace = dest.place
            val boundLoc = dest.location

            val transPlace = TranslationHelper.getOrTranslate(context, boundPlace, currentLang, scope) { res ->
                if (holder.bindingAdapterPosition == position && destinationList.getOrNull(position)?.place == boundPlace) {
                    holder.tvDestinationName.text = res
                    holder.tvDestinationName.setTranslateMode(true)
                }
            }
            holder.tvDestinationName.text = transPlace

            val transLoc = TranslationHelper.getOrTranslate(context, boundLoc, currentLang, scope) { res ->
                if (holder.bindingAdapterPosition == position && destinationList.getOrNull(position)?.location == boundLoc) {
                    holder.tvDestinationLocation.text = res
                    holder.tvDestinationLocation.setTranslateMode(true)
                }
            }
            holder.tvDestinationLocation.text = transLoc

            val priceStr = dest.price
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
            holder.tvDestinationPrice.text = localizedPrice
        } else {
            holder.tvDestinationName.text = dest.place
            holder.tvDestinationLocation.text = dest.location
            holder.tvDestinationPrice.text = dest.price
        }

        holder.tvDestinationRating.text = dest.rating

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

        holder.itemView.setOnClickListener {
            onItemClick(dest)
        }
    }

    override fun getItemCount(): Int = destinationList.size

    fun updateList(newList: List<TravelModel>) {
        this.destinationList = newList
        notifyDataSetChanged()
    }

    fun updateData(newList: List<TravelModel>) {
        this.destinationList = newList
        notifyDataSetChanged()
    }
}

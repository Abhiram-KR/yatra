package com.echo.yatra.adapter

import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CalendarView
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.airbnb.lottie.LottieAnimationView
import com.bumptech.glide.Glide
import com.echo.yatra.Message
import com.echo.yatra.MessageType
import com.echo.yatra.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ChatAdapter(
    private val messages: MutableList<Message>,
    private val onImageClick: ((String, List<String>) -> Unit)? = null,
    private val onSaveClick: ((Message, Boolean) -> Unit)? = null
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    var isOfflineMode: Boolean = false

    companion object {
        private const val TYPE_SENT = 0
        private const val TYPE_RECEIVED = 1
        private const val TYPE_CALENDAR = 2
        private const val TYPE_BUDGET = 3
        private const val TYPE_IMAGES = 4
        private const val TYPE_MAP = 5
    }

    override fun getItemViewType(position: Int): Int {
        val message = messages[position]
        if (message.isSentByMe) return TYPE_SENT
        return when (message.type) {
            MessageType.CALENDAR -> TYPE_CALENDAR
            MessageType.BUDGET -> TYPE_BUDGET
            MessageType.IMAGES -> TYPE_IMAGES
            MessageType.MAP -> TYPE_MAP
            else -> TYPE_RECEIVED
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_SENT -> SentViewHolder(inflater.inflate(R.layout.item_message_sent, parent, false))
            TYPE_CALENDAR -> CalendarViewHolder(inflater.inflate(R.layout.item_message_calendar, parent, false))
            TYPE_BUDGET -> BudgetViewHolder(inflater.inflate(R.layout.item_message_budget, parent, false))
            TYPE_IMAGES -> ImagesViewHolder(inflater.inflate(R.layout.item_message_images, parent, false))
            TYPE_MAP -> MapViewHolder(inflater.inflate(R.layout.item_message_map, parent, false))
            else -> ReceivedViewHolder(inflater.inflate(R.layout.item_message_received, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val message = messages[position]
        val timeStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(message.timestamp))

        when (holder) {
            is SentViewHolder -> {
                formatMessageText(holder.tvMessage, message.text)
                holder.tvTime.text = timeStr
                if (isOfflineMode) {
                    holder.tvMessage.setBackgroundResource(R.drawable.bg_bubble_sent_blue)
                } else {
                    holder.tvMessage.setBackgroundResource(R.drawable.bg_bubble_sent)
                }
            }
            is ReceivedViewHolder -> {
                formatMessageText(holder.tvMessage, message.text)
                holder.tvTime.text = timeStr
                
                holder.btnSave?.let { btnSave ->
                    btnSave.setImageResource(
                        if (message.isSaved) R.drawable.circle_white else R.drawable.circle_border_white
                    )
                    btnSave.contentDescription = if (message.isSaved) "Remove from Chat History" else "Save to Chat History"
                    btnSave.setOnClickListener {
                        val newSavedState = !message.isSaved
                        message.isSaved = newSavedState
                        btnSave.setImageResource(
                            if (newSavedState) R.drawable.circle_white else R.drawable.circle_border_white
                        )
                        btnSave.contentDescription = if (newSavedState) "Remove from Chat History" else "Save to Chat History"
                        onSaveClick?.invoke(message, newSavedState)
                    }
                }
            }
            is CalendarViewHolder -> {
                // Interactive Calendar logic: restrict to current and future dates
                holder.calendar.minDate = System.currentTimeMillis() - 1000L
                holder.calendar.setOnDateChangeListener { _, year, month, dayOfMonth ->
                    // User can edit dates here
                }
                holder.btnConfirm.setOnClickListener {
                    // Logic to update plan
                    holder.btnConfirm.text = "Confirmed"
                    holder.btnConfirm.isEnabled = false
                }
                holder.btnCancel.setOnClickListener {
                    // Logic to cancel
                }
            }
            is BudgetViewHolder -> {
                var currentBudget = message.budgetAmount ?: 0.0
                holder.tvAmount.text = "₹ ${currentBudget.toInt()}"
                
                holder.btnIncrease.setOnClickListener {
                    currentBudget += 500
                    holder.tvAmount.text = "₹ ${currentBudget.toInt()}"
                    playBudgetAnimation(holder.lottieAnim)
                }
                holder.btnDecrease.setOnClickListener {
                    if (currentBudget >= 500) currentBudget -= 500
                    holder.tvAmount.text = "₹ ${currentBudget.toInt()}"
                    playBudgetAnimation(holder.lottieAnim)
                }
            }
            is ImagesViewHolder -> {
                val imageUrls = message.images ?: emptyList()
                val descriptions = message.imageDescriptions ?: emptyList()
                val imageViews = listOf(holder.iv1, holder.iv2, holder.iv3, holder.iv4)
                val descViews = listOf(holder.tvDesc1, holder.tvDesc2, holder.tvDesc3, holder.tvDesc4)
                val containers = listOf(holder.c1, holder.c2, holder.c3, holder.c4)

                containers.forEachIndexed { index, container ->
                    if (index < imageUrls.size) {
                        container.visibility = View.VISIBLE
                        Glide.with(holder.itemView.context)
                            .load("https://picsum.photos/seed/${imageUrls[index]}/400/400")
                            .centerCrop()
                            .into(imageViews[index])

                        descViews[index].text = if (index < descriptions.size) descriptions[index] else "Visit Spot"
                        
                        imageViews[index].setOnClickListener {
                            onImageClick?.invoke(imageUrls[index], imageUrls)
                        }
                    } else {
                        container.visibility = View.GONE
                    }
                }
            }
            is MapViewHolder -> {
                holder.tvName.text = message.location?.name ?: "Destination"
                holder.tvAddress.text = message.location?.address ?: "Click for directions"
                holder.btnOpenMap.setOnClickListener {
                    val lat = message.location?.latitude ?: 0.0
                    val lng = message.location?.longitude ?: 0.0
                    val uri = "google.navigation:q=$lat,$lng"
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
                    intent.setPackage("com.google.android.apps.maps")
                    holder.itemView.context.startActivity(intent)
                }
            }
        }
    }

    override fun getItemCount(): Int = messages.size

    private fun formatMessageText(tv: TextView, text: String) {
        val spannable = SpannableStringBuilder()
        
        // Match both bold **text** and links [text](url)
        // Regex logic:
        // Group 1: bold text (if bold match)
        // Group 2: link text (if link match)
        // Group 3: link url (if link match)
        val regex = Regex("\\*\\*(.*?)\\*\\*|\\[(.*?)\\]\\((https?://.*?)\\)")
        var lastMatchEnd = 0

        regex.findAll(text).forEach { matchResult ->
            spannable.append(text.substring(lastMatchEnd, matchResult.range.first))

            if (matchResult.groups[1] != null) {
                // It's a bold text match
                val boldText = matchResult.groupValues[1]
                val start = spannable.length
                spannable.append(boldText)
                spannable.setSpan(
                    StyleSpan(Typeface.BOLD),
                    start,
                    spannable.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            } else if (matchResult.groups[2] != null && matchResult.groups[3] != null) {
                // It's a link match
                val linkText = matchResult.groupValues[2]
                val url = matchResult.groupValues[3]
                val start = spannable.length
                spannable.append(linkText)
                
                val clickableSpan = object : android.text.style.ClickableSpan() {
                    override fun onClick(widget: View) {
                        try {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            widget.context.startActivity(intent)
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }

                    override fun updateDrawState(ds: android.text.TextPaint) {
                        super.updateDrawState(ds)
                        ds.color = androidx.core.content.ContextCompat.getColor(tv.context, R.color.primary_yellow)
                        ds.isUnderlineText = true
                    }
                }
                
                spannable.setSpan(
                    clickableSpan,
                    start,
                    spannable.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
            lastMatchEnd = matchResult.range.last + 1
        }

        if (lastMatchEnd < text.length) {
            spannable.append(text.substring(lastMatchEnd))
        }

        tv.text = if (spannable.isEmpty() && text.isNotEmpty()) text else spannable
        tv.movementMethod = android.text.method.LinkMovementMethod.getInstance()
    }

    // ViewHolders
    class SentViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvMessage: TextView = view.findViewById(R.id.tvMessage)
        val tvTime: TextView = view.findViewById(R.id.tvTime)
    }

    class ReceivedViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvMessage: TextView = view.findViewById(R.id.tvMessage)
        val tvTime: TextView = view.findViewById(R.id.tvTime)
        val btnSave: ImageView? = view.findViewById(R.id.btnSave)
    }

    class CalendarViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val calendar: CalendarView = view.findViewById(R.id.messageCalendar)
        val btnConfirm: Button = view.findViewById(R.id.btnConfirmDates)
        val btnCancel: Button = view.findViewById(R.id.btnCancelDates)
    }

    class BudgetViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvAmount: TextView = view.findViewById(R.id.tvBudgetAmount)
        val btnIncrease: View = view.findViewById(R.id.btnIncreaseBudget)
        val btnDecrease: View = view.findViewById(R.id.btnDecreaseBudget)
        val lottieAnim: LottieAnimationView = view.findViewById(R.id.budgetAnimation)
    }

    private fun playBudgetAnimation(animationView: LottieAnimationView) {
        animationView.visibility = View.VISIBLE
        animationView.setAnimation(R.raw.budget_success)
        animationView.playAnimation()
    }

    class ImagesViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val iv1: ImageView = view.findViewById(R.id.iv1)
        val iv2: ImageView = view.findViewById(R.id.iv2)
        val iv3: ImageView = view.findViewById(R.id.iv3)
        val iv4: ImageView = view.findViewById(R.id.iv4)
        val tvDesc1: TextView = view.findViewById(R.id.tvDesc1)
        val tvDesc2: TextView = view.findViewById(R.id.tvDesc2)
        val tvDesc3: TextView = view.findViewById(R.id.tvDesc3)
        val tvDesc4: TextView = view.findViewById(R.id.tvDesc4)
        val c1: View = view.findViewById(R.id.container1)
        val c2: View = view.findViewById(R.id.container2)
        val c3: View = view.findViewById(R.id.container3)
        val c4: View = view.findViewById(R.id.container4)
    }

    class MapViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvName: TextView = view.findViewById(R.id.tvLocationName)
        val tvAddress: TextView = view.findViewById(R.id.tvLocationAddress)
        val btnOpenMap: View = view.findViewById(R.id.btnOpenMap)
    }
}
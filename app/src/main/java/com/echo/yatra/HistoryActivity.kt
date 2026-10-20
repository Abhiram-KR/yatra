package com.echo.yatra

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.*

data class TravelHistoryItem(
    val id: String = "",
    val destination: String = "",
    val noteTitle: String = "",
    val noteContent: String = "",
    val checklist: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    var startDate: String = "",
    var endDate: String = "",
    val isLocal: Boolean = false
)

class HistoryActivity : BaseActivity() {

    private lateinit var rvPinnedDestinations: RecyclerView
    private lateinit var rvHistory: RecyclerView
    private lateinit var llEmptyState: LinearLayout
    private lateinit var llEmptyPinned: LinearLayout
    private lateinit var llEmptyTrips: LinearLayout
    private lateinit var layoutPinnedSection: LinearLayout
    private lateinit var layoutTripsSection: LinearLayout

    private lateinit var tabAll: TextView
    private lateinit var tabPinned: TextView
    private lateinit var tabTrips: TextView

    private lateinit var tvPinnedCount: TextView
    private lateinit var tvTripsCount: TextView

    private val pinnedList = mutableListOf<PinnedDestination>()
    private val tripHistoryList = mutableListOf<TravelHistoryItem>()

    private lateinit var pinnedAdapter: PinnedDestinationsAdapter
    private lateinit var tripAdapter: TravelHistoryAdapter

    private val db = FirebaseFirestore.getInstance()
    private var selectedTab = "ALL" // "ALL", "PINNED", "TRIPS"

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_history)

        applySystemBarInsets(findViewById(R.id.main))

        findViewById<ImageView>(R.id.ivBack).setOnClickListener {
            finish()
        }

        initViews()
        setupAdapters()
        setupTabListeners()

        val swipeRefresh = findViewById<androidx.swiperefreshlayout.widget.SwipeRefreshLayout>(R.id.swipeRefreshHistory)
        swipeRefresh?.setOnRefreshListener {
            loadAllHistory {
                swipeRefresh.isRefreshing = false
            }
        }

        NavigationUtils.setupBottomNavigation(this, findViewById(R.id.main))
        loadAllHistory()
    }

    private var historyLoadJob: kotlinx.coroutines.Job? = null

    override fun onResume() {
        super.onResume()
        loadAllHistory()
    }

    private fun initViews() {
        rvPinnedDestinations = findViewById(R.id.rvPinnedDestinations)
        rvHistory = findViewById(R.id.rvHistory)
        llEmptyState = findViewById(R.id.llEmptyState)
        llEmptyPinned = findViewById(R.id.llEmptyPinned)
        llEmptyTrips = findViewById(R.id.llEmptyTrips)
        layoutPinnedSection = findViewById(R.id.layoutPinnedSection)
        layoutTripsSection = findViewById(R.id.layoutTripsSection)

        tabAll = findViewById(R.id.tabAll)
        tabPinned = findViewById(R.id.tabPinned)
        tabTrips = findViewById(R.id.tabTrips)

        tvPinnedCount = findViewById(R.id.tvPinnedCount)
        tvTripsCount = findViewById(R.id.tvTripsCount)
    }

    private fun setupAdapters() {
        // Horizontal Pinned Destinations List
        rvPinnedDestinations.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        pinnedAdapter = PinnedDestinationsAdapter(
            list = pinnedList,
            onCardClick = { item ->
                val intent = Intent(this, DestinationDetailsActivity::class.java).apply {
                    putExtra("DESTINATION_NAME", item.destination)
                    putExtra("DESTINATION_LOCATION", item.location)
                    if (item.imageUrl.isNotEmpty()) {
                        putExtra("DESTINATION_IMAGE_URL", item.imageUrl)
                    } else if (item.imageRes != 0) {
                        putExtra("DESTINATION_IMAGE_RES", item.imageRes)
                    }
                    if (item.price.isNotEmpty()) putExtra("DESTINATION_PRICE", item.price)
                    if (item.rating.isNotEmpty()) putExtra("DESTINATION_RATING", item.rating)
                    if (item.destinationId.isNotEmpty()) putExtra("DESTINATION_ID", item.destinationId)
                }
                startActivity(intent)
            },
            onUnpinClick = { item ->
                confirmUnpin(item)
            }
        )
        rvPinnedDestinations.adapter = pinnedAdapter

        // Vertical Travel History (Trip Plans & Notes)
        rvHistory.layoutManager = LinearLayoutManager(this)
        tripAdapter = TravelHistoryAdapter(
            list = tripHistoryList,
            onDeleteClick = { itemToDelete ->
                confirmDelete(itemToDelete)
            },
            onReminderClick = { item ->
                val reminderTrip = PlannedTripReminder(
                    id = item.id,
                    destination = item.destination,
                    startDate = item.startDate,
                    endDate = item.endDate,
                    noteTitle = item.noteTitle,
                    noteContent = item.noteContent,
                    checklist = item.checklist,
                    isLocal = item.isLocal
                )
                TravelReminderManager.showReminderDialog(
                    activity = this,
                    trip = reminderTrip,
                    onTripUpdated = { updated ->
                        item.startDate = updated.startDate
                        item.endDate = updated.endDate
                        loadAllHistory()
                    },
                    onTripCancelled = {
                        loadAllHistory()
                    }
                )
            }
        )
        rvHistory.adapter = tripAdapter
    }

    private fun setupTabListeners() {
        tabAll.setOnClickListener {
            selectedTab = "ALL"
            updateTabUi()
        }

        tabPinned.setOnClickListener {
            selectedTab = "PINNED"
            updateTabUi()
        }

        tabTrips.setOnClickListener {
            selectedTab = "TRIPS"
            updateTabUi()
        }
    }

    private fun updateTabUi() {
        val activeBg = getDrawable(R.drawable.bg_rounded_16)?.apply { setTint(Color.parseColor("#EBB207")) }
        val inactiveBg = getDrawable(R.drawable.bg_rounded_16)?.apply { setTint(Color.parseColor("#263238")) }
        val activeTextColor = Color.BLACK
        val inactiveTextColor = Color.parseColor("#9E9E9E")

        when (selectedTab) {
            "ALL" -> {
                tabAll.background = activeBg
                tabAll.setTextColor(activeTextColor)

                tabPinned.background = inactiveBg
                tabPinned.setTextColor(inactiveTextColor)

                tabTrips.background = inactiveBg
                tabTrips.setTextColor(inactiveTextColor)

                layoutPinnedSection.visibility = View.VISIBLE
                layoutTripsSection.visibility = View.VISIBLE
            }
            "PINNED" -> {
                tabAll.background = inactiveBg
                tabAll.setTextColor(inactiveTextColor)

                tabPinned.background = activeBg
                tabPinned.setTextColor(activeTextColor)

                tabTrips.background = inactiveBg
                tabTrips.setTextColor(inactiveTextColor)

                layoutPinnedSection.visibility = View.VISIBLE
                layoutTripsSection.visibility = View.GONE
            }
            "TRIPS" -> {
                tabAll.background = inactiveBg
                tabAll.setTextColor(inactiveTextColor)

                tabPinned.background = inactiveBg
                tabPinned.setTextColor(inactiveTextColor)

                tabTrips.background = activeBg
                tabTrips.setTextColor(activeTextColor)

                layoutPinnedSection.visibility = View.GONE
                layoutTripsSection.visibility = View.VISIBLE
            }
        }
    }

    private fun loadAllHistory(onComplete: (() -> Unit)? = null) {
        val user = FirebaseAuth.getInstance().currentUser
        val userId = user?.uid ?: "guest_user"

        historyLoadJob?.cancel()
        historyLoadJob = lifecycleScope.launch {
            pinnedList.clear()
            tripHistoryList.clear()

            // 1. Fetch from travel_history if online & authenticated
            if (user != null) {
                try {
                    val snapshot = db.collection("travel_history")
                        .whereEqualTo("userId", userId)
                        .get()
                        .await()

                    for (doc in snapshot.documents) {
                        val isPinned = doc.getBoolean("isPinned") ?: false
                        val type = doc.getString("type") ?: ""

                        if (isPinned || type == "pinned") {
                            val dest = doc.getString("destination")?.trim() ?: ""
                            if (dest.isNotEmpty() && pinnedList.none { it.destination.equals(dest, ignoreCase = true) }) {
                                val imgRes = (doc.getLong("imageRes") ?: 0L).toInt()
                                val item = PinnedDestination(
                                    id = doc.id,
                                    destination = dest,
                                    location = doc.getString("location") ?: "India",
                                    imageUrl = doc.getString("imageUrl") ?: "",
                                    imageRes = imgRes,
                                    rating = doc.getString("rating") ?: "★ 4.5",
                                    price = doc.getString("price") ?: "Rs. 15,000",
                                    destinationId = doc.getString("destinationId") ?: "",
                                    createdAt = doc.getTimestamp("createdAt")
                                )
                                pinnedList.add(item)
                            }
                        } else {
                            val item = TravelHistoryItem(
                                id = doc.id,
                                destination = doc.getString("destination") ?: "",
                                noteTitle = doc.getString("noteTitle") ?: "",
                                noteContent = doc.getString("noteContent") ?: "",
                                checklist = (doc.get("checklist") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList(),
                                createdAt = doc.getTimestamp("createdAt"),
                                startDate = doc.getString("startDate") ?: "",
                                endDate = doc.getString("endDate") ?: "",
                                isLocal = false
                            )
                            tripHistoryList.add(item)
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }

                // 2. Also check trips collection for any unmerged trip plans
                try {
                    val tripsSnapshot = db.collection("trips")
                        .whereEqualTo("userId", userId)
                        .get()
                        .await()

                    for (doc in tripsSnapshot.documents) {
                        val dest = doc.getString("destination") ?: ""
                        if (dest.isNotEmpty() && tripHistoryList.none { it.id == doc.id || (it.destination.equals(dest, true) && it.createdAt == doc.getTimestamp("createdAt")) }) {
                            val start = doc.getString("startDate") ?: ""
                            val end = doc.getString("endDate") ?: ""
                            val range = if (start.isNotEmpty()) "$start to $end" else "Saved Plan"
                            val item = TravelHistoryItem(
                                id = doc.id,
                                destination = dest,
                                noteTitle = doc.getString("noteTitle") ?: "Trip Plan to $dest ($range)",
                                noteContent = doc.getString("noteContent") ?: "Schedule: $range",
                                checklist = (doc.get("checklist") as? List<*>)?.mapNotNull { it?.toString() } ?: listOf("Tickets", "ID Cards", "Travel Essentials"),
                                createdAt = doc.getTimestamp("createdAt"),
                                startDate = start,
                                endDate = end,
                                isLocal = false
                            )
                            tripHistoryList.add(item)
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            // 3. Merge locally cached trip plans (works offline, guest mode, or instant sync)
            try {
                val sp = getSharedPreferences("yatra_travel_history_cache", android.content.Context.MODE_PRIVATE)
                val json = sp.getString("cached_trips", "[]") ?: "[]"
                val array = com.google.gson.JsonParser.parseString(json).asJsonArray
                for (elem in array) {
                    if (elem.isJsonObject) {
                        val obj = elem.asJsonObject
                        val id = obj.get("id")?.asString ?: ""
                        val dest = obj.get("destination")?.asString ?: ""
                        val title = obj.get("noteTitle")?.asString ?: ""
                        val content = obj.get("noteContent")?.asString ?: ""
                        val sDate = obj.get("startDate")?.asString ?: ""
                        val eDate = obj.get("endDate")?.asString ?: ""
                        val millis = obj.get("createdAtMillis")?.asLong ?: System.currentTimeMillis()
                        val clList = mutableListOf<String>()
                        obj.getAsJsonArray("checklist")?.forEach { clList.add(it.asString) }

                        if (dest.isNotEmpty() && tripHistoryList.none { it.id == id || (it.destination.equals(dest, true) && it.noteTitle == title) }) {
                            tripHistoryList.add(
                                TravelHistoryItem(
                                    id = id,
                                    destination = dest,
                                    noteTitle = title,
                                    noteContent = content,
                                    checklist = clList,
                                    createdAt = Timestamp(Date(millis)),
                                    startDate = sDate,
                                    endDate = eDate,
                                    isLocal = true
                                )
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            // 4. Also merge any locally pinned places from SharedPreferences cache
            try {
                val pinnedSet = getSharedPreferences("yatra_pinned_prefs", android.content.Context.MODE_PRIVATE)
                    .getStringSet("pinned_destinations_set", emptySet()) ?: emptySet()
                for (placeName in pinnedSet) {
                    if (placeName.isNotBlank() && pinnedList.none { it.destination.equals(placeName, ignoreCase = true) }) {
                        val entity = com.echo.yatra.database.DestinationRepository.getDestination(this@HistoryActivity, null, placeName)
                        val item = PinnedDestination(
                            id = "local_pinned_${placeName.trim().lowercase()}",
                            destination = entity?.name ?: placeName.replaceFirstChar { it.uppercase() },
                            location = entity?.location ?: "India",
                            imageUrl = entity?.heroImage ?: entity?.coverImage ?: "",
                            imageRes = 0,
                            rating = entity?.rating ?: "★ 4.5",
                            price = entity?.budget ?: "Rs. 15,000",
                            destinationId = entity?.id ?: "",
                            createdAt = Timestamp.now()
                        )
                        pinnedList.add(item)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            // Sort by descending date
            pinnedList.sortByDescending { it.createdAt?.toDate()?.time ?: 0L }
            tripHistoryList.sortByDescending { it.createdAt?.toDate()?.time ?: 0L }

            updateUi()
            onComplete?.invoke()
        }
    }

    private fun updateUi() {
        tvPinnedCount.text = pinnedList.size.toString()
        tvTripsCount.text = tripHistoryList.size.toString()

        tabPinned.text = "📌 Pinned (${pinnedList.size})"
        tabTrips.text = "🧳 Trip Plans (${tripHistoryList.size})"

        val isOverallEmpty = pinnedList.isEmpty() && tripHistoryList.isEmpty()
        val swipeRefresh = findViewById<androidx.swiperefreshlayout.widget.SwipeRefreshLayout>(R.id.swipeRefreshHistory)

        if (isOverallEmpty) {
            llEmptyState.visibility = View.VISIBLE
            swipeRefresh.visibility = View.GONE
        } else {
            llEmptyState.visibility = View.GONE
            swipeRefresh.visibility = View.VISIBLE

            // Pinned Section Empty state
            if (pinnedList.isEmpty()) {
                llEmptyPinned.visibility = View.VISIBLE
                rvPinnedDestinations.visibility = View.GONE
            } else {
                llEmptyPinned.visibility = View.GONE
                rvPinnedDestinations.visibility = View.VISIBLE
                pinnedAdapter.notifyDataSetChanged()
            }

            // Trip Section Empty state
            if (tripHistoryList.isEmpty()) {
                llEmptyTrips.visibility = View.VISIBLE
                rvHistory.visibility = View.GONE
            } else {
                llEmptyTrips.visibility = View.GONE
                rvHistory.visibility = View.VISIBLE
                tripAdapter.notifyDataSetChanged()
            }

            updateTabUi()
        }
    }

    private fun confirmUnpin(item: PinnedDestination) {
        AlertDialog.Builder(this)
            .setTitle("Unpin Location")
            .setMessage("Do you want to unpin '${item.destination}' from your travel history?")
            .setPositiveButton("Unpin") { _, _ ->
                PinnedLocationManager.unpin(this, item.destination, item.id) {
                    pinnedList.removeAll {
                        it.destination.equals(item.destination, ignoreCase = true) ||
                        (item.id.isNotBlank() && it.id == item.id)
                    }
                    pinnedAdapter.notifyDataSetChanged()
                    updateUi()
                    Toast.makeText(this, "Unpinned ${item.destination}", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmDelete(item: TravelHistoryItem) {
        AlertDialog.Builder(this)
            .setTitle("Delete Trip Plan")
            .setMessage("Do you want to delete this trip record from your history?")
            .setPositiveButton("Delete") { _, _ ->
                deleteItem(item)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun deleteItem(item: TravelHistoryItem) {
        deleteHistoryRecord(this, item.id, item.destination, item.noteTitle) {
            val toRemove = tripHistoryList.filter {
                (item.id.isNotBlank() && it.id == item.id) ||
                (it.destination.trim().equals(item.destination.trim(), ignoreCase = true) &&
                 (item.noteTitle.isBlank() || it.noteTitle.isBlank() || it.noteTitle.trim().equals(item.noteTitle.trim(), ignoreCase = true)))
            }
            tripHistoryList.removeAll(toRemove)
            tripAdapter.notifyDataSetChanged()
            updateUi()
            Toast.makeText(this@HistoryActivity, "Deleted from history", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        fun deleteHistoryRecord(
            context: android.content.Context,
            id: String,
            destination: String,
            noteTitle: String = "",
            onComplete: (() -> Unit)? = null
        ) {
            // 1. Remove from local persistent cache immediately
            try {
                val sp = context.getSharedPreferences("yatra_travel_history_cache", android.content.Context.MODE_PRIVATE)
                val json = sp.getString("cached_trips", "[]") ?: "[]"
                val array = com.google.gson.JsonParser.parseString(json).asJsonArray
                val newArray = com.google.gson.JsonArray()

                for (elem in array) {
                    if (elem.isJsonObject) {
                        val obj = elem.asJsonObject
                        val cachedId = obj.get("id")?.asString ?: ""
                        val cachedDest = obj.get("destination")?.asString ?: ""
                        val cachedTitle = obj.get("noteTitle")?.asString ?: ""

                        val idMatches = id.isNotBlank() && cachedId == id
                        val destMatches = destination.isNotBlank() && cachedDest.trim().equals(destination.trim(), ignoreCase = true)
                        val titleMatches = noteTitle.isBlank() || cachedTitle.isBlank() || cachedTitle.trim().equals(noteTitle.trim(), ignoreCase = true)

                        if (idMatches || (destMatches && titleMatches)) {
                            // Skip item (delete)
                        } else {
                            newArray.add(elem)
                        }
                    } else {
                        newArray.add(elem)
                    }
                }
                sp.edit().putString("cached_trips", newArray.toString()).apply()
            } catch (e: Exception) {
                e.printStackTrace()
            }

            // 2. Remove from Firestore collections (travel_history & trips)
            val user = FirebaseAuth.getInstance().currentUser
            val userId = user?.uid ?: "guest_user"
            val db = FirebaseFirestore.getInstance()

            if (user != null) {
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    try {
                        // A. Delete by exact id if not local
                        if (id.isNotBlank() && !id.startsWith("local_")) {
                            try { db.collection("travel_history").document(id).delete().await() } catch (_: Exception) {}
                            try { db.collection("trips").document(id).delete().await() } catch (_: Exception) {}
                        }

                        // B. Clean up any matching documents in travel_history for this user
                        val histDocs = db.collection("travel_history")
                            .whereEqualTo("userId", userId)
                            .get()
                            .await()

                        for (doc in histDocs.documents) {
                            val isPinned = doc.getBoolean("isPinned") ?: false
                            val type = doc.getString("type") ?: ""
                            if (isPinned || type == "pinned") {
                                if (doc.id == id) {
                                    try { doc.reference.delete().await() } catch (_: Exception) {}
                                }
                                continue
                            }

                            val docDest = doc.getString("destination")?.trim() ?: ""
                            val docTitle = doc.getString("noteTitle")?.trim() ?: ""

                            val idMatches = id.isNotBlank() && doc.id == id
                            val destMatches = destination.isNotBlank() && docDest.equals(destination.trim(), ignoreCase = true)
                            val titleMatches = noteTitle.isBlank() || docTitle.isBlank() || docTitle.equals(noteTitle.trim(), ignoreCase = true)

                            if (idMatches || (destMatches && titleMatches)) {
                                try { doc.reference.delete().await() } catch (_: Exception) {}
                            }
                        }

                        // C. Clean up any matching documents in trips collection for this user
                        val tripsDocs = db.collection("trips")
                            .whereEqualTo("userId", userId)
                            .get()
                            .await()

                        for (doc in tripsDocs.documents) {
                            val docDest = doc.getString("destination")?.trim() ?: ""
                            val docTitle = doc.getString("noteTitle")?.trim() ?: ""

                            val idMatches = id.isNotBlank() && doc.id == id
                            val destMatches = destination.isNotBlank() && docDest.equals(destination.trim(), ignoreCase = true)
                            val titleMatches = noteTitle.isBlank() || docTitle.isBlank() || docTitle.equals(noteTitle.trim(), ignoreCase = true)

                            if (idMatches || (destMatches && titleMatches)) {
                                try { doc.reference.delete().await() } catch (_: Exception) {}
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }

                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        onComplete?.invoke()
                    }
                }
            } else {
                onComplete?.invoke()
            }
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // ADAPTER 1: PINNED DESTINATIONS
    // ──────────────────────────────────────────────────────────────────────────
    class PinnedDestinationsAdapter(
        private val list: List<PinnedDestination>,
        private val onCardClick: (PinnedDestination) -> Unit,
        private val onUnpinClick: (PinnedDestination) -> Unit
    ) : RecyclerView.Adapter<PinnedDestinationsAdapter.PinnedViewHolder>() {

        class PinnedViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val imgPlace: ImageView = view.findViewById(R.id.imgPinnedPlace)
            val txtPlace: TextView = view.findViewById(R.id.txtPinnedPlace)
            val txtLocation: TextView = view.findViewById(R.id.txtPinnedLocation)
            val txtRating: TextView = view.findViewById(R.id.txtPinnedRating)
            val txtPrice: TextView = view.findViewById(R.id.txtPinnedPrice)
            val btnToggle: ImageView = view.findViewById(R.id.btnPinnedToggle)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PinnedViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_pinned_destination, parent, false)
            return PinnedViewHolder(view)
        }

        override fun onBindViewHolder(holder: PinnedViewHolder, position: Int) {
            val item = list[position]
            val context = holder.itemView.context

            holder.txtPlace.text = item.destination
            holder.txtLocation.text = item.location
            holder.txtRating.text = item.rating
            holder.txtPrice.text = item.price

            if (item.imageUrl.isNotEmpty()) {
                Glide.with(context)
                    .load(item.imageUrl)
                    .placeholder(R.drawable.placeholder)
                    .into(holder.imgPlace)
            } else if (item.imageRes != 0) {
                holder.imgPlace.setImageResource(item.imageRes)
            } else {
                holder.imgPlace.setImageResource(R.drawable.placeholder)
            }

            holder.btnToggle.setOnClickListener {
                onUnpinClick(item)
            }

            holder.itemView.setOnClickListener {
                onCardClick(item)
            }
        }

        override fun getItemCount(): Int = list.size
    }

    // ──────────────────────────────────────────────────────────────────────────
    // ADAPTER 2: TRIP PLANS & NOTES HISTORY
    // ──────────────────────────────────────────────────────────────────────────
    class TravelHistoryAdapter(
        private val list: List<TravelHistoryItem>,
        private val onDeleteClick: (TravelHistoryItem) -> Unit,
        private val onReminderClick: (TravelHistoryItem) -> Unit
    ) : RecyclerView.Adapter<TravelHistoryAdapter.ViewHolder>() {

        class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val tvDestination: TextView = view.findViewById(R.id.tvDestination)
            val tvTitle: TextView = view.findViewById(R.id.tvTitle)
            val tvContent: TextView = view.findViewById(R.id.tvContent)
            val tvChecklist: TextView = view.findViewById(R.id.tvChecklist)
            val tvDate: TextView = view.findViewById(R.id.tvDate)
            val btnReminder: ImageView = view.findViewById(R.id.btnReminder)
            val btnDelete: ImageView = view.findViewById(R.id.btnDelete)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_travel_history_card, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = list[position]
            val destName = if (item.destination.isNotEmpty()) item.destination else "Trip"
            holder.tvDestination.text = "📍 " + destName
            holder.tvTitle.text = if (item.noteTitle.isNotEmpty()) item.noteTitle else "Trip Notes"

            if (item.noteContent.isNotEmpty()) {
                holder.tvContent.visibility = View.VISIBLE
                holder.tvContent.text = item.noteContent
            } else {
                holder.tvContent.visibility = View.GONE
            }

            if (item.checklist.isNotEmpty()) {
                holder.tvChecklist.visibility = View.VISIBLE
                holder.tvChecklist.text = "Checklist: " + item.checklist.joinToString(", ")
            } else {
                holder.tvChecklist.visibility = View.GONE
            }

            val dateStr = item.createdAt?.toDate()?.let {
                SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(it)
            } ?: "Recent"
            holder.tvDate.text = "Saved: $dateStr"

            holder.btnReminder.setOnClickListener {
                onReminderClick(item)
            }

            holder.btnDelete.setOnClickListener {
                onDeleteClick(item)
            }

            holder.itemView.setOnClickListener {
                val context = holder.itemView.context
                val intent = Intent(context, TravelHistoryDetailActivity::class.java).apply {
                    putExtra("TRIP_ID", item.id)
                    putExtra("DESTINATION", destName)
                    putExtra("TITLE", item.noteTitle)
                    putExtra("CONTENT", item.noteContent)
                    putExtra("CHECKLIST", item.checklist.joinToString(", "))
                    putExtra("DATE", dateStr)
                }
                context.startActivity(intent)
            }
        }

        override fun getItemCount() = list.size
    }
}

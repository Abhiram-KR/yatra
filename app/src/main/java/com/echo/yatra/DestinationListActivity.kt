package com.echo.yatra

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.widget.EditText
import android.widget.ImageView
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import android.content.res.ColorStateList
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.echo.yatra.database.DestinationDatabase
import com.echo.yatra.database.DestinationRepository
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DestinationListActivity : BaseActivity() {

    private lateinit var rvDestinations: RecyclerView
    private lateinit var etSearchDestination: EditText
    private lateinit var adapter: DestinationAdapter

    // Master list of all destinations (Room + Firestore)
    private val allDestinationsList = ArrayList<TravelModel>()

    // Fallback baseline destinations
    private val baselineDestinations = arrayListOf(
        TravelModel(R.drawable.place1, "Karnataka", "Coorg & Hampi, India", "⭐ 4.9", "Rs. 18,000", "karnataka", category = "Culture"),
        TravelModel(R.drawable.place4, "Goa", "Panaji & Beaches, India", "⭐ 4.8", "Rs. 15,000", "goa", category = "Relax"),
        TravelModel(R.drawable.place2, "Tamilnadu", "Ooty & Madurai, India", "⭐ 4.9", "Rs. 16,000", "tamilnadu", category = "Nature"),
        TravelModel(R.drawable.place3, "Kerala", "Munnar & Alleppey, India", "⭐ 4.9", "Rs. 22,000", "kerala", category = "Relax"),
        TravelModel(R.drawable.place1, "Ladakh", "Pangong & Leh, India", "⭐ 5.0", "Rs. 35,000", "ladakh", category = "Adventure"),
        TravelModel(R.drawable.place4, "Himachal Pradesh", "Manali & Shimla, India", "⭐ 4.8", "Rs. 20,000", "himachal_pradesh", category = "Adventure"),
        TravelModel(R.drawable.place2, "Rajasthan", "Jaipur & Udaipur, India", "⭐ 4.9", "Rs. 24,000", "rajasthan", category = "Culture")
    )

    private var selectedCategory: String = "ALL"

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_destination_list)

        applySystemBarInsets(findViewById(R.id.main))

        findViewById<ImageView>(R.id.ivBack).setOnClickListener {
            finish()
        }

        rvDestinations = findViewById(R.id.rvDestinations)
        rvDestinations.layoutManager = LinearLayoutManager(this)

        allDestinationsList.clear()
        allDestinationsList.addAll(baselineDestinations)

        adapter = DestinationAdapter(allDestinationsList) { travel ->
            val intent = Intent(this, DestinationDetailsActivity::class.java)
            val cleanId = travel.id.ifBlank { travel.place.lowercase().trim().replace(" ", "_") }
            intent.putExtra("DESTINATION_ID", cleanId)
            intent.putExtra("DESTINATION_NAME", travel.place)
            intent.putExtra("DESTINATION_LOCATION", travel.location)
            when (val img = travel.image) {
                is Int -> intent.putExtra("DESTINATION_IMAGE_RES", img)
                is String -> intent.putExtra("DESTINATION_IMAGE_URL", img)
            }
            intent.putExtra("DESTINATION_RATING", travel.rating)
            intent.putExtra("DESTINATION_PRICE", travel.price)
            if (travel.latitude != 0.0 && travel.longitude != 0.0) {
                intent.putExtra("DEST_LAT", travel.latitude)
                intent.putExtra("DEST_LNG", travel.longitude)
            }
            val searchQuery = etSearchDestination.text?.toString()?.trim()
            if (!searchQuery.isNullOrBlank()) {
                intent.putExtra("IS_FROM_SEARCH", true)
                intent.putExtra("SEARCH_QUERY", searchQuery)
            }
            startActivity(intent)
        }
        rvDestinations.adapter = adapter

        // Setup Interactive Category Filter Chips
        setupCategoryChips()

        // 1. Load from Room Database immediately (renders full 92 destinations instantly)
        loadDestinationsFromRoom()

        // 2. Safely sync from Firestore & register real-time updates
        fetchPlacesFromFirestore()
        startDestinationLiveUpdates()

        etSearchDestination = findViewById(R.id.etSearchDestination)
        etSearchDestination.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterDestinations()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        NavigationUtils.setupBottomNavigation(this, findViewById(R.id.main))
    }

    private fun setupCategoryChips() {
        val chips = listOf(
            findViewById<TextView>(R.id.chipAll) to "ALL",
            findViewById<TextView>(R.id.chipAdventure) to "Adventure",
            findViewById<TextView>(R.id.chipCulture) to "Culture",
            findViewById<TextView>(R.id.chipRelax) to "Relax",
            findViewById<TextView>(R.id.chipNature) to "Nature",
            findViewById<TextView>(R.id.chipLearning) to "Learning"
        )

        chips.forEach { (chipView, catValue) ->
            chipView?.setOnClickListener {
                selectedCategory = catValue
                chips.forEach { (v, cat) ->
                    val isSelected = cat == selectedCategory
                    if (isSelected) {
                        v?.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.primary_yellow))
                        v?.setTextColor(ContextCompat.getColor(this, R.color.black))
                    } else {
                        v?.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.card_surface))
                        v?.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
                    }
                }
                filterDestinations()
            }
        }
    }

    private fun filterDestinations() {
        val query = etSearchDestination.text?.toString()?.trim() ?: ""
        val filtered = allDestinationsList.filter { item ->
            val matchesQuery = query.isEmpty() ||
                item.place.contains(query, ignoreCase = true) ||
                item.location.contains(query, ignoreCase = true) ||
                item.id.contains(query, ignoreCase = true) ||
                item.category.contains(query, ignoreCase = true)

            val matchesCategory = if (selectedCategory == "ALL") {
                true
            } else {
                item.category.contains(selectedCategory, ignoreCase = true)
            }

            matchesQuery && matchesCategory
        }
        adapter.updateList(filtered)
    }

    private fun loadDestinationsFromRoom() {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                DestinationRepository.ensurePrepopulated(applicationContext, force = false)
                val db = DestinationDatabase.getInstance(applicationContext)
                val entities = db.destinationDao().allDestinations
                if (entities.isNotEmpty()) {
                    val roomModels = entities.map { entity ->
                        val cover: Any = if (entity.heroImage.isNotBlank()) entity.heroImage
                            else if (entity.coverImage.isNotBlank()) entity.coverImage
                            else R.drawable.placeholder
                        TravelModel(
                            image = cover,
                            place = entity.name,
                            location = entity.location,
                            rating = entity.rating,
                            price = entity.budget,
                            id = entity.id,
                            isPinned = PinnedLocationManager.isPinned(applicationContext, entity.name),
                            latitude = entity.latitude,
                            longitude = entity.longitude,
                            category = entity.category
                        )
                    }

                    withContext(Dispatchers.Main) {
                        allDestinationsList.clear()
                        allDestinationsList.addAll(roomModels.sortedBy { it.place.lowercase().trim() })
                        filterDestinations()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading destinations from Room", e)
            }
        }
    }

    private var destinationsListenerRegistration: com.google.firebase.firestore.ListenerRegistration? = null

    private fun fetchPlacesFromFirestore() {
        val db = FirebaseFirestore.getInstance()
        db.collection("destinations").get()
            .addOnSuccessListener { result ->
                if (result != null && !result.isEmpty) {
                    processFirestorePlaces(result)
                } else {
                    db.collection("places").get()
                        .addOnSuccessListener { fallbackResult ->
                            processFirestorePlaces(fallbackResult)
                        }
                }
            }
            .addOnFailureListener {
                db.collection("places").get()
                    .addOnSuccessListener { fallbackResult ->
                        processFirestorePlaces(fallbackResult)
                    }
            }
    }

    private fun startDestinationLiveUpdates() {
        try {
            val db = FirebaseFirestore.getInstance()
            destinationsListenerRegistration?.remove()
            destinationsListenerRegistration = db.collection("destinations")
                .addSnapshotListener { snapshots, error ->
                    if (error != null) {
                        Log.w(TAG, "Live destinations listen error: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshots != null && !snapshots.isEmpty) {
                        processFirestorePlaces(snapshots)
                    }
                }
        } catch (e: Exception) {
            Log.e(TAG, "Error attaching live updates listener", e)
        }
    }

    private fun processFirestorePlaces(result: com.google.firebase.firestore.QuerySnapshot) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val roomDao = DestinationDatabase.getInstance(applicationContext).destinationDao()
                val firestorePlaces = mutableListOf<TravelModel>()

                for (document in result) {
                    try {
                        val name = document.getString("name") ?: document.get("name")?.toString() ?: "Unknown"
                        
                        val rawLoc = document.get("location")
                        val locFromField = when (rawLoc) {
                            is String -> rawLoc
                            is Map<*, *> -> "${rawLoc["state"] ?: ""}, ${rawLoc["country"] ?: ""}".trim(',', ' ')
                            else -> ""
                        }
                        val state = document.getString("state") ?: ""
                        val country = document.getString("country") ?: ""
                        val stateCountry = if (state.isNotEmpty() && country.isNotEmpty()) "$state, $country" else state.ifEmpty { country }
                        val locationStr = locFromField.ifBlank { stateCountry }.ifBlank { "India" }

                        val coverImage = document.getString("coverImage")
                        val heroImage = document.getString("heroImage")
                        val singleImage = document.getString("image")
                        val imagesList = (document.get("images") as? List<*>)?.mapNotNull { it?.toString() }
                        val onlineImageUrl = (heroImage?.takeIf { it.isNotBlank() }
                            ?: coverImage?.takeIf { it.isNotBlank() }
                            ?: singleImage?.takeIf { it.isNotBlank() }
                            ?: imagesList?.firstOrNull()?.takeIf { it.isNotBlank() }
                            ?: "").trim()

                        val ratingRaw = document.get("rating")
                        val ratingStr = when (ratingRaw) {
                            is Number -> "★ $ratingRaw"
                            is String -> if (ratingRaw.startsWith("★") || ratingRaw.startsWith("⭐")) ratingRaw else "★ $ratingRaw"
                            else -> "★ 4.5"
                        }

                        val budgetRaw = document.get("budget")
                        val budgetStr = when (budgetRaw) {
                            is Number -> "Rs. $budgetRaw"
                            is String -> budgetRaw
                            else -> "Rs. 15,000"
                        }

                        val (lat, lng) = extractCoordinatesSafely(document)

                        val localEntity = roomDao.getDestinationByIdIgnoreCase(document.id)
                            ?: roomDao.getDestinationByName(name)
                            ?: roomDao.searchSingleDestination(name)

                        // Online image configured in Admin portal ALWAYS takes precedence over bundled asset
                        val finalImage: Any = if (onlineImageUrl.isNotBlank()) {
                            onlineImageUrl
                        } else if (localEntity != null && localEntity.heroImage.isNotBlank()) {
                            localEntity.heroImage
                        } else if (localEntity != null && localEntity.coverImage.isNotBlank()) {
                            localEntity.coverImage
                        } else {
                            R.drawable.placeholder
                        }

                        val finalLat = if (lat != 0.0) lat else (localEntity?.latitude ?: 0.0)
                        val finalLng = if (lng != 0.0) lng else (localEntity?.longitude ?: 0.0)
                        val finalPrice = if (budgetStr.isNotBlank() && budgetStr != "Rs. 15,000") budgetStr else (localEntity?.budget ?: budgetStr)
                        val finalRating = if (ratingStr.isNotBlank() && ratingStr != "★ 4.5") ratingStr else (localEntity?.rating ?: ratingStr)
                        val finalCat = document.getString("category")?.takeIf { it.isNotBlank() } ?: (localEntity?.category ?: "")

                        // Update local Room database so offline experience stays fresh
                        if (localEntity != null) {
                            if (onlineImageUrl.isNotBlank()) {
                                localEntity.heroImage = onlineImageUrl
                                localEntity.coverImage = onlineImageUrl
                            }
                            localEntity.rating = finalRating
                            localEntity.budget = finalPrice
                            if (finalCat.isNotBlank()) localEntity.category = finalCat
                            roomDao.insert(localEntity)
                        } else {
                            val newEntity = com.echo.yatra.database.DestinationEntity().apply {
                                this.id = document.id
                                this.name = name
                                this.location = locationStr
                                this.heroImage = onlineImageUrl
                                this.coverImage = onlineImageUrl
                                this.rating = finalRating
                                this.budget = finalPrice
                                this.category = finalCat
                                this.latitude = finalLat
                                this.longitude = finalLng
                            }
                            roomDao.insert(newEntity)
                        }

                        firestorePlaces.add(
                            TravelModel(
                                image = finalImage,
                                place = name,
                                location = locationStr,
                                rating = finalRating,
                                price = finalPrice,
                                id = document.id,
                                isPinned = PinnedLocationManager.isPinned(applicationContext, name),
                                latitude = finalLat,
                                longitude = finalLng,
                                category = finalCat
                            )
                        )
                    } catch (itemErr: Exception) {
                        Log.e(TAG, "Error parsing Firestore place document ${document.id}", itemErr)
                    }
                }

                if (firestorePlaces.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        val updatedMap = firestorePlaces.associateBy { it.id.lowercase() }
                        val merged = allDestinationsList.map { local ->
                            updatedMap[local.id.lowercase()] ?: local
                        }.toMutableList()
                        val knownIds = merged.map { it.id.lowercase() }.toSet()
                        firestorePlaces.forEach { if (it.id.lowercase() !in knownIds) merged.add(0, it) }

                        allDestinationsList.clear()
                        allDestinationsList.addAll(merged.sortedBy { it.place.lowercase().trim() })

                        filterDestinations()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error merging Firestore places into DestinationList", e)
            }
        }
    }

    private fun extractCoordinatesSafely(document: DocumentSnapshot): Pair<Double, Double> {
        try {
            val rawGeo = document.get("geoPoint") ?: document.get("coordinates")
            when (rawGeo) {
                is GeoPoint -> return Pair(rawGeo.latitude, rawGeo.longitude)
                is Map<*, *> -> {
                    val lat = ((rawGeo["latitude"] ?: rawGeo["lat"]) as? Number)?.toDouble() ?: 0.0
                    val lng = ((rawGeo["longitude"] ?: rawGeo["lng"]) as? Number)?.toDouble() ?: 0.0
                    if (lat != 0.0 || lng != 0.0) return Pair(lat, lng)
                }
                is String -> {
                    val parts = rawGeo.split(",")
                    if (parts.size >= 2) {
                        val lat = parts[0].trim().toDoubleOrNull() ?: 0.0
                        val lng = parts[1].trim().toDoubleOrNull() ?: 0.0
                        if (lat != 0.0 || lng != 0.0) return Pair(lat, lng)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error extracting GeoPoint from ${document.id}", e)
        }

        val locMap = document.get("location") as? Map<*, *>
        if (locMap != null) {
            val lat = (locMap["latitude"] as? Number)?.toDouble() ?: 0.0
            val lng = (locMap["longitude"] as? Number)?.toDouble() ?: 0.0
            if (lat != 0.0 || lng != 0.0) return Pair(lat, lng)
        }
        return Pair(0.0, 0.0)
    }

    override fun onDestroy() {
        destinationsListenerRegistration?.remove()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "DestinationListActivity"
    }
}
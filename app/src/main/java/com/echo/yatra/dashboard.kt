package com.echo.yatra

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import com.echo.yatra.BuildConfig
import com.echo.yatra.network.RetrofitClient
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.View
import android.view.animation.AnimationUtils
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.cardview.widget.CardView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.echo.yatra.adapter.SearchSuggestion
import com.echo.yatra.adapter.SearchSuggestionAdapter
import com.echo.yatra.adapter.SuggestionType
import com.echo.yatra.utils.LocaleHelper
import com.echo.yatra.utils.ThemeHelper
import com.google.firebase.auth.FirebaseAuth
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.MotionEvent
import android.widget.LinearLayout
import android.content.res.ColorStateList
import androidx.lifecycle.lifecycleScope
import com.echo.yatra.ai.SpotModeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class dashboard : BaseActivity() {

    lateinit var rvTravel: RecyclerView
    lateinit var rvEvents: RecyclerView
    lateinit var travelList: ArrayList<TravelModel>
    lateinit var eventList: ArrayList<TravelModel>

    private val allKnownPlaces = ArrayList<TravelModel>()
    private lateinit var searchSuggestionAdapter: SearchSuggestionAdapter

    private var pillDismissHandler: android.os.Handler? = null
    private var pillDismissRunnable: Runnable? = null

    private val spotModeListener: (Boolean) -> Unit = { isOffline ->
        findViewById<SpotAiOrbView>(R.id.cvSpotAi)?.setOfflineMode(isOffline, animated = true)
        showSpotModeAnimation(isOffline)
    }


    override fun onDestroy() {
        super.onDestroy()
        SpotModeManager.removeListener(spotModeListener)
        firestoreListener?.remove()
    }
    private lateinit var cvSearchSuggestions: CardView
    private lateinit var etDashboardSearch: EditText
    private lateinit var ivClearSearch: ImageView
    private lateinit var ivSearchIcon: ImageView

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dashboard)

        val bottomNav = findViewById<View>(R.id.bottomNavCard)
        val spotAi = findViewById<View>(R.id.cvSpotAi)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime())
            val isImeVisible = insets.isVisible(WindowInsetsCompat.Type.ime()) || imeInsets.bottom > 0

            // Keep bottom nav bar and Spot AI below / hidden under keyboard when active
            if (isImeVisible) {
                bottomNav?.visibility = View.GONE
                spotAi?.visibility = View.GONE
            } else {
                bottomNav?.visibility = View.VISIBLE
                spotAi?.visibility = View.VISIBLE
            }

            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        initKnownPlaces()
        setupRecyclerViews()
        setupSearchBar()
        setupClickListeners()
        NavigationUtils.setupBottomNavigation(this, findViewById(R.id.main))

        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.echo.yatra.database.DestinationRepository.ensurePrepopulated(applicationContext, force = true)
            try {
                val db = com.echo.yatra.database.DestinationDatabase.getInstance(applicationContext)
                val allRoomDestinations = db.destinationDao().allDestinations
                if (allRoomDestinations.isNotEmpty()) {
                    val models = allRoomDestinations.map { entity ->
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
                            isPinned = false,
                            latitude = entity.latitude,
                            longitude = entity.longitude
                        )
                    }
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        val existingIds = allKnownPlaces.map { it.id.lowercase() }.toSet()
                        val toAdd = models.filter { it.id.lowercase() !in existingIds }
                        allKnownPlaces.addAll(toAdd)

                        // Immediately populate dashboard widgets from Room if travelList is empty
                        if (travelList.isEmpty()) {
                            travelList.addAll(models.take(5))
                            eventList.addAll(models.drop(5).take(5))
                            rvTravel.adapter?.notifyDataSetChanged()
                            rvEvents.adapter?.notifyDataSetChanged()
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("dashboard", "Error syncing Room destinations to allKnownPlaces", e)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        findViewById<SpotAiOrbView>(R.id.cvSpotAi)?.let { orb ->
            orb.setOfflineMode(SpotModeManager.isOfflineMode(this), animated = false)
        }
        PinnedLocationManager.loadPinnedFromFirestore(this) {
            rvTravel.adapter?.notifyDataSetChanged()
            rvEvents.adapter?.notifyDataSetChanged()
        }
    }

    private fun initKnownPlaces() {
        allKnownPlaces.clear()
        // Curated local destination database fallback
        allKnownPlaces.addAll(
            listOf(
                TravelModel(R.drawable.place1, "Ooty", "Tamil Nadu, India", "⭐ 4.9", "Rs. 15,000", "ooty"),
                TravelModel(R.drawable.place4, "Goa", "Panaji & Beaches, India", "⭐ 4.8", "Rs. 15,000", "goa"),
                TravelModel(R.drawable.place2, "Tamilnadu", "Ooty & Madurai, India", "⭐ 4.9", "Rs. 16,000", "tamilnadu"),
                TravelModel(R.drawable.place3, "Kerala", "Munnar & Alleppey, India", "⭐ 4.9", "Rs. 22,000", "kerala"),
                TravelModel(R.drawable.place1, "Ladakh", "Pangong & Leh, India", "⭐ 5.0", "Rs. 35,000", "ladakh"),
                TravelModel(R.drawable.place4, "Himachal Pradesh", "Manali & Shimla, India", "⭐ 4.8", "Rs. 20,000", "himachal_pradesh"),
                TravelModel(R.drawable.place2, "Rajasthan", "Jaipur & Udaipur, India", "⭐ 4.9", "Rs. 24,000", "rajasthan"),
                TravelModel(R.drawable.place1, "Coorg", "Karnataka, India", "⭐ 4.8", "Rs. 14,000", "coorg"),
                TravelModel(R.drawable.place3, "Hampi", "Karnataka, India", "⭐ 4.7", "Rs. 12,000", "hampi"),
                TravelModel(R.drawable.place2, "Madurai", "Tamil Nadu, India", "⭐ 4.6", "Rs. 10,000", "madurai")
            )
        )
    }

    private fun setupRecyclerViews() {
        rvTravel = findViewById(R.id.rvTravel)
        rvEvents = findViewById(R.id.rvEvents)

        travelList = ArrayList()
        eventList = ArrayList()

        val onTravelClick: (TravelModel) -> Unit = { travel ->
            openDestinationDetails(travel)
        }

        rvTravel.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        rvTravel.adapter = TravelAdapter(travelList, onTravelClick)

        rvEvents.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        rvEvents.adapter = TravelAdapter(eventList, onTravelClick)

        fetchPlacesFromFirestore()
        startDestinationLiveUpdates()
        registerDeviceSilently()
    }

    private fun fetchPlacesFromFirestore() {
        val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
        db.collection("places").get()
            .addOnSuccessListener { result ->
                travelList.clear()
                eventList.clear()
                
                val firestorePlaces = mutableListOf<TravelModel>()
                for (document in result) {
                    try {
                        val name = document.getString("name") ?: document.get("name")?.toString() ?: "Unknown"
                        val state = document.getString("state") ?: ""
                        val country = document.getString("country") ?: ""
                        val rawLoc = document.get("location")
                        val locStr = when (rawLoc) {
                            is String -> rawLoc
                            is Map<*, *> -> "${rawLoc["state"] ?: ""}, ${rawLoc["country"] ?: ""}".trim(',', ' ')
                            else -> ""
                        }
                        val locationStr = locStr.ifBlank { if (state.isNotEmpty() && country.isNotEmpty()) "$state, $country" else state.ifEmpty { country } }.ifBlank { "India" }
                        
                        val images = document.get("images") as? List<*>
                        val coverImage = document.getString("coverImage")
                        val heroImage = document.getString("heroImage")
                        val singleImage = document.getString("image")
                        val imageUrl = coverImage ?: heroImage ?: singleImage ?: (images?.firstOrNull() as? String) ?: ""
                        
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
                        
                        firestorePlaces.add(TravelModel(imageUrl, name, locationStr, ratingStr, budgetStr, document.id))
                    } catch (e: Exception) {
                        android.util.Log.e("dashboard", "Error parsing Firestore place ${document.id}", e)
                    }
                }
                
                lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    val dbRoom = com.echo.yatra.database.DestinationDatabase.getInstance(applicationContext)
                    val dao = dbRoom.destinationDao()

                    val enriched = if (firestorePlaces.isNotEmpty()) {
                        firestorePlaces.map { model ->
                            val localEntity = dao.getDestinationByIdIgnoreCase(model.id)
                                ?: dao.getDestinationByName(model.place)
                                ?: dao.searchSingleDestination(model.place)

                            val hero: Any = if (localEntity != null && localEntity.heroImage.isNotBlank()) {
                                localEntity.heroImage
                            } else if (localEntity != null && localEntity.coverImage.isNotBlank()) {
                                localEntity.coverImage
                            } else if (model.image.toString().isNotBlank() && model.image != R.drawable.placeholder) {
                                model.image
                            } else {
                                R.drawable.placeholder
                            }

                            model.copy(image = hero)
                        }
                    } else {
                        allKnownPlaces
                    }

                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        travelList.clear()
                        eventList.clear()

                        val existingIds = enriched.map { it.id.lowercase() }.toSet()
                        val remainingLocals = allKnownPlaces.filter { it.id.lowercase() !in existingIds }
                        allKnownPlaces.clear()
                        allKnownPlaces.addAll(enriched)
                        allKnownPlaces.addAll(remainingLocals)

                        travelList.addAll(enriched.take(5))
                        eventList.addAll(enriched.drop(5).take(5))

                        rvTravel.adapter?.notifyDataSetChanged()
                        rvEvents.adapter?.notifyDataSetChanged()
                    }
                }
            }
            .addOnFailureListener {
                travelList.addAll(allKnownPlaces.take(5))
                eventList.addAll(allKnownPlaces.drop(5).take(5))
                rvTravel.adapter?.notifyDataSetChanged()
                rvEvents.adapter?.notifyDataSetChanged()
            }
    }

    private fun setupSearchBar() {
        etDashboardSearch = findViewById(R.id.etDashboardSearch)
        ivClearSearch = findViewById(R.id.ivClearSearch)
        ivSearchIcon = findViewById(R.id.ivSearchIcon)
        cvSearchSuggestions = findViewById(R.id.cvSearchSuggestions)
        val rvSearchSuggestions = findViewById<RecyclerView>(R.id.rvSearchSuggestions)

        searchSuggestionAdapter = SearchSuggestionAdapter(emptyList()) { suggestion ->
            cvSearchSuggestions.visibility = View.GONE
            etDashboardSearch.clearFocus()
            hideKeyboard()

            when (suggestion.type) {
                SuggestionType.DATABASE -> {
                    suggestion.travelModel?.let { openDestinationDetails(it) }
                }
                SuggestionType.SPOT_AI -> {
                    openSpotChatWithLocation(suggestion.title)
                }
            }
        }

        rvSearchSuggestions.layoutManager = LinearLayoutManager(this)
        rvSearchSuggestions.adapter = searchSuggestionAdapter

        // Clear icon click
        ivClearSearch.setOnClickListener {
            etDashboardSearch.text.clear()
            cvSearchSuggestions.visibility = View.GONE
            ivClearSearch.visibility = View.GONE
        }

        // Live text change listener for auto-suggest
        etDashboardSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s?.toString()?.trim() ?: ""
                if (query.isEmpty()) {
                    ivClearSearch.visibility = View.GONE
                    cvSearchSuggestions.visibility = View.GONE
                    searchSuggestionAdapter.updateData(emptyList())
                } else {
                    ivClearSearch.visibility = View.VISIBLE
                    filterAndShowSuggestions(query)
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        // Execute smart search on keyboard action or search icon tap
        val executeSearchAction: () -> Unit = {
            val query = etDashboardSearch.text.toString().trim()
            if (query.isNotEmpty()) {
                cvSearchSuggestions.visibility = View.GONE
                etDashboardSearch.clearFocus()
                hideKeyboard()

                // Check if query is in Firestore or local database
                val exactMatch = allKnownPlaces.find { it.place.equals(query, ignoreCase = true) }
                val partialMatch = allKnownPlaces.find {
                    it.place.contains(query, ignoreCase = true) || it.location.contains(query, ignoreCase = true)
                }
                val matched = exactMatch ?: partialMatch

                if (matched != null) {
                    // Redirect to Destination Details
                    openDestinationDetails(matched)
                } else {
                    // Not in database -> Redirect to SPOT Chat with this location
                    openSpotChatWithLocation(query)
                }
            }
        }

        ivSearchIcon.setOnClickListener {
            executeSearchAction()
        }

        etDashboardSearch.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                findViewById<View>(R.id.bottomNavCard)?.visibility = View.GONE
                findViewById<View>(R.id.cvSpotAi)?.visibility = View.GONE
            }
        }

        etDashboardSearch.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            ) {
                executeSearchAction()
                true
            } else {
                false
            }
        }
    }

    private fun filterAndShowSuggestions(query: String) {
        val matches = allKnownPlaces.filter {
            it.place.contains(query, ignoreCase = true) || it.location.contains(query, ignoreCase = true)
        }

        val suggestions = mutableListOf<SearchSuggestion>()
        for (place in matches.take(4)) {
            suggestions.add(
                SearchSuggestion(
                    title = place.place,
                    subtitle = place.location,
                    type = SuggestionType.DATABASE,
                    travelModel = place
                )
            )
        }

        // Always provide the SPOT AI option for smart discovery
        suggestions.add(
            SearchSuggestion(
                title = query,
                subtitle = if (matches.isEmpty()) "Not in database • Tap to explore with SPOT AI" else "Ask SPOT AI for trip planning & insights",
                type = SuggestionType.SPOT_AI
            )
        )

        searchSuggestionAdapter.updateData(suggestions)
        cvSearchSuggestions.visibility = View.VISIBLE
    }

    private fun openDestinationDetails(travel: TravelModel) {
        val intent = Intent(this, DestinationDetailsActivity::class.java)
        intent.putExtra("DESTINATION_ID", travel.id.ifEmpty { travel.place.lowercase().replace(" ", "_") })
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
        startActivity(intent)
    }

    private fun openSpotChatWithLocation(query: String) {
        val intent = Intent(this, Spot_chat::class.java)
        intent.putExtra("DESTINATION_NAME", query)
        intent.putExtra("INITIAL_PROMPT", "Tell me about visiting $query. What are the best places to visit, hotels, local food, and travel tips?")
        startActivity(intent)
    }

    private fun hideKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
        currentFocus?.let {
            imm?.hideSoftInputFromWindow(it.windowToken, 0)
        }
        findViewById<View>(R.id.bottomNavCard)?.visibility = View.VISIBLE
        findViewById<View>(R.id.cvSpotAi)?.visibility = View.VISIBLE
    }

    private fun setupClickListeners() {
        // Dismiss suggestions if user touches outside
        findViewById<View>(R.id.main).setOnClickListener {
            if (::cvSearchSuggestions.isInitialized && cvSearchSuggestions.visibility == View.VISIBLE) {
                cvSearchSuggestions.visibility = View.GONE
                etDashboardSearch.clearFocus()
                hideKeyboard()
            }
        }
        // Language Switcher Dialog
        findViewById<ImageView>(R.id.ivLanguage).setOnClickListener {
            showLanguageSelectionDialog()
        }

        // Dark / Light Mode Toggle
        findViewById<ImageView>(R.id.ivThemeToggle).setOnClickListener {
            toggleThemeMode()
        }

        // Profile Button Dialog (Username, Gmail ID, Logout)
        findViewById<ImageView>(R.id.ivProfile).setOnClickListener {
            showUserProfileDialog()
        }

        // Settings Dialog (Model, Spot AI version, About)
        findViewById<ImageView>(R.id.ivSettings).setOnClickListener {
            showAppSettingsDialog()
        }

        // Spot AI Orb with 3-second hold switch and charge-up animation
        val cvSpotAi = findViewById<SpotAiOrbView>(R.id.cvSpotAi)
        SpotModeManager.addListener(spotModeListener)
        cvSpotAi.setOfflineMode(SpotModeManager.isOfflineMode(this), animated = false)

        var holdStartTime = 0L
        var isSwitched = false
        var holdAnimator: ValueAnimator? = null

        cvSpotAi.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    holdStartTime = System.currentTimeMillis()
                    isSwitched = false

                    holdAnimator?.cancel()
                    holdAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                        duration = 3000
                        addUpdateListener { animator ->
                            val progress = animator.animatedValue as Float
                            cvSpotAi.setHoldProgress(progress)
                            cvSpotAi.scaleX = 1.0f + progress * 0.12f
                            cvSpotAi.scaleY = 1.0f + progress * 0.12f

                            if (progress >= 1.0f && !isSwitched) {
                                isSwitched = true

                                // Haptic feedback pulse
                                try {
                                    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager
                                        vibratorManager?.defaultVibrator
                                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        @Suppress("DEPRECATION")
                                        getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                                    } else {
                                        null
                                    }
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        vibrator?.vibrate(VibrationEffect.createOneShot(100, VibrationEffect.DEFAULT_AMPLITUDE))
                                    }
                                } catch (e: Exception) {
                                    e.printStackTrace()
                                }

                                // Toggle mode between Online (Green) and Offline (Blue)
                                val toggleResult = SpotModeManager.toggleManualModeWithResult(this@dashboard)
                                val newOffline = toggleResult.isOffline
                                cvSpotAi.setHoldProgress(0f)
                                cvSpotAi.triggerSwitchBurst(toOffline = newOffline)

                                if (toggleResult.couldNotSwitchOnlineDueToNoInternet) {
                                    showSpotModeAnimation(isOffline = true, warningMessage = "Spot Offline (No Internet)")
                                } else {
                                    showSpotModeAnimation(newOffline)
                                }
                            }
                        }
                        start()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    holdAnimator?.cancel()
                    cvSpotAi.setHoldProgress(0f)
                    cvSpotAi.animate().scaleX(1.0f).scaleY(1.0f).setDuration(200).start()

                    val duration = System.currentTimeMillis() - holdStartTime
                    if (!isSwitched && duration < 600) {
                        // Quick tap: Open SPOT Chat
                        startActivity(Intent(this, Spot_chat::class.java))
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    holdAnimator?.cancel()
                    cvSpotAi.setHoldProgress(0f)
                    cvSpotAi.animate().scaleX(1.0f).scaleY(1.0f).setDuration(200).start()
                    true
                }
                else -> false
            }
        }

        // Category Listeners
        // 1. History -> Opens Firestore travel_history
        findViewById<android.widget.LinearLayout>(R.id.catHistory).setOnClickListener {
            startActivity(Intent(this, HistoryActivity::class.java))
        }

        // 2. Explore -> Destination List
        findViewById<android.widget.LinearLayout>(R.id.catExplore).setOnClickListener {
            startActivity(Intent(this, DestinationListActivity::class.java))
        }

        // 3. Journal -> Local Room DB Journal List
        findViewById<android.widget.LinearLayout>(R.id.catJournal).setOnClickListener {
            startActivity(Intent(this, com.echo.yatra.journal.JournalListActivity::class.java))
        }

        // 4. Budget -> Local Room DB Budget List
        findViewById<android.widget.LinearLayout>(R.id.catBudget).setOnClickListener {
            startActivity(Intent(this, com.echo.yatra.budget.BudgetListActivity::class.java))
        }

        // 5. Gallery -> Local Trip Album Storage
        findViewById<android.widget.LinearLayout>(R.id.catGallery).setOnClickListener {
            startActivity(Intent(this, GalleryActivity::class.java))
        }

        // View More Listeners
        findViewById<android.widget.TextView>(R.id.tvViewMorePopular).setOnClickListener {
            startActivity(Intent(this, DestinationListActivity::class.java))
        }

        findViewById<android.widget.TextView>(R.id.tvViewMoreEvents).setOnClickListener {
            val intent = Intent(this, DestinationListActivity::class.java)
            intent.putExtra("TYPE", "EVENTS")
            startActivity(intent)
        }
    }

    @SuppressLint("InflateParams")
    private fun showUserProfileDialog() {
        val user = FirebaseAuth.getInstance().currentUser

        // Inflate custom layout
        val view = layoutInflater.inflate(R.layout.dialog_user_profile, null)

        val tvAvatarInitial = view.findViewById<android.widget.TextView>(R.id.tvAvatarInitial)
        val etUsername      = view.findViewById<android.widget.EditText>(R.id.etUsername)
        val tvEmail         = view.findViewById<android.widget.TextView>(R.id.tvEmail)
        val btnSave         = view.findViewById<android.widget.Button>(R.id.btnSaveProfile)
        val btnLogout       = view.findViewById<android.widget.Button>(R.id.btnLogout)

        // Populate fields
        val currentName  = user?.displayName?.takeIf { it.isNotBlank() }
            ?: user?.email?.substringBefore("@")?.replaceFirstChar { it.uppercase() }
            ?: "Traveler"
        val email = user?.email ?: "guest@yatra.app"

        etUsername.setText(currentName)
        tvEmail.text = email
        tvAvatarInitial.text = currentName.firstOrNull()?.uppercaseChar()?.toString() ?: "?"

        // Live update of avatar initial while typing
        etUsername.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {
                tvAvatarInitial.text = s?.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        // Build dialog
        val dialog = android.app.Dialog(this)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        dialog.setContentView(view)
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout(
                (resources.displayMetrics.widthPixels * 0.88).toInt(),
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            )
            // Rounded corners via window background
            val roundedBg = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 24f * resources.displayMetrics.density
                setColor(android.graphics.Color.TRANSPARENT)
            }
            setBackgroundDrawable(roundedBg)
        }
        // Clip the view itself to rounded corners
        view.clipToOutline = true
        view.outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
        view.background = androidx.core.content.ContextCompat.getDrawable(
            this, R.drawable.bg_rounded_profile_dialog
        )

        // ── Save ──────────────────────────────────────────────────────────────
        btnSave.setOnClickListener {
            val newName = etUsername.text.toString().trim()
            if (newName.isEmpty()) {
                etUsername.error = "Name cannot be empty"
                return@setOnClickListener
            }
            btnSave.isEnabled = false
            btnSave.text = "Saving…"

            val profileUpdates = com.google.firebase.auth.UserProfileChangeRequest.Builder()
                .setDisplayName(newName)
                .build()

            user?.updateProfile(profileUpdates)
                ?.addOnSuccessListener {
                    btnSave.isEnabled = true
                    btnSave.text = "Saved ✓"
                    Toast.makeText(this, "Profile updated!", Toast.LENGTH_SHORT).show()
                    // Re-enable after short delay
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        btnSave.text = "Save Changes"
                    }, 1500)
                }
                ?.addOnFailureListener { e ->
                    btnSave.isEnabled = true
                    btnSave.text = "Save Changes"
                    Toast.makeText(this, "Update failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                }
                ?: run {
                    btnSave.isEnabled = true
                    btnSave.text = "Save Changes"
                    Toast.makeText(this, "Not logged in", Toast.LENGTH_SHORT).show()
                }
        }

        // ── Logout ────────────────────────────────────────────────────────────
        btnLogout.setOnClickListener {
            dialog.dismiss()
            FirebaseAuth.getInstance().signOut()
            Toast.makeText(this, "Logged out", Toast.LENGTH_SHORT).show()
            val intent = Intent(this, Login::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
        }

        dialog.show()
    }

    private fun showAppSettingsDialog() {
        val options = arrayOf(
            "Change Language",
            "Change Theme",
            "Check for Updates",
            "Send Feedback",
            "About Yatra"
        )

        AlertDialog.Builder(this)
            .setTitle("Settings")
            .setItems(options) { dialog, which ->
                when (which) {
                    0 -> showLanguageSelectionDialog()
                    1 -> showThemeSelectionDialog()
                    2 -> checkForAppUpdates()
                    3 -> showFeedbackDialog()
                    4 -> showAboutYatraDialog()
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showAboutYatraDialog() {
        val pInfo = try {
            packageManager.getPackageInfo(packageName, 0)
        } catch (e: Exception) {
            null
        }
        val liveVersionName = pInfo?.versionName ?: BuildConfig.VERSION_NAME
        val liveVersionCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            pInfo?.longVersionCode ?: BuildConfig.VERSION_CODE.toLong()
        } else {
            @Suppress("DEPRECATION")
            pInfo?.versionCode?.toLong() ?: BuildConfig.VERSION_CODE.toLong()
        }

        val dialogView = layoutInflater.inflate(R.layout.dialog_about_yatra, null)
        dialogView.findViewById<TextView>(R.id.tvAboutAppName).text = "Yatra $liveVersionName"
        dialogView.findViewById<TextView>(R.id.tvAboutStudioName).text = "Echo Studio"
        dialogView.findViewById<TextView>(R.id.tvAboutVersionCode).text = liveVersionCode.toString()
        dialogView.findViewById<TextView>(R.id.tvAboutRegion).text = "India & Global Locations"
        dialogView.findViewById<TextView>(R.id.tvAboutDevelopers).text = "Abhiram, Sushanth, Vaishak, Harshith"
        dialogView.findViewById<TextView>(R.id.tvAboutStudioRow).text = "Echo Studio"

        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        dialogView.findViewById<Button>(R.id.btnAboutClose).setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun showRoomDbSyncDialog() {
        val sp = getSharedPreferences("yatra_room_sync", Context.MODE_PRIVATE)
        val savedHost = sp.getString("admin_server_host", "192.168.1.40:8000") ?: "192.168.1.40:8000"

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padH = (20 * resources.displayMetrics.density).toInt()
            val padV = (14 * resources.displayMetrics.density).toInt()
            setPadding(padH, padV, padH, (4 * resources.displayMetrics.density).toInt())
        }

        val tvInfo = TextView(this).apply {
            text = "Sync your local Room Database directly with the Admin Web Portal to load all newly added destinations, hero images, and changes without needing to rebuild or re-run the app!"
            textSize = 13f
            setTextColor(Color.parseColor("#444444"))
            setPadding(0, 0, 0, (12 * resources.displayMetrics.density).toInt())
        }
        container.addView(tvInfo)

        val tvHostLabel = TextView(this).apply {
            text = "Admin Server Host (IP:Port or URL):"
            textSize = 12f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#111827"))
            setPadding(0, 0, 0, (6 * resources.displayMetrics.density).toInt())
        }
        container.addView(tvHostLabel)

        val etHost = EditText(this).apply {
            setText(savedHost)
            hint = "e.g. 192.168.1.40:8000 or localhost:8000"
            textSize = 14f
            setSingleLine(true)
            setTextColor(Color.parseColor("#111827"))
            setBackgroundResource(android.R.drawable.editbox_background_normal)
            val p = (10 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
        }
        container.addView(etHost)

        val tvTip = TextView(this).apply {
            text = "💡 Connected via USB/ADB or Wi-Fi. If the server is offline, it will automatically fall back to local Room preloads."
            textSize = 11f
            setTextColor(Color.parseColor("#10B981"))
            setPadding(0, (8 * resources.displayMetrics.density).toInt(), 0, 0)
        }
        container.addView(tvTip)

        val dialog = AlertDialog.Builder(this)
            .setTitle("🔄 Refresh Room Database")
            .setView(container)
            .setPositiveButton("Sync Now", null)
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            val syncBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            syncBtn.setOnClickListener {
                val inputHost = etHost.text.toString().trim()
                if (inputHost.isNotEmpty()) {
                    sp.edit().putString("admin_server_host", inputHost).apply()
                }

                syncBtn.isEnabled = false
                etHost.isEnabled = false
                tvInfo.text = "⏳ Contacting Admin Server and updating Room Database... Please wait."
                tvInfo.setTextColor(Color.parseColor("#3B6BB8"))

                lifecycleScope.launch(Dispatchers.IO) {
                    val result = com.echo.yatra.database.DestinationRepository.syncWithAdminServer(applicationContext, inputHost)

                    // Reload Room destinations
                    val db = com.echo.yatra.database.DestinationDatabase.getInstance(applicationContext)
                    val allDestinations = db.destinationDao().allDestinations
                    val freshModels = allDestinations.map { entity ->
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
                            longitude = entity.longitude
                        )
                    }

                    withContext(Dispatchers.Main) {
                        if (dialog.isShowing) dialog.dismiss()

                        if (result.success) {
                            allKnownPlaces.clear()
                            allKnownPlaces.addAll(freshModels)

                            travelList.clear()
                            eventList.clear()
                            travelList.addAll(freshModels.take(5))
                            eventList.addAll(freshModels.drop(5).take(5))

                            rvTravel.adapter?.notifyDataSetChanged()
                            rvEvents.adapter?.notifyDataSetChanged()

                            AlertDialog.Builder(this@dashboard)
                                .setTitle("✓ Room Database Synced!")
                                .setMessage("Successfully refreshed ${result.count} destinations in Room DB from ${result.source}.\n\nYour dashboard widgets, hero images, and explore cards are now refreshed!")
                                .setPositiveButton("Awesome", null)
                                .show()
                        } else {
                            AlertDialog.Builder(this@dashboard)
                                .setTitle("✕ Sync Failed")
                                .setMessage(result.message)
                                .setPositiveButton("OK", null)
                                .show()
                        }
                    }
                }
            }
        }

        dialog.show()
    }

    private fun showLanguageSelectionDialog() {
        val languages = LocaleHelper.SUPPORTED_LANGUAGES
        val currentLang = LocaleHelper.getLanguage(this)

        val items = languages.map { "${it.nativeName} (${it.englishName})" }.toTypedArray()
        val checkedIndex = languages.indexOfFirst { it.code == currentLang }.coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.choose_language_title))
            .setSingleChoiceItems(items, checkedIndex) { dialog, which ->
                val selected = languages[which]
                if (selected.code != currentLang) {
                    LocaleHelper.setLocale(this, selected.code)
                    dialog.dismiss()
                    recreate()
                } else {
                    dialog.dismiss()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun toggleThemeMode() {
        val isDark = ThemeHelper.isDarkMode(this)
        val newMode = if (isDark) ThemeHelper.MODE_LIGHT else ThemeHelper.MODE_DARK
        ThemeHelper.setTheme(this, newMode)
        val modeName = if (isDark) getString(R.string.light_mode) else getString(R.string.dark_mode)
        Toast.makeText(this, modeName, Toast.LENGTH_SHORT).show()
    }

    private fun showThemeSelectionDialog() {
        val options = arrayOf(
            getString(R.string.light_mode),
            getString(R.string.dark_mode),
            getString(R.string.system_default)
        )
        val currentMode = ThemeHelper.getPersistedTheme(this)
        val checkedItem = when (currentMode) {
            ThemeHelper.MODE_LIGHT -> 0
            ThemeHelper.MODE_DARK -> 1
            else -> 2
        }

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.theme))
            .setSingleChoiceItems(options, checkedItem) { dialog, which ->
                val selectedMode = when (which) {
                    0 -> ThemeHelper.MODE_LIGHT
                    1 -> ThemeHelper.MODE_DARK
                    else -> ThemeHelper.MODE_SYSTEM
                }
                ThemeHelper.setTheme(this, selectedMode)
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showSpotModeAnimation(isOffline: Boolean, warningMessage: String? = null) {
        val pill = findViewById<LinearLayout>(R.id.llSpotModePill) ?: return
        val dot = findViewById<View>(R.id.viewSpotStatusDot)
        val tv = findViewById<TextView>(R.id.tvSpotStatusText)

        pillDismissHandler?.removeCallbacksAndMessages(null)

        if (warningMessage != null) {
            tv?.text = warningMessage
            dot?.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#F59E0B"))
            pill.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#3D2905"))
        } else if (isOffline) {
            tv?.text = "Spot Offline"
            dot?.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#00E5FF"))
            pill.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#0A1E38"))
        } else {
            tv?.text = "Spot Online"
            dot?.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#10B981"))
            pill.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#0F2F24"))
        }

        pill.visibility = View.VISIBLE
        pill.alpha = 0f
        pill.translationY = 20f
        pill.scaleX = 0.85f
        pill.scaleY = 0.85f

        pill.animate()
            .alpha(1f)
            .translationY(0f)
            .scaleX(1.05f)
            .scaleY(1.05f)
            .setDuration(280)
            .setInterpolator(android.view.animation.OvershootInterpolator())
            .withEndAction {
                pill.animate().scaleX(1.0f).scaleY(1.0f).setDuration(120).start()
            }
            .start()

        if (pillDismissHandler == null) {
            pillDismissHandler = android.os.Handler(android.os.Looper.getMainLooper())
        }
        pillDismissRunnable = Runnable {
            pill.animate()
                .alpha(0f)
                .translationY(-12f)
                .setDuration(350)
                .withEndAction { pill.visibility = View.GONE }
                .start()
        }
        pillDismissHandler?.postDelayed(pillDismissRunnable!!, 2400)
    }

    private fun checkForAppUpdates() {
        Toast.makeText(this, "Checking for updates...", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val response = RetrofitClient.api.getAppVersion()
                withContext(Dispatchers.Main) {
                    if (response.isSuccessful) {
                        val ver = response.body()
                        if (ver != null && (ver.latest_version_code > BuildConfig.VERSION_CODE || ver.force_update)) {
                            AlertDialog.Builder(this@dashboard)
                                .setTitle("Update Available! 🎉")
                                .setMessage("Version ${ver.latest_version_name} is available.\n\nWhat's new:\n${ver.changelog}")
                                .setPositiveButton("Download Update") { _, _ ->
                                    try {
                                        startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(ver.download_url)))
                                    } catch (e: Exception) {
                                        Toast.makeText(this@dashboard, "Could not open download link.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .setNegativeButton("Later", null)
                                .show()
                        } else if (ver != null) {
                            Toast.makeText(this@dashboard, "✓ You're on the latest version! (v${ver.latest_version_name})", Toast.LENGTH_LONG).show()
                        }
                    } else {
                        Toast.makeText(this@dashboard, "Could not check for updates. Please try again.", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@dashboard, "Could not check for updates. Please try again.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // ─────────────────────────────────────────────────────────────
    // Feedback Dialog — allows users to send text + star rating
    // ─────────────────────────────────────────────────────────────
    private fun showFeedbackDialog() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (20 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, (8 * resources.displayMetrics.density).toInt())
        }

        val tvRatingLabel = TextView(this).apply {
            text = "Your Rating"
            textSize = 12f
            setTextColor(Color.parseColor("#9CA3AF"))
            setPadding(0, 0, 0, (6 * resources.displayMetrics.density).toInt())
        }
        container.addView(tvRatingLabel)

        // Star rating row
        var selectedRating = 0
        val starRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val stars = ArrayList<TextView>()
        for (i in 0..4) {
            val starTv = TextView(this).apply {
                text = "☆"
                textSize = 28f
                setTextColor(Color.parseColor("#FF9F1C"))
                setPadding((4 * resources.displayMetrics.density).toInt(), 0, (4 * resources.displayMetrics.density).toInt(), 0)
                setOnClickListener {
                    selectedRating = i + 1
                    for (j in 0..4) {
                        stars[j].text = if (j < selectedRating) "★" else "☆"
                    }
                }
            }
            stars.add(starTv)
            starRow.addView(starTv)
        }
        container.addView(starRow)

        val etFeedback = EditText(this).apply {
            hint = "Tell us what you think about Yatra..."
            minLines = 3
            maxLines = 6
            textSize = 14f
            setTextColor(Color.parseColor("#F3F4F6"))
            setHintTextColor(Color.parseColor("#6B7280"))
            val pad = (12 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
            val mt = (12 * resources.displayMetrics.density).toInt()
            (layoutParams ?: LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )).also { lp ->
                (lp as LinearLayout.LayoutParams).topMargin = mt
                layoutParams = lp
            }
        }
        container.addView(etFeedback)

        val dialog = AlertDialog.Builder(this)
            .setTitle("💬 Send Feedback")
            .setView(container)
            .setPositiveButton("Submit", null)
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val message = etFeedback.text.toString().trim()
                if (message.isEmpty()) {
                    etFeedback.error = "Please enter your feedback"
                    return@setOnClickListener
                }
                if (selectedRating == 0) {
                    Toast.makeText(this, "Please select a star rating", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                dialog.dismiss()
                submitFeedback(message, selectedRating)
            }
        }
        dialog.show()
    }

    private fun submitFeedback(message: String, rating: Int) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                val uid = user?.uid ?: "anonymous"
                val url = java.net.URL("https://spot-ai-fzt9.onrender.com/api/user/feedback")
                val conn = url.openConnection() as java.net.HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.doOutput = true
                conn.connectTimeout = 8000
                val body = """{"uid":"$uid","message":${com.google.gson.JsonPrimitive(message)},"rating":$rating,"app_version":"${BuildConfig.VERSION_NAME}"}"""
                conn.outputStream.write(body.toByteArray())
                val code = conn.responseCode
                withContext(Dispatchers.Main) {
                    if (code == 200) {
                        Toast.makeText(this@dashboard, "✓ Thank you for your feedback!", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(this@dashboard, "Could not submit feedback. Try again.", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@dashboard, "Could not submit feedback. Try again.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // ─────────────────────────────────────────────────────────────
    // Device Registration — silently records user in backend on login
    // ─────────────────────────────────────────────────────────────
    private fun registerDeviceSilently() {
        val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser ?: return
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val url = java.net.URL("https://spot-ai-fzt9.onrender.com/api/user/register-device")
                val conn = url.openConnection() as java.net.HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.doOutput = true
                conn.connectTimeout = 6000
                val email = com.google.gson.JsonPrimitive(user.email ?: "")
                val name = com.google.gson.JsonPrimitive(user.displayName ?: "")
                val body = """{"uid":"${user.uid}","email":$email,"display_name":$name,"app_version":"${BuildConfig.VERSION_NAME}","device_model":"${android.os.Build.MODEL}","os_version":"${android.os.Build.VERSION.RELEASE}"}"""
                conn.outputStream.write(body.toByteArray())
                conn.responseCode // consume response
            } catch (e: Exception) {
                // Silent — don't bother user with registration errors
            }
        }
    }

    // ─────────────────────────────────────────────────────────────
    // Firestore real-time listener — auto-refresh dashboard when
    // admin adds / removes / updates destinations in Firestore
    // ─────────────────────────────────────────────────────────────
    private var firestoreListener: com.google.firebase.firestore.ListenerRegistration? = null

    private fun startDestinationLiveUpdates() {
        val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
        firestoreListener = db.collection("destinations")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val updatedModels = mutableListOf<TravelModel>()
                for (doc in snapshot.documents) {
                    try {
                        val name = doc.getString("name") ?: continue
                        val location = doc.getString("location") ?: ""
                        val coverImage = doc.getString("coverImage") ?: doc.getString("heroImage") ?: ""
                        val ratingRaw = doc.get("rating")
                        val ratingStr = when (ratingRaw) {
                            is Number -> "★ $ratingRaw"
                            is String -> if (ratingRaw.startsWith("★") || ratingRaw.startsWith("⭐")) ratingRaw else "★ $ratingRaw"
                            else -> "★ 4.5"
                        }
                        val budgetRaw = doc.get("budget")
                        val budgetStr = when (budgetRaw) {
                            is Number -> "Rs. $budgetRaw"
                            is String -> budgetRaw
                            else -> "Rs. 15,000"
                        }
                        val lat = (doc.get("latitude") as? Number)?.toDouble() ?: 0.0
                        val lng = (doc.get("longitude") as? Number)?.toDouble() ?: 0.0
                        updatedModels.add(
                            TravelModel(
                                image = coverImage.ifBlank { R.drawable.placeholder },
                                place = name,
                                location = location,
                                rating = ratingStr,
                                price = budgetStr,
                                id = doc.id,
                                isPinned = false,
                                latitude = lat,
                                longitude = lng
                            )
                        )
                    } catch (e: Exception) {
                        android.util.Log.e("dashboard", "Firestore live update parse error", e)
                    }
                }
                if (updatedModels.isNotEmpty()) {
                    val existingIds = allKnownPlaces.map { it.id.lowercase() }.toSet()
                    val newOnes = updatedModels.filter { it.id.lowercase() !in existingIds }
                    if (newOnes.isNotEmpty()) {
                        allKnownPlaces.addAll(0, newOnes)
                        travelList.clear()
                        eventList.clear()
                        travelList.addAll(allKnownPlaces.take(5))
                        eventList.addAll(allKnownPlaces.drop(5).take(5))
                        rvTravel.adapter?.notifyDataSetChanged()
                        rvEvents.adapter?.notifyDataSetChanged()
                    }
                }
            }
    }
}
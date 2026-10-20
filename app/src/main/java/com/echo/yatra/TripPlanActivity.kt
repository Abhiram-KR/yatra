package com.echo.yatra

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.widget.SwitchCompat
import androidx.cardview.widget.CardView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.echo.yatra.model.SpotChatRequest
import com.echo.yatra.network.RetrofitClient
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.PolygonOptions
import com.google.android.gms.maps.model.CircleOptions
import com.google.android.gms.maps.CameraUpdateFactory
import android.location.Location
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat

class TripPlanActivity : BaseActivity() {

    private lateinit var fragmentContainer: FrameLayout
    private lateinit var tabs: List<TextView>

    private val destination: String by lazy {
        intent.getStringExtra("DESTINATION_NAME")?.takeIf { it.isNotBlank() } ?: "Your Destination"
    }
    private val tripDaysCount: String by lazy {
        intent.getStringExtra("TRIP_DAYS_COUNT") ?: "0"
    }
    private val tripDaysRange: String by lazy {
        intent.getStringExtra("TRIP_DAYS_RANGE") ?: ""
    }

    private var basePerPersonBudget = 15000
    private var travellerCount = 1
    private var currentBudgetValue = 15000
    private var isUpdatingBudgetProgrammatically = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_trip_plan)

        applySystemBarInsets(findViewById(R.id.main))

        fragmentContainer = findViewById(R.id.fragmentContainer)

        // Top-Right Back Button
        findViewById<ImageView>(R.id.ivBack).setOnClickListener {
            finish()
        }

        val tabItinerary = findViewById<TextView>(R.id.tabItinerary)
        val tabBudget = findViewById<TextView>(R.id.tabBudget)
        val tabNote = findViewById<TextView>(R.id.tabNote)

        tabs = listOf(tabItinerary, tabBudget, tabNote)

        tabs.forEachIndexed { index, textView ->
            textView.setOnClickListener {
                updateTabs(index)
                loadTabContent(index)
            }
        }

        updateTabs(0)
        loadTabContent(0)
        setupDoneButton()
        NavigationUtils.setupBottomNavigation(this, findViewById(R.id.main))
    }

    private fun updateTabs(selectedIndex: Int) {
        val yellowColor = androidx.core.content.ContextCompat.getColor(this, R.color.primary_yellow)
        val activeTextColor = androidx.core.content.ContextCompat.getColor(this, R.color.black)
        val inactiveTextColor = androidx.core.content.ContextCompat.getColor(this, R.color.text_secondary)

        tabs.forEachIndexed { index, textView ->
            if (index == selectedIndex) {
                textView.setBackgroundResource(R.drawable.bg_rounded_12)
                textView.backgroundTintList = ColorStateList.valueOf(yellowColor)
                textView.setTextColor(activeTextColor)
            } else {
                textView.setBackgroundResource(R.drawable.bg_rounded_12)
                textView.backgroundTintList = null
                textView.setTextColor(inactiveTextColor)
            }
        }
    }

    private fun loadTabContent(index: Int) {
        fragmentContainer.removeAllViews()

        val layoutRes = when (index) {
            0 -> R.layout.layout_trip_itinerary
            1 -> R.layout.layout_trip_budget
            2 -> R.layout.layout_trip_note
            else -> R.layout.layout_trip_itinerary
        }
        layoutInflater.inflate(layoutRes, fragmentContainer, true)

        val infoCard = findViewById<FrameLayout>(R.id.infoCard)
        infoCard?.removeAllViews()
        val tvHeaderMessage = findViewById<TextView>(R.id.tvHeaderMessage)
        val tvDestinationSubtitle = findViewById<TextView>(R.id.tvDestinationSubtitle)
        tvDestinationSubtitle?.text = destination

        when (index) {
            0 -> { // Itinerary
                val view = layoutInflater.inflate(R.layout.layout_days_info, infoCard, false)
                val daysInt = tripDaysCount.toIntOrNull() ?: 0
                if (daysInt > 0 && tripDaysRange.isNotBlank()) {
                    view.findViewById<TextView>(R.id.tvHeaderDaysCount)?.text = tripDaysCount
                    view.findViewById<TextView>(R.id.tvHeaderDaysRange)?.text = tripDaysRange
                    tvHeaderMessage?.text = getString(R.string.adventure_awaits)
                } else {
                    view.findViewById<TextView>(R.id.tvHeaderDaysCount)?.text = "—"
                    view.findViewById<TextView>(R.id.tvHeaderDaysRange)?.text = "No dates selected"
                    tvHeaderMessage?.text = "Please select dates"
                }
                infoCard?.addView(view)
                setupItineraryTab()
            }
            1 -> { // Budget
                val view = layoutInflater.inflate(R.layout.layout_amount_info, infoCard, false)
                infoCard?.addView(view)
                tvHeaderMessage?.text = getString(R.string.total_estimated_budget)
                setupBudgetTab()
            }
            2 -> { // Notes
                val view = layoutInflater.inflate(R.layout.layout_weather_info, infoCard, false)
                bindWeatherWidget(view, weatherCondition = "partly_cloudy", tempC = 26)
                infoCard?.addView(view)
                tvHeaderMessage?.text = getString(R.string.trip_journal)
                setupNoteTab()
            }
        }
    }

    /** Maps a condition string to a Lottie animation and updates the weather widget card */
    private fun bindWeatherWidget(view: android.view.View, weatherCondition: String, tempC: Int) {
        val (animRes, label) = when (weatherCondition.lowercase()) {
            "sunny", "clear"           -> R.raw.weather_day to "Sunny"
            "partly_cloudy", "cloudy", "overcast", "fog", "foggy", "mist"  -> R.raw.weather_cloud to "Cloudy"
            "rainy", "rain", "heavy_rain", "storm"            -> R.raw.weather_rain to "Rainy"
            "snow", "snowy", "hail"            -> R.raw.weather_snow to "Snowy"
            else                       -> R.raw.weather_day to "Clear"
        }
        val lottie = view.findViewById<com.airbnb.lottie.LottieAnimationView>(R.id.lottieWeatherIcon)
        lottie?.setAnimation(animRes)
        lottie?.playAnimation()
        view.findViewById<TextView>(R.id.tvWeatherTemp)?.text = "${tempC}°C"
        view.findViewById<TextView>(R.id.tvWeatherCondition)?.text = label
    }

    private fun setupItineraryTab() {
        val user = FirebaseAuth.getInstance().currentUser
        val container = fragmentContainer.findViewById<android.widget.LinearLayout>(R.id.llItineraryContainer) ?: return
        val emptyView = fragmentContainer.findViewById<android.widget.LinearLayout>(R.id.llEmptyItinerary)
        container.removeAllViews()

        val days = tripDaysCount.toIntOrNull() ?: 0

        if (days <= 0 || tripDaysRange.isBlank()) {
            emptyView?.visibility = View.VISIBLE
            container.visibility = View.GONE

            fragmentContainer.findViewById<View>(R.id.btnSelectDates)?.setOnClickListener {
                val intent = Intent(this, DateSelectionActivity::class.java)
                intent.putExtra("DESTINATION_NAME", destination)
                startActivity(intent)
                finish()
            }
            return
        }

        emptyView?.visibility = View.GONE
        container.visibility = View.VISIBLE

        val userCategories = intent.getStringArrayListExtra("SELECTED_CATEGORIES") ?: arrayListOf()

        // Populate Category Focus Chips Bar
        val focusBar = fragmentContainer.findViewById<android.widget.LinearLayout>(R.id.llCategoryFocusBar)
        val chipsContainer = fragmentContainer.findViewById<android.widget.LinearLayout>(R.id.llCategoryChipsContainer)

        if (userCategories.isNotEmpty() && focusBar != null && chipsContainer != null) {
            focusBar.visibility = View.VISIBLE
            chipsContainer.removeAllViews()
            userCategories.forEach { cat ->
                val chip = TextView(this).apply {
                    val icon = when (cat.lowercase()) {
                        "adventure" -> "🏔️ "
                        "culture" -> "🏛️ "
                        "food" -> "🍜 "
                        "sightseeing" -> "📸 "
                        "entertainment" -> "🎭 "
                        "relax" -> "🏖️ "
                        "learning" -> "📚 "
                        "family" -> "👨‍👩‍👧 "
                        "events" -> "🎪 "
                        "park" -> "🌲 "
                        else -> "✨ "
                    }
                    text = "$icon$cat"
                    setTextColor(androidx.core.content.ContextCompat.getColor(this@TripPlanActivity, R.color.text_primary))
                    textSize = 12f
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    setBackgroundResource(R.drawable.bg_rounded_16)
                    backgroundTintList = ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(this@TripPlanActivity, R.color.card_surface))
                    setPadding(32, 16, 32, 16)
                    val params = android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        marginEnd = 16
                    }
                    layoutParams = params
                }
                chipsContainer.addView(chip)
            }
        } else {
            focusBar?.visibility = View.GONE
        }

        for (day in 1..days) {
            val itemView = layoutInflater.inflate(R.layout.layout_itinerary_day_item, container, false)
            
            val tvTitle = itemView.findViewById<TextView>(R.id.tvDayTitle)
            val btnSpotAiRec = itemView.findViewById<TextView>(R.id.btnSpotAiRec)
            val tvSpotAiResult = itemView.findViewById<TextView>(R.id.tvSpotAiResult)

            tvTitle.text = "Day $day"

            val categoryPromptSuffix = if (userCategories.isNotEmpty()) {
                " focusing specifically on my selected interests: ${userCategories.joinToString(", ")}. Suggest top attractions, activities, and dining spots that fit these themes."
            } else {
                "."
            }

            btnSpotAiRec.setOnClickListener {
                tvSpotAiResult.visibility = View.VISIBLE
                fetchSpotAiText(
                    user,
                    "Recommend top activities and places to visit on Day $day in $destination$categoryPromptSuffix",
                    tvSpotAiResult,
                    userCategories
                )
            }

            container.addView(itemView)
        }
    }



    private fun getSmartRatios(): FloatArray {
        // Base ratios: Stay 40%, Food 25%, Transport 20%, Activities 15%
        var rStay = 0.40f
        var rFood = 0.25f
        var rTravel = 0.20f
        var rActivity = 0.15f

        val destLower = destination.lowercase()
        when {
            destLower.contains("goa") -> {
                rStay = 0.35f; rFood = 0.25f; rTravel = 0.15f; rActivity = 0.25f
            }
            destLower.contains("ladakh") || destLower.contains("leh") -> {
                rStay = 0.30f; rFood = 0.20f; rTravel = 0.35f; rActivity = 0.15f
            }
            destLower.contains("kerala") || destLower.contains("munnar") || destLower.contains("alleppey") -> {
                rStay = 0.45f; rFood = 0.25f; rTravel = 0.15f; rActivity = 0.15f
            }
            destLower.contains("rajasthan") || destLower.contains("jaipur") || destLower.contains("udaipur") ||
            destLower.contains("hampi") || destLower.contains("madurai") -> {
                rStay = 0.35f; rFood = 0.25f; rTravel = 0.20f; rActivity = 0.20f
            }
            destLower.contains("manali") || destLower.contains("shimla") || destLower.contains("himachal") -> {
                rStay = 0.35f; rFood = 0.25f; rTravel = 0.20f; rActivity = 0.20f
            }
        }

        // Adjust dynamically based on user's selected categories
        val userCategories = intent.getStringArrayListExtra("SELECTED_CATEGORIES") ?: arrayListOf()
        for (cat in userCategories.map { it.lowercase() }) {
            when {
                cat.contains("food") || cat.contains("dining") || cat.contains("culinary") -> {
                    rFood += 0.05f
                    rStay -= 0.05f
                }
                cat.contains("adventure") || cat.contains("trek") || cat.contains("activit") || cat.contains("safari") -> {
                    rActivity += 0.05f
                    rTravel -= 0.05f
                }
                cat.contains("resort") || cat.contains("stay") || cat.contains("luxury") -> {
                    rStay += 0.05f
                    rFood -= 0.05f
                }
                cat.contains("road") || cat.contains("drive") || cat.contains("cab") -> {
                    rTravel += 0.05f
                    rStay -= 0.05f
                }
            }
        }

        // Normalize sum to 1.0
        val sum = rStay + rFood + rTravel + rActivity
        return floatArrayOf(rStay / sum, rFood / sum, rTravel / sum, rActivity / sum)
    }

    private fun setupBudgetTab() {
        val tvHero = fragmentContainer.findViewById<TextView>(R.id.tvBudgetHero)
        val tvPerDay = fragmentContainer.findViewById<TextView>(R.id.tvBudgetPerDay)
        val switchAuto = fragmentContainer.findViewById<SwitchCompat>(R.id.switchAutoSplit)
        val tvSplitDesc = fragmentContainer.findViewById<TextView>(R.id.tvSplitDescription)

        val tvTravellerPriceSubtitle = fragmentContainer.findViewById<TextView>(R.id.tvTravellerPriceSubtitle)
        val tvTravellerCount = fragmentContainer.findViewById<TextView>(R.id.tvTravellerCount)
        val btnMinusTraveller = fragmentContainer.findViewById<View>(R.id.btnMinusTraveller)
        val btnAddTraveller = fragmentContainer.findViewById<View>(R.id.btnAddTraveller)
        val tvMinBudgetHint = fragmentContainer.findViewById<TextView>(R.id.tvMinBudgetHint)

        val etStay = fragmentContainer.findViewById<EditText>(R.id.etBudgetStay)
        val etFood = fragmentContainer.findViewById<EditText>(R.id.etBudgetFood)
        val etTravel = fragmentContainer.findViewById<EditText>(R.id.etBudgetTravel)
        val etActivity = fragmentContainer.findViewById<EditText>(R.id.etBudgetActivity)

        val tvStayPercent = fragmentContainer.findViewById<TextView>(R.id.tvStayPercent)
        val tvFoodPercent = fragmentContainer.findViewById<TextView>(R.id.tvFoodPercent)
        val tvTravelPercent = fragmentContainer.findViewById<TextView>(R.id.tvTravelPercent)
        val tvActivityPercent = fragmentContainer.findViewById<TextView>(R.id.tvActivityPercent)

        // Read destination base price per person, defaulting to 15,000 if not found
        val priceStr = intent.getStringExtra("DESTINATION_PRICE")
            ?.replace(",", "")?.replace("Rs.", "")?.replace("₹", "")?.trim()
        val parsedBudget = priceStr?.toIntOrNull()
        if (parsedBudget != null && parsedBudget > 0) {
            basePerPersonBudget = parsedBudget
        }

        val getMinBudget = { basePerPersonBudget * travellerCount }
        currentBudgetValue = maxOf(getMinBudget(), currentBudgetValue)

        val updateDailyEstimate = {
            val minBudget = getMinBudget()
            tvTravellerCount?.text = travellerCount.toString()
            tvTravellerPriceSubtitle?.text = "₹ %,d / person base".format(basePerPersonBudget)
            tvMinBudgetHint?.text = "Min. ₹ %,d".format(minBudget)
            tvHero?.text = "₹ %,d".format(currentBudgetValue)

            val days = tripDaysCount.toIntOrNull() ?: 0
            if (days > 0) {
                val perDay = currentBudgetValue / days
                if (travellerCount > 1) {
                    tvPerDay?.text = "₹ %,d / day approx (%d travellers • %d days)".format(perDay, travellerCount, days)
                } else {
                    tvPerDay?.text = "₹ %,d / day approx (%d days)".format(perDay, days)
                }
            } else {
                if (travellerCount > 1) {
                    tvPerDay?.text = "₹ %,d total approx (%d travellers)".format(currentBudgetValue, travellerCount)
                } else {
                    tvPerDay?.text = "₹ %,d total approx (1 traveller)".format(currentBudgetValue)
                }
            }
        }

        val applyAutoSplit = {
            val ratios = getSmartRatios()
            val stay = Math.round(currentBudgetValue * ratios[0]).toInt()
            val food = Math.round(currentBudgetValue * ratios[1]).toInt()
            val travel = Math.round(currentBudgetValue * ratios[2]).toInt()
            val activity = currentBudgetValue - stay - food - travel

            isUpdatingBudgetProgrammatically = true
            etStay?.setText(stay.toString())
            etFood?.setText(food.toString())
            etTravel?.setText(travel.toString())
            etActivity?.setText(activity.toString())
            isUpdatingBudgetProgrammatically = false

            tvStayPercent?.text = "${Math.round(ratios[0] * 100)}%"
            tvFoodPercent?.text = "${Math.round(ratios[1] * 100)}%"
            tvTravelPercent?.text = "${Math.round(ratios[2] * 100)}%"
            tvActivityPercent?.text = "${Math.round(ratios[3] * 100)}%"

            updateDailyEstimate()
        }

        val updatePercentBadges = { s: Int, f: Int, t: Int, a: Int, total: Int ->
            if (total > 0) {
                tvStayPercent?.text = "${Math.round((s.toDouble() / total) * 100)}%"
                tvFoodPercent?.text = "${Math.round((f.toDouble() / total) * 100)}%"
                tvTravelPercent?.text = "${Math.round((t.toDouble() / total) * 100)}%"
                tvActivityPercent?.text = "${Math.round((a.toDouble() / total) * 100)}%"
            }
        }

        // Auto / Manual mode controller
        val setAutoMode = { isAuto: Boolean ->
            etStay?.isEnabled = !isAuto
            etFood?.isEnabled = !isAuto
            etTravel?.isEnabled = !isAuto
            etActivity?.isEnabled = !isAuto

            if (isAuto) {
                switchAuto?.text = "Auto "
                tvSplitDesc?.text = "Smart breakdown automatically calculated for $destination based on your preferences."
                applyAutoSplit()
            } else {
                switchAuto?.text = "Manual "
                tvSplitDesc?.text = "Manual mode: Edit category values directly. Total cannot be less than provided destination budget."
            }
        }

        switchAuto?.setOnCheckedChangeListener { _, isChecked ->
            setAutoMode(isChecked)
        }

        // Manual text watchers for category editing
        val manualWatcher = object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                if (switchAuto?.isChecked == false && !isUpdatingBudgetProgrammatically) {
                    val stay = etStay?.text?.toString()?.toIntOrNull() ?: 0
                    val food = etFood?.text?.toString()?.toIntOrNull() ?: 0
                    val travel = etTravel?.text?.toString()?.toIntOrNull() ?: 0
                    val activity = etActivity?.text?.toString()?.toIntOrNull() ?: 0
                    val sum = stay + food + travel + activity
                    val minBudget = getMinBudget()
                    currentBudgetValue = maxOf(minBudget, sum)
                    updateDailyEstimate()
                    updatePercentBadges(stay, food, travel, activity, currentBudgetValue)
                }
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        }

        etStay?.addTextChangedListener(manualWatcher)
        etFood?.addTextChangedListener(manualWatcher)
        etTravel?.addTextChangedListener(manualWatcher)
        etActivity?.addTextChangedListener(manualWatcher)

        // Travellers Stepper: Plus
        btnAddTraveller?.setOnClickListener {
            val oldTravellers = travellerCount
            travellerCount++
            val oldPerPerson = currentBudgetValue / oldTravellers
            val newPerPerson = maxOf(basePerPersonBudget, oldPerPerson)
            currentBudgetValue = newPerPerson * travellerCount
            if (switchAuto?.isChecked != false) {
                applyAutoSplit()
            } else {
                applyAutoSplit()
            }
        }

        // Travellers Stepper: Minus
        btnMinusTraveller?.setOnClickListener {
            if (travellerCount > 1) {
                val oldTravellers = travellerCount
                travellerCount--
                val oldPerPerson = currentBudgetValue / oldTravellers
                val newPerPerson = maxOf(basePerPersonBudget, oldPerPerson)
                currentBudgetValue = maxOf(getMinBudget(), newPerPerson * travellerCount)
                if (switchAuto?.isChecked != false) {
                    applyAutoSplit()
                } else {
                    applyAutoSplit()
                }
            } else {
                Toast.makeText(this@TripPlanActivity, "Minimum 1 traveller required", Toast.LENGTH_SHORT).show()
            }
        }

        // Budget Stepper: + Button
        fragmentContainer.findViewById<View>(R.id.btnAddBudget)?.setOnClickListener {
            currentBudgetValue += 1000
            if (switchAuto?.isChecked != false) {
                applyAutoSplit()
            } else {
                val currentStay = etStay?.text?.toString()?.toIntOrNull() ?: 0
                etStay?.setText((currentStay + 1000).toString())
            }
        }

        // Budget Stepper: - Button (cannot reduce below base destination budget * travellers)
        fragmentContainer.findViewById<View>(R.id.btnMinusBudget)?.setOnClickListener {
            val minBudget = getMinBudget()
            if (currentBudgetValue - 1000 >= minBudget) {
                currentBudgetValue -= 1000
                if (switchAuto?.isChecked != false) {
                    applyAutoSplit()
                } else {
                    val currentStay = etStay?.text?.toString()?.toIntOrNull() ?: 0
                    if (currentStay >= 1000) {
                        etStay?.setText((currentStay - 1000).toString())
                    }
                }
            } else if (currentBudgetValue > minBudget) {
                currentBudgetValue = minBudget
                if (switchAuto?.isChecked != false) {
                    applyAutoSplit()
                }
            } else {
                Toast.makeText(
                    this@TripPlanActivity,
                    "Cannot reduce below provided destination budget of ₹ %,d for %d traveller%s"
                        .format(minBudget, travellerCount, if (travellerCount > 1) "s" else ""),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        // Initial launch in Auto mode
        setAutoMode(true)
    }

    private val dynamicCheckboxes = mutableListOf<CheckBox>()

    private fun setupNoteTab() {
        val btnSaveNote = fragmentContainer.findViewById<Button>(R.id.btnSaveNoteToHistory) ?: return
        val llContainer = fragmentContainer.findViewById<android.widget.LinearLayout>(R.id.llChecklistContainer)
        val etCustom = fragmentContainer.findViewById<EditText>(R.id.etCustomChecklistItem)
        val btnAddCustom = fragmentContainer.findViewById<View>(R.id.btnAddCustomChecklistItem)

        dynamicCheckboxes.clear()

        // Pre-populate smart packing checklist items based on user's selected categories
        val userCategories = intent.getStringArrayListExtra("SELECTED_CATEGORIES") ?: arrayListOf()
        val categoryChecklistItems = mutableListOf<String>()

        for (cat in userCategories.map { it.lowercase() }) {
            when {
                cat.contains("adventure") -> {
                    categoryChecklistItems.add("Trekking Shoes")
                    categoryChecklistItems.add("First Aid Kit")
                    categoryChecklistItems.add("Rain Poncho / Jacket")
                }
                cat.contains("culture") || cat.contains("learning") -> {
                    categoryChecklistItems.add("Camera & Extra Battery")
                    categoryChecklistItems.add("Modest Temple Wear")
                }
                cat.contains("food") -> {
                    categoryChecklistItems.add("Digestive Tablets / ORS")
                    categoryChecklistItems.add("Refillable Water Bottle")
                }
                cat.contains("relax") || cat.contains("park") -> {
                    categoryChecklistItems.add("Sunscreen & UV Shades")
                    categoryChecklistItems.add("Comfortable Slip-ons")
                }
                cat.contains("family") -> {
                    categoryChecklistItems.add("Travel Wet Wipes & Sanitizer")
                    categoryChecklistItems.add("Kid-Friendly Snacks")
                }
            }
        }

        categoryChecklistItems.distinct().forEach { itemText ->
            if (llContainer != null) {
                val newCb = CheckBox(this).apply {
                    text = itemText
                    setTextColor(androidx.core.content.ContextCompat.getColor(this@TripPlanActivity, R.color.text_primary))
                    buttonTintList = ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(this@TripPlanActivity, R.color.primary_yellow))
                    isChecked = true
                    textSize = 15f
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        setMargins(0, 0, 0, 16)
                    }
                }
                dynamicCheckboxes.add(newCb)
                llContainer.addView(newCb, llContainer.childCount - 1)
            }
        }

        btnAddCustom?.setOnClickListener {
            val itemText = etCustom?.text?.toString()?.trim() ?: ""
            if (itemText.isNotEmpty() && llContainer != null) {
                val newCb = CheckBox(this).apply {
                    text = itemText
                    setTextColor(androidx.core.content.ContextCompat.getColor(this@TripPlanActivity, R.color.text_primary))
                    buttonTintList = ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(this@TripPlanActivity, R.color.primary_yellow))
                    isChecked = true
                    textSize = 15f
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        setMargins(0, 0, 0, 16)
                    }
                }
                dynamicCheckboxes.add(newCb)
                llContainer.addView(newCb, llContainer.childCount - 1)
                etCustom?.setText("")
                Toast.makeText(this, "Added to checklist!", Toast.LENGTH_SHORT).show()
            }
        }

        btnSaveNote.setOnClickListener {
            val user = FirebaseAuth.getInstance().currentUser
            if (user == null) {
                Toast.makeText(this, "Please log in to save notes", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val title = fragmentContainer.findViewById<EditText>(R.id.etNoteTitle)?.text?.toString()?.trim() ?: ""
            val content = fragmentContainer.findViewById<EditText>(R.id.etNoteContent)?.text?.toString()?.trim() ?: ""

            val checklist = mutableListOf<String>()
            if (fragmentContainer.findViewById<CheckBox>(R.id.cbTickets)?.isChecked == true) checklist.add("Tickets")
            if (fragmentContainer.findViewById<CheckBox>(R.id.cbIdProof)?.isChecked == true) checklist.add("ID Cards")
            if (fragmentContainer.findViewById<CheckBox>(R.id.cbMedicine)?.isChecked == true) checklist.add("Medicines")
            if (fragmentContainer.findViewById<CheckBox>(R.id.cbCharger)?.isChecked == true) checklist.add("Chargers")
            if (fragmentContainer.findViewById<CheckBox>(R.id.cbCamera)?.isChecked == true) checklist.add("Camera")

            dynamicCheckboxes.forEach { cb ->
                if (cb.isChecked) {
                    checklist.add(cb.text.toString())
                }
            }

            val historyData = hashMapOf(
                "userId"      to user.uid,
                "destination" to destination,
                "noteTitle"   to if (title.isNotEmpty()) title else "Trip Notes for $destination",
                "noteContent" to content,
                "checklist"   to checklist,
                "createdAt"   to Timestamp.now()
            )

            btnSaveNote.isEnabled = false
            btnSaveNote.text = "Saving to Travel History..."

            // Save directly to Firestore travel_history collection
            FirebaseFirestore.getInstance()
                .collection("travel_history")
                .add(historyData)
                .addOnSuccessListener {
                    btnSaveNote.isEnabled = true
                    btnSaveNote.text = "Saved to Travel History!"
                    Toast.makeText(this, "Saved to Travel History & Phone!", Toast.LENGTH_SHORT).show()
                }
                .addOnFailureListener { e ->
                    btnSaveNote.isEnabled = true
                    btnSaveNote.text = "Save to Travel History"
                    Toast.makeText(this, "Failed to save: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                }
        }
    }

    private fun fetchSpotAiText(
        user: FirebaseUser?,
        prompt: String,
        resultView: TextView,
        categories: List<String> = emptyList()
    ) {
        resultView.visibility = View.VISIBLE
        resultView.text = "Spot AI is generating recommendations..."

        lifecycleScope.launch {
            try {
                if (user != null) {
                    val idToken = user.getIdToken(false).await()
                    val token = "Bearer ${idToken.token}"
                    val request = SpotChatRequest(message = prompt, destination = destination)
                    val response = RetrofitClient.api.spotChat(token, request)

                    if (response.isSuccessful) {
                        resultView.text = response.body()?.spotResponse ?: "Explore top spots in $destination!"
                        return@launch
                    }
                }
                resultView.text = buildSmartFallbackRecommendation(categories)
            } catch (e: Exception) {
                resultView.text = buildSmartFallbackRecommendation(categories)
            }
        }
    }

    private fun buildSmartFallbackRecommendation(categories: List<String>): String {
        val cats = categories.map { it.lowercase() }
        val recommendations = mutableListOf<String>()

        if (cats.any { it.contains("adventure") || it.contains("trek") }) {
            recommendations.add("Explore rugged mountain trails, sunrise viewpoints, and adventure sports hubs")
        }
        if (cats.any { it.contains("culture") || it.contains("history") || it.contains("learning") }) {
            recommendations.add("Visit historic heritage sites, cultural art centers, and ancient architecture")
        }
        if (cats.any { it.contains("food") || it.contains("dining") }) {
            recommendations.add("Experience famous local eateries, authentic regional cuisine, and evening street food lanes")
        }
        if (cats.any { it.contains("relax") || it.contains("park") }) {
            recommendations.add("Unwind by serene lakes, botanical gardens, and scenic peaceful viewpoints")
        }
        if (cats.any { it.contains("family") || it.contains("sightseeing") }) {
            recommendations.add("Visit iconic city landmarks, kid-friendly parks, and popular viewpoint photography spots")
        }

        return if (recommendations.isNotEmpty()) {
            "Spot AI Recommendations:\n• " + recommendations.joinToString("\n• ") + " in $destination!"
        } else {
            "Spot AI: Discover the most iconic attractions, serene landscapes, and local experiences across $destination!"
        }
    }


    private fun setupDoneButton() {
        val btnDone = findViewById<Button>(R.id.btnDone) ?: return

        btnDone.setOnClickListener {
            val user = FirebaseAuth.getInstance().currentUser
            val userId = user?.uid ?: "guest_user"
            val startDate = intent.getStringExtra("START_DATE") ?: ""
            val endDate = intent.getStringExtra("END_DATE") ?: ""
            val categories = intent.getStringArrayListExtra("SELECTED_CATEGORIES") ?: arrayListOf<String>()

            val rangeStr = if (tripDaysRange.isNotBlank()) tripDaysRange else if (startDate.isNotBlank()) "$startDate to $endDate" else "Planned Trip"
            val daysStr = if (tripDaysCount != "0" && tripDaysCount.isNotBlank()) "$tripDaysCount days" else ""

            val titleText = "Trip to $destination ($rangeStr)"
            val contentText = buildString {
                append("• Destination: $destination\n")
                if (rangeStr.isNotBlank()) append("• Schedule: $rangeStr ($daysStr)\n")
                append("• Travellers: $travellerCount person%s\n".format(if (travellerCount > 1) "s" else ""))
                append("• Total Budget: ₹%,d\n".format(currentBudgetValue))
                if (categories.isNotEmpty()) append("• Focus: ${categories.joinToString(", ")}\n")
            }

            val defaultChecklist = listOf("Tickets", "ID Cards", "Medicines", "Chargers", "Travel Essentials")

            val historyData = hashMapOf(
                "userId" to userId,
                "destination" to destination,
                "noteTitle" to titleText,
                "noteContent" to contentText,
                "checklist" to defaultChecklist,
                "budget" to currentBudgetValue,
                "travellers" to travellerCount,
                "startDate" to startDate,
                "endDate" to endDate,
                "categories" to categories,
                "createdAt" to Timestamp.now()
            )

            // Save immediately to local persistent cache for instant offline access
            saveTripToLocalCache(destination, titleText, contentText, defaultChecklist, startDate, endDate)

            btnDone.isEnabled = false
            btnDone.text = "Saving..."

            if (user != null) {
                val firestore = FirebaseFirestore.getInstance()
                // 1. Save to travel_history (where HistoryActivity reads)
                firestore.collection("travel_history")
                    .add(historyData)
                    .addOnSuccessListener {
                        // 2. Also save to trips collection for backwards compatibility
                        firestore.collection("trips").add(historyData)
                        Toast.makeText(this, "Plan saved to Travel History! 🧳", Toast.LENGTH_SHORT).show()
                        finish()
                    }
                    .addOnFailureListener { e ->
                        // Local cache already saved, finish gracefully
                        Toast.makeText(this, "Saved to device Travel History! 📱", Toast.LENGTH_SHORT).show()
                        finish()
                    }
            } else {
                // Guest user: Saved locally
                Toast.makeText(this, "Plan saved to device Travel History! 📱", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    private fun saveTripToLocalCache(dest: String, title: String, content: String, checklist: List<String>, startDate: String = "", endDate: String = "") {
        try {
            val sp = getSharedPreferences("yatra_travel_history_cache", android.content.Context.MODE_PRIVATE)
            val existingJson = sp.getString("cached_trips", "[]") ?: "[]"
            val array = com.google.gson.JsonParser.parseString(existingJson).asJsonArray
            val newObj = com.google.gson.JsonObject().apply {
                addProperty("id", "local_${System.currentTimeMillis()}")
                addProperty("destination", dest)
                addProperty("noteTitle", title)
                addProperty("noteContent", content)
                addProperty("startDate", startDate)
                addProperty("endDate", endDate)
                addProperty("createdAtMillis", System.currentTimeMillis())
                val clArray = com.google.gson.JsonArray()
                checklist.forEach { clArray.add(it) }
                add("checklist", clArray)
            }
            array.add(newObj)
            sp.edit().putString("cached_trips", array.toString()).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

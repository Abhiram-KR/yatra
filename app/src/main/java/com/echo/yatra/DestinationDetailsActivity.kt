package com.echo.yatra

import android.Manifest
import android.app.Dialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.location.Location
import android.location.Geocoder
import android.net.Uri
import android.os.Bundle
import java.util.Locale
import android.text.Html
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.echo.yatra.utils.DestinationCacheManager
import com.echo.yatra.utils.ImageUtils
import com.echo.yatra.database.DestinationEntity
import com.echo.yatra.database.DestinationRepository
import androidx.activity.enableEdgeToEdge
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.airbnb.lottie.LottieAnimationView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.echo.yatra.network.RetrofitClient
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.firebase.firestore.FirebaseFirestore
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import android.widget.ProgressBar
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.echo.yatra.utils.LocaleHelper
import com.echo.yatra.utils.TranslationHelper

class DestinationDetailsActivity : BaseActivity() {

    private lateinit var destinationName: String
    private lateinit var destinationId: String
    private lateinit var destinationLocation: String
    private var destinationImageUrl: String? = null
    private lateinit var destinationPrice: String

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var currentLat: Double? = null
    private var currentLng: Double? = null

    private var placeDescription: String = "Loading details..."
    private var placeCategory: String? = null
    private var placeImages: List<String> = emptyList()
    private var currentHeroImageSrc: String = ""
    private var destLat: Double? = null
    private var destLng: Double? = null

    private var localDestinationEntity: DestinationEntity? = null

    private var weatherCondCode: String = "Clear"
    private var youtubeGuideId: String? = null
    private var youtubeShortId: String? = null

    private var originalWikiHtml: String = ""
    private var originalTravelInfo: String = ""
    private var originalPlaceName: String = ""
    private var originalLocationName: String = ""
    private var originalWeatherLabel: String = ""
    private var currentDisplayLang: String = "en"
    private var isUserExplicitChoice: Boolean = false

    private var isFromSearch: Boolean = false
    private var searchQuery: String? = null
    private var isUserCurrentlyHere: Boolean = false
    private var userCurrentLocality: String? = null
    private var userCurrentSubLocality: String? = null
    private var userCurrentAdminArea: String? = null
    private var userCurrentFeatureName: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_destination_details)

        applySystemBarInsets(findViewById(R.id.main), applyTop = false)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        isFromSearch = intent.getBooleanExtra("IS_FROM_SEARCH", false)
        searchQuery = intent.getStringExtra("SEARCH_QUERY")

        destinationName = intent.getStringExtra("DESTINATION_NAME") ?: ""
        originalPlaceName = destinationName
        val rawId = intent.getStringExtra("DESTINATION_ID")
        destinationId = if (!rawId.isNullOrBlank()) rawId else destinationName.lowercase().trim().replace(" ", "_")
        destinationLocation = intent.getStringExtra("DESTINATION_LOCATION") ?: ""
        originalLocationName = destinationLocation
        destinationImageUrl = intent.getStringExtra("DESTINATION_IMAGE_URL")
        destinationPrice = intent.getStringExtra("DESTINATION_PRICE") ?: "15,000"

        // 1. Check coordinates from intent if passed
        val inLat = intent.getDoubleExtra("DEST_LAT", 0.0)
        val inLng = intent.getDoubleExtra("DEST_LNG", 0.0)
        if (inLat != 0.0 && inLng != 0.0) {
            destLat = inLat
            destLng = inLng
        } else {
            val knownCoords = getKnownCoordinates(destinationName)
            if (knownCoords.first != 20.5937) {
                destLat = knownCoords.first
                destLng = knownCoords.second
            }
        }

        initViews()
        requestLocationAndCalculateDistance()
        fetchPlaceData()
        NavigationUtils.setupBottomNavigation(this, findViewById(R.id.main))
    }

    private fun initViews() {
        findViewById<TextView>(R.id.tvPlaceName).text = destinationName
        findViewById<TextView>(R.id.tvLocationName).text = destinationLocation

        findViewById<ImageView>(R.id.ivBack).setOnClickListener {
            finish()
        }

        findViewById<Button>(R.id.btnAdd).setOnClickListener {
            val intent = Intent(this, DateSelectionActivity::class.java)
            intent.putExtra("DESTINATION_NAME", destinationName)
            if (!destinationImageUrl.isNullOrEmpty()) {
                intent.putExtra("DESTINATION_IMAGE_URL", destinationImageUrl)
            }
            intent.putExtra("DESTINATION_PRICE", destinationPrice)
            startActivity(intent)
        }

        findViewById<View>(R.id.btnYoutubeShort)?.setOnClickListener {
            openYouTubeShort(youtubeShortId, destinationName)
        }

        findViewById<View>(R.id.btnYoutubeGuide)?.setOnClickListener {
            openYouTubeGuide(youtubeGuideId, destinationName)
        }

        findViewById<View>(R.id.btnTranslateWiki)?.setOnClickListener {
            handleTranslateButtonClick()
        }

        findViewById<View>(R.id.btnTranslateWiki)?.setOnLongClickListener {
            showWikiLanguageSelectionDialog()
            true
        }

        findViewById<View>(R.id.cardDistance)?.setOnClickListener {
            val hasFine = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val hasCoarse = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (!hasFine && !hasCoarse) {
                ActivityCompat.requestPermissions(
                    this, 
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 
                    100
                )
            } else {
                if (isUserCurrentlyHere) {
                    Toast.makeText(this, getString(R.string.you_are_here), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Refreshing location & distance...", Toast.LENGTH_SHORT).show()
                }
                requestLocationAndCalculateDistance()
            }
        }

        findViewById<View>(R.id.cardWeather)?.setOnClickListener {
            val currentT = findViewById<TextView>(R.id.tvWeatherTemp)?.text ?: "--"
            Toast.makeText(this, "Weather: $weatherCondCode ($currentT)", Toast.LENGTH_SHORT).show()
            ensureWeatherPopulated()
        }

        findViewById<View>(R.id.ivPostcard)?.setOnClickListener {
            val intent = Intent(this, PostcardGeneratorActivity::class.java).apply {
                putExtra("DESTINATION_NAME", destinationName)
                putExtra("DESTINATION_LOCATION", destinationLocation)
                val bestImage = if (currentHeroImageSrc.isNotBlank()) currentHeroImageSrc else destinationImageUrl
                putExtra("IMAGE_URI", bestImage)
                if (destLat != null && destLng != null) {
                    putExtra("DEST_LAT", destLat!!)
                    putExtra("DEST_LNG", destLng!!)
                }
                putExtra("WEATHER_COND", weatherCondCode)
            }
            startActivity(intent)
        }
    }

    private fun handleTranslateButtonClick() {
        if (originalWikiHtml.isBlank()) {
            Toast.makeText(this, getString(R.string.loading_description), Toast.LENGTH_SHORT).show()
            return
        }

        if (currentDisplayLang != "en") {
            // Currently translated -> Quick toggle back to original English
            isUserExplicitChoice = true
            applyWikiLanguage("en")
        } else {
            // Currently in English -> If app language is regional, translate to app language;
            // Otherwise, open the language picker dialog
            val appLang = LocaleHelper.getLanguage(this)
            if (appLang != "en") {
                isUserExplicitChoice = true
                applyWikiLanguage(appLang)
            } else {
                showWikiLanguageSelectionDialog()
            }
        }
    }

    private fun showWikiLanguageSelectionDialog() {
        if (originalWikiHtml.isBlank()) {
            Toast.makeText(this, getString(R.string.loading_description), Toast.LENGTH_SHORT).show()
            return
        }

        val languages = LocaleHelper.SUPPORTED_LANGUAGES
        val items = languages.map { lang ->
            if (lang.code == "en") {
                getString(R.string.original_english)
            } else {
                "${lang.nativeName} (${lang.englishName})"
            }
        }.toTypedArray()

        val checkedIndex = languages.indexOfFirst { it.code == currentDisplayLang }.coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.choose_translation_language))
            .setSingleChoiceItems(items, checkedIndex) { dialog, which ->
                val selected = languages[which]
                isUserExplicitChoice = true
                dialog.dismiss()
                applyWikiLanguage(selected.code)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun updateWikiDescription(rawHtml: String) {
        if (rawHtml.isBlank() || rawHtml == "Loading details...") return
        originalWikiHtml = rawHtml

        val appLang = LocaleHelper.getLanguage(this)
        val targetLang = if (isUserExplicitChoice) {
            currentDisplayLang
        } else {
            appLang
        }

        applyWikiLanguage(targetLang)
    }

    private fun applyWikiLanguage(targetLang: String) {
        currentDisplayLang = targetLang
        val tvOverview = findViewById<TextView>(R.id.tvOverviewDescription) ?: return
        val tvLabel = findViewById<TextView>(R.id.tvTranslateLabel)
        val pbTranslating = findViewById<ProgressBar>(R.id.pbTranslating)

        if (originalWikiHtml.isBlank() && originalTravelInfo.isBlank()) return

        if (targetLang == "en") {
            tvOverview.text = Html.fromHtml(originalWikiHtml, Html.FROM_HTML_MODE_COMPACT)
            tvLabel?.text = getString(R.string.translate)
            pbTranslating?.visibility = View.GONE

            if (originalPlaceName.isNotBlank()) findViewById<TextView>(R.id.tvPlaceName)?.text = originalPlaceName
            if (originalLocationName.isNotBlank()) findViewById<TextView>(R.id.tvLocationName)?.text = originalLocationName
            if (originalTravelInfo.isNotBlank()) findViewById<TextView>(R.id.tvTravelInfo)?.text = originalTravelInfo
            findViewById<TextView>(R.id.tvAboutDestinationHeader)?.text = getString(R.string.about_destination)
            findViewById<TextView>(R.id.tvWeatherLabel)?.text = if (originalWeatherLabel.isNotBlank()) originalWeatherLabel else weatherCondCode
            findViewById<Button>(R.id.btnAdd)?.text = getString(R.string.plan_trip)
            if (isUserCurrentlyHere) {
                findViewById<TextView>(R.id.tvOverviewDistance)?.text = getString(R.string.you_are_here)
            }

            restoreExploreCardsToOriginal()
            return
        }

        val langOption = LocaleHelper.SUPPORTED_LANGUAGES.find { it.code == targetLang }
        val nativeName = langOption?.nativeName ?: targetLang.uppercase()

        // 1. Asynchronously translate via Google Translate API
        pbTranslating?.visibility = View.VISIBLE
        tvLabel?.text = getString(R.string.translating)

        lifecycleScope.launch {
            // Overview description
            if (originalWikiHtml.isNotBlank()) {
                val cached = TranslationHelper.getCachedTranslation(this@DestinationDetailsActivity, originalWikiHtml, targetLang)
                if (!cached.isNullOrBlank()) {
                    tvOverview.text = Html.fromHtml(cached, Html.FROM_HTML_MODE_COMPACT)
                } else {
                    val result = TranslationHelper.translateText(this@DestinationDetailsActivity, originalWikiHtml, targetLang)
                    result.onSuccess { tvOverview.text = Html.fromHtml(it, Html.FROM_HTML_MODE_COMPACT) }
                }
            }

            // Travel info advisory
            if (originalTravelInfo.isNotBlank()) {
                val res = TranslationHelper.translateText(this@DestinationDetailsActivity, originalTravelInfo, targetLang)
                res.onSuccess { findViewById<TextView>(R.id.tvTravelInfo)?.text = it }
            }

            // Destination title & location widget
            if (originalPlaceName.isNotBlank()) {
                val res = TranslationHelper.translateText(this@DestinationDetailsActivity, originalPlaceName, targetLang)
                res.onSuccess { findViewById<TextView>(R.id.tvPlaceName)?.text = it }
            }
            if (originalLocationName.isNotBlank()) {
                val res = TranslationHelper.translateText(this@DestinationDetailsActivity, originalLocationName, targetLang)
                res.onSuccess { findViewById<TextView>(R.id.tvLocationName)?.text = it }
            }

            // Section headers & Plan Trip button
            val aboutRes = TranslationHelper.translateText(this@DestinationDetailsActivity, "About this place", targetLang)
            aboutRes.onSuccess { findViewById<TextView>(R.id.tvAboutDestinationHeader)?.text = it }

            val planRes = TranslationHelper.translateText(this@DestinationDetailsActivity, "Plan Trip", targetLang)
            planRes.onSuccess { findViewById<Button>(R.id.btnAdd)?.text = it }

            // Destination Weather widget
            val condText = if (originalWeatherLabel.isNotBlank()) originalWeatherLabel else weatherCondCode
            if (condText.isNotBlank()) {
                val wRes = TranslationHelper.translateText(this@DestinationDetailsActivity, condText, targetLang)
                wRes.onSuccess { findViewById<TextView>(R.id.tvWeatherLabel)?.text = it }
            }

            // Translate Explore cards
            translateExploreCards(targetLang)

            if (isUserCurrentlyHere) {
                val hereRes = TranslationHelper.translateText(this@DestinationDetailsActivity, "You are here !", targetLang)
                hereRes.onSuccess {
                    if (isUserCurrentlyHere) {
                        findViewById<TextView>(R.id.tvOverviewDistance)?.text = it
                    }
                }
            }

            if (currentDisplayLang != targetLang) return@launch

            pbTranslating?.visibility = View.GONE
            tvLabel?.text = "$nativeName • ${getString(R.string.show_original)}"
        }
    }

    private fun translateExploreCards(targetLang: String) {
        val containers = listOf(
            findViewById<LinearLayout>(R.id.llPlacesContainer),
            findViewById<LinearLayout>(R.id.llHotelsContainer),
            findViewById<LinearLayout>(R.id.llRestaurantsContainer)
        )
        lifecycleScope.launch {
            for (container in containers) {
                if (container == null) continue
                for (i in 0 until container.childCount) {
                    val card = container.getChildAt(i)
                    val tvTitle = card.findViewById<TextView>(R.id.tvExploreItemTitle) ?: continue
                    val origTitle = tvTitle.tag as? String ?: tvTitle.text.toString().also { tvTitle.tag = it }
                    if (origTitle.isNotBlank()) {
                        val trans = TranslationHelper.translateText(this@DestinationDetailsActivity, origTitle, targetLang)
                        trans.onSuccess { tvTitle.text = it }
                    }
                }
            }
        }
    }

    private fun restoreExploreCardsToOriginal() {
        val containers = listOf(
            findViewById<LinearLayout>(R.id.llPlacesContainer),
            findViewById<LinearLayout>(R.id.llHotelsContainer),
            findViewById<LinearLayout>(R.id.llRestaurantsContainer)
        )
        for (container in containers) {
            if (container == null) continue
            for (i in 0 until container.childCount) {
                val card = container.getChildAt(i)
                val tvTitle = card.findViewById<TextView>(R.id.tvExploreItemTitle) ?: continue
                val origTitle = tvTitle.tag as? String
                if (!origTitle.isNullOrBlank()) {
                    tvTitle.text = origTitle
                }
            }
        }
    }

    private fun requestLocationAndCalculateDistance() {
        val hasFine = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) {
            updateDistanceUi()
            ActivityCompat.requestPermissions(
                this, 
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 
                100
            )
            return
        }

        // 1. FAST PATH: Check lastLocation immediately
        try {
            fusedLocationClient.lastLocation.addOnSuccessListener { location: Location? ->
                if (location != null) {
                    currentLat = location.latitude
                    currentLng = location.longitude
                    resolveUserAddress(location)
                    updateDistanceUi()
                } else {
                    updateDistanceUi()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            updateDistanceUi()
        }

        // 2. Concurrently refresh with fresh position fix
        try {
            val cancellationTokenSource = CancellationTokenSource()
            fusedLocationClient.getCurrentLocation(
                com.google.android.gms.location.Priority.PRIORITY_BALANCED_POWER_ACCURACY, 
                cancellationTokenSource.token
            ).addOnSuccessListener { location: Location? ->
                if (location != null) {
                    currentLat = location.latitude
                    currentLng = location.longitude
                    resolveUserAddress(location)
                }
                updateDistanceUi()
            }.addOnFailureListener {
                updateDistanceUi()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            updateDistanceUi()
        }
    }

    private fun resolveUserAddress(location: Location) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val geocoder = Geocoder(this@DestinationDetailsActivity, Locale.ENGLISH)
                @Suppress("DEPRECATION")
                val addresses = geocoder.getFromLocation(location.latitude, location.longitude, 1)
                if (!addresses.isNullOrEmpty()) {
                    val addr = addresses[0]
                    userCurrentLocality = addr.locality
                    userCurrentSubLocality = addr.subLocality
                    userCurrentAdminArea = addr.adminArea
                    userCurrentFeatureName = addr.featureName
                    withContext(Dispatchers.Main) {
                        updateDistanceUi()
                    }
                }
            } catch (e: Exception) {
                // Geocoder service offline or unavailable
            }
        }
    }

    private fun checkIfUserIsHere(distMeters: Float, distKm: Double): Boolean {
        // 1. Immediate close proximity to destination coordinates (<= 2.5 km)
        // This covers specific tourist attractions, monuments, parks, temples, beaches, or resort grounds
        if (distMeters <= 2500) {
            return true
        }

        val destNameLower = destinationName.lowercase().trim()
        val destLocLower = destinationLocation.lowercase().trim()

        // 2. Known cities proximity check (<= 15 km)
        val knownCities = listOf(
            "bengaluru", "bangalore", "mysuru", "mysore", "agra", "delhi", "new delhi",
            "mumbai", "bombay", "kolkata", "calcutta", "hyderabad", "chennai", "madras",
            "varanasi", "amritsar", "rishikesh", "haridwar", "darjeeling", "gangtok",
            "shillong", "cherrapunji", "ooty", "kodaikanal", "coorg", "wayanad", "goa",
            "panaji", "munnar", "alleppey", "alappuzha", "leh", "ladakh", "manali",
            "shimla", "jaipur", "udaipur", "jaisalmer", "jodhpur", "hampi", "madurai",
            "puri", "bhubaneswar", "tirupati", "ayodhya", "ahmedabad", "pune", "kochi",
            "cochin", "gokarna", "pondicherry", "puducherry", "varkala", "nainital", "kasol"
        )
        val isCityDestination = knownCities.any { destNameLower.contains(it) || destLocLower.contains(it) }
        if (isCityDestination && distKm <= 15.0) {
            return true
        }

        // 3. Geocoder locality / sublocality / adminArea match
        val locality = userCurrentLocality?.lowercase()?.trim() ?: ""
        val subLocality = userCurrentSubLocality?.lowercase()?.trim() ?: ""
        val adminArea = userCurrentAdminArea?.lowercase()?.trim() ?: ""
        val featureName = userCurrentFeatureName?.lowercase()?.trim() ?: ""

        val localityMatch = locality.isNotBlank() && (
            destNameLower.contains(locality) || locality.contains(destNameLower) ||
            destLocLower.contains(locality) || locality.contains(destLocLower)
        )
        val subLocalityMatch = subLocality.isNotBlank() && (
            destNameLower.contains(subLocality) || subLocality.contains(destNameLower)
        )
        val featureMatch = featureName.isNotBlank() && (
            destNameLower.contains(featureName) || featureName.contains(destNameLower)
        )
        val stateMatch = adminArea.isNotBlank() && (
            destNameLower.equals(adminArea, ignoreCase = true) || destLocLower.contains(adminArea)
        )

        // If city/locality matches and user is within metropolitan distance (<= 35 km)
        if ((localityMatch || subLocalityMatch || featureMatch) && distKm <= 35.0) {
            return true
        }

        // If state destination matches and within region (<= 50 km)
        if (stateMatch && distKm <= 50.0) {
            return true
        }

        // 4. Intent passed search query match
        val query = searchQuery?.lowercase()?.trim() ?: ""
        if (query.isNotBlank()) {
            val hereKeywords = listOf("current location", "my location", "here", "near me", "present location")
            if (hereKeywords.any { query.contains(it) } && distKm <= 30.0) {
                return true
            }
            if (locality.isNotBlank() && query.contains(locality) && distKm <= 35.0) {
                return true
            }
        }

        return false
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.isNotEmpty() && grantResults.any { it == PackageManager.PERMISSION_GRANTED }) {
            requestLocationAndCalculateDistance()
        } else {
            updateDistanceUi()
        }
    }

    private fun updateDistanceUi() {
        val tvDist = findViewById<TextView>(R.id.tvOverviewDistance) ?: return
        val ivLoc = findViewById<ImageView>(R.id.ivLocationStatusIcon)

        // Ensure destination coordinates are resolved
        if (destLat == null || destLng == null || destLat == 0.0 || destLng == 0.0) {
            val (resolvedLat, resolvedLng) = getDestinationCoordinates()
            if (resolvedLat != 0.0 && resolvedLng != 0.0) {
                destLat = resolvedLat
                destLng = resolvedLng
            }
        }

        if (currentLat != null && currentLng != null && destLat != null && destLng != null && destLat != 0.0 && destLng != 0.0) {
            val res = FloatArray(1)
            Location.distanceBetween(currentLat!!, currentLng!!, destLat!!, destLng!!, res)
            val distMeters = res[0]
            val distKm = (distMeters / 1000.0)

            isUserCurrentlyHere = checkIfUserIsHere(distMeters, distKm)

            if (isUserCurrentlyHere) {
                tvDist.text = getString(R.string.you_are_here)
                tvDist.setTextColor(Color.parseColor("#2E7D32"))
                tvDist.textSize = 12.5f
                ivLoc?.setImageResource(R.drawable.ic_location)
                ivLoc?.backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#E8F5E9"))
                ivLoc?.imageTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#2E7D32"))
            } else {
                tvDist.text = String.format(Locale.US, "%.1f km", distKm)
                tvDist.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
                tvDist.textSize = 14f
                ivLoc?.setImageResource(R.drawable.ic_location)
                ivLoc?.backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#E8F5E9"))
                ivLoc?.imageTintList = null
            }
        } else {
            isUserCurrentlyHere = false
            tvDist.textSize = 14f
            tvDist.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
            ivLoc?.imageTintList = null
            val hasFine = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val hasCoarse = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (!hasFine && !hasCoarse) {
                tvDist.text = "Tap for loc"
            } else if (currentLat == null) {
                tvDist.text = "Loc off"
            } else {
                tvDist.text = "Unavailable"
            }
            ivLoc?.setImageResource(R.drawable.ic_offlocation)
            ivLoc?.backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#FFF3E0"))
        }
    }

    private fun fetchPlaceData() {
        lifecycleScope.launch {
            // 1. INSTANT LOCAL ROOM DATABASE RETRIEVAL (0ms latency, 100% offline, zero waiting)
            val localDestination = DestinationRepository.getDestination(this@DestinationDetailsActivity, destinationId, destinationName)
            if (localDestination != null) {
                localDestinationEntity = localDestination
                applyDestinationEntity(localDestination)
            } else {
                // Check memory/file cache fallback
                val cachedEnrichment = DestinationCacheManager.getCachedEnrichment(this@DestinationDetailsActivity, destinationId)
                if (cachedEnrichment != null) {
                    populateEnrichmentUi(cachedEnrichment)
                } else {
                    showExploreLoadingState()
                }
            }

            // Fetch live weather immediately (always, regardless of DB data)
            fetchLiveWeather()

            // 2. Silent background sync (non-blocking, merges in background if newer online data exists)
            backgroundSyncData(localDestination != null)
        }
    }

    /**
     * Fetches live weather from Open-Meteo API using destination coordinates.
     * This is always called on page open regardless of stored DB weather.
     */
    private fun fetchLiveWeather() {
        val lat = destLat ?: return
        val lng = destLng ?: return
        if (lat == 0.0 && lng == 0.0) return

        // Show loading state
        findViewById<TextView>(R.id.tvWeatherTemp)?.text = "...°"

        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val url = java.net.URL(
                    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lng&current_weather=true"
                )
                val conn = url.openConnection() as java.net.HttpURLConnection
                conn.connectTimeout = 5000
                conn.readTimeout = 5000
                if (conn.responseCode == 200) {
                    val stream = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = com.google.gson.JsonParser.parseString(stream).asJsonObject
                    val cw = json.getAsJsonObject("current_weather")
                    if (cw != null && cw.has("temperature")) {
                        val temp = Math.round(cw.get("temperature").asDouble)
                        val wcode = cw.get("weathercode")?.asInt ?: 0
                        val cond = when (wcode) {
                            0 -> "Clear"
                            1, 2 -> "Partly Cloudy"
                            3 -> "Cloudy"
                            45, 48 -> "Foggy"
                            51, 53, 55, 61, 63, 65, 80, 81, 82 -> "Rainy"
                            71, 73, 75 -> "Snowy"
                            95, 96, 99 -> "Thunderstorm"
                            else -> "Clear"
                        }
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            weatherCondCode = cond
                            findViewById<TextView>(R.id.tvWeatherTemp)?.text = "${temp}°"
                            // Show "Live" badge if the label view exists
                            findViewById<TextView>(R.id.tvWeatherLabel)?.text = "Live"
                            setWeatherLottieAnimation()
                        }
                        return@launch
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            // Fallback: keep whatever is currently shown (DB value or ensureWeatherPopulated)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                val currentTemp = findViewById<TextView>(R.id.tvWeatherTemp)?.text?.toString() ?: ""
                if (currentTemp == "...°" || currentTemp.isBlank()) {
                    ensureWeatherPopulated()
                }
            }
        }
    }

    private fun applyDestinationEntity(entity: DestinationEntity) {
        if (entity.name.isNotBlank() && (destinationName == "Ooty" || destinationName.isBlank())) {
            destinationName = entity.name
            originalPlaceName = destinationName
            findViewById<TextView>(R.id.tvPlaceName)?.text = destinationName
        } else if (originalPlaceName.isBlank()) {
            originalPlaceName = destinationName
        }
        if (entity.location.isNotBlank()) {
            destinationLocation = entity.location
            originalLocationName = destinationLocation
            findViewById<TextView>(R.id.tvLocationName)?.text = destinationLocation
        } else if (originalLocationName.isBlank()) {
            originalLocationName = destinationLocation
        }
        if (entity.budget.isNotBlank()) {
            destinationPrice = entity.budget
            val formattedBudget = if (destinationPrice.startsWith("Rs.") || destinationPrice.startsWith("₹")) destinationPrice else "₹ $destinationPrice"
            findViewById<TextView>(R.id.tvExploreBudgetAmount)?.text = formattedBudget
        }
        if (entity.category.isNotBlank()) {
            placeCategory = entity.category
            val badge = findViewById<TextView>(R.id.tvCategoryBadge)
            if (badge != null) {
                badge.text = placeCategory
                badge.visibility = View.VISIBLE
            }
        }

        // Coordinates & distance calculation
        if (entity.latitude != 0.0 && entity.longitude != 0.0) {
            destLat = entity.latitude
            destLng = entity.longitude
            updateDistanceUi()
        }

        // Images
        val entityImages = DestinationRepository.getImagesList(entity)
        val heroSrc = if (!entity.heroImage.isNullOrBlank()) entity.heroImage
            else if (entityImages.isNotEmpty()) entityImages[0]
            else entity.coverImage
        currentHeroImageSrc = heroSrc

        val ivHero = findViewById<ImageView>(R.id.ivHeroImage)
        if (ivHero != null && heroSrc.isNotBlank()) {
            ImageUtils.loadDestinationImage(ivHero, heroSrc)
        }

        if (entityImages.isNotEmpty()) {
            placeImages = entityImages
            populateSubImagesGallery()
        }

        // Populate Enrichment UI (Wiki 10+ lines, places to visit, hotels, restaurants, travel info, weather, youtube)
        val enrichJson = DestinationRepository.toEnrichmentJsonObject(entity)
        populateEnrichmentUi(enrichJson)
    }

    private suspend fun backgroundSyncData(hasLocalData: Boolean) {
        try {
            // Check Firestore for any updated details (destinations collection first, then places)
            val db = FirebaseFirestore.getInstance()
            var doc = db.collection("destinations").document(destinationId).get().await()
            if (!doc.exists()) {
                doc = db.collection("places").document(destinationId).get().await()
            }
            if (!doc.exists() && destinationName.isNotBlank()) {
                val queryByName = db.collection("destinations").whereEqualTo("name", destinationName).get().await()
                if (!queryByName.isEmpty) {
                    doc = queryByName.documents[0]
                }
            }

            if (doc.exists()) {
                val newDesc = doc.getString("wikiSummary") ?: doc.getString("description")
                if (!newDesc.isNullOrBlank()) {
                    placeDescription = newDesc
                    updateWikiDescription(placeDescription)
                }

                val newCat = doc.getString("category")
                if (!newCat.isNullOrBlank()) {
                    placeCategory = newCat
                    val badge = findViewById<TextView>(R.id.tvCategoryBadge)
                    badge?.text = placeCategory
                    badge?.visibility = View.VISIBLE
                }

                val hero = doc.getString("heroImage") ?: doc.getString("coverImage")
                val imagesRaw = doc.get("images") as? List<*>
                val imagesList = imagesRaw?.mapNotNull { it as? String }?.filter { it.isNotBlank() } ?: emptyList()
                val bestHero = (hero?.takeIf { it.isNotBlank() } ?: imagesList.firstOrNull()) ?: ""

                if (bestHero.isNotBlank()) {
                    currentHeroImageSrc = bestHero
                    val ivHero = findViewById<ImageView>(R.id.ivHeroImage)
                    if (ivHero != null) {
                        ImageUtils.loadDestinationImage(ivHero, bestHero)
                    }
                }

                if (imagesList.isNotEmpty()) {
                    placeImages = imagesList
                    populateSubImagesGallery()
                }

                if (destLat == null || destLng == null) {
                    val (lat, lng) = extractCoordinatesFromDoc(doc)
                    if (lat != 0.0 && lng != 0.0) {
                        destLat = lat
                        destLng = lng
                        updateDistanceUi()
                    }
                }

                val ytGuide = doc.getString("youtubeGuidePrompt") ?: doc.getString("youtubeGuideId")
                if (!ytGuide.isNullOrBlank()) {
                    youtubeGuideId = ytGuide
                }
                val ytShort = doc.getString("youtubeShortPrompt") ?: doc.getString("youtubeShortId")
                if (!ytShort.isNullOrBlank()) {
                    youtubeShortId = ytShort
                }

                // Sync the latest Firestore data into Room DB
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    try {
                        val roomDao = com.echo.yatra.database.DestinationDatabase.getInstance(applicationContext).destinationDao()
                        val local = roomDao.getDestinationByIdIgnoreCase(destinationId)
                            ?: roomDao.getDestinationByName(destinationName)
                        if (local != null) {
                            if (bestHero.isNotBlank()) {
                                local.heroImage = bestHero
                                local.coverImage = bestHero
                            }
                            if (imagesList.isNotEmpty()) {
                                local.imagesJson = com.google.gson.Gson().toJson(imagesList)
                            }
                            if (!newDesc.isNullOrBlank()) local.wikiSummary = newDesc
                            if (!newCat.isNullOrBlank()) local.category = newCat
                            if (!ytGuide.isNullOrBlank()) local.youtubeGuideId = ytGuide
                            if (!ytShort.isNullOrBlank()) local.youtubeShortId = ytShort
                            roomDao.insert(local)
                        }
                    } catch (e: Exception) {
                        android.util.Log.w("DestinationDetails", "Error updating Room from Firestore: ${e.message}")
                    }
                }
            }

            // Silent fetch from remote enrichment API if online
            fetchAndCacheEnrichmentData(hasLocalData)
        } catch (e: Exception) {
            // Local Room database already rendered full rich details, ignore background sync error
        }
    }

    private fun showExploreLoadingState() {
        findViewById<TextView>(R.id.tvTravelInfo)?.text = "Spot AI is gathering travel insights..."

        val llPlaces = findViewById<LinearLayout>(R.id.llPlacesContainer)
        llPlaces?.removeAllViews()
        val tvLoadingPlaces = TextView(this).apply {
            text = "Discovering top places to visit..."
            setTextColor(getColor(R.color.text_secondary))
            textSize = 13f
        }
        llPlaces?.addView(tvLoadingPlaces)

        val llHotels = findViewById<LinearLayout>(R.id.llHotelsContainer)
        llHotels?.removeAllViews()
        val tvLoadingHotels = TextView(this).apply {
            text = "Finding comfortable stays..."
            setTextColor(getColor(R.color.text_secondary))
            textSize = 13f
        }
        llHotels?.addView(tvLoadingHotels)

        val llRestaurants = findViewById<LinearLayout>(R.id.llRestaurantsContainer)
        llRestaurants?.removeAllViews()
        val tvLoadingRestaurants = TextView(this).apply {
            text = "Finding food & dining spots..."
            setTextColor(getColor(R.color.text_secondary))
            textSize = 13f
        }
        llRestaurants?.addView(tvLoadingRestaurants)
    }

    private suspend fun fetchAndCacheEnrichmentData(hasLocalData: Boolean = false) {
        try {
            val enrichmentResp = RetrofitClient.api.getPlaceEnrichment(destinationId)
            if (enrichmentResp.isSuccessful) {
                val enrichData = enrichmentResp.body()?.enrichment?.asJsonObject
                if (enrichData != null) {
                    // Save to local temporary storage (cacheDir file and SharedPreferences)
                    DestinationCacheManager.saveEnrichment(this@DestinationDetailsActivity, destinationId, enrichData)
                    if (hasLocalData && localDestinationEntity != null) {
                        mergeSpotWithLocalData(enrichData, localDestinationEntity!!)
                    } else {
                        populateEnrichmentUi(enrichData)
                    }
                }
            } else {
                if (!hasLocalData && DestinationCacheManager.getCachedEnrichment(this, destinationId) == null) {
                    updateWikiDescription(placeDescription)
                    showExploreEmptyOrErrorState()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            // If network failed, check if we have any cached data to show
            if (!hasLocalData) {
                val cached = DestinationCacheManager.getCachedEnrichment(this, destinationId)
                if (cached != null) {
                    populateEnrichmentUi(cached)
                } else {
                    updateWikiDescription(placeDescription)
                    showExploreEmptyOrErrorState()
                }
            }
        }
    }

    private fun mergeSpotWithLocalData(enrichData: com.google.gson.JsonObject, localEntity: DestinationEntity) {
        // 1. Wikipedia Summary: Keep Room database wiki summary as primary; do not overwrite with spot
        if (localEntity.wikiSummary.isNotBlank()) {
            updateWikiDescription(localEntity.wikiSummary)
        } else if (enrichData.has("wikipedia_summary") && !enrichData.get("wikipedia_summary").isJsonNull) {
            val wikiHtml = enrichData.get("wikipedia_summary").asString
            updateWikiDescription(wikiHtml)
        }

        // 2. Weather: update if Spot has live weather, otherwise PRESERVE Room DB weather!
        if (enrichData.has("weather") && !enrichData.get("weather").isJsonNull) {
            val weather = enrichData.getAsJsonObject("weather")
            val tempElem = weather.get("temperature_c")
            if (tempElem != null && !tempElem.isJsonNull) {
                val tempC = if (tempElem.isJsonPrimitive && tempElem.asJsonPrimitive.isNumber) {
                    Math.round(tempElem.asDouble)
                } else {
                    tempElem.asString
                }
                weatherCondCode = weather.get("condition")?.takeIf { !it.isJsonNull }?.asString ?: "Clear"
                findViewById<TextView>(R.id.tvWeatherTemp)?.text = "${tempC}°"
                setWeatherLottieAnimation()
            }
        } else {
            // Retain Room DB weather
            if (localEntity.weatherTempC > 0) {
                findViewById<TextView>(R.id.tvWeatherTemp)?.text = "${localEntity.weatherTempC}°"
                weatherCondCode = localEntity.weatherCondition
                setWeatherLottieAnimation()
            } else {
                ensureWeatherPopulated()
            }
        }

        // 3. Media (YouTube)
        val spotGuide = enrichData.get("youtube_guide_id")?.takeIf { !it.isJsonNull }?.asString
        val spotShort = enrichData.get("youtube_short_id")?.takeIf { !it.isJsonNull }?.asString
        if (youtubeGuideId.isNullOrEmpty() && !spotGuide.isNullOrEmpty()) youtubeGuideId = spotGuide
        if (youtubeShortId.isNullOrEmpty() && !spotShort.isNullOrEmpty()) youtubeShortId = spotShort
        setupYouTubePlayers()

        // 4. Travel Information: Preserve Room DB travel info. Append live update/advisory if available.
        val baseTravel = if (localEntity.travelInfo.isNotBlank()) localEntity.travelInfo else ""
        val spotTravel = if (enrichData.has("travel_info") && !enrichData.get("travel_info").isJsonNull) {
            enrichData.get("travel_info").asString
        } else ""

        val combinedTravel = when {
            baseTravel.isNotBlank() && spotTravel.contains("Expected weather") -> {
                val weatherNote = spotTravel.substringAfter("Expected weather", "").trim()
                if (weatherNote.isNotEmpty()) "$baseTravel\n\n• Live Weather Advisory: Expected weather $weatherNote" else baseTravel
            }
            baseTravel.isNotBlank() -> baseTravel
            spotTravel.isNotBlank() -> spotTravel
            else -> "$destinationName offers scenic attractions, comfortable accommodations, and famous dining options."
        }
        originalTravelInfo = combinedTravel
        findViewById<TextView>(R.id.tvTravelInfo)?.text = combinedTravel

        // 5. Merge Nearby Categories: Places, Hotels, Restaurants
        // Room DB items are kept; new/additional spots from Spot AI are added.
        val nearbyObj = if (enrichData.has("nearby") && !enrichData.get("nearby").isJsonNull) enrichData.getAsJsonObject("nearby") else null

        mergeExploreCategory(
            containerId = R.id.llPlacesContainer,
            localJsonString = localEntity.placesToVisitJson,
            spotItems = nearbyObj?.getAsJsonArray("places_to_visit"),
            emptyMessage = "No nearby tourist attractions listed."
        )

        mergeExploreCategory(
            containerId = R.id.llHotelsContainer,
            localJsonString = localEntity.hotelsJson,
            spotItems = nearbyObj?.getAsJsonArray("hotels"),
            emptyMessage = "No hotels found nearby."
        )

        mergeExploreCategory(
            containerId = R.id.llRestaurantsContainer,
            localJsonString = localEntity.restaurantsJson,
            spotItems = nearbyObj?.getAsJsonArray("restaurants"),
            emptyMessage = "No restaurants found nearby."
        )
    }

    private fun mergeExploreCategory(
        containerId: Int,
        localJsonString: String,
        spotItems: com.google.gson.JsonArray?,
        emptyMessage: String
    ) {
        val mergedList = mutableListOf<com.google.gson.JsonObject>()
        val seenNames = mutableSetOf<String>()

        // 1. Room Database items (Primary truth - never removed or changed)
        try {
            val localArray = com.google.gson.JsonParser.parseString(localJsonString).asJsonArray
            for (elem in localArray) {
                if (elem.isJsonObject) {
                    val obj = elem.asJsonObject
                    val name = obj.get("name")?.takeIf { !it.isJsonNull }?.asString?.trim() ?: ""
                    if (name.isNotEmpty()) {
                        seenNames.add(normalizeName(name))
                    }
                    mergedList.add(obj)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // 2. Add additional/new items from Spot AI if not already in Room DB
        if (spotItems != null) {
            for (elem in spotItems) {
                if (elem.isJsonObject) {
                    val obj = elem.asJsonObject
                    val rawName = obj.get("name")?.takeIf { !it.isJsonNull }?.asString?.trim() ?: ""
                    val norm = normalizeName(rawName)
                    if (rawName.isNotEmpty() && !seenNames.contains(norm) && rawName != "Unknown") {
                        seenNames.add(norm)
                        // Mark as newly added item from Spot AI
                        obj.addProperty("is_spot_ai_addition", true)
                        mergedList.add(obj)
                    }
                }
            }
        }

        renderExploreItems(containerId, mergedList, emptyMessage)
    }

    private fun normalizeName(str: String): String {
        return str.lowercase().replace(Regex("[^a-z0-9]"), "")
    }

    private fun renderExploreItems(
        containerId: Int,
        items: List<com.google.gson.JsonObject>,
        emptyMessage: String
    ) {
        val container = findViewById<LinearLayout>(containerId) ?: return
        container.removeAllViews()

        if (items.isEmpty()) {
            val tvEmpty = TextView(this).apply {
                text = emptyMessage
                setTextColor(getColor(R.color.text_secondary))
                textSize = 13f
            }
            container.addView(tvEmpty)
            return
        }

        val inflater = LayoutInflater.from(this)
        for (itemObj in items.take(10)) {
            val itemView = inflater.inflate(R.layout.item_explore_card, container, false)

            val tvTitle = itemView.findViewById<TextView>(R.id.tvExploreItemTitle)
            val tvDistance = itemView.findViewById<TextView>(R.id.tvExploreItemDistance)
            val tvSubtitle = itemView.findViewById<TextView>(R.id.tvExploreItemSubtitle)

            val name = itemObj.get("name")?.takeIf { !it.isJsonNull }?.asString ?: "Unknown"
            val dist = itemObj.get("distance_km")?.takeIf { !it.isJsonNull }?.asDouble
            val address = itemObj.get("address")?.takeIf { !it.isJsonNull }?.asString
            val hours = itemObj.get("visiting_hours")?.takeIf { !it.isJsonNull }?.asString
            val mapUrl = itemObj.get("map_url")?.takeIf { !it.isJsonNull }?.asString
            val isSpotAddition = itemObj.get("is_spot_ai_addition")?.takeIf { !it.isJsonNull }?.asBoolean ?: false

            tvTitle.text = name
            if (dist != null && dist > 0.0) {
                tvDistance.text = String.format(Locale.US, "%.1f km", dist)
                tvDistance.visibility = View.VISIBLE
            } else {
                tvDistance.visibility = View.GONE
            }

            val baseSubtitle = when {
                !hours.isNullOrBlank() && !address.isNullOrBlank() -> "$hours • $address"
                !hours.isNullOrBlank() -> hours
                !address.isNullOrBlank() -> address
                else -> "Location near $destinationName"
            }
            val finalSubtitle = if (isSpotAddition) "★ Spot AI Live • $baseSubtitle" else baseSubtitle
            tvSubtitle.text = finalSubtitle

            val actionView = itemView.findViewById<View>(R.id.llExploreAction)
            val openMapClickListener = View.OnClickListener {
                openPlaceOnMap(name, address, mapUrl)
            }
            itemView.setOnClickListener(openMapClickListener)
            actionView?.setOnClickListener(openMapClickListener)

            container.addView(itemView)
        }
    }

    private fun showExploreEmptyOrErrorState() {
        findViewById<TextView>(R.id.tvTravelInfo)?.text = "Explore the best attractions, hotels, and cuisines in $destinationName."

        val llPlaces = findViewById<LinearLayout>(R.id.llPlacesContainer)
        if (llPlaces != null && llPlaces.childCount == 0) {
            val tv = TextView(this).apply {
                text = "Tap to search places to visit"
                setTextColor(getColor(R.color.text_secondary))
                textSize = 13f
            }
            llPlaces.addView(tv)
        }

        val llHotels = findViewById<LinearLayout>(R.id.llHotelsContainer)
        if (llHotels != null && llHotels.childCount == 0) {
            val tv = TextView(this).apply {
                text = "Search hotels and stays"
                setTextColor(getColor(R.color.text_secondary))
                textSize = 13f
            }
            llHotels.addView(tv)
        }

        val llRestaurants = findViewById<LinearLayout>(R.id.llRestaurantsContainer)
        if (llRestaurants != null && llRestaurants.childCount == 0) {
            val tv = TextView(this).apply {
                text = "Search food & dining"
                setTextColor(getColor(R.color.text_secondary))
                textSize = 13f
            }
            llRestaurants.addView(tv)
        }
    }

    private fun populateEnrichmentUi(enrichData: com.google.gson.JsonObject) {
        // 1. Wikipedia Summary
        if (enrichData.has("wikipedia_summary") && !enrichData.get("wikipedia_summary").isJsonNull) {
            val wikiHtml = enrichData.get("wikipedia_summary").asString
            updateWikiDescription(wikiHtml)
        } else if (placeDescription != "Loading details...") {
            updateWikiDescription(placeDescription)
        }
        
        // 2. Weather: do not reset to "--°"
        if (enrichData.has("weather") && !enrichData.get("weather").isJsonNull) {
            val weather = enrichData.getAsJsonObject("weather")
            val tempElem = weather.get("temperature_c")
            if (tempElem != null && !tempElem.isJsonNull) {
                val tempC = if (tempElem.isJsonPrimitive && tempElem.asJsonPrimitive.isNumber) {
                    Math.round(tempElem.asDouble)
                } else {
                    tempElem.asString
                }
                weatherCondCode = weather.get("condition")?.takeIf { !it.isJsonNull }?.asString ?: "Clear"
                findViewById<TextView>(R.id.tvWeatherTemp)?.text = "${tempC}°"
                setWeatherLottieAnimation()
            }
        } else {
            val currentTemp = findViewById<TextView>(R.id.tvWeatherTemp)?.text?.toString() ?: ""
            if (currentTemp.isEmpty() || currentTemp == "--°" || currentTemp == "--") {
                ensureWeatherPopulated()
            }
        }

        // 3. Media (YouTube)
        youtubeGuideId = enrichData.get("youtube_guide_id")?.takeIf { !it.isJsonNull }?.asString ?: youtubeGuideId
        youtubeShortId = enrichData.get("youtube_short_id")?.takeIf { !it.isJsonNull }?.asString ?: youtubeShortId
        setupYouTubePlayers()

        // 4. Budget Estimation
        val formattedBudget = if (destinationPrice.startsWith("₹") || destinationPrice.startsWith("Rs.")) destinationPrice else "₹ $destinationPrice"
        findViewById<TextView>(R.id.tvExploreBudgetAmount)?.text = formattedBudget

        // 5. Travel Information Summary
        val travelInfoText = if (enrichData.has("travel_info") && !enrichData.get("travel_info").isJsonNull) {
            enrichData.get("travel_info").asString
        } else {
            "$destinationName offers scenic attractions, comfortable accommodations, and famous dining options. Explore the curated recommendations below."
        }
        originalTravelInfo = travelInfoText
        findViewById<TextView>(R.id.tvTravelInfo)?.text = travelInfoText

        // 6. Nearby Explore Sections (Places, Hotels, Restaurants)
        if (enrichData.has("nearby") && !enrichData.get("nearby").isJsonNull) {
            val nearby = enrichData.getAsJsonObject("nearby")
            if (nearby != null) {
                populateExploreCategory(
                    containerId = R.id.llPlacesContainer,
                    items = nearby.getAsJsonArray("places_to_visit"),
                    emptyMessage = "No nearby tourist attractions listed."
                )
                populateExploreCategory(
                    containerId = R.id.llHotelsContainer,
                    items = nearby.getAsJsonArray("hotels"),
                    emptyMessage = "No hotels found nearby."
                )
                populateExploreCategory(
                    containerId = R.id.llRestaurantsContainer,
                    items = nearby.getAsJsonArray("restaurants"),
                    emptyMessage = "No restaurants found nearby."
                )
            }
        }
    }

    private fun populateExploreCategory(
        containerId: Int,
        items: com.google.gson.JsonArray?,
        emptyMessage: String
    ) {
        val list = mutableListOf<com.google.gson.JsonObject>()
        if (items != null) {
            for (elem in items) {
                if (elem.isJsonObject) list.add(elem.asJsonObject)
            }
        }
        renderExploreItems(containerId, list, emptyMessage)
    }

    private fun ensureWeatherPopulated() {
        val tvWeather = findViewById<TextView>(R.id.tvWeatherTemp)
        val currentText = tvWeather?.text?.toString() ?: "--°"
        if (currentText == "--°" || currentText == "--" || currentText == "0°" || currentText.isBlank() || currentText == "Offline") {
            val (lat, lng) = getDestinationCoordinates()
            if (lat != 0.0 && lng != 0.0) {
                lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    try {
                        val url = java.net.URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lng&current_weather=true")
                        val conn = url.openConnection() as java.net.HttpURLConnection
                        conn.connectTimeout = 4000
                        conn.readTimeout = 4000
                        if (conn.responseCode == 200) {
                            val stream = conn.inputStream.bufferedReader().use { it.readText() }
                            val json = com.google.gson.JsonParser.parseString(stream).asJsonObject
                            val cw = json.getAsJsonObject("current_weather")
                            if (cw != null && cw.has("temperature")) {
                                val temp = Math.round(cw.get("temperature").asDouble)
                                val wcode = cw.get("weathercode")?.asInt ?: 0
                                val cond = when (wcode) {
                                    0 -> "Clear"
                                    1, 2 -> "Partly Cloudy"
                                    3 -> "Cloudy"
                                    45, 48 -> "Foggy"
                                    51, 53, 55, 61, 63, 65, 80, 81, 82 -> "Rainy"
                                    71, 73, 75 -> "Snowy"
                                    95, 96, 99 -> "Thunderstorm"
                                    else -> "Clear"
                                }
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                    weatherCondCode = cond
                                    findViewById<TextView>(R.id.tvWeatherTemp)?.text = "${temp}°"
                                    setWeatherLottieAnimation()
                                }
                                return@launch
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        if (tvWeather?.text == "--°" || tvWeather?.text == "0°" || tvWeather?.text?.isBlank() == true) {
                            tvWeather?.text = "Offline"
                        }
                    }
                }
            } else {
                tvWeather?.text = "Offline"
            }
        }
    }


    private fun populateSubImagesGallery() {
        val container = findViewById<LinearLayout>(R.id.llSubImages) ?: return
        container.removeAllViews()
        
        // Exclude the hero image currently showing in the top banner so remaining are the sub-images
        val subImagesToDisplay = placeImages
            .filter { it.isNotBlank() && it != currentHeroImageSrc }
            .ifEmpty { placeImages }
            .take(6)

        for ((index, url) in subImagesToDisplay.withIndex()) {
            val imageView = ImageView(this)
            val params = LinearLayout.LayoutParams(
                (resources.displayMetrics.density * 120).toInt(),
                (resources.displayMetrics.density * 120).toInt()
            )
            params.marginEnd = (resources.displayMetrics.density * 12).toInt()
            imageView.layoutParams = params
            imageView.scaleType = ImageView.ScaleType.CENTER_CROP
            imageView.background = getDrawable(R.drawable.bg_rounded_16)
            imageView.clipToOutline = true

            ImageUtils.loadDestinationImage(imageView, url)
                
            imageView.setOnClickListener {
                openFullScreenGallery(subImagesToDisplay, index)
            }

            container.addView(imageView)
        }
    }
    
    private fun openFullScreenGallery(images: List<String>, startIndex: Int) {
        val dialog = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        
        val recyclerView = RecyclerView(this)
        recyclerView.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        val snapHelper = PagerSnapHelper()
        snapHelper.attachToRecyclerView(recyclerView)
        
        recyclerView.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val iv = ImageView(parent.context)
                iv.layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                iv.scaleType = ImageView.ScaleType.FIT_CENTER
                return object : RecyclerView.ViewHolder(iv) {}
            }
            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                ImageUtils.loadDestinationImage(
                    holder.itemView as ImageView, 
                    images[position], 
                    centerCrop = false
                )
            }
            override fun getItemCount(): Int = images.size
        }
        
        recyclerView.scrollToPosition(startIndex)
        dialog.setContentView(recyclerView)
        dialog.show()
    }

    private fun setupYouTubePlayers() {
        val shortPlayerView = findViewById<YouTubePlayerView>(R.id.ytShortPlayer)
        val fullPlayerView = findViewById<YouTubePlayerView>(R.id.ytFullPlayer)

        val validShortId = youtubeShortId?.takeIf { it.matches(Regex("^[a-zA-Z0-9_-]{11}$")) }
        val validGuideId = youtubeGuideId?.takeIf { it.matches(Regex("^[a-zA-Z0-9_-]{11}$")) }

        if (validShortId != null && shortPlayerView != null) {
            lifecycle.addObserver(shortPlayerView)
            shortPlayerView.addYouTubePlayerListener(object : AbstractYouTubePlayerListener() {
                override fun onReady(youTubePlayer: YouTubePlayer) {
                    youTubePlayer.cueVideo(validShortId, 0f)
                }
            })
        }

        if (validGuideId != null && fullPlayerView != null) {
            lifecycle.addObserver(fullPlayerView)
            fullPlayerView.addYouTubePlayerListener(object : AbstractYouTubePlayerListener() {
                override fun onReady(youTubePlayer: YouTubePlayer) {
                    youTubePlayer.cueVideo(validGuideId, 0f)
                }
            })
        }
    }

    private fun openPlaceOnMap(name: String, address: String?, explicitMapUrl: String?) {
        // 1. If explicit valid Google Maps URL or http URL is given, try opening it
        if (!explicitMapUrl.isNullOrBlank() && explicitMapUrl.startsWith("http")) {
            try {
                // Try Google Maps app first
                val mapIntent = Intent(Intent.ACTION_VIEW, Uri.parse(explicitMapUrl)).apply {
                    setPackage("com.google.android.apps.maps")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(mapIntent)
                return
            } catch (e: Exception) {
                try {
                    // Fall back to any browser or map app
                    val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(explicitMapUrl)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(browserIntent)
                    return
                } catch (ex: Exception) {
                    // Fall back to geo search below
                }
            }
        }

        // 2. Build precise location query for Google Maps
        val placeTarget = when {
            !address.isNullOrBlank() && !address.equals(name, ignoreCase = true) -> "$name, $address"
            destinationName.isNotBlank() && !destinationName.equals(name, ignoreCase = true) -> "$name, $destinationName"
            destinationLocation.isNotBlank() && !destinationLocation.equals(name, ignoreCase = true) -> "$name, $destinationLocation"
            else -> name
        }

        val encodedQuery = Uri.encode(placeTarget.trim())
        val geoUri = Uri.parse("geo:0,0?q=$encodedQuery")
        val googleMapsWebUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=$encodedQuery")

        // First try Google Maps app directly via geo: URI
        try {
            val appMapIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
                setPackage("com.google.android.apps.maps")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(appMapIntent)
            return
        } catch (e: Exception) {
            // Google Maps app not installed or could not handle geo scheme
        }

        // Second try opening geo scheme with any installed map provider
        try {
            val genericMapIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(genericMapIntent)
            return
        } catch (e: Exception) {
            // No native map handler
        }

        // Final fallback: open standard Google Maps in web browser
        try {
            val webIntent = Intent(Intent.ACTION_VIEW, googleMapsWebUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(webIntent)
        } catch (e: Exception) {
            Toast.makeText(this, "Could not open map for $name", Toast.LENGTH_SHORT).show()
        }
    }

    private fun isDummyOrSyntheticId(id: String?): Boolean {
        if (id.isNullOrBlank()) return true
        val trimmed = id.trim()
        if (trimmed.contains(" ")) return true
        if (trimmed == "Vu1gpNhbpUk" || trimmed == "C2KA9W9VuJk" ||
            trimmed == "x8p_w0s8e9A" || trimmed == "d8f7s6d5f4g" ||
            trimmed == "YnIffvXWq9E" || trimmed == "e0k6sE3Mv3Q" ||
            trimmed == "3zQ9v7_v2s8" || trimmed == "eK0v5j4L5bU" ||
            trimmed == "NBvPQcYXhHE" || trimmed == "jcdV1xxHxvg" ||
            trimmed == "jQoUf_jE2Y8" || trimmed == "qK9w6X8u9nA" ||
            trimmed == "WNiD8jddhiI" || trimmed == "vjhnX471uvY" ||
            trimmed == "vYd3gN7F_oM" || trimmed == "kM0v9L8v7wA") {
            return true
        }
        if (trimmed.endsWith("L9v8k7j6hA") || trimmed.endsWith("8s7d6f5g4h")) {
            return true
        }
        if (trimmed.matches(Regex("^[a-z][0-9][a-z][0-9][a-z][0-9].*"))) {
            return true
        }
        return false
    }

    private fun openYouTubeShort(shortIdOrPrompt: String?, destination: String) {
        val targetDest = destination.ifBlank { destinationName }.ifBlank { "India" }.trim()
        val query = when {
            !shortIdOrPrompt.isNullOrBlank() && !isDummyOrSyntheticId(shortIdOrPrompt) && shortIdOrPrompt.contains(" ") -> {
                shortIdOrPrompt.trim()
            }
            else -> "$targetDest travel shorts"
        }
        launchYouTubeSearch(query)
    }

    private fun openYouTubeGuide(guideIdOrPrompt: String?, destination: String) {
        val targetDest = destination.ifBlank { destinationName }.ifBlank { "India" }.trim()
        val query = when {
            !guideIdOrPrompt.isNullOrBlank() && !isDummyOrSyntheticId(guideIdOrPrompt) && guideIdOrPrompt.contains(" ") -> {
                guideIdOrPrompt.trim()
            }
            else -> "$targetDest travel guide"
        }
        launchYouTubeSearch(query)
    }

    private fun launchYouTubeSearch(query: String) {
        val encodedQuery = Uri.encode(query.trim())
        val searchWebUri = Uri.parse("https://www.youtube.com/results?search_query=$encodedQuery")

        // 1. First try launching YouTube application directly with search query
        try {
            val appIntent = Intent(Intent.ACTION_VIEW, searchWebUri).apply {
                setPackage("com.google.android.youtube")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(appIntent)
            return
        } catch (e: Exception) {
            // YouTube app not installed or unavailable
        }

        // 2. Try generic ACTION_SEARCH for YouTube
        try {
            val searchIntent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage("com.google.android.youtube")
                putExtra("query", query.trim())
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(searchIntent)
            return
        } catch (e: Exception) {
            // ignore
        }

        // 3. Fall back to web browser
        try {
            val webIntent = Intent(Intent.ACTION_VIEW, searchWebUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(webIntent)
        } catch (e: Exception) {
            Toast.makeText(this, "Could not open YouTube for: $query", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setWeatherLottieAnimation() {
        val lottie = findViewById<LottieAnimationView>(R.id.lottieWeatherIcon) ?: return
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val isDay = hour in 6..18
        
        val cond = weatherCondCode.lowercase()
        val animRes = when {
            cond.contains("rain") -> R.raw.weather_rain
            cond.contains("cloud") -> R.raw.weather_cloud
            cond.contains("snow") -> R.raw.weather_snow
            else -> if (isDay) R.raw.weather_day else R.raw.weather_night
        }
        lottie.setAnimation(animRes)
        lottie.playAnimation()
    }

    fun getDestinationName(): String = destinationName
    fun getDestinationImageUrl(): String? = destinationImageUrl
    fun getDestinationPrice(): String = destinationPrice

    private fun extractCoordinatesFromDoc(doc: com.google.firebase.firestore.DocumentSnapshot): Pair<Double, Double> {
        try {
            val rawGeo = doc.get("geoPoint") ?: doc.get("coordinates")
            when (rawGeo) {
                is com.google.firebase.firestore.GeoPoint -> return Pair(rawGeo.latitude, rawGeo.longitude)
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
            // Safe fallback
        }
        val locMap = doc.get("location") as? Map<*, *>
        if (locMap != null) {
            val lat = (locMap["latitude"] as? Number)?.toDouble() ?: 0.0
            val lng = (locMap["longitude"] as? Number)?.toDouble() ?: 0.0
            if (lat != 0.0 || lng != 0.0) return Pair(lat, lng)
        }
        return Pair(0.0, 0.0)
    }
    fun getDestinationCoordinates(): Pair<Double, Double> {
        if (destLat != null && destLng != null && destLat != 0.0 && destLng != 0.0 && destLat != 20.5937) {
            return Pair(destLat!!, destLng!!)
        }
        val entityLat = localDestinationEntity?.latitude ?: 0.0
        val entityLng = localDestinationEntity?.longitude ?: 0.0
        if (entityLat != 0.0 && entityLng != 0.0 && entityLat != 20.5937) {
            destLat = entityLat
            destLng = entityLng
            return Pair(entityLat, entityLng)
        }
        val known = getKnownCoordinates(destinationName)
        if (known.first != 20.5937) {
            destLat = known.first
            destLng = known.second
            return known
        }
        return known
    }

    private fun getKnownCoordinates(name: String): Pair<Double, Double> {
        val lower = name.lowercase().trim()
        return when {
            lower.contains("agra") -> Pair(27.1767, 78.0081)
            lower.contains("delhi") || lower.contains("new delhi") -> Pair(28.6139, 77.2090)
            lower.contains("mumbai") || lower.contains("bombay") -> Pair(19.0760, 72.8777)
            lower.contains("kolkata") || lower.contains("calcutta") -> Pair(22.5726, 88.3639)
            lower.contains("bangalore") || lower.contains("bengaluru") -> Pair(12.9716, 77.5946)
            lower.contains("hyderabad") -> Pair(17.3850, 78.4867)
            lower.contains("chennai") || lower.contains("madras") -> Pair(13.0827, 80.2707)
            lower.contains("varanasi") || lower.contains("banaras") || lower.contains("kashi") -> Pair(25.3176, 82.9739)
            lower.contains("amritsar") -> Pair(31.6340, 74.8723)
            lower.contains("rishikesh") -> Pair(30.0869, 78.2676)
            lower.contains("haridwar") -> Pair(29.9457, 78.1642)
            lower.contains("darjeeling") -> Pair(27.0410, 88.2663)
            lower.contains("gangtok") || lower.contains("sikkim") -> Pair(27.3389, 88.6065)
            lower.contains("shillong") || lower.contains("meghalaya") -> Pair(25.5788, 91.8933)
            lower.contains("cherrapunji") || lower.contains("sohra") -> Pair(25.2702, 91.7323)
            lower.contains("mysore") || lower.contains("mysuru") -> Pair(12.2958, 76.6394)
            lower.contains("ooty") || lower.contains("udhagamandalam") || lower.contains("nilgiri") -> Pair(11.4102, 76.6950)
            lower.contains("kodaikanal") -> Pair(10.2381, 77.4892)
            lower.contains("coorg") || lower.contains("kodagu") -> Pair(12.3375, 75.8069)
            lower.contains("wayanad") -> Pair(11.6854, 76.1320)
            lower.contains("goa") || lower.contains("panaji") -> Pair(15.2993, 74.1240)
            lower.contains("munnar") -> Pair(10.0889, 77.0595)
            lower.contains("alleppey") || lower.contains("alappuzha") -> Pair(9.4981, 76.3388)
            lower.contains("ladakh") || lower.contains("leh") || lower.contains("pangong") -> Pair(34.1526, 77.5771)
            lower.contains("manali") -> Pair(32.2432, 77.1892)
            lower.contains("shimla") -> Pair(31.1048, 77.1734)
            lower.contains("jaipur") -> Pair(26.9124, 75.7873)
            lower.contains("udaipur") -> Pair(24.5854, 73.7125)
            lower.contains("jaisalmer") -> Pair(26.9157, 70.9083)
            lower.contains("jodhpur") -> Pair(26.2389, 73.0243)
            lower.contains("hampi") -> Pair(15.3350, 76.4600)
            lower.contains("madurai") -> Pair(9.9252, 78.1198)
            lower.contains("puri") -> Pair(19.8135, 85.8312)
            lower.contains("bhubaneswar") -> Pair(20.2961, 85.8245)
            lower.contains("tirupati") -> Pair(13.6288, 79.4192)
            lower.contains("ayodhya") -> Pair(26.7922, 82.1998)
            lower.contains("agartala") -> Pair(23.8314, 91.2869)
            lower.contains("aizawl") -> Pair(23.7330, 92.7180)
            lower.contains("ahmedabad") -> Pair(23.0225, 72.5714)
            lower.contains("pune") -> Pair(18.5204, 73.8567)
            lower.contains("kochi") || lower.contains("cochin") -> Pair(9.9312, 76.2673)
            lower.contains("gokarna") -> Pair(14.5479, 74.3188)
            lower.contains("pondicherry") || lower.contains("puducherry") -> Pair(11.9416, 79.8083)
            lower.contains("varkala") -> Pair(8.7379, 76.7163)
            lower.contains("nainital") -> Pair(29.3919, 79.4542)
            lower.contains("kasol") -> Pair(32.0100, 77.3150)
            lower.contains("spiti") -> Pair(32.2461, 78.0349)
            lower.contains("andaman") || lower.contains("port blair") -> Pair(11.6234, 92.7265)
            else -> Pair(20.5937, 78.9629)
        }
    }
}

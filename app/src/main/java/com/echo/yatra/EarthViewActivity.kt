package com.echo.yatra

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.card.MaterialCardView

class EarthViewActivity : BaseActivity() {

    private lateinit var mapWebView: WebView
    private lateinit var mapTypeCard: MaterialCardView
    private lateinit var tvMapModeSubtitle: TextView
    private lateinit var tvLocationTitle: TextView

    private var destinationName: String? = null
    private var destinationLat: Double = 0.0
    private var destinationLng: Double = 0.0
    private var userLat: Double? = null
    private var userLng: Double? = null
    private var currentMode = "hybrid"
    private var isMapLoaded = false

    private val locationPermissionRequest = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        when {
            permissions.getOrDefault(Manifest.permission.ACCESS_FINE_LOCATION, false) ||
            permissions.getOrDefault(Manifest.permission.ACCESS_COARSE_LOCATION, false) -> {
                fetchCurrentUserLocation(moveCamera = true)
            }
            else -> {
                Toast.makeText(this, "Location permission denied", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_earth_view)

        applySystemBarInsets(findViewById(R.id.main))

        destinationName = intent.getStringExtra("DESTINATION_NAME")
        destinationLat = intent.getDoubleExtra("LATITUDE", 0.0)
        destinationLng = intent.getDoubleExtra("LONGITUDE", 0.0)

        initViews()
        setupBottomNav()
        setupMapWebView()
        checkLocationPermissionAndFetch()
    }

    private fun initViews() {
        mapWebView = findViewById(R.id.mapWebView)
        mapTypeCard = findViewById(R.id.mapTypeCard)
        tvMapModeSubtitle = findViewById(R.id.tvMapModeSubtitle)
        tvLocationTitle = findViewById(R.id.tvLocationTitle)

        if (!destinationName.isNullOrBlank()) {
            tvLocationTitle.text = destinationName
        }

        findViewById<ImageView>(R.id.ivBack).setOnClickListener {
            finish()
        }

        val btnLayerToggle = findViewById<FrameLayout>(R.id.btnLayerToggle)
        btnLayerToggle.setOnClickListener {
            mapTypeCard.visibility = if (mapTypeCard.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }

        findViewById<TextView>(R.id.btnSatelliteMode).setOnClickListener {
            setMapMode("satellite", getString(R.string.satellite_map))
        }

        findViewById<TextView>(R.id.btnHybridMode).setOnClickListener {
            setMapMode("hybrid", getString(R.string.hybrid_map))
        }

        findViewById<TextView>(R.id.btnNormalMode).setOnClickListener {
            setMapMode("normal", getString(R.string.standard_map))
        }

        findViewById<TextView>(R.id.btnTerrainMode).setOnClickListener {
            setMapMode("terrain", getString(R.string.terrain_map))
        }

        findViewById<FrameLayout>(R.id.btnQuickSatellite).setOnClickListener {
            if (currentMode == "satellite" || currentMode == "hybrid") {
                setMapMode("normal", getString(R.string.standard_map))
            } else {
                setMapMode("hybrid", getString(R.string.hybrid_map))
            }
        }

        // My Location Button
        findViewById<FrameLayout>(R.id.btnMyLocation).setOnClickListener {
            if (hasLocationPermission()) {
                fetchCurrentUserLocation(moveCamera = true)
            } else {
                locationPermissionRequest.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
        }

        findViewById<FrameLayout>(R.id.btnTilt3D).setOnClickListener {
            mapWebView.evaluateJavascript("toggle3D();", null)
        }

        findViewById<FrameLayout>(R.id.btnZoomIn).setOnClickListener {
            mapWebView.evaluateJavascript("zoomIn();", null)
        }

        findViewById<FrameLayout>(R.id.btnZoomOut).setOnClickListener {
            mapWebView.evaluateJavascript("zoomOut();", null)
        }
    }

    private fun setupBottomNav() {
        NavigationUtils.setupBottomNavigation(this, findViewById(R.id.main))
        findViewById<ImageView>(R.id.ivLocation)?.setColorFilter(Color.parseColor("#EBB207"))
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    private fun checkLocationPermissionAndFetch() {
        if (hasLocationPermission()) {
            fetchCurrentUserLocation(moveCamera = destinationLat == 0.0)
        } else {
            locationPermissionRequest.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun fetchCurrentUserLocation(moveCamera: Boolean) {
        try {
            val locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val providers = locationManager.getProviders(true)
            var bestLocation: Location? = null

            for (provider in providers) {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    val location = locationManager.getLastKnownLocation(provider) ?: continue
                    if (bestLocation == null || location.accuracy < bestLocation.accuracy) {
                        bestLocation = location
                    }
                }
            }

            bestLocation?.let { loc ->
                userLat = loc.latitude
                userLng = loc.longitude
                if (isMapLoaded) {
                    mapWebView.evaluateJavascript("setUserLocation(${loc.latitude}, ${loc.longitude}, $moveCamera);", null)
                }
            }

            // Also request single update for fresh coordinates
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                val singleListener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        userLat = location.latitude
                        userLng = location.longitude
                        if (isMapLoaded) {
                            mapWebView.evaluateJavascript("setUserLocation(${location.latitude}, ${location.longitude}, $moveCamera);", null)
                        }
                        locationManager.removeUpdates(this)
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                }
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 10f, singleListener)
                locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 1000L, 10f, singleListener)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupMapWebView() {
        val webSettings: WebSettings = mapWebView.settings
        webSettings.javaScriptEnabled = true
        webSettings.domStorageEnabled = true
        webSettings.loadWithOverviewMode = true
        webSettings.useWideViewPort = true
        webSettings.setSupportZoom(true)
        webSettings.builtInZoomControls = false
        webSettings.displayZoomControls = false
        webSettings.cacheMode = WebSettings.LOAD_DEFAULT

        mapWebView.setBackgroundColor(Color.parseColor("#0B1D1C"))
        mapWebView.webChromeClient = WebChromeClient()
        mapWebView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                isMapLoaded = true
                if (destinationLat != 0.0 && destinationLng != 0.0) {
                    val safeTitle = (destinationName ?: "Destination").replace("'", "\\'")
                    mapWebView.evaluateJavascript("setLocation($destinationLat, $destinationLng, '$safeTitle');", null)
                }

                userLat?.let { uLat ->
                    userLng?.let { uLng ->
                        val shouldMove = destinationLat == 0.0
                        mapWebView.evaluateJavascript("setUserLocation($uLat, $uLng, $shouldMove);", null)
                    }
                }
            }
        }

        val htmlContent = getMapHtml()
        mapWebView.loadDataWithBaseURL("https://server.arcgisonline.com", htmlContent, "text/html", "UTF-8", null)
    }

    private fun setMapMode(type: String, name: String) {
        currentMode = type
        tvMapModeSubtitle.text = name
        mapTypeCard.visibility = View.GONE
        mapWebView.evaluateJavascript("setMapType('$type');", null)
    }

    private fun getMapHtml(): String {
        val initialLat = if (destinationLat != 0.0) destinationLat else 20.5937
        val initialLng = if (destinationLng != 0.0) destinationLng else 78.9629
        val initialZoom = if (destinationLat != 0.0) 14 else 5

        return """
            <!DOCTYPE html>
            <html>
            <head>
                <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
                <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
                <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
                <style>
                    html, body, #map {
                        height: 100%;
                        width: 100%;
                        margin: 0;
                        padding: 0;
                        background: #0b1d1c;
                        overflow: hidden;
                    }
                    .leaflet-control-attribution, .leaflet-control-zoom {
                        display: none !important;
                    }
                    .custom-popup .leaflet-popup-content-wrapper {
                        background: #112826;
                        color: #ffffff;
                        border-radius: 12px;
                        border: 1px solid rgba(255,255,255,0.2);
                        box-shadow: 0 4px 20px rgba(0,0,0,0.5);
                    }
                    .custom-popup .leaflet-popup-tip {
                        background: #112826;
                    }
                    .pulse-circle {
                        animation: pulse 2s infinite;
                    }
                    @keyframes pulse {
                        0% { opacity: 0.6; transform: scale(0.95); }
                        50% { opacity: 0.2; transform: scale(1.15); }
                        100% { opacity: 0.6; transform: scale(0.95); }
                    }
                </style>
            </head>
            <body>
                <div id="map"></div>
                <script>
                    var satelliteLayer = L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}', {
                        maxZoom: 19,
                        attribution: 'Esri'
                    });
                    
                    var labelsLayer = L.tileLayer('https://{s}.basemaps.cartocdn.com/light_only_labels/{z}/{x}/{y}{r}.png', {
                        maxZoom: 19,
                        subdomains: 'abcd'
                    });
                    
                    var normalLayer = L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
                        maxZoom: 19
                    });
                    
                    var terrainLayer = L.tileLayer('https://{s}.tile.opentopomap.org/{z}/{x}/{y}.png', {
                        maxZoom: 17
                    });

                    var map = L.map('map', {
                        center: [$initialLat, $initialLng],
                        zoom: $initialZoom,
                        layers: [satelliteLayer, labelsLayer],
                        zoomControl: false
                    });

                    var destinationMarker = null;
                    var userMarker = null;
                    var userPulseCircle = null;

                    function setLocation(lat, lng, title) {
                        if (destinationMarker) {
                            map.removeLayer(destinationMarker);
                        }
                        map.setView([lat, lng], 15, { animate: true });
                        destinationMarker = L.marker([lat, lng]).addTo(map)
                            .bindPopup("<div style='font-size:14px; font-weight:bold; color:#FFC833;'>📍 " + title + "</div>", { className: 'custom-popup' })
                            .openPopup();
                    }

                    function setUserLocation(lat, lng, moveCamera) {
                        if (userMarker) map.removeLayer(userMarker);
                        if (userPulseCircle) map.removeLayer(userPulseCircle);

                        // Glowing outer pulsating yellow circle
                        userPulseCircle = L.circle([lat, lng], {
                            radius: 120,
                            color: '#FFC833',
                            fillColor: '#FFC833',
                            fillOpacity: 0.25,
                            weight: 2
                        }).addTo(map);

                        // Solid bright yellow location dot
                        userMarker = L.circleMarker([lat, lng], {
                            radius: 9,
                            color: '#FFFFFF',
                            weight: 3,
                            fillColor: '#FFC833',
                            fillOpacity: 1.0
                        }).addTo(map)
                        .bindPopup("<div style='font-size:14px; font-weight:bold; color:#FFC833;'>🟡 You are here</div>", { className: 'custom-popup' });

                        if (moveCamera) {
                            map.setView([lat, lng], 16, { animate: true });
                            userMarker.openPopup();
                        }
                    }

                    function setMapType(type) {
                        map.eachLayer(function(layer) {
                            if (layer !== destinationMarker && layer !== userMarker && layer !== userPulseCircle) {
                                map.removeLayer(layer);
                            }
                        });
                        
                        if (type === 'satellite') {
                            satelliteLayer.addTo(map);
                        } else if (type === 'hybrid') {
                            satelliteLayer.addTo(map);
                            labelsLayer.addTo(map);
                        } else if (type === 'terrain') {
                            terrainLayer.addTo(map);
                        } else {
                            normalLayer.addTo(map);
                        }
                        
                        if (destinationMarker) destinationMarker.addTo(map);
                        if (userPulseCircle) userPulseCircle.addTo(map);
                        if (userMarker) userMarker.addTo(map);
                    }

                    function zoomIn() {
                        map.zoomIn();
                    }

                    function zoomOut() {
                        map.zoomOut();
                    }

                    var is3D = false;
                    function toggle3D() {
                        var el = document.getElementById('map');
                        is3D = !is3D;
                        if (is3D) {
                            el.style.transform = 'perspective(900px) rotateX(28deg)';
                            el.style.transition = 'transform 0.4s cubic-bezier(0.25, 1, 0.5, 1)';
                        } else {
                            el.style.transform = 'none';
                            el.style.transition = 'transform 0.4s cubic-bezier(0.25, 1, 0.5, 1)';
                        }
                    }
                </script>
            </body>
            </html>
        """.trimIndent()
    }
}
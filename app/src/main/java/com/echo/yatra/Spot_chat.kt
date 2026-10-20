package com.echo.yatra

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.echo.yatra.adapter.ChatAdapter
import com.echo.yatra.adapter.ImagePagerAdapter
import com.echo.yatra.model.SpotChatRequest
import com.echo.yatra.model.SpotChatResponse
import com.echo.yatra.network.RetrofitClient
import com.echo.yatra.network.SpotApi
import com.echo.yatra.security.LocationCryptoManager
import com.echo.yatra.security.SecureLocationManager
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import com.echo.yatra.ai.OfflineSpotEngine
import com.echo.yatra.ai.QuickSuggestionChip
import com.echo.yatra.ai.SpotModeManager
import com.echo.yatra.ai.SpotSuggestionEngine
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.io.InputStream
import java.nio.charset.Charset

class Spot_chat : BaseActivity() {

    private lateinit var chatRecyclerView: RecyclerView
    private lateinit var etMessage: EditText
    private lateinit var btnSend: FloatingActionButton
    private lateinit var btnBack: ImageButton
    private lateinit var tvStatus: TextView
    private lateinit var btnLocationSecure: ImageButton
    private lateinit var btnTranslateChat: ImageButton
    private var currentChatLang: String = "en"
    private lateinit var hsvQuickChips: HorizontalScrollView
    private lateinit var llQuickChips: LinearLayout
    private val LOCATION_PERMISSION_REQUEST_CODE = 2001

    private lateinit var fullScreenPreview: View
    private lateinit var viewPagerFullImage: ViewPager2
    private lateinit var btnClosePreview: ImageButton

    private lateinit var adapter: ChatAdapter
    private val messageList = mutableListOf<Message>()
    private var spotData: JSONObject? = null

    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    private val spotModeListener: (Boolean) -> Unit = {
        applySpotTheme()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_spot_chat)

        loadSpotData()

        chatRecyclerView = findViewById(R.id.chatRecyclerView)
        etMessage = findViewById(R.id.etMessage)
        btnSend = findViewById(R.id.btnSend)
        btnBack = findViewById(R.id.btnBack)
        tvStatus = findViewById(R.id.tvStatus)
        tvStatus.setOnClickListener {
            val toggleResult = SpotModeManager.toggleManualModeWithResult(this)
            applySpotTheme()
            if (toggleResult.couldNotSwitchOnlineDueToNoInternet) {
                Toast.makeText(this, "No internet. Spot stays in Offline Mode", Toast.LENGTH_SHORT).show()
            } else if (toggleResult.isOffline) {
                Toast.makeText(this, "Switched to Spot Offline", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Switched to Spot Online", Toast.LENGTH_SHORT).show()
            }
        }
        val btnHistory: ImageButton = findViewById(R.id.btnHistory)
        
        btnHistory.setOnClickListener {
            startActivity(Intent(this, SpotChatHistoryActivity::class.java))
        }

        btnTranslateChat = findViewById(R.id.btnTranslateChat)
        btnTranslateChat.setOnClickListener {
            showChatLanguageSelectionDialog()
        }

        fullScreenPreview = findViewById(R.id.fullScreenPreview)
        viewPagerFullImage = findViewById(R.id.viewPagerFullImage)
        btnClosePreview = findViewById(R.id.btnClosePreview)

        btnClosePreview.setOnClickListener {
            fullScreenPreview.visibility = View.GONE
        }

        applySystemBarInsets(findViewById(R.id.main), applyIme = true)

        hsvQuickChips = findViewById(R.id.hsvQuickChips)
        llQuickChips = findViewById(R.id.llQuickChips)
        btnLocationSecure = findViewById(R.id.btnLocationSecure)

        btnLocationSecure.setOnClickListener {
            handleLocationToggleClick()
        }

        val destIntent = intent.getStringExtra("DESTINATION_NAME")
        if (!destIntent.isNullOrBlank()) {
            OfflineSpotEngine.activeDestinationName = destIntent
        } else {
            OfflineSpotEngine.clearMemory()
        }

        setupRecyclerView()
        applySpotTheme()
        refreshQuickChips()
        updateLocationButtonUi()
        SpotModeManager.addListener(spotModeListener)

        lifecycleScope.launch {
            if (SecureLocationManager.hasLocationPermission(this@Spot_chat) &&
                SecureLocationManager.isLocationSharingEnabled(this@Spot_chat)) {
                SecureLocationManager.getSecureLocationPayload(applicationContext)
                updateLocationButtonUi()
                refreshQuickChips()
            }
        }

        val isOffline = SpotModeManager.isOfflineMode(this)
        if (isOffline) {
            addMessage(
                Message(
                    text = "Hello! I'm SPOT, running 100% offline on your device processor. ⚡\n\nAsk me for packing lists, place guides, emergency SOS, or travel tips!",
                    isSentByMe = false
                )
            )
        } else {
            addMessage(Message("Hello! I'm SPOT. Your travel companion!", false))
        }

        btnSend.setOnClickListener {
            val text = etMessage.text.toString().trim()
            if (text.isNotEmpty()) {
                handleUserQuery(text)
            }
        }

        btnBack.setOnClickListener { finish() }
        
        // Handle automated prompt from intent
        val initialPrompt = intent.getStringExtra("INITIAL_PROMPT")
        if (!initialPrompt.isNullOrEmpty()) {
            handleUserQuery(initialPrompt)
        }
    }

    private fun setupRecyclerView() {
        adapter = ChatAdapter(
            messages = messageList,
            onImageClick = { selectedUrl, allUrls ->
                showFullScreenImages(selectedUrl, allUrls)
            },
            onSaveClick = { message, isSaved ->
                handleSaveChat(message, isSaved)
            }
        )
        chatRecyclerView.layoutManager =
            LinearLayoutManager(this).apply { stackFromEnd = true }
        chatRecyclerView.adapter = adapter
    }

    private fun handleSaveChat(message: Message, isSaved: Boolean) {
        val user = auth.currentUser
        val userId = user?.uid ?: getGuestUserId()

        val db = FirebaseFirestore.getInstance()
        val destination = intent.getStringExtra("DESTINATION_NAME")
            ?: message.destination
            ?: OfflineSpotEngine.activeDestinationName
            ?: "Travel Guide"

        if (isSaved) {
            val docRef = db.collection("spot_ai_chats").document()
            val generatedId = docRef.id
            message.chatId = generatedId
            message.isSaved = true

            val now = System.currentTimeMillis()
            val isOffline = SpotModeManager.isOfflineMode(this)
            val chatData = hashMapOf(
                "userId" to userId,
                "destination" to (destination ?: "Travel Guide"),
                "userMessage" to (message.userMessage ?: "Hello SPOT"),
                "spotResponse" to message.text,
                "mode" to (if (isOffline) "offline" else "online"),
                "timestampMs" to now,
                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
            )

            docRef.set(chatData)
                .addOnSuccessListener {
                    Toast.makeText(this@Spot_chat, "Chat saved to history", Toast.LENGTH_SHORT).show()
                    adapter.notifyDataSetChanged()
                }
                .addOnFailureListener { e ->
                    e.printStackTrace()
                    message.isSaved = false
                    message.chatId = null
                    adapter.notifyDataSetChanged()
                    Toast.makeText(this@Spot_chat, "Failed to save: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
        } else {
            val chatId = message.chatId
            if (chatId != null) {
                db.collection("spot_ai_chats").document(chatId)
                    .delete()
                    .addOnSuccessListener {
                        message.chatId = null
                        message.isSaved = false
                        adapter.notifyDataSetChanged()
                        Toast.makeText(this@Spot_chat, "Chat removed from history", Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener { e ->
                        e.printStackTrace()
                        message.isSaved = true
                        adapter.notifyDataSetChanged()
                        Toast.makeText(this@Spot_chat, "Failed to unsave: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                    }
            } else {
                message.isSaved = false
                adapter.notifyDataSetChanged()
            }
        }
    }

    private fun showFullScreenImages(selectedUrl: String, allUrls: List<String>) {
        val pagerAdapter = ImagePagerAdapter(allUrls)
        viewPagerFullImage.adapter = pagerAdapter

        val index = allUrls.indexOf(selectedUrl)
        if (index >= 0) {
            viewPagerFullImage.setCurrentItem(index, false)
        }

        fullScreenPreview.visibility = View.VISIBLE
    }

    private fun loadSpotData() {
        try {
            val inputStream: InputStream = resources.openRawResource(R.raw.spot_ai)
            val size = inputStream.available()
            val buffer = ByteArray(size)
            inputStream.read(buffer)
            inputStream.close()
            spotData = JSONObject(String(buffer, Charset.forName("UTF-8")))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onResume() {
        super.onResume()
        applySpotTheme()
    }

    override fun onDestroy() {
        super.onDestroy()
        SpotModeManager.removeListener(spotModeListener)
        OfflineSpotEngine.clearMemory()
    }

    private fun showChatLanguageSelectionDialog() {
        val languages = com.echo.yatra.utils.LocaleHelper.SUPPORTED_LANGUAGES
        val items = languages.map { lang ->
            if (lang.code == "en") {
                getString(R.string.original_english)
            } else {
                "${lang.nativeName} (${lang.englishName})"
            }
        }.toTypedArray()

        val checkedIndex = languages.indexOfFirst { it.code == currentChatLang }.coerceAtLeast(0)

        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(getString(R.string.choose_translation_language))
            .setSingleChoiceItems(items, checkedIndex) { dialog, which ->
                val selected = languages[which]
                dialog.dismiss()
                applyChatLanguage(selected.code, selected.nativeName)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun applyChatLanguage(targetLang: String, nativeName: String) {
        currentChatLang = targetLang
        if (targetLang == "en") {
            for (msg in messageList) {
                msg.text = msg.originalText
            }
            adapter.notifyDataSetChanged()
            applySpotTheme()
            etMessage.hint = getString(R.string.ask_spot_hint)
            refreshQuickChips()
            Toast.makeText(this, "Restored chat to English", Toast.LENGTH_SHORT).show()
            return
        }

        Toast.makeText(this, "Translating SPOT to $nativeName...", Toast.LENGTH_SHORT).show()

        lifecycleScope.launch {
            for (msg in messageList) {
                if (msg.originalText.isNotBlank()) {
                    val res = com.echo.yatra.utils.TranslationHelper.translateText(
                        context = this@Spot_chat,
                        text = msg.originalText,
                        targetLang = targetLang
                    )
                    res.onSuccess { translated ->
                        msg.text = translated
                    }
                }
            }
            adapter.notifyDataSetChanged()

            val isOffline = SpotModeManager.isOfflineMode(this@Spot_chat)
            val baseStatus = if (isOffline) "Spot Offline • Local Memory" else "Spot Online • Live AI"
            val statusRes = com.echo.yatra.utils.TranslationHelper.translateText(
                context = this@Spot_chat,
                text = baseStatus,
                targetLang = targetLang
            )
            statusRes.onSuccess {
                tvStatus.text = it
            }

            val hintRes = com.echo.yatra.utils.TranslationHelper.translateText(
                context = this@Spot_chat,
                text = "Ask SPOT anything...",
                targetLang = targetLang
            )
            hintRes.onSuccess { etMessage.hint = it }

            refreshQuickChips()
        }
    }

    private fun renderQuickChips(chips: List<QuickSuggestionChip>) {
        llQuickChips.removeAllViews()
        val isOffline = SpotModeManager.isOfflineMode(this)
        if (!isOffline || chips.isEmpty()) {
            hsvQuickChips.visibility = View.GONE
            return
        }
        hsvQuickChips.visibility = View.VISIBLE
        val inflater = LayoutInflater.from(this)
        for (chip in chips) {
            val chipView = inflater.inflate(R.layout.item_spot_quick_chip, llQuickChips, false) as TextView
            chipView.text = chip.label
            chipView.setTextColor(Color.parseColor(chip.colorHex))

            if (currentChatLang != "en") {
                lifecycleScope.launch {
                    val res = com.echo.yatra.utils.TranslationHelper.translateText(
                        this@Spot_chat,
                        chip.label,
                        currentChatLang
                    )
                    res.onSuccess { chipView.text = it }
                }
            }

            chipView.setOnClickListener {
                handleUserQuery(chip.query)
            }
            llQuickChips.addView(chipView)
        }
        hsvQuickChips.post {
            hsvQuickChips.smoothScrollTo(0, 0)
        }
    }

    private fun refreshQuickChips(lastQuery: String? = null, lastResponse: String? = null) {
        if (!::llQuickChips.isInitialized) return
        val isOffline = SpotModeManager.isOfflineMode(this)
        if (!isOffline) {
            llQuickChips.removeAllViews()
            hsvQuickChips.visibility = View.GONE
            return
        }
        val currentDest = intent.getStringExtra("DESTINATION_NAME") ?: OfflineSpotEngine.activeDestinationName
        val locality = if (!isOffline && SecureLocationManager.isLocationSharingEnabled(this) && SecureLocationManager.hasLocationPermission(this)) {
            SecureLocationManager.getCachedPayload()?.locality
        } else null

        val suggestions = SpotSuggestionEngine.generateSuggestions(
            isOffline = isOffline,
            activeDestination = currentDest,
            lastUserQuery = lastQuery,
            lastResponse = lastResponse,
            currentLocality = locality
        )
        renderQuickChips(suggestions)
    }

    private fun handleLocationToggleClick() {
        if (!SecureLocationManager.hasLocationPermission(this)) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ),
                LOCATION_PERMISSION_REQUEST_CODE
            )
            return
        }

        val currentState = SecureLocationManager.isLocationSharingEnabled(this)
        val newState = !currentState
        SecureLocationManager.setLocationSharingEnabled(this, newState)

        if (newState) {
            Toast.makeText(this, "Encrypted Location Active (AES-256-GCM)", Toast.LENGTH_SHORT).show()
            lifecycleScope.launch {
                val payload = SecureLocationManager.getSecureLocationPayload(applicationContext)
                updateLocationButtonUi()
                refreshQuickChips()
                if (payload?.locality != null) {
                    Toast.makeText(this@Spot_chat, "Location locked: ${payload.locality}", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            Toast.makeText(this, "Location Sharing Paused", Toast.LENGTH_SHORT).show()
            updateLocationButtonUi()
            refreshQuickChips()
        }
    }

    private fun updateLocationButtonUi() {
        if (!::btnLocationSecure.isInitialized) return
        val isOffline = SpotModeManager.isOfflineMode(this)
        if (isOffline) {
            btnLocationSecure.visibility = View.GONE
            tvStatus.text = "Spot Offline • Local Memory"
            return
        }
        btnLocationSecure.visibility = View.VISIBLE
        val hasPermission = SecureLocationManager.hasLocationPermission(this)
        val isEnabled = SecureLocationManager.isLocationSharingEnabled(this)

        if (hasPermission && isEnabled) {
            btnLocationSecure.imageTintList = ColorStateList.valueOf(Color.parseColor("#34D399")) // Emerald active
            val cachedLoc = SecureLocationManager.getCachedPayload()?.locality
            val locLabel = if (!cachedLoc.isNullOrBlank()) " • $cachedLoc" else " • Location Active"
            tvStatus.text = "Spot Online$locLabel"
        } else {
            btnLocationSecure.imageTintList = ColorStateList.valueOf(Color.parseColor("#80FFFFFF")) // Dimmed
            tvStatus.text = "Spot Online • Live AI"
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == LOCATION_PERMISSION_REQUEST_CODE) {
            val granted = grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }
            if (granted) {
                SecureLocationManager.setLocationSharingEnabled(this, true)
                Toast.makeText(this, "Encrypted Location Access Granted", Toast.LENGTH_SHORT).show()
                lifecycleScope.launch {
                    SecureLocationManager.getSecureLocationPayload(applicationContext)
                    updateLocationButtonUi()
                    refreshQuickChips()
                }
            } else {
                Toast.makeText(this, "Location permission denied. SPOT will operate without live location.", Toast.LENGTH_SHORT).show()
                updateLocationButtonUi()
            }
        }
    }

    private fun applySpotTheme() {
        val isOffline = SpotModeManager.isOfflineMode(this)
        val mainView = findViewById<View>(R.id.main)

        if (isOffline) {
            mainView?.setBackgroundResource(R.drawable.bg_spot_chat_blue)
            btnSend.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#2979FF"))
            tvStatus.text = "Spot Offline • Local Memory"
            tvStatus.setTextColor(Color.parseColor("#38BDF8"))
            if (::adapter.isInitialized) {
                adapter.isOfflineMode = true
                adapter.notifyDataSetChanged()
            }
        } else {
            mainView?.setBackgroundResource(R.drawable.bg_spot_chat)
            btnSend.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#63D1CC"))
            tvStatus.text = "Spot Online • Live AI"
            tvStatus.setTextColor(Color.parseColor("#B3FFFFFF"))
            if (::adapter.isInitialized) {
                adapter.isOfflineMode = false
                adapter.notifyDataSetChanged()
            }
        }
        updateLocationButtonUi()
        if (::llQuickChips.isInitialized) {
            refreshQuickChips()
        }
    }

    private fun handleUserQuery(query: String) {
        addMessage(Message(query, true))
        etMessage.text.clear()
        btnSend.isEnabled = false

        // Extract and maintain active destination continuity across turns
        val extractedPlace = OfflineSpotEngine.extractCandidateLocation(query)
        if (extractedPlace != null) {
            intent.putExtra("DESTINATION_NAME", extractedPlace)
            OfflineSpotEngine.activeDestinationName = extractedPlace
        }

        val isOffline = SpotModeManager.isOfflineMode(this)
        val destination = intent.getStringExtra("DESTINATION_NAME") ?: OfflineSpotEngine.activeDestinationName

        if (isOffline) {
            tvStatus.text = "Spot Offline • Thinking..."
            lifecycleScope.launch {
                val offlineAnswer = OfflineSpotEngine.processQuery(applicationContext, query, destination)
                val currentPlace = OfflineSpotEngine.activeDestinationName ?: destination
                if (currentPlace != null) {
                    intent.putExtra("DESTINATION_NAME", currentPlace)
                }
                addOfflineMessage(query, offlineAnswer, currentPlace)
                refreshQuickChips(lastQuery = query, lastResponse = offlineAnswer)
                btnSend.isEnabled = true
                updateLocationButtonUi()
            }
            return
        }

        tvStatus.text = "Spot Online • Thinking..."

        lifecycleScope.launch {
            try {
                val user = auth.currentUser

                if (user == null) {
                    val offlineAnswer = OfflineSpotEngine.processQuery(applicationContext, query, destination)
                    val currentPlace = OfflineSpotEngine.activeDestinationName ?: destination
                    if (currentPlace != null) intent.putExtra("DESTINATION_NAME", currentPlace)
                    addOfflineMessage(query, offlineAnswer, currentPlace)
                    refreshQuickChips(lastQuery = query, lastResponse = offlineAnswer)
                    return@launch
                }

                // Fast token retrieval without blocking force-refresh
                val token = user.getIdToken(false).await().token

                if (token.isNullOrBlank()) {
                    val offlineAnswer = OfflineSpotEngine.processQuery(applicationContext, query, destination)
                    val currentPlace = OfflineSpotEngine.activeDestinationName ?: destination
                    if (currentPlace != null) intent.putExtra("DESTINATION_NAME", currentPlace)
                    addOfflineMessage(query, offlineAnswer, currentPlace)
                    refreshQuickChips(lastQuery = query, lastResponse = offlineAnswer)
                    return@launch
                }

                // Retrieve and encrypt live location securely if user enabled it
                var encryptedLocationPayload: String? = null
                var locLatitude: Double? = null
                var locLongitude: Double? = null
                var locLocality: String? = null

                if (SecureLocationManager.isLocationSharingEnabled(this@Spot_chat) &&
                    SecureLocationManager.hasLocationPermission(this@Spot_chat)) {
                    val secureLocation = SecureLocationManager.getSecureLocationPayload(applicationContext)
                    if (secureLocation != null) {
                        encryptedLocationPayload = LocationCryptoManager.encryptLocation(secureLocation)
                        locLatitude = secureLocation.latitude
                        locLongitude = secureLocation.longitude
                        locLocality = secureLocation.locality
                    }
                }

                val response = RetrofitClient.api.spotChat(
                    token = "Bearer $token",
                    request = SpotChatRequest(
                        message = query,
                        destination = destination,
                        encryptedLocation = encryptedLocationPayload,
                        latitude = locLatitude,
                        longitude = locLongitude,
                        locality = locLocality
                    )
                )

                if (response.isSuccessful) {
                    val body = response.body()

                    if (body?.success == true && !body.spotResponse.isNullOrBlank()) {
                        val spotResp = body.spotResponse
                        if (currentChatLang != "en") {
                            val trans = com.echo.yatra.utils.TranslationHelper.translateText(
                                context = this@Spot_chat,
                                text = spotResp,
                                targetLang = currentChatLang
                            )
                            val finalResp = trans.getOrDefault(spotResp)
                            addMessage(
                                Message(
                                    text = finalResp,
                                    isSentByMe = false,
                                    type = MessageType.TEXT,
                                    chatId = null,
                                    destination = destination,
                                    userMessage = query,
                                    isSaved = false,
                                    originalText = spotResp
                                )
                            )
                        } else {
                            addMessage(
                                Message(
                                    text = spotResp,
                                    isSentByMe = false,
                                    type = MessageType.TEXT,
                                    chatId = null,
                                    destination = destination,
                                    userMessage = query,
                                    isSaved = false,
                                    originalText = spotResp
                                )
                            )
                        }
                        refreshQuickChips(lastQuery = query, lastResponse = body.spotResponse)
                    } else {
                        val offlineAnswer = OfflineSpotEngine.processQuery(applicationContext, query, destination)
                        val currentPlace = OfflineSpotEngine.activeDestinationName ?: destination
                        if (currentPlace != null) intent.putExtra("DESTINATION_NAME", currentPlace)
                        addOfflineMessage(query, offlineAnswer, currentPlace)
                        refreshQuickChips(lastQuery = query, lastResponse = offlineAnswer)
                    }
                } else {
                    // Graceful fallback on HTTP error to offline engine
                    val offlineAnswer = OfflineSpotEngine.processQuery(applicationContext, query, destination)
                    val currentPlace = OfflineSpotEngine.activeDestinationName ?: destination
                    if (currentPlace != null) intent.putExtra("DESTINATION_NAME", currentPlace)
                    addOfflineMessage(
                        query,
                        "🌐 *(Cloud server unavailable — answered by On-Device SPOT Engine ⚡)*\n\n$offlineAnswer",
                        currentPlace
                    )
                    refreshQuickChips(lastQuery = query, lastResponse = offlineAnswer)
                }
            } catch (e: Exception) {
                e.printStackTrace()
                // Graceful fallback on network timeout/disconnection to offline engine
                val offlineAnswer = OfflineSpotEngine.processQuery(applicationContext, query, destination)
                val currentPlace = OfflineSpotEngine.activeDestinationName ?: destination
                if (currentPlace != null) intent.putExtra("DESTINATION_NAME", currentPlace)
                addOfflineMessage(
                    query,
                    "🌐 *(Cloud unreachable — answered by On-Device SPOT Engine ⚡)*\n\n$offlineAnswer",
                    currentPlace
                )
                refreshQuickChips(lastQuery = query, lastResponse = offlineAnswer)
            } finally {
                btnSend.isEnabled = true
                updateLocationButtonUi()
            }
        }
    }

    private fun addOfflineMessage(query: String, answerText: String, destination: String?) {
        if (currentChatLang != "en") {
            lifecycleScope.launch {
                val res = com.echo.yatra.utils.TranslationHelper.translateText(
                    context = this@Spot_chat,
                    text = answerText,
                    targetLang = currentChatLang
                )
                val finalText = res.getOrDefault(answerText)
                val message = Message(
                    text = finalText,
                    isSentByMe = false,
                    type = MessageType.TEXT,
                    destination = destination,
                    userMessage = query,
                    isSaved = false,
                    originalText = answerText
                )
                addMessage(message)
            }
        } else {
            val message = Message(
                text = answerText,
                isSentByMe = false,
                type = MessageType.TEXT,
                destination = destination,
                userMessage = query,
                isSaved = false,
                originalText = answerText
            )
            addMessage(message)
        }
    }

    private fun getGuestUserId(): String {
        val sp = getSharedPreferences("yatra_user_prefs", android.content.Context.MODE_PRIVATE)
        var guestId = sp.getString("guest_user_id", null)
        if (guestId == null) {
            guestId = "guest_" + java.util.UUID.randomUUID().toString()
            sp.edit().putString("guest_user_id", guestId).apply()
        }
        return guestId
    }

    private fun addMessage(message: Message) {
        messageList.add(message)
        adapter.notifyItemInserted(messageList.size - 1)
        chatRecyclerView.smoothScrollToPosition(messageList.size - 1)
    }

}

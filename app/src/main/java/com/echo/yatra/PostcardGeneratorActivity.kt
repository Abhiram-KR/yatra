package com.echo.yatra

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.cardview.widget.CardView
import androidx.core.content.FileProvider
import com.bumptech.glide.Glide
import com.echo.yatra.ai.OfflineSpotEngine
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PostcardGeneratorActivity : BaseActivity() {

    private lateinit var postcardCanvas: CardView
    private lateinit var ivPostcardPhoto: ImageView
    private lateinit var tvPostcardCity: TextView
    private lateinit var tvPostcardState: TextView
    private lateinit var tvPostcardDate: TextView
    private lateinit var tvStampDate: TextView
    private lateinit var tvCoordinates: TextView
    private lateinit var tvWeatherBadge: TextView
    private lateinit var tvCaptionStyleBadge: TextView
    private lateinit var etPostcardCaption: EditText

    private var destinationName: String = "Ooty"
    private var destinationLocation: String = "Tamil Nadu, India"
    private var imageUriStr: String? = null
    private var destLat: Double = 11.4102
    private var destLng: Double = 76.6950
    private var weatherTemp: String = "19°C"
    private var weatherCond: String = "Mist"

    private var currentStyleIndex: Int = 0
    private var currentLanguageCode: String = "en"

    private val photoPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            try {
                contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) {
                // Ignore if not supported
            }
            imageUriStr = it.toString()
            Glide.with(this).load(it).into(ivPostcardPhoto)
            Toast.makeText(this, "Photo updated! 📸", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_postcard_generator)

        applySystemBarInsets(findViewById(R.id.main))

        extractIntentData()
        initViews()
        populatePostcardData()
        generateNewCaption()
    }

    private fun extractIntentData() {
        destinationName = intent.getStringExtra("DESTINATION_NAME") ?: "Ooty"
        destinationLocation = intent.getStringExtra("DESTINATION_LOCATION") ?: "Tamil Nadu, India"
        imageUriStr = intent.getStringExtra("IMAGE_URI") ?: intent.getStringExtra("DESTINATION_IMAGE_URL")

        destLat = intent.getDoubleExtra("DEST_LAT", 11.4102)
        destLng = intent.getDoubleExtra("DEST_LNG", 76.6950)
        weatherTemp = intent.getStringExtra("WEATHER_TEMP") ?: "20°C"
        weatherCond = intent.getStringExtra("WEATHER_COND") ?: "Pleasant"
    }

    private fun initViews() {
        postcardCanvas = findViewById(R.id.postcardCanvas)
        ivPostcardPhoto = findViewById(R.id.ivPostcardPhoto)
        tvPostcardCity = findViewById(R.id.tvPostcardCity)
        tvPostcardState = findViewById(R.id.tvPostcardState)
        tvPostcardDate = findViewById(R.id.tvPostcardDate)
        tvStampDate = findViewById(R.id.tvStampDate)
        tvCoordinates = findViewById(R.id.tvCoordinates)
        tvWeatherBadge = findViewById(R.id.tvWeatherBadge)
        tvCaptionStyleBadge = findViewById(R.id.tvCaptionStyleBadge)
        etPostcardCaption = findViewById(R.id.etPostcardCaption)

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }

        // Change Photo triggers
        findViewById<View>(R.id.btnChangePhotoPill).setOnClickListener {
            photoPicker.launch("image/*")
        }
        ivPostcardPhoto.setOnClickListener {
            photoPicker.launch("image/*")
        }

        // Caption Shuffling
        findViewById<Button>(R.id.btnShuffleCaption).setOnClickListener {
            currentStyleIndex++
            generateNewCaption()
        }

        // Language Selection
        findViewById<Button>(R.id.btnLanguageStyle).setOnClickListener {
            showLanguageDialog()
        }

        // Share Story
        findViewById<Button>(R.id.btnSharePostcard).setOnClickListener {
            sharePostcard()
        }

        // Save to Gallery
        findViewById<Button>(R.id.btnSaveGallery).setOnClickListener {
            savePostcardToGallery()
        }
    }

    private fun populatePostcardData() {
        tvPostcardCity.text = destinationName
        tvPostcardState.text = destinationLocation

        val dateFull = SimpleDateFormat("dd MMMM yyyy", Locale.getDefault()).format(Date())
        val dateCompact = SimpleDateFormat("dd.MM.yy", Locale.getDefault()).format(Date())
        tvPostcardDate.text = dateFull
        tvStampDate.text = dateCompact

        if (destLat != 0.0 && destLng != 0.0) {
            val latStr = String.format(Locale.US, "%.2f° N", destLat)
            val lngStr = String.format(Locale.US, "%.2f° E", destLng)
            tvCoordinates.text = "📍 $latStr, $lngStr"
        } else {
            tvCoordinates.text = "📍 $destinationLocation"
        }

        tvWeatherBadge.text = "⛅ $weatherTemp $weatherCond"

        // Load Photo
        if (!imageUriStr.isNullOrBlank()) {
            Glide.with(this)
                .load(imageUriStr)
                .placeholder(R.drawable.placeholder)
                .error(R.drawable.placeholder)
                .into(ivPostcardPhoto)
        } else {
            ivPostcardPhoto.setImageResource(R.drawable.placeholder)
        }
    }

    private fun generateNewCaption() {
        val caption = OfflineSpotEngine.generatePostcardCaption(
            destination = destinationName,
            styleIndex = currentStyleIndex,
            language = currentLanguageCode
        )
        etPostcardCaption.setText(caption)

        val styleBadgeText = when (currentLanguageCode) {
            "ml" -> "✨ SPOT AI • MALAYALAM"
            "hi" -> "✨ SPOT AI • HINDI"
            "ta" -> "✨ SPOT AI • TAMIL"
            "kn" -> "✨ SPOT AI • KANNADA"
            else -> when (currentStyleIndex % 4) {
                0 -> "✨ SPOT AI • POETIC"
                1 -> "✨ SPOT AI • WITTY"
                2 -> "✨ SPOT AI • ADVENTURE"
                else -> "✨ SPOT AI • MINIMAL"
            }
        }
        tvCaptionStyleBadge.text = styleBadgeText
    }

    private fun showLanguageDialog() {
        val languages = arrayOf("English", "മലയാളം (Malayalam)", "हिन्दी (Hindi)", "தமிழ் (Tamil)", "ಕನ್ನಡ (Kannada)")
        val codes = arrayOf("en", "ml", "hi", "ta", "kn")

        AlertDialog.Builder(this)
            .setTitle("Select Caption Language")
            .setItems(languages) { _, which ->
                currentLanguageCode = codes[which]
                currentStyleIndex = 0
                generateNewCaption()
            }
            .show()
    }

    /**
     * Captures the postcard card layout into a crisp Bitmap.
     */
    private fun renderPostcardBitmap(): Bitmap? {
        return try {
            val width = postcardCanvas.width
            val height = postcardCanvas.height
            if (width <= 0 || height <= 0) return null

            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            postcardCanvas.draw(canvas)
            bitmap
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun sharePostcard() {
        val bitmap = renderPostcardBitmap()
        if (bitmap == null) {
            Toast.makeText(this, "Failed to render postcard image", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val cachePath = File(cacheDir, "postcards")
            if (!cachePath.exists()) cachePath.mkdirs()
            val file = File(cachePath, "yatra_postcard_${System.currentTimeMillis()}.png")
            val stream = FileOutputStream(file)
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            stream.flush()
            stream.close()

            val contentUri: Uri = FileProvider.getUriForFile(
                this,
                "${applicationContext.packageName}.fileprovider",
                file
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_TEXT, "${etPostcardCaption.text}\n\n#Yatra #$destinationName #Wanderlust")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            startActivity(Intent.createChooser(shareIntent, "Share Postcard to Instagram / WhatsApp"))
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Error sharing postcard: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun savePostcardToGallery() {
        val bitmap = renderPostcardBitmap()
        if (bitmap == null) {
            Toast.makeText(this, "Failed to render postcard", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val filename = "Yatra_Postcard_${System.currentTimeMillis()}.jpg"
            var fos: OutputStream? = null

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                    put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Yatra")
                }
                val imageUri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                if (imageUri != null) {
                    fos = contentResolver.openOutputStream(imageUri)
                }
            } else {
                val imagesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES).toString() + "/Yatra"
                val file = File(imagesDir)
                if (!file.exists()) file.mkdir()
                val image = File(imagesDir, filename)
                fos = FileOutputStream(image)
            }

            fos?.use {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)
                Toast.makeText(this, "Postcard saved to Gallery! 📸", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Failed to save to gallery: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }
}

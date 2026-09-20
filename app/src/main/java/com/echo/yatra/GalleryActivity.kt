package com.echo.yatra

import android.app.Dialog
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

data class LocalTripPhoto(
    val filePath: String,
    val dateAdded: String
)

class GalleryActivity : BaseActivity() {

    private lateinit var rvGallery: RecyclerView
    private lateinit var llEmptyState: LinearLayout
    private lateinit var adapter: GalleryAdapter
    private val photoList = mutableListOf<LocalTripPhoto>()

    private val selectImagesLauncher = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri>? ->
        if (!uris.isNullOrEmpty()) {
            saveSelectedPhotos(uris)
        }
    }

    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            saveCameraPhoto(bitmap)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_gallery)

        applySystemBarInsets(findViewById(R.id.main))

        findViewById<ImageView>(R.id.ivBack).setOnClickListener {
            finish()
        }

        findViewById<View>(R.id.btnAddPhoto).setOnClickListener {
            selectImagesLauncher.launch("image/*")
        }

        findViewById<View>(R.id.btnCameraPhoto)?.setOnClickListener {
            takePictureLauncher.launch(null)
        }

        rvGallery = findViewById(R.id.rvGallery)
        llEmptyState = findViewById(R.id.llEmptyState)

        rvGallery.layoutManager = GridLayoutManager(this, 2)
        adapter = GalleryAdapter(
            photoList,
            onPhotoClick = { photo -> showFullImageDialog(photo) },
            onDeleteClick = { photoToDelete -> deletePhoto(photoToDelete) }
        )
        rvGallery.adapter = adapter

        NavigationUtils.setupBottomNavigation(this, findViewById(R.id.main))
        loadSavedPhotos()
    }

    private fun loadSavedPhotos() {
        photoList.clear()
        val albumDir = File(filesDir, "trip_album")
        if (albumDir.exists() && albumDir.isDirectory) {
            val files = albumDir.listFiles { file -> file.extension.lowercase() in listOf("jpg", "jpeg", "png") }
            if (files != null) {
                val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                files.sortedByDescending { it.lastModified() }.forEach { file ->
                    val date = sdf.format(Date(file.lastModified()))
                    photoList.add(LocalTripPhoto(file.absolutePath, date))
                }
            }
        }
        updateUi()
    }

    private fun saveSelectedPhotos(uris: List<Uri>) {
        val albumDir = File(filesDir, "trip_album")
        if (!albumDir.exists()) {
            albumDir.mkdirs()
        }

        var savedCount = 0
        val sdf = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())

        for (uri in uris) {
            try {
                contentResolver.openInputStream(uri)?.use { inputStream ->
                    val timeStamp = sdf.format(Date()) + "_" + (100..999).random()
                    val targetFile = File(albumDir, "TRIP_$timeStamp.jpg")
                    FileOutputStream(targetFile).use { outputStream ->
                        inputStream.copyTo(outputStream)
                    }
                    savedCount++
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        if (savedCount > 0) {
            Toast.makeText(this, "Saved $savedCount photos to Trip Album!", Toast.LENGTH_SHORT).show()
            loadSavedPhotos()
        }
    }

    private fun saveCameraPhoto(bitmap: android.graphics.Bitmap) {
        val albumDir = File(filesDir, "trip_album")
        if (!albumDir.exists()) {
            albumDir.mkdirs()
        }
        val sdf = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
        val timeStamp = sdf.format(Date()) + "_" + (100..999).random()
        val targetFile = File(albumDir, "TRIP_CAM_$timeStamp.jpg")

        try {
            FileOutputStream(targetFile).use { out ->
                bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, out)
            }
            Toast.makeText(this, "Photo snapped & saved to Album! 📸", Toast.LENGTH_SHORT).show()
            loadSavedPhotos()
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Failed to save camera photo", Toast.LENGTH_SHORT).show()
        }
    }

    private fun deletePhoto(photo: LocalTripPhoto) {
        val file = File(photo.filePath)
        if (file.exists() && file.delete()) {
            val index = photoList.indexOf(photo)
            if (index != -1) {
                photoList.removeAt(index)
                adapter.notifyItemRemoved(index)
                updateUi()
                Toast.makeText(this, "Photo deleted from album", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showFullImageDialog(photo: LocalTripPhoto) {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_full_image_preview)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

        val ivFull = dialog.findViewById<ImageView>(R.id.ivFullImage)
        val tvDate = dialog.findViewById<TextView>(R.id.tvFullImageDate)
        val btnClose = dialog.findViewById<ImageView>(R.id.btnCloseFullImage)
        val btnShare = dialog.findViewById<ImageView>(R.id.btnShareFullImage)

        val bitmap = BitmapFactory.decodeFile(photo.filePath)
        ivFull.setImageBitmap(bitmap)
        tvDate.text = "Captured: ${photo.dateAdded}"

        btnShare?.setOnClickListener {
            try {
                val file = File(photo.filePath)
                val uri = androidx.core.content.FileProvider.getUriForFile(
                    this,
                    "${applicationContext.packageName}.provider",
                    file
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/jpeg"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(shareIntent, "Share Trip Memory"))
            } catch (e: Exception) {
                Toast.makeText(this, "Photo saved at: ${photo.filePath}", Toast.LENGTH_SHORT).show()
            }
        }

        btnClose.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun updateUi() {
        val tvCount = findViewById<TextView>(R.id.tvPhotoCount)
        if (photoList.isEmpty()) {
            llEmptyState.visibility = View.VISIBLE
            rvGallery.visibility = View.GONE
            tvCount?.text = "No memories saved yet"
        } else {
            llEmptyState.visibility = View.GONE
            rvGallery.visibility = View.VISIBLE
            tvCount?.text = "${photoList.size} Memories Saved 📸"
            adapter.notifyDataSetChanged()
        }
    }

    class GalleryAdapter(
        private val list: List<LocalTripPhoto>,
        private val onPhotoClick: (LocalTripPhoto) -> Unit,
        private val onDeleteClick: (LocalTripPhoto) -> Unit
    ) : RecyclerView.Adapter<GalleryAdapter.ViewHolder>() {

        class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val ivPhoto: ImageView = view.findViewById(R.id.ivPhoto)
            val tvDate: TextView = view.findViewById(R.id.tvDate)
            val btnDelete: ImageView = view.findViewById(R.id.btnDeletePhoto)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_gallery_photo, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = list[position]
            val bitmap = BitmapFactory.decodeFile(item.filePath)
            holder.ivPhoto.setImageBitmap(bitmap)
            holder.tvDate.text = item.dateAdded

            holder.itemView.setOnClickListener {
                onPhotoClick(item)
            }

            holder.btnDelete.setOnClickListener {
                onDeleteClick(item)
            }
        }

        override fun getItemCount() = list.size
    }
}

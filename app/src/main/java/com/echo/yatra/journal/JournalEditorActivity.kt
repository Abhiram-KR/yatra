package com.echo.yatra.journal

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.echo.yatra.BaseActivity
import com.echo.yatra.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class JournalEditorActivity : BaseActivity() {

    private var currentEntryId: Long = 0
    private var currentEntry = JournalEntry()
    private var blocks = mutableListOf<JournalBlock>()
    private lateinit var adapter: JournalBlockAdapter

    private lateinit var ivCover: ImageView
    private lateinit var tvAddCover: TextView
    private lateinit var etTitle: EditText
    private lateinit var tvMoodPicker: TextView
    private lateinit var tvDate: TextView
    private lateinit var etDestination: EditText
    private lateinit var rvBlocks: RecyclerView

    private var currentImageBlockIndex = -1

    private val coverImagePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            currentEntry.coverImageUri = it.toString()
            Glide.with(this).load(it).into(ivCover)
            tvAddCover.visibility = View.GONE
        }
    }

    private val blockImagePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (currentImageBlockIndex in blocks.indices) {
                blocks[currentImageBlockIndex].imageUri = it.toString()
                adapter.notifyItemChanged(currentImageBlockIndex)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_journal_editor)

        applySystemBarInsets(findViewById(R.id.main), applyIme = true)

        currentEntryId = intent.getLongExtra("JOURNAL_ID", 0L)

        initViews()
        setupAddButtons()

        if (currentEntryId > 0) {
            loadEntry(currentEntryId)
        } else {
            blocks.add(JournalBlock.text())
            adapter.notifyDataSetChanged()
            updateDateLabel()
        }
    }

    private fun initViews() {
        ivCover = findViewById(R.id.ivCover)
        tvAddCover = findViewById(R.id.tvAddCover)
        etTitle = findViewById(R.id.etTitle)
        tvMoodPicker = findViewById(R.id.tvMoodPicker)
        tvDate = findViewById(R.id.tvDate)
        etDestination = findViewById(R.id.etDestination)
        rvBlocks = findViewById(R.id.rvBlocks)

        findViewById<View>(R.id.ivBack).setOnClickListener { finish() }
        findViewById<View>(R.id.btnSaveJournal).setOnClickListener { saveEntry() }
        findViewById<View>(R.id.coverFrame).setOnClickListener { coverImagePicker.launch("image/*") }

        findViewById<View>(R.id.btnGeneratePostcard).setOnClickListener {
            val destination = etDestination.text.toString().trim().ifBlank {
                etTitle.text.toString().trim().ifBlank { "My Journey" }
            }
            val photoUri = currentEntry.coverImageUri.takeIf { it.isNotBlank() }
                ?: blocks.firstOrNull { it.type == BlockType.IMAGE && it.imageUri.isNotBlank() }?.imageUri

            val intent = Intent(this, com.echo.yatra.PostcardGeneratorActivity::class.java).apply {
                putExtra("DESTINATION_NAME", destination)
                putExtra("DESTINATION_LOCATION", destination)
                if (!photoUri.isNullOrBlank()) {
                    putExtra("IMAGE_URI", photoUri)
                }
            }
            startActivity(intent)
        }

        tvMoodPicker.setOnClickListener { showMoodPicker() }

        adapter = JournalBlockAdapter(
            blocks,
            onImageClick = { pos ->
                currentImageBlockIndex = pos
                blockImagePicker.launch("image/*")
            },
            onLocationClick = { pos ->
                if (pos in blocks.indices) {
                    if (blocks[pos].type == BlockType.TEXT) {
                        showLinkDialog(pos)
                    } else {
                        showLocationDialog(pos)
                    }
                }
            },
            onDeleteBlock = { pos ->
                if (pos in blocks.indices) {
                    blocks.removeAt(pos)
                    adapter.notifyItemRemoved(pos)
                    adapter.notifyItemRangeChanged(pos, blocks.size - pos)
                }
            }
        )
        rvBlocks.layoutManager = LinearLayoutManager(this)
        rvBlocks.adapter = adapter
    }

    private fun setupAddButtons() {
        findViewById<View>(R.id.btnAddText).setOnClickListener { addBlock(JournalBlock.text()) }
        findViewById<View>(R.id.btnAddImage).setOnClickListener { addBlock(JournalBlock.image("")) }
        findViewById<View>(R.id.btnAddCheckbox).setOnClickListener { addBlock(JournalBlock.checkbox("")) }
        findViewById<View>(R.id.btnAddSticker).setOnClickListener { showStickerPicker() }
        findViewById<View>(R.id.btnAddLocation).setOnClickListener { addBlock(JournalBlock.location("", "")) }
    }

    private fun addBlock(block: JournalBlock) {
        blocks.add(block)
        adapter.notifyItemInserted(blocks.size - 1)
        rvBlocks.scrollToPosition(blocks.size - 1)
    }

    private fun loadEntry(id: Long) {
        lifecycleScope.launch {
            val db = JournalDatabase.getInstance(this@JournalEditorActivity)
            val entry = withContext(Dispatchers.IO) { db.journalDao().getEntryById(id) }
            if (entry != null) {
                currentEntry = entry
                etTitle.setText(entry.title)
                etDestination.setText(entry.destination)
                tvMoodPicker.text = entry.mood
                updateDateLabel()

                if (entry.coverImageUri.isNotBlank()) {
                    Glide.with(this@JournalEditorActivity).load(Uri.parse(entry.coverImageUri)).into(ivCover)
                    tvAddCover.visibility = View.GONE
                }

                val loadedBlocks = JournalBlock.fromJson(entry.blocksJson)
                blocks.clear()
                blocks.addAll(loadedBlocks)
                adapter.notifyDataSetChanged()
            }
        }
    }

    private fun saveEntry() {
        // commit active edits from fields
        currentEntry.title = etTitle.text.toString().trim()
        currentEntry.destination = etDestination.text.toString().trim()
        currentEntry.mood = tvMoodPicker.text.toString()
        currentEntry.blocksJson = JournalBlock.toJson(blocks)
        currentEntry.updatedAt = System.currentTimeMillis()

        lifecycleScope.launch {
            val db = JournalDatabase.getInstance(this@JournalEditorActivity)
            withContext(Dispatchers.IO) {
                if (currentEntry.id == 0L) {
                    db.journalDao().insertEntry(currentEntry)
                } else {
                    db.journalDao().updateEntry(currentEntry)
                }
            }
            Toast.makeText(this@JournalEditorActivity, "Saved", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun updateDateLabel() {
        val df = SimpleDateFormat("EEEE, MMM dd yyyy", Locale.getDefault())
        tvDate.text = "📅 ${df.format(Date(currentEntry.createdAt))}"
    }

    private fun showMoodPicker() {
        val moods = arrayOf("😊", "😎", "🤩", "😍", "🥳", "😌", "🤔", "😴", "🤒", "🥶", "🤯", "❤️", "🔥", "✨", "🌴", "🏔️")
        AlertDialog.Builder(this)
            .setTitle("How are you feeling?")
            .setItems(moods) { _, which ->
                tvMoodPicker.text = moods[which]
            }
            .show()
    }

    private fun showStickerPicker() {
        val stickers = arrayOf("❤️ Love", "😎 Cool", "🏍️ Bikes", "🌅 Sunrise", "🌇 Sunset", "📸 Memories", "👫 Friends", "👨‍👩‍👧‍👦 Family", "🎓 Education", "✈️ Flight", "🚆 Train", "🏕️ Camping", "🍔 Food")
        AlertDialog.Builder(this)
            .setTitle("Add a Sticker")
            .setItems(stickers) { _, which ->
                val emoji = stickers[which].substringBefore(" ")
                addBlock(JournalBlock.sticker(emoji))
            }
            .show()
    }

    private fun showLinkDialog(pos: Int) {
        val block = blocks[pos]
        val input = EditText(this)
        input.hint = "https://..."
        input.setText(block.linkUrl)

        AlertDialog.Builder(this)
            .setTitle("Add Link")
            .setView(input)
            .setPositiveButton("Set") { _, _ ->
                block.linkUrl = input.text.toString().trim()
                adapter.notifyItemChanged(pos)
            }
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Remove") { _, _ ->
                block.linkUrl = ""
                adapter.notifyItemChanged(pos)
            }
            .show()
    }

    private fun showLocationDialog(pos: Int) {
        val block = blocks[pos]
        // input fields in dialog
        val nameInput = EditText(this).apply { hint = "Location Name"; setText(block.locationName) }
        val addrInput = EditText(this).apply { hint = "Address"; setText(block.locationAddress) }

        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(50, 20, 50, 20)
            addView(nameInput)
            addView(addrInput)
        }

        AlertDialog.Builder(this)
            .setTitle("Edit Location")
            .setView(layout)
            .setPositiveButton("Save") { _, _ ->
                block.locationName = nameInput.text.toString().trim()
                block.locationAddress = addrInput.text.toString().trim()
                adapter.notifyItemChanged(pos)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}

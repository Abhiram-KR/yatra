package com.echo.yatra.journal

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.echo.yatra.BaseActivity
import com.echo.yatra.NavigationUtils
import com.echo.yatra.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class JournalListActivity : BaseActivity() {

    private lateinit var rvJournals: RecyclerView
    private lateinit var emptyState: View
    private lateinit var adapter: JournalAdapter

    private var journals = mutableListOf<JournalEntry>()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_journal_list)

        applySystemBarInsets(findViewById(R.id.main))

        initViews()
        NavigationUtils.setupBottomNavigation(this, findViewById(R.id.main))
        loadJournals()
    }

    override fun onResume() {
        super.onResume()
        loadJournals()
    }

    private fun initViews() {
        rvJournals = findViewById(R.id.rvJournals)
        emptyState = findViewById(R.id.emptyState)

        findViewById<View>(R.id.ivBack).setOnClickListener { finish() }
        findViewById<View>(R.id.fabNewJournal).setOnClickListener {
            startActivity(Intent(this, JournalEditorActivity::class.java))
        }

        adapter = JournalAdapter(journals, this::openEditor, this::deleteJournal)
        rvJournals.layoutManager = LinearLayoutManager(this)
        rvJournals.adapter = adapter
    }

    private fun loadJournals() {
        lifecycleScope.launch {
            val db = JournalDatabase.getInstance(this@JournalListActivity)
            val list = withContext(Dispatchers.IO) { db.journalDao().getAllEntries() }
            journals.clear()
            journals.addAll(list)
            adapter.notifyDataSetChanged()
            updateEmptyState()
        }
    }

    private fun updateEmptyState() {
        if (journals.isEmpty()) {
            emptyState.visibility = View.VISIBLE
            rvJournals.visibility = View.GONE
        } else {
            emptyState.visibility = View.GONE
            rvJournals.visibility = View.VISIBLE
        }
    }

    private fun openEditor(entry: JournalEntry) {
        val intent = Intent(this, JournalEditorActivity::class.java)
        intent.putExtra("JOURNAL_ID", entry.id)
        startActivity(intent)
    }

    private fun deleteJournal(entry: JournalEntry, position: Int) {
        AlertDialog.Builder(this)
            .setTitle("Delete Journal")
            .setMessage("Are you sure you want to delete '${entry.title}'?")
            .setPositiveButton("Delete") { _, _ ->
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        JournalDatabase.getInstance(this@JournalListActivity).journalDao().deleteById(entry.id)
                    }
                    journals.removeAt(position)
                    adapter.notifyItemRemoved(position)
                    updateEmptyState()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}

class JournalAdapter(
    private val items: List<JournalEntry>,
    private val onClick: (JournalEntry) -> Unit,
    private val onDelete: (JournalEntry, Int) -> Unit
) : RecyclerView.Adapter<JournalAdapter.VH>() {

    private val df = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val ivCover: ImageView = view.findViewById(R.id.ivJournalCover)
        val tvMood: TextView = view.findViewById(R.id.tvMood)
        val tvTitle: TextView = view.findViewById(R.id.tvJournalTitle)
        val tvDest: TextView = view.findViewById(R.id.tvJournalDestination)
        val tvDate: TextView = view.findViewById(R.id.tvJournalDate)
        val btnDelete: View = view.findViewById(R.id.btnDeleteJournal)

        fun bind(item: JournalEntry, position: Int) {
            tvMood.text = item.mood
            tvTitle.text = item.title.ifBlank { "Untitled Journey" }
            if (item.destination.isNotBlank()) {
                tvDest.text = "📍 ${item.destination}"
                tvDest.visibility = View.VISIBLE
            } else {
                tvDest.visibility = View.GONE
            }
            tvDate.text = df.format(Date(item.createdAt))

            if (item.coverImageUri.isNotBlank()) {
                ivCover.visibility = View.VISIBLE
                Glide.with(ivCover).load(Uri.parse(item.coverImageUri)).into(ivCover)
            } else {
                ivCover.visibility = View.GONE
                ivCover.setImageDrawable(null)
            }

            itemView.setOnClickListener { onClick(item) }
            btnDelete.setOnClickListener { onDelete(item, position) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        return VH(LayoutInflater.from(parent.context).inflate(R.layout.item_journal_card, parent, false))
    }

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(items[position], position)
    }
}

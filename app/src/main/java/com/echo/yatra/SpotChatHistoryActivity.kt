package com.echo.yatra

import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.echo.yatra.adapter.HistoryAdapter
import com.echo.yatra.model.SpotChatResponse
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class SpotChatHistoryActivity : BaseActivity() {

    private lateinit var historyRecyclerView: RecyclerView
    private lateinit var btnBack: ImageButton
    private lateinit var progressBar: ProgressBar
    private lateinit var tvEmpty: TextView
    private lateinit var adapter: HistoryAdapter
    private val historyList = mutableListOf<SpotChatResponse>()
    
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_spot_chat_history)

        historyRecyclerView = findViewById(R.id.historyRecyclerView)
        btnBack = findViewById(R.id.btnBack)
        progressBar = findViewById(R.id.progressBar)
        tvEmpty = findViewById(R.id.tvEmpty)

        applySystemBarInsets(findViewById(R.id.main))

        btnBack.setOnClickListener { finish() }

        setupRecyclerView()
        loadHistory()
    }

    private fun setupRecyclerView() {
        adapter = HistoryAdapter(historyList) { chat, position ->
            unsaveChat(chat, position)
        }
        historyRecyclerView.layoutManager = LinearLayoutManager(this)
        historyRecyclerView.adapter = adapter
    }

    private fun loadHistory() {
        progressBar.visibility = View.VISIBLE
        tvEmpty.visibility = View.GONE
        
        val user = auth.currentUser
        val userId = user?.uid ?: getSharedPreferences("yatra_user_prefs", android.content.Context.MODE_PRIVATE).getString("guest_user_id", null)

        if (userId.isNullOrBlank()) {
            Toast.makeText(this@SpotChatHistoryActivity, "Please log in to view chat history", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val db = FirebaseFirestore.getInstance()
        val query = db.collection("spot_ai_chats")
            .whereEqualTo("userId", userId)

        val isOffline = com.echo.yatra.ai.SpotModeManager.isOfflineMode(this)

        if (isOffline) {
            // Load instantly from local offline cache
            query.get(com.google.firebase.firestore.Source.CACHE)
                .addOnSuccessListener { snapshot ->
                    processHistorySnapshot(snapshot)
                }
                .addOnFailureListener {
                    query.get()
                        .addOnSuccessListener { snapshot -> processHistorySnapshot(snapshot) }
                        .addOnFailureListener {
                            progressBar.visibility = View.GONE
                            if (historyList.isEmpty()) tvEmpty.visibility = View.VISIBLE
                        }
                }
        } else {
            // Online mode with automatic offline cache fallback
            query.get()
                .addOnSuccessListener { snapshot ->
                    processHistorySnapshot(snapshot)
                }
                .addOnFailureListener { e ->
                    query.get(com.google.firebase.firestore.Source.CACHE)
                        .addOnSuccessListener { cacheSnapshot ->
                            processHistorySnapshot(cacheSnapshot)
                        }
                        .addOnFailureListener {
                            progressBar.visibility = View.GONE
                            if (historyList.isEmpty()) tvEmpty.visibility = View.VISIBLE
                        }
                }
        }
    }

    private fun processHistorySnapshot(snapshot: com.google.firebase.firestore.QuerySnapshot) {
        historyList.clear()
        val items = snapshot.documents.mapNotNull { doc ->
            val timestamp = doc.getTimestamp("createdAt")?.toDate()
                ?: doc.getLong("timestampMs")?.let { java.util.Date(it) }
                ?: java.util.Date()
            val createdAtStr = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.getDefault()).format(timestamp)
            val item = SpotChatResponse(
                success = true,
                chatId = doc.id,
                userId = doc.getString("userId"),
                destination = doc.getString("destination"),
                userMessage = doc.getString("userMessage") ?: "",
                spotResponse = doc.getString("spotResponse") ?: "",
                createdAt = createdAtStr,
                mode = doc.getString("mode")
            )
            Pair(item, timestamp.time)
        }.sortedByDescending { it.second }.map { it.first }

        historyList.addAll(items)
        progressBar.visibility = View.GONE
        if (historyList.isEmpty()) {
            tvEmpty.visibility = View.VISIBLE
        } else {
            adapter.notifyDataSetChanged()
        }
    }

    private fun unsaveChat(chat: SpotChatResponse, position: Int) {
        val chatId = chat.chatId ?: return
        
        android.app.AlertDialog.Builder(this)
            .setTitle("Unsave Chat")
            .setMessage("Are you sure you want to remove this chat from history? It will no longer be available in saved chats.")
            .setPositiveButton("Unsave") { _, _ ->
                val db = FirebaseFirestore.getInstance()
                db.collection("spot_ai_chats").document(chatId).delete()

                if (position in 0 until historyList.size) {
                    historyList.removeAt(position)
                    adapter.notifyItemRemoved(position)
                    adapter.notifyItemRangeChanged(position, historyList.size - position)
                }
                if (historyList.isEmpty()) {
                    tvEmpty.visibility = View.VISIBLE
                }
                Toast.makeText(this@SpotChatHistoryActivity, "Removed from History", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}

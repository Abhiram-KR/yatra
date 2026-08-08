package com.echo.yatra

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.echo.yatra.adapter.ChatAdapter
import com.google.android.material.floatingactionbutton.FloatingActionButton

class Spot_chat : AppCompatActivity() {

    private lateinit var chatRecyclerView: RecyclerView
    private lateinit var etMessage: EditText
    private lateinit var btnSend: FloatingActionButton
    private lateinit var btnBack: ImageButton
    private lateinit var tvStatus: TextView
    
    private lateinit var adapter: ChatAdapter
    private val messageList = mutableListOf<Message>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_spot_chat)

        // Initialize Views
        chatRecyclerView = findViewById(R.id.chatRecyclerView)
        etMessage = findViewById(R.id.etMessage)
        btnSend = findViewById(R.id.btnSend)
        btnBack = findViewById(R.id.btnBack)
        tvStatus = findViewById(R.id.tvStatus)

        // Apply Window Insets for Liquid Glass Layout
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        setupRecyclerView()

        // Initial Greeting from Spot
        addMessage(Message("Hello! I'm Spot, your travel companion. Where would you like to go today?", false))

        btnSend.setOnClickListener {
            val text = etMessage.text.toString().trim()
            if (text.isNotEmpty()) {
                sendMessage(text)
            }
        }

        btnBack.setOnClickListener {
            finish()
        }
    }

    private fun setupRecyclerView() {
        adapter = ChatAdapter(messageList)
        chatRecyclerView.layoutManager = LinearLayoutManager(this).apply {
            stackFromEnd = true
        }
        chatRecyclerView.adapter = adapter
    }

    private fun sendMessage(text: String) {
        // Add User Message
        addMessage(Message(text, true))
        etMessage.text.clear()

        // Simulate AI "Typing" Status
        tvStatus.text = "Spot is thinking..."
        
        // Mock AI Response after a delay
        Handler(Looper.getMainLooper()).postDelayed({
            tvStatus.text = "Your Travel Companion"
            val aiResponse = when {
                text.contains("hello", true) -> "Hi there! Ready to plan your next adventure?"
                text.contains("bali", true) -> "Bali is beautiful! I can help you find the best beaches and temples."
                text.contains("price", true) || text.contains("cost", true) -> "I can fetch the latest travel deals for you. Where are we heading?"
                else -> "That sounds interesting! Tell me more about your travel plans."
            }
            addMessage(Message(aiResponse, false))
        }, 1500)
    }

    private fun addMessage(message: Message) {
        messageList.add(message)
        adapter.notifyItemInserted(messageList.size - 1)
        chatRecyclerView.smoothScrollToPosition(messageList.size - 1)
    }
}

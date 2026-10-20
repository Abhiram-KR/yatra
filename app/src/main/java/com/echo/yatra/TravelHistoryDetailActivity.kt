package com.echo.yatra

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class TravelHistoryDetailActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_travel_history_detail)

        applySystemBarInsets(findViewById(R.id.main))

        val tripId = intent.getStringExtra("TRIP_ID") ?: ""
        val destination = intent.getStringExtra("DESTINATION") ?: ""
        val title = intent.getStringExtra("TITLE") ?: ""
        val content = intent.getStringExtra("CONTENT") ?: ""
        val checklistString = intent.getStringExtra("CHECKLIST") ?: ""
        val dateString = intent.getStringExtra("DATE") ?: ""

        findViewById<ImageView>(R.id.ivBack).setOnClickListener { finish() }

        findViewById<ImageView>(R.id.ivDeleteTrip)?.setOnClickListener {
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Delete Trip Record")
                .setMessage("Are you sure you want to delete this trip record for '$destination' from your travel history?")
                .setPositiveButton("Delete") { _, _ ->
                    HistoryActivity.deleteHistoryRecord(this, tripId, destination, title) {
                        android.widget.Toast.makeText(this, "Deleted from history", android.widget.Toast.LENGTH_SHORT).show()
                        finish()
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        findViewById<TextView>(R.id.tvDestination).text = "📍 $destination"
        findViewById<TextView>(R.id.tvDate).text = "Saved on: $dateString"
        findViewById<TextView>(R.id.tvTitle).text = title
        
        val tvContent = findViewById<TextView>(R.id.tvContent)
        if (content.isNotEmpty()) {
            tvContent.text = content
            tvContent.visibility = View.VISIBLE
        } else {
            tvContent.visibility = View.GONE
        }

        val llChecklistContainer = findViewById<LinearLayout>(R.id.llChecklistContainer)
        val tvChecklist = findViewById<TextView>(R.id.tvChecklist)
        if (checklistString.isNotEmpty()) {
            llChecklistContainer.visibility = View.VISIBLE
            // Format checklist with bullets
            val formattedChecklist = checklistString.split(",").joinToString("\n") { "• ${it.trim()}" }
            tvChecklist.text = formattedChecklist
        } else {
            llChecklistContainer.visibility = View.GONE
        }

        findViewById<CardView>(R.id.btnAskSpot).setOnClickListener {
            val prompt = "I previously visited $destination. Here are my notes from that trip: '$content'. Based on my experience and these notes, when is the best time for me to revisit this place, or can you recommend a similar place?"
            val intent = Intent(this, Spot_chat::class.java).apply {
                putExtra("INITIAL_PROMPT", prompt)
                putExtra("DESTINATION_NAME", destination)
            }
            startActivity(intent)
        }
    }
}

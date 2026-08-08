package com.echo.yatra

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView

class dashboard : AppCompatActivity() {

    lateinit var recyclerView: RecyclerView
    lateinit var travelList: ArrayList<TravelModel>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dashboard)

        recyclerView = findViewById(R.id.rvTravel)

        travelList = ArrayList()

        travelList.add(
            TravelModel(
                R.drawable.place1,
                "Mt. Fuji",
                "Japan",
                "⭐ 4.9",
                "$450"
            )
        )

        travelList.add(
            TravelModel(
                R.drawable.place2,
                "Kuta Beach",
                "Indonesia",
                "⭐ 4.8",
                "$350"
            )
        )

        travelList.add(
            TravelModel(
                R.drawable.place3,
                "Raja Ampat",
                "Indonesia",
                "⭐ 5.0",
                "$650"
            )
        )

        travelList.add(
            TravelModel(
                R.drawable.place4,
                "Vale Veneziano",
                "Italy",
                "⭐ 4.7",
                "$420"
            )
        )

        recyclerView.layoutManager = GridLayoutManager(this,2)

        recyclerView.adapter = TravelAdapter(travelList)
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNavigation)
        bottomNav.itemIconTintList = null

        bottomNav.setOnItemSelectedListener {

            when(it.itemId){

                R.id.home -> {

                    true
                }

                R.id.favorite -> {

                    true
                }

                R.id.profile -> {

                    true
                }

                R.id.spot_ai -> {
                    startActivity(Intent(this, Spot_chat::class.java))
                    true
                }

                else -> false

            }

        }

    }
}
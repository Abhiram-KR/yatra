package com.echo.yatra

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class CategorySelectionActivity : BaseActivity() {

    private val selectedCategories = mutableSetOf<String>()
    private var isSelectAll = false

    private lateinit var categoryViews: Map<String, Pair<LinearLayout, ImageView>>
    private lateinit var checkSelectAll: ImageView

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_category_selection)

        applySystemBarInsets(findViewById(R.id.main))

        initCategoryViews()
        setupListeners()
        NavigationUtils.setupBottomNavigation(this, findViewById(R.id.main))
    }

    private fun initCategoryViews() {
        checkSelectAll = findViewById(R.id.checkSelectAll)

        categoryViews = mapOf(
            "Adventure"     to Pair(findViewById(R.id.catAdventure), findViewById(R.id.checkAdventure)),
            "Culture"       to Pair(findViewById(R.id.catCulture), findViewById(R.id.checkCulture)),
            "Food"          to Pair(findViewById(R.id.catFood), findViewById(R.id.checkFood)),
            "Sightseeing"   to Pair(findViewById(R.id.catSightseeing), findViewById(R.id.checkSightseeing)),
            "Entertainment" to Pair(findViewById(R.id.catEntertainment), findViewById(R.id.checkEntertainment)),
            "Relax"         to Pair(findViewById(R.id.catRelax), findViewById(R.id.checkRelax)),
            "Learning"      to Pair(findViewById(R.id.catLearning), findViewById(R.id.checkLearning)),
            "Family"        to Pair(findViewById(R.id.catFamily), findViewById(R.id.checkFamily)),
            "Events"        to Pair(findViewById(R.id.catEvents), findViewById(R.id.checkEvents)),
            "Park"          to Pair(findViewById(R.id.catPark), findViewById(R.id.checkPark))
        )
    }

    private fun setupListeners() {
        categoryViews.forEach { (name, pair) ->
            pair.first.setOnClickListener {
                toggleCategory(name, pair.second)
            }
        }

        findViewById<View>(R.id.layoutSelectAll).setOnClickListener {
            toggleSelectAll()
        }

        findViewById<Button>(R.id.btnNext).setOnClickListener {
            val destName = intent.getStringExtra("DESTINATION_NAME") ?: ""
            val startDate = intent.getStringExtra("START_DATE") ?: ""
            val endDate = intent.getStringExtra("END_DATE") ?: ""
            val daysCount = intent.getStringExtra("TRIP_DAYS_COUNT") ?: "0"
            val daysRange = intent.getStringExtra("TRIP_DAYS_RANGE") ?: ""

            val nextIntent = Intent(this, TripPlanActivity::class.java)
            nextIntent.putExtra("DESTINATION_NAME", destName)
            nextIntent.putExtra("START_DATE", startDate)
            nextIntent.putExtra("END_DATE", endDate)
            nextIntent.putExtra("TRIP_DAYS_COUNT", daysCount)
            nextIntent.putExtra("TRIP_DAYS_RANGE", daysRange)
            nextIntent.putStringArrayListExtra("SELECTED_CATEGORIES", ArrayList(selectedCategories))
            intent.getStringExtra("DESTINATION_IMAGE_URL")?.let {
                nextIntent.putExtra("DESTINATION_IMAGE_URL", it)
            }
            intent.getStringExtra("DESTINATION_PRICE")?.let {
                nextIntent.putExtra("DESTINATION_PRICE", it)
            }
            intent.getStringExtra("DESTINATION_LOCATION")?.let {
                nextIntent.putExtra("DESTINATION_LOCATION", it)
            }
            startActivity(nextIntent)
        }

        // Top-Right Back Button
        findViewById<ImageView>(R.id.ivBack).setOnClickListener {
            finish()
        }
    }

    private fun toggleCategory(name: String, checkView: ImageView) {
        if (selectedCategories.contains(name)) {
            selectedCategories.remove(name)
            checkView.visibility = View.GONE
        } else {
            selectedCategories.add(name)
            checkView.visibility = View.VISIBLE
        }
        updateSelectAllState()
    }

    private fun toggleSelectAll() {
        isSelectAll = !isSelectAll
        selectedCategories.clear()

        if (isSelectAll) {
            categoryViews.forEach { (name, pair) ->
                selectedCategories.add(name)
                pair.second.visibility = View.VISIBLE
            }
            checkSelectAll.visibility = View.VISIBLE
        } else {
            categoryViews.forEach { (_, pair) ->
                pair.second.visibility = View.GONE
            }
            checkSelectAll.visibility = View.GONE
        }
    }

    private fun updateSelectAllState() {
        isSelectAll = selectedCategories.size == categoryViews.size
        checkSelectAll.visibility = if (isSelectAll) View.VISIBLE else View.GONE
    }
}
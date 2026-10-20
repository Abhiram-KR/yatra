package com.echo.yatra.budget

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.widget.SwitchCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.echo.yatra.BaseActivity
import com.echo.yatra.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BudgetEditorActivity : BaseActivity() {

    private var currentEntryId: Long = 0
    private var currentEntry = BudgetEntry()

    private lateinit var etDestination: EditText
    private lateinit var etTotalBudget: EditText
    private lateinit var etTripDays: EditText
    private lateinit var tvDailyPace: TextView
    private lateinit var switchAutoSplit: SwitchCompat
    private lateinit var tvSplitDescription: TextView
    private lateinit var tvRemaining: TextView

    // Budget & Target Goal Views
    private lateinit var etTargetBudget: EditText
    private lateinit var pbTargetProgress: android.widget.ProgressBar
    private lateinit var tvTargetPct: TextView
    private lateinit var tvTargetStatus: TextView

    // Trip Style Chips
    private lateinit var chipRoadTrip: TextView
    private lateinit var chipBackpacker: TextView
    private lateinit var chipLeisure: TextView
    private lateinit var chipMountain: TextView
    private var selectedTripStyle: String = "ROAD_TRIP"

    // Savings Buffer Card
    private lateinit var tvSavingsAmountBadge: TextView
    private lateinit var tvSavingsDescription: TextView

    // Category Views
    private lateinit var etHotel: EditText
    private lateinit var etFood: EditText
    private lateinit var etTransport: EditText
    private lateinit var etActivities: EditText
    private lateinit var etMisc: EditText

    // Budget Minimum Restriction & Fade Controls
    private lateinit var tvMinBudgetNotice: TextView
    private lateinit var btnMinus500: TextView
    private lateinit var btnMinus1000: TextView
    private var minDestinationBudget: Double = 0.0

    private var isUpdatingFieldsProgrammatically = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_budget_editor)

        applySystemBarInsets(findViewById(R.id.main), applyIme = true)

        currentEntryId = intent.getLongExtra("BUDGET_ID", 0L)

        initViews()
        setupListeners()

        if (currentEntryId > 0) {
            loadEntry(currentEntryId)
        } else {
            // Default sample budget if destination passed from intent
            val destIntent = intent.getStringExtra("DESTINATION_NAME")
            if (!destIntent.isNullOrBlank()) {
                etDestination.setText(destIntent)
                fetchDestinationMinimumBudget(destIntent)
            } else {
                fetchDestinationMinimumBudget("Agartala")
            }
            etTotalBudget.setText("30000")
            etTripDays.setText("5")
            recalculateAutoSplit()
            updateTargetProgress()
            updateMinusButtonsState()
        }
    }

    private fun initViews() {
        findViewById<View>(R.id.ivBack).setOnClickListener { finish() }

        etDestination = findViewById(R.id.etDestination)
        etTotalBudget = findViewById(R.id.etTotalBudget)
        tvMinBudgetNotice = findViewById(R.id.tvMinBudgetNotice)
        btnMinus500 = findViewById(R.id.btnMinus500)
        btnMinus1000 = findViewById(R.id.btnMinus1000)

        etTripDays = findViewById(R.id.etTripDays)
        tvDailyPace = findViewById(R.id.tvDailyPace)
        switchAutoSplit = findViewById(R.id.switchAutoSplit)
        tvSplitDescription = findViewById(R.id.tvSplitDescription)
        tvRemaining = findViewById(R.id.tvRemaining)

        // Budget & target
        etTargetBudget = findViewById(R.id.etTargetBudget)
        pbTargetProgress = findViewById(R.id.pbTargetProgress)
        tvTargetPct = findViewById(R.id.tvTargetPct)
        tvTargetStatus = findViewById(R.id.tvTargetStatus)

        chipRoadTrip = findViewById(R.id.chipRoadTrip)
        chipBackpacker = findViewById(R.id.chipBackpacker)
        chipLeisure = findViewById(R.id.chipLeisure)
        chipMountain = findViewById(R.id.chipMountain)

        tvSavingsAmountBadge = findViewById(R.id.tvSavingsAmountBadge)
        tvSavingsDescription = findViewById(R.id.tvSavingsDescription)

        // Setup Category Includes
        val viewHotel = findViewById<View>(R.id.catHotel)
        viewHotel.findViewById<TextView>(R.id.tvCategoryIcon).text = "🏨"
        viewHotel.findViewById<TextView>(R.id.tvCategoryName).text = "Hotel & Stays"
        etHotel = viewHotel.findViewById(R.id.etCategoryAmount)

        val viewFood = findViewById<View>(R.id.catFood)
        viewFood.findViewById<TextView>(R.id.tvCategoryIcon).text = "🍔"
        viewFood.findViewById<TextView>(R.id.tvCategoryName).text = "Food & Dining"
        etFood = viewFood.findViewById(R.id.etCategoryAmount)

        val viewTransport = findViewById<View>(R.id.catTransport)
        viewTransport.findViewById<TextView>(R.id.tvCategoryIcon).text = "🚗"
        viewTransport.findViewById<TextView>(R.id.tvCategoryName).text = "Fuel & Transport"
        etTransport = viewTransport.findViewById(R.id.etCategoryAmount)

        val viewActivities = findViewById<View>(R.id.catActivities)
        viewActivities.findViewById<TextView>(R.id.tvCategoryIcon).text = "🎟️"
        viewActivities.findViewById<TextView>(R.id.tvCategoryName).text = "Activities & Tolls"
        etActivities = viewActivities.findViewById(R.id.etCategoryAmount)

        val viewMisc = findViewById<View>(R.id.catMisc)
        viewMisc.findViewById<TextView>(R.id.tvCategoryIcon).text = "💰"
        viewMisc.findViewById<TextView>(R.id.tvCategoryName).text = "Savings & Reserve"
        etMisc = viewMisc.findViewById(R.id.etCategoryAmount)

        findViewById<Button>(R.id.btnSaveBudget).setOnClickListener { saveEntry() }
    }

    private fun setupListeners() {
        switchAutoSplit.setOnCheckedChangeListener { _, isChecked ->
            setManualMode(!isChecked)
            if (isChecked) recalculateAutoSplit()
        }

        // Quick Budget Adjust Buttons (+ / -)
        findViewById<View>(R.id.btnPlus500).setOnClickListener { adjustBudget(500.0) }
        findViewById<View>(R.id.btnPlus1000).setOnClickListener { adjustBudget(1000.0) }
        findViewById<View>(R.id.btnPlus5000).setOnClickListener { adjustBudget(5000.0) }
        findViewById<View>(R.id.btnMinus500).setOnClickListener { adjustBudget(-500.0) }
        findViewById<View>(R.id.btnMinus1000).setOnClickListener { adjustBudget(-1000.0) }

        // Chip selection listeners
        chipRoadTrip.setOnClickListener { selectTripStyle("ROAD_TRIP") }
        chipBackpacker.setOnClickListener { selectTripStyle("BACKPACKER") }
        chipLeisure.setOnClickListener { selectTripStyle("LEISURE") }
        chipMountain.setOnClickListener { selectTripStyle("MOUNTAIN") }

        val textChangeWatcher = object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                if (!isUpdatingFieldsProgrammatically) {
                    updateTargetProgress()
                    updateMinusButtonsState()
                }
                if (switchAutoSplit.isChecked && !isUpdatingFieldsProgrammatically) {
                    recalculateAutoSplit()
                } else if (!switchAutoSplit.isChecked) {
                    updateRemaining()
                    updateDailyPaceOnly()
                }
            }
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
        }

        etTotalBudget.addTextChangedListener(textChangeWatcher)
        etTripDays.addTextChangedListener(textChangeWatcher)

        etDestination.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                if (!isUpdatingFieldsProgrammatically) {
                    fetchDestinationMinimumBudget(s?.toString()?.trim() ?: "")
                }
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        etTargetBudget.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                if (!isUpdatingFieldsProgrammatically) {
                    updateTargetProgress()
                }
            }
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
        })

        // Manual mode watchers for remaining calculation
        val manualWatcher = object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                if (!switchAutoSplit.isChecked && !isUpdatingFieldsProgrammatically) {
                    updateRemaining()
                }
            }
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
        }

        etHotel.addTextChangedListener(manualWatcher)
        etFood.addTextChangedListener(manualWatcher)
        etTransport.addTextChangedListener(manualWatcher)
        etActivities.addTextChangedListener(manualWatcher)
        etMisc.addTextChangedListener(manualWatcher)
    }

    private fun selectTripStyle(style: String) {
        selectedTripStyle = style
        val activeBg = getColor(R.color.primary_yellow)
        val inactiveBg = getColor(R.color.card_surface)
        val activeText = android.graphics.Color.BLACK
        val inactiveText = getColor(R.color.text_secondary)

        val chips = listOf(
            chipRoadTrip to "ROAD_TRIP",
            chipBackpacker to "BACKPACKER",
            chipLeisure to "LEISURE",
            chipMountain to "MOUNTAIN"
        )

        chips.forEach { (view, st) ->
            if (st == style) {
                view.backgroundTintList = android.content.res.ColorStateList.valueOf(activeBg)
                view.setTextColor(activeText)
                view.setTypeface(null, android.graphics.Typeface.BOLD)
            } else {
                view.backgroundTintList = android.content.res.ColorStateList.valueOf(inactiveBg)
                view.setTextColor(inactiveText)
                view.setTypeface(null, android.graphics.Typeface.NORMAL)
            }
        }

        if (switchAutoSplit.isChecked) {
            recalculateAutoSplit()
        }
    }

    private fun setManualMode(isManual: Boolean) {
        val isEnabled = isManual
        etHotel.isEnabled = isEnabled
        etFood.isEnabled = isEnabled
        etTransport.isEnabled = isEnabled
        etActivities.isEnabled = isEnabled
        etMisc.isEnabled = isEnabled

        if (isManual) {
            tvSplitDescription.text = "Manual Mode: Adjust each category directly. Remaining balance updates automatically."
            switchAutoSplit.text = "Manual "
        } else {
            tvSplitDescription.text = "Smart Split: Automatically calculates optimal breakdown based on location, pace, and savings buffer."
            switchAutoSplit.text = "Auto  "
        }
        updateRemaining()
    }

    private fun recalculateAutoSplit() {
        val totalStr = etTotalBudget.text.toString()
        val total = totalStr.toDoubleOrNull() ?: 0.0
        val dest = etDestination.text.toString().lowercase()
        val days = etTripDays.text.toString().toIntOrNull() ?: 0

        var rHotel: Double
        var rFood: Double
        var rTrans: Double
        var rAct: Double
        var rSavings: Double

        when (selectedTripStyle) {
            "ROAD_TRIP" -> {
                // Moving place to place: High fuel/transit, balanced stays, emergency buffer
                rTrans = 0.32
                rHotel = 0.28
                rFood = 0.20
                rAct = 0.10
                rSavings = 0.10 // 10% guaranteed savings reserve
            }
            "BACKPACKER" -> {
                // Careful saver: Hostel/budget stays, street food, transit, 15% savings
                rHotel = 0.25
                rFood = 0.25
                rTrans = 0.20
                rAct = 0.15
                rSavings = 0.15
            }
            "LEISURE" -> {
                // Relaxed vacation: High stay/resort, dining, 5% buffer
                rHotel = 0.40
                rFood = 0.25
                rTrans = 0.15
                rAct = 0.15
                rSavings = 0.05
            }
            "MOUNTAIN" -> {
                // Hills & Mountains: High terrain transport/4x4, cozy stays, guide fees
                rTrans = 0.30
                rHotel = 0.32
                rFood = 0.18
                rAct = 0.10
                rSavings = 0.10
            }
            else -> {
                rTrans = 0.25; rHotel = 0.35; rFood = 0.20; rAct = 0.10; rSavings = 0.10
            }
        }

        // Location-specific adjustments
        if (dest.contains("goa") || dest.contains("gokarna") || dest.contains("andaman")) {
            // Beach/coastal: higher activities/water sports
            rAct += 0.05
            rHotel -= 0.05
        } else if (dest.contains("ladakh") || dest.contains("leh") || dest.contains("spiti")) {
            // Extreme altitude: high transport & fuel
            rTrans += 0.08
            rHotel -= 0.08
        } else if (dest.contains("munnar") || dest.contains("ooty") || dest.contains("manali") || dest.contains("shimla")) {
            // Scenic hill station
            rHotel += 0.04
            rAct -= 0.04
        }

        val hotelVal = (total * rHotel).toInt()
        val foodVal = (total * rFood).toInt()
        val transVal = (total * rTrans).toInt()
        val actVal = (total * rAct).toInt()
        val savingsVal = total.toInt() - hotelVal - foodVal - transVal - actVal

        isUpdatingFieldsProgrammatically = true
        etHotel.setText(hotelVal.toString())
        etFood.setText(foodVal.toString())
        etTransport.setText(transVal.toString())
        etActivities.setText(actVal.toString())
        etMisc.setText(savingsVal.toString())
        isUpdatingFieldsProgrammatically = false

        // Update Genuine Savings Reserve banner
        tvSavingsAmountBadge.text = "₹ %,d Safe".format(savingsVal)
        val pct = if (total > 0) Math.round((savingsVal.toDouble() / total) * 100) else 0
        val destName = if (etDestination.text.isNotBlank()) etDestination.text.toString() else "your destination"
        tvSavingsDescription.text = "₹ %,d (%d%%) locked as unspent savings reserve so you travel %s safely within your ₹%,d budget!".format(
            savingsVal, pct, destName, total.toInt()
        )

        updateRemaining()
        updateDailyPaceOnly()
    }

    private fun updateDailyPaceOnly() {
        val total = etTotalBudget.text.toString().toDoubleOrNull() ?: 0.0
        val savings = etMisc.text.toString().toDoubleOrNull() ?: 0.0
        val days = etTripDays.text.toString().toIntOrNull() ?: 0
        val spendable = maxOf(0.0, total - savings)

        if (days > 0 && spendable > 0) {
            val perDay = Math.round(spendable / days)
            tvDailyPace.text = "₹ %,d / day".format(perDay)
        } else if (days > 0 && total > 0) {
            val perDay = Math.round(total / days)
            tvDailyPace.text = "₹ %,d / day".format(perDay)
        } else {
            tvDailyPace.text = "₹ 0 / day"
        }
    }

    private fun updateRemaining() {
        val total = etTotalBudget.text.toString().toDoubleOrNull() ?: 0.0
        val h = etHotel.text.toString().toDoubleOrNull() ?: 0.0
        val f = etFood.text.toString().toDoubleOrNull() ?: 0.0
        val t = etTransport.text.toString().toDoubleOrNull() ?: 0.0
        val a = etActivities.text.toString().toDoubleOrNull() ?: 0.0
        val m = etMisc.text.toString().toDoubleOrNull() ?: 0.0

        val sum = h + f + t + a + m
        val remaining = total - sum

        tvRemaining.text = "Remaining: Rs. ${remaining.toInt()}"
        if (remaining < 0) {
            tvRemaining.setTextColor(android.graphics.Color.RED)
        } else {
            tvRemaining.setTextColor(getColor(R.color.primary_yellow))
        }
    }

    private var destBudgetJob: kotlinx.coroutines.Job? = null

    private fun fetchDestinationMinimumBudget(destName: String) {
        if (destName.isBlank()) {
            minDestinationBudget = 0.0
            tvMinBudgetNotice.visibility = View.GONE
            updateMinusButtonsState()
            return
        }

        destBudgetJob?.cancel()
        destBudgetJob = lifecycleScope.launch {
            val budgetAmount = withContext(Dispatchers.IO) {
                try {
                    val destDao = com.echo.yatra.database.DestinationDatabase.getInstance(this@BudgetEditorActivity).destinationDao()
                    val entity = destDao.getDestinationByName(destName) ?: destDao.searchSingleDestination(destName)
                    if (entity != null && entity.budget.isNotBlank()) {
                        val cleaned = entity.budget.replace("[^0-9.]".toRegex(), "")
                        val amt = cleaned.toDoubleOrNull()
                        if (amt != null && amt > 0) return@withContext amt
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }

                val lower = destName.lowercase()
                when {
                    lower.contains("ladakh") -> 35000.0
                    lower.contains("rajasthan") -> 24000.0
                    lower.contains("kerala") -> 22000.0
                    lower.contains("goa") -> 20000.0
                    lower.contains("himachal") || lower.contains("manali") || lower.contains("shimla") -> 20000.0
                    lower.contains("tamilnadu") -> 16000.0
                    lower.contains("ooty") -> 15000.0
                    lower.contains("agartala") -> 15000.0
                    lower.contains("varanasi") -> 12000.0
                    lower.contains("madurai") -> 10000.0
                    lower.contains("delhi") -> 18000.0
                    lower.contains("mumbai") -> 25000.0
                    else -> 0.0
                }
            }

            minDestinationBudget = budgetAmount
            if (minDestinationBudget > 0) {
                tvMinBudgetNotice.visibility = View.VISIBLE
                tvMinBudgetNotice.text = "📍 Recommended minimum to visit %s: ₹ %,d".format(destName, minDestinationBudget.toInt())

                val current = etTotalBudget.text.toString().toDoubleOrNull() ?: 0.0
                if (current < minDestinationBudget && !isUpdatingFieldsProgrammatically) {
                    isUpdatingFieldsProgrammatically = true
                    etTotalBudget.setText(minDestinationBudget.toInt().toString())
                    isUpdatingFieldsProgrammatically = false
                    if (switchAutoSplit.isChecked) recalculateAutoSplit()
                }
            } else {
                tvMinBudgetNotice.visibility = View.GONE
            }
            updateMinusButtonsState()
        }
    }

    private fun updateMinusButtonsState() {
        if (!::btnMinus500.isInitialized || !::btnMinus1000.isInitialized) return
        val currentTotal = etTotalBudget.text.toString().toDoubleOrNull() ?: 0.0

        // Minus 500: fade out/in
        val canMinus500 = (currentTotal - 500.0) >= minDestinationBudget
        if (canMinus500) {
            btnMinus500.animate().alpha(1.0f).setDuration(180).start()
            btnMinus500.isClickable = true
        } else {
            btnMinus500.animate().alpha(0.35f).setDuration(180).start()
            btnMinus500.isClickable = false
        }

        // Minus 1000: fade out/in
        val canMinus1000 = (currentTotal - 1000.0) >= minDestinationBudget
        if (canMinus1000) {
            btnMinus1000.animate().alpha(1.0f).setDuration(180).start()
            btnMinus1000.isClickable = true
        } else {
            btnMinus1000.animate().alpha(0.35f).setDuration(180).start()
            btnMinus1000.isClickable = false
        }
    }

    private fun adjustBudget(delta: Double) {
        val current = etTotalBudget.text.toString().toDoubleOrNull() ?: 0.0
        val target = current + delta

        if (delta < 0 && minDestinationBudget > 0 && target < minDestinationBudget) {
            val destName = etDestination.text.toString().ifBlank { "this destination" }
            Toast.makeText(
                this,
                "⚠️ Cannot reduce below ₹ %,d required to visit %s!".format(minDestinationBudget.toInt(), destName),
                Toast.LENGTH_SHORT
            ).show()
            updateMinusButtonsState()
            return
        }

        val updated = maxOf(minDestinationBudget, target)
        etTotalBudget.setText(updated.toInt().toString())
        val actionText = if (delta > 0) "Added ₹ %,d to Budget".format(delta.toInt()) else "Deducted ₹ %,d from Budget".format((-delta).toInt())
        Toast.makeText(this, actionText, Toast.LENGTH_SHORT).show()
        updateMinusButtonsState()
    }

    private fun updateTargetProgress() {
        val total = etTotalBudget.text.toString().toDoubleOrNull() ?: 0.0
        val target = etTargetBudget.text.toString().toDoubleOrNull() ?: 0.0

        if (target > 0) {
            val pct = ((total / target) * 100).toInt().coerceIn(0, 100)
            pbTargetProgress.progress = pct
            tvTargetPct.text = "$pct%"
            val diff = target - total
            if (diff > 0) {
                tvTargetStatus.text = "Saved ₹ %,d of ₹ %,d • ₹ %,d more to reach goal!".format(
                    total.toInt(), target.toInt(), diff.toInt()
                )
                tvTargetStatus.setTextColor(getColor(R.color.text_hint))
            } else {
                tvTargetStatus.text = "🎉 Target reached! Saved ₹ %,d (100%% of ₹ %,d goal)".format(
                    total.toInt(), target.toInt()
                )
                tvTargetStatus.setTextColor(getColor(R.color.primary_yellow))
            }
        } else {
            pbTargetProgress.progress = 0
            tvTargetPct.text = "0%"
            tvTargetStatus.text = "Set a target budget to track your budget progress!"
            tvTargetStatus.setTextColor(getColor(R.color.text_hint))
        }
    }

    private fun loadEntry(id: Long) {
        lifecycleScope.launch {
            val db = BudgetDatabase.getInstance(this@BudgetEditorActivity)
            val entry = withContext(Dispatchers.IO) { db.budgetDao().getBudgetById(id) }
            if (entry != null) {
                currentEntry = entry
                
                isUpdatingFieldsProgrammatically = true
                etDestination.setText(entry.destination)
                etTotalBudget.setText(entry.totalBudget.toInt().toString())
                
                // Restore Trip Duration (Fixes duration reset bug!)
                etTripDays.setText(if (entry.tripDays > 0) entry.tripDays.toString() else "1")

                // Restore Target Budget Goal
                if (entry.targetBudget > 0) {
                    etTargetBudget.setText(entry.targetBudget.toInt().toString())
                } else {
                    etTargetBudget.setText("")
                }

                switchAutoSplit.isChecked = entry.isAutoSplit
                setManualMode(!entry.isAutoSplit)

                etHotel.setText(entry.hotelAmount.toInt().toString())
                etFood.setText(entry.foodAmount.toInt().toString())
                etTransport.setText(entry.transportAmount.toInt().toString())
                etActivities.setText(entry.activitiesAmount.toInt().toString())
                etMisc.setText(entry.miscAmount.toInt().toString())
                isUpdatingFieldsProgrammatically = false

                fetchDestinationMinimumBudget(entry.destination)
                updateRemaining()
                updateDailyPaceOnly()
                updateTargetProgress()
                updateMinusButtonsState()
            }
        }
    }

    private fun saveEntry() {
        currentEntry.destination = etDestination.text.toString().trim()
        currentEntry.totalBudget = etTotalBudget.text.toString().toDoubleOrNull() ?: 0.0
        currentEntry.isAutoSplit = switchAutoSplit.isChecked

        val destName = etDestination.text.toString().ifBlank { "this destination" }
        if (minDestinationBudget > 0 && currentEntry.totalBudget < minDestinationBudget) {
            Toast.makeText(
                this,
                "⚠️ Total budget cannot be less than ₹ %,d to visit %s".format(minDestinationBudget.toInt(), destName),
                Toast.LENGTH_LONG
            ).show()
            return
        }

        // Save Trip Duration and Target Budget
        currentEntry.tripDays = etTripDays.text.toString().toIntOrNull() ?: 1
        currentEntry.targetBudget = etTargetBudget.text.toString().toDoubleOrNull() ?: 0.0

        currentEntry.hotelAmount = etHotel.text.toString().toDoubleOrNull() ?: 0.0
        currentEntry.foodAmount = etFood.text.toString().toDoubleOrNull() ?: 0.0
        currentEntry.transportAmount = etTransport.text.toString().toDoubleOrNull() ?: 0.0
        currentEntry.activitiesAmount = etActivities.text.toString().toDoubleOrNull() ?: 0.0
        currentEntry.miscAmount = etMisc.text.toString().toDoubleOrNull() ?: 0.0

        // Validation for manual mode
        if (!currentEntry.isAutoSplit) {
            val sum = currentEntry.hotelAmount + currentEntry.foodAmount + 
                      currentEntry.transportAmount + currentEntry.activitiesAmount + currentEntry.miscAmount
            if (sum > currentEntry.totalBudget) {
                Toast.makeText(this, "Total categories exceed budget!", Toast.LENGTH_SHORT).show()
                return
            }
        }

        lifecycleScope.launch {
            val db = BudgetDatabase.getInstance(this@BudgetEditorActivity)
            withContext(Dispatchers.IO) {
                if (currentEntry.id == 0L) {
                    db.budgetDao().insertBudget(currentEntry)
                } else {
                    db.budgetDao().updateBudget(currentEntry)
                }
            }
            Toast.makeText(this@BudgetEditorActivity, "Budget Saved", Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}

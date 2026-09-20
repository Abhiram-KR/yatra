package com.echo.yatra

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

class DateSelectionActivity : BaseActivity() {

    private lateinit var rvCalendar: RecyclerView
    private lateinit var tvMonthYear: TextView
    private lateinit var btnPrevMonth: ImageView
    private lateinit var btnNextMonth: ImageView

    // FROM / TO / DURATION summary row
    private lateinit var tvStartDate: TextView
    private lateinit var tvEndDate: TextView
    private lateinit var tvDayCount: TextView
    private lateinit var tvTripSummary: TextView

    private val calendar = Calendar.getInstance()
    private val dayList = mutableListOf<CalendarDayModel>()
    private lateinit var adapter: RangeCalendarAdapter

    private var startDate: Date? = null
    private var endDate: Date? = null

    private val monthYearFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
    private val dateFormat      = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val shortDayFormat  = SimpleDateFormat("EEE M/d",    Locale.getDefault())
    private val displayFmt      = SimpleDateFormat("MMM d",      Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_date_selection)

        applySystemBarInsets(findViewById(R.id.main))

        initViews()
        setupCalendar()
        setupListeners()
        NavigationUtils.setupBottomNavigation(this, findViewById(R.id.main))
    }

    private fun initViews() {
        rvCalendar    = findViewById(R.id.rvCalendar)
        tvMonthYear   = findViewById(R.id.tvMonthYear)
        btnPrevMonth  = findViewById(R.id.btnPrevMonth)
        btnNextMonth  = findViewById(R.id.btnNextMonth)
        tvStartDate   = findViewById(R.id.tvStartDate)
        tvEndDate     = findViewById(R.id.tvEndDate)
        tvDayCount    = findViewById(R.id.tvDayCount)
        tvTripSummary = findViewById(R.id.tvTripSummary)
    }

    private fun setupCalendar() {
        adapter = RangeCalendarAdapter(dayList) { dayModel ->
            handleDateSelection(dayModel)
        }
        rvCalendar.layoutManager = GridLayoutManager(this, 7)
        rvCalendar.adapter = adapter
        updateCalendar()
    }

    private fun updateCalendar() {
        dayList.clear()
        tvMonthYear.text = monthYearFormat.format(calendar.time)

        val monthCalendar = calendar.clone() as Calendar
        monthCalendar.set(Calendar.DAY_OF_MONTH, 1)

        val firstDayOfWeek = (monthCalendar.get(Calendar.DAY_OF_WEEK) + 5) % 7 // Mo-Su 0-based

        for (i in 0 until firstDayOfWeek) {
            dayList.add(CalendarDayModel(null, ""))
        }

        val daysInMonth = monthCalendar.getActualMaximum(Calendar.DAY_OF_MONTH)
        for (i in 1..daysInMonth) {
            val date = monthCalendar.time
            val dayModel = CalendarDayModel(date, i.toString())
            updateDayModelRangeInfo(dayModel)
            dayList.add(dayModel)
            monthCalendar.add(Calendar.DAY_OF_MONTH, 1)
        }

        adapter.notifyDataSetChanged()
    }

    private fun updateDayModelRangeInfo(day: CalendarDayModel) {
        val date = day.date ?: return

        day.isSelected    = false
        day.isRangeStart  = false
        day.isRangeEnd    = false
        day.isWithinRange = false

        if (startDate != null && isSameDay(date, startDate!!)) {
            day.isSelected   = true
            day.isRangeStart = true
            if (endDate != null) day.isWithinRange = true
        } else if (endDate != null && isSameDay(date, endDate!!)) {
            day.isSelected    = true
            day.isRangeEnd    = true
            day.isWithinRange = true
        } else if (startDate != null && endDate != null &&
                   date.after(startDate) && date.before(endDate)) {
            day.isWithinRange = true
        }
    }

    private fun isSameDay(d1: Date, d2: Date): Boolean {
        val c1 = Calendar.getInstance().apply { time = d1 }
        val c2 = Calendar.getInstance().apply { time = d2 }
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
               c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
    }

    private fun handleDateSelection(day: CalendarDayModel) {
        val clickedDate = day.date ?: return

        when {
            // Nothing selected, or both already selected → start fresh
            startDate == null || (startDate != null && endDate != null) -> {
                startDate = clickedDate
                endDate   = null
            }
            // Tapped before current start → shift start backwards
            clickedDate.before(startDate) -> {
                startDate = clickedDate
            }
            // Tapped the same day as start → deselect
            isSameDay(clickedDate, startDate!!) -> {
                startDate = null
            }
            // Second tap after start → set end date
            else -> {
                endDate = clickedDate
            }
        }

        dayList.forEach { if (it.date != null) updateDayModelRangeInfo(it) }
        adapter.notifyDataSetChanged()
        updateDateSummary()     // ← keeps FROM / TO / DURATION card live
    }

    /** Updates the FROM / TO / DURATION summary card after every selection change. */
    private fun updateDateSummary() {
        when {
            startDate == null -> {
                tvStartDate.text   = "—"
                tvEndDate.text     = "—"
                tvDayCount.text    = "— Days"
                tvTripSummary.text = "Pick your travel start & end date"
            }
            endDate == null -> {
                tvStartDate.text   = displayFmt.format(startDate!!)
                tvEndDate.text     = "—"
                tvDayCount.text    = "— Days"
                tvTripSummary.text = "Now pick your return date"
            }
            else -> {
                val diffMs = abs(endDate!!.time - startDate!!.time)
                val days   = (diffMs / (1000L * 60 * 60 * 24)).toInt() + 1
                tvStartDate.text   = displayFmt.format(startDate!!)
                tvEndDate.text     = displayFmt.format(endDate!!)
                tvDayCount.text    = "$days ${if (days == 1) "Day" else "Days"}"
                tvTripSummary.text = "$days-day trip selected ✓"
            }
        }
    }

    private fun setupListeners() {
        btnPrevMonth.setOnClickListener {
            calendar.add(Calendar.MONTH, -1)
            updateCalendar()
        }

        btnNextMonth.setOnClickListener {
            calendar.add(Calendar.MONTH, 1)
            updateCalendar()
        }

        findViewById<Button>(R.id.btnNext).setOnClickListener {
            navigateToCategory()
        }

        findViewById<TextView>(R.id.tvSkip).setOnClickListener {
            navigateToCategory()
        }

        // Top-Right Back Button
        findViewById<ImageView>(R.id.ivBack).setOnClickListener {
            finish()
        }
    }

    private fun navigateToCategory() {
        val destName = intent.getStringExtra("DESTINATION_NAME") ?: "Ooty"
        val nextIntent = Intent(this, CategorySelectionActivity::class.java)
        nextIntent.putExtra("DESTINATION_NAME", destName)

        if (startDate != null && endDate != null) {
            val diff = abs(endDate!!.time - startDate!!.time)
            val daysCount = (diff / (1000L * 60 * 60 * 24)).toInt() + 1
            val formattedDays = String.format(Locale.getDefault(), "%02d", daysCount)
            val rangeLabel = "${shortDayFormat.format(startDate!!)} → ${shortDayFormat.format(endDate!!)}"

            nextIntent.putExtra("START_DATE",       dateFormat.format(startDate!!))
            nextIntent.putExtra("END_DATE",         dateFormat.format(endDate!!))
            nextIntent.putExtra("TRIP_DAYS_COUNT",  formattedDays)
            nextIntent.putExtra("TRIP_DAYS_RANGE",  rangeLabel)
        } else {
            nextIntent.putExtra("START_DATE",       "")
            nextIntent.putExtra("END_DATE",         "")
            nextIntent.putExtra("TRIP_DAYS_COUNT",  "0")
            nextIntent.putExtra("TRIP_DAYS_RANGE",  "")
        }

        startActivity(nextIntent)
    }
}

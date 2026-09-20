package com.echo.yatra.budget

import android.content.Intent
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
import com.echo.yatra.BaseActivity
import com.echo.yatra.NavigationUtils
import com.echo.yatra.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BudgetListActivity : BaseActivity() {

    private lateinit var rvBudgets: RecyclerView
    private lateinit var emptyState: View
    private lateinit var adapter: BudgetAdapter

    private var budgets = mutableListOf<BudgetEntry>()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_budget_list)

        applySystemBarInsets(findViewById(R.id.main))

        initViews()
        NavigationUtils.setupBottomNavigation(this, findViewById(R.id.main))
    }

    override fun onResume() {
        super.onResume()
        loadBudgets()
    }

    private fun initViews() {
        rvBudgets = findViewById(R.id.rvBudgets)
        emptyState = findViewById(R.id.emptyState)

        findViewById<View>(R.id.ivBack).setOnClickListener { finish() }
        findViewById<View>(R.id.fabNewBudget).setOnClickListener {
            startActivity(Intent(this, BudgetEditorActivity::class.java))
        }

        adapter = BudgetAdapter(budgets, this::openEditor, this::deleteBudget)
        rvBudgets.layoutManager = LinearLayoutManager(this)
        rvBudgets.adapter = adapter
    }

    private fun loadBudgets() {
        lifecycleScope.launch {
            val db = BudgetDatabase.getInstance(this@BudgetListActivity)
            val list = withContext(Dispatchers.IO) { db.budgetDao().allBudgets }
            budgets.clear()
            budgets.addAll(list)
            adapter.notifyDataSetChanged()
            updateEmptyState()
        }
    }

    private fun updateEmptyState() {
        if (budgets.isEmpty()) {
            emptyState.visibility = View.VISIBLE
            rvBudgets.visibility = View.GONE
        } else {
            emptyState.visibility = View.GONE
            rvBudgets.visibility = View.VISIBLE
        }
    }

    private fun openEditor(entry: BudgetEntry) {
        val intent = Intent(this, BudgetEditorActivity::class.java)
        intent.putExtra("BUDGET_ID", entry.id)
        startActivity(intent)
    }

    private fun deleteBudget(entry: BudgetEntry, position: Int) {
        AlertDialog.Builder(this)
            .setTitle("Delete Budget")
            .setMessage("Delete budget for '${entry.destination}'?")
            .setPositiveButton("Delete") { _, _ ->
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        BudgetDatabase.getInstance(this@BudgetListActivity).budgetDao().deleteById(entry.id)
                    }
                    budgets.removeAt(position)
                    adapter.notifyItemRemoved(position)
                    updateEmptyState()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}

class BudgetAdapter(
    private val items: List<BudgetEntry>,
    private val onClick: (BudgetEntry) -> Unit,
    private val onDelete: (BudgetEntry, Int) -> Unit
) : RecyclerView.Adapter<BudgetAdapter.VH>() {

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val tvDest: TextView = view.findViewById(R.id.tvBudgetDestination)
        val tvTotal: TextView = view.findViewById(R.id.tvBudgetTotal)
        val tvDuration: TextView = view.findViewById(R.id.tvBudgetDuration)
        val tvSplitType: TextView = view.findViewById(R.id.tvBudgetSplitType)
        val tvTarget: TextView = view.findViewById(R.id.tvBudgetTarget)
        val btnDelete: View = view.findViewById(R.id.btnDeleteBudget)

        fun bind(item: BudgetEntry, position: Int) {
            tvDest.text = item.destination.ifBlank { "Unknown Destination" }
            tvTotal.text = "🐷 ₹ %,d Saved".format(item.totalBudget.toInt())

            val days = if (item.tripDays > 0) item.tripDays else 1
            val perDay = if (days > 0 && item.totalBudget > 0) Math.round(item.totalBudget / days) else 0
            tvDuration.text = "⏱️ %d %s • ₹ %,d/day".format(days, if (days == 1) "Day" else "Days", perDay)

            tvSplitType.text = if (item.isAutoSplit) "Auto Split" else "Manual Split"

            if (item.targetBudget > 0) {
                val pct = ((item.totalBudget / item.targetBudget) * 100).toInt().coerceIn(0, 100)
                tvTarget.text = "🎯 Goal: ₹ %,d (%d%%)".format(item.targetBudget.toInt(), pct)
                tvTarget.visibility = View.VISIBLE
            } else {
                tvTarget.visibility = View.GONE
            }

            itemView.setOnClickListener { onClick(item) }
            btnDelete.setOnClickListener { onDelete(item, position) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        return VH(LayoutInflater.from(parent.context).inflate(R.layout.item_budget_card, parent, false))
    }

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(items[position], position)
    }
}

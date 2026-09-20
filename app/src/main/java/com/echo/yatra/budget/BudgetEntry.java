package com.echo.yatra.budget;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "budget_entries")
public class BudgetEntry {
    @PrimaryKey(autoGenerate = true)
    public long id;

    public String destination = "";
    public double totalBudget = 0.0;
    
    public boolean isAutoSplit = true;
    
    public double hotelAmount = 0.0;
    public double foodAmount = 0.0;
    public double transportAmount = 0.0;
    public double activitiesAmount = 0.0;
    public double miscAmount = 0.0;
    
    public int tripDays = 1;
    public double targetBudget = 0.0;
    
    public long createdAt = System.currentTimeMillis();
}

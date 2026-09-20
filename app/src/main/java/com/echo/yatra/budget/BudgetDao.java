package com.echo.yatra.budget;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

@Dao
public interface BudgetDao {
    @Query("SELECT * FROM budget_entries ORDER BY createdAt DESC")
    List<BudgetEntry> getAllBudgets();

    @Query("SELECT * FROM budget_entries WHERE id = :id")
    BudgetEntry getBudgetById(long id);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertBudget(BudgetEntry entry);

    @Update
    void updateBudget(BudgetEntry entry);

    @Delete
    void deleteBudget(BudgetEntry entry);

    @Query("DELETE FROM budget_entries WHERE id = :id")
    void deleteById(long id);
}

package com.echo.yatra.budget;

import android.content.Context;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

@Database(entities = {BudgetEntry.class}, version = 2, exportSchema = false)
public abstract class BudgetDatabase extends RoomDatabase {
    public abstract BudgetDao budgetDao();

    private static volatile BudgetDatabase INSTANCE;

    public static BudgetDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (BudgetDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                            context.getApplicationContext(),
                            BudgetDatabase.class,
                            "yatra_budget.db"
                    ).fallbackToDestructiveMigration().build();
                }
            }
        }
        return INSTANCE;
    }
}

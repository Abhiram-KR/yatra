package com.echo.yatra.journal;

import android.content.Context;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

@Database(entities = {JournalEntry.class}, version = 1, exportSchema = false)
public abstract class JournalDatabase extends RoomDatabase {
    public abstract JournalDao journalDao();

    private static volatile JournalDatabase INSTANCE;

    public static JournalDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (JournalDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                            context.getApplicationContext(),
                            JournalDatabase.class,
                            "yatra_journal.db"
                    ).build();
                }
            }
        }
        return INSTANCE;
    }
}

package com.echo.yatra.database;

import android.content.Context;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

@Database(entities = {DestinationEntity.class}, version = 12, exportSchema = false)
public abstract class DestinationDatabase extends RoomDatabase {

    public abstract DestinationDao destinationDao();

    private static volatile DestinationDatabase INSTANCE;

    public static DestinationDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (DestinationDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                            context.getApplicationContext(),
                            DestinationDatabase.class,
                            "yatra_destinations.db"
                    )
                    .fallbackToDestructiveMigration()
                    .build();
                }
            }
        }
        return INSTANCE;
    }
}

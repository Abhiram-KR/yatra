package com.echo.yatra.journal;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

@Dao
public interface JournalDao {
    @Query("SELECT * FROM journal_entries ORDER BY updatedAt DESC")
    List<JournalEntry> getAllEntries();

    @Query("SELECT * FROM journal_entries WHERE id = :id")
    JournalEntry getEntryById(long id);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertEntry(JournalEntry entry);

    @Update
    void updateEntry(JournalEntry entry);

    @Delete
    void deleteEntry(JournalEntry entry);

    @Query("DELETE FROM journal_entries WHERE id = :id")
    void deleteById(long id);
}

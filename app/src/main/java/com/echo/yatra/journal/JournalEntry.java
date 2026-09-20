package com.echo.yatra.journal;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "journal_entries")
public class JournalEntry {
    @PrimaryKey(autoGenerate = true)
    public long id;

    public String title = "Untitled Journey";
    public String coverImageUri = "";
    public String blocksJson = "";
    public String mood = "😊";
    public String destination = "";
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
}

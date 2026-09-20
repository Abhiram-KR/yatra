package com.echo.yatra.database;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "destinations")
public class DestinationEntity {

    @PrimaryKey
    @NonNull
    public String id = "";

    public String name = "";
    public String location = "";
    public String category = "";
    public String rating = "";
    public String budget = "";

    public double latitude = 0.0;
    public double longitude = 0.0;

    public String coverImage = "";
    public String heroImage = "";
    public String imagesJson = "[]";

    public String wikiSummary = "";
    public String travelInfo = "";

    public String weatherCondition = "Clear";
    public int weatherTempC = 22;

    public String youtubeGuideId = "";
    public String youtubeShortId = "";

    public String placesToVisitJson = "[]";
    public String hotelsJson = "[]";
    public String restaurantsJson = "[]";

    public long updatedAt = System.currentTimeMillis();

    public DestinationEntity() {
    }
}

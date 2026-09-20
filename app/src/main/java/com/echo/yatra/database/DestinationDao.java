package com.echo.yatra.database;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import java.util.List;

@Dao
public interface DestinationDao {

    @Query("SELECT * FROM destinations WHERE id = :id LIMIT 1")
    DestinationEntity getDestinationById(String id);

    @Query("SELECT * FROM destinations WHERE LOWER(id) = LOWER(:id) LIMIT 1")
    DestinationEntity getDestinationByIdIgnoreCase(String id);

    @Query("SELECT * FROM destinations WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    DestinationEntity getDestinationByName(String name);

    @Query("SELECT * FROM destinations WHERE LOWER(name) LIKE '%' || LOWER(:query) || '%' OR LOWER(id) LIKE '%' || LOWER(:query) || '%' LIMIT 1")
    DestinationEntity searchSingleDestination(String query);

    @Query("SELECT * FROM destinations")
    List<DestinationEntity> getAllDestinations();

    @Query("SELECT COUNT(*) FROM destinations")
    int getDestinationCount();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<DestinationEntity> destinations);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(DestinationEntity destination);
}

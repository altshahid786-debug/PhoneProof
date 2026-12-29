package com.phoneproof.core.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.phoneproof.core.database.entity.TechnicianEntity;

import java.util.List;

@Dao
public interface TechnicianDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(TechnicianEntity technician);

    @Query("SELECT * FROM technicians WHERE active = 1 ORDER BY name")
    LiveData<List<TechnicianEntity>> observeActive();

    @Query("SELECT * FROM technicians ORDER BY name")
    List<TechnicianEntity> getAllSync();
}

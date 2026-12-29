package com.phoneproof.core.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.phoneproof.core.database.entity.DeviceEntity;

@Dao
public interface DeviceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(DeviceEntity device);

    @Query("SELECT * FROM devices WHERE id = :id LIMIT 1")
    LiveData<DeviceEntity> observeById(String id);

    @Query("SELECT * FROM devices WHERE id = :id LIMIT 1")
    DeviceEntity getByIdSync(String id);
}

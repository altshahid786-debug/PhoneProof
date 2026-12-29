package com.phoneproof.core.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.phoneproof.core.database.entity.ShopSettingsEntity;

@Dao
public interface ShopSettingsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(ShopSettingsEntity settings);

    @Query("SELECT * FROM shop_settings WHERE id = :id LIMIT 1")
    LiveData<ShopSettingsEntity> observeById(String id);

    @Query("SELECT * FROM shop_settings WHERE id = :id LIMIT 1")
    ShopSettingsEntity getByIdSync(String id);
}

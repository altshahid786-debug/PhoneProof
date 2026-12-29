package com.phoneproof.core.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.phoneproof.core.database.entity.CustomerEntity;

import java.util.List;

@Dao
public interface CustomerDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(CustomerEntity customer);

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    LiveData<CustomerEntity> observeById(String id);

    @Query("SELECT * FROM customers ORDER BY created_at_ms DESC")
    LiveData<List<CustomerEntity>> observeAll();

    @Query("DELETE FROM customers WHERE id = :id")
    void deleteById(String id);
}

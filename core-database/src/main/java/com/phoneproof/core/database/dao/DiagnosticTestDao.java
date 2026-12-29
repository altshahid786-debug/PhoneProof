package com.phoneproof.core.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.phoneproof.core.database.entity.DiagnosticTestEntity;
import com.phoneproof.core.model.TestCategory;

import java.util.List;

@Dao
public interface DiagnosticTestDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<DiagnosticTestEntity> tests);

    @Query("SELECT * FROM diagnostic_tests ORDER BY category, name")
    LiveData<List<DiagnosticTestEntity>> observeAll();

    @Query("SELECT * FROM diagnostic_tests ORDER BY category, name")
    List<DiagnosticTestEntity> getAllSync();

    @Query("SELECT * FROM diagnostic_tests WHERE category = :category ORDER BY name")
    LiveData<List<DiagnosticTestEntity>> observeByCategory(TestCategory category);

    @Query("SELECT COUNT(*) FROM diagnostic_tests")
    int countSync();
}

package com.phoneproof.core.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.phoneproof.core.database.entity.ReportEntity;

import java.util.List;

@Dao
public interface ReportDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insert(ReportEntity report);

    @Query("SELECT * FROM reports ORDER BY created_at_ms DESC LIMIT :limit")
    LiveData<List<ReportEntity>> observeRecent(int limit);

    @Query("SELECT * FROM reports WHERE inspection_id = :inspectionId ORDER BY created_at_ms DESC")
    LiveData<List<ReportEntity>> observeForInspection(String inspectionId);

    @Query("SELECT COUNT(*) FROM reports")
    LiveData<Integer> observeTotalCount();
}

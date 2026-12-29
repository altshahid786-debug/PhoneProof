package com.phoneproof.core.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.phoneproof.core.database.entity.InspectionEntity;
import com.phoneproof.core.model.InspectionStatus;

import java.util.List;

@Dao
public interface InspectionDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insert(InspectionEntity inspection);

    @Update
    void update(InspectionEntity inspection);

    @Query("SELECT * FROM inspections WHERE id = :id LIMIT 1")
    LiveData<InspectionEntity> observeById(String id);

    @Query("SELECT * FROM inspections WHERE id = :id LIMIT 1")
    InspectionEntity getByIdSync(String id);

    @Query("SELECT * FROM inspections ORDER BY updated_at_ms DESC LIMIT :limit")
    LiveData<List<InspectionEntity>> observeRecent(int limit);

    @Query("SELECT * FROM inspections ORDER BY updated_at_ms DESC")
    LiveData<List<InspectionEntity>> observeAll();

    @Query("SELECT * FROM inspections WHERE status = :status ORDER BY updated_at_ms DESC")
    LiveData<List<InspectionEntity>> observeByStatus(InspectionStatus status);

    @Query("SELECT * FROM inspections WHERE device_label LIKE '%' || :query || '%' OR id LIKE '%' || :query || '%' OR notes LIKE '%' || :query || '%' ORDER BY updated_at_ms DESC")
    LiveData<List<InspectionEntity>> search(String query);

    @Query("SELECT * FROM inspections WHERE status = :status AND (device_label LIKE '%' || :query || '%' OR id LIKE '%' || :query || '%' OR notes LIKE '%' || :query || '%') ORDER BY updated_at_ms DESC")
    LiveData<List<InspectionEntity>> searchByStatus(String query, InspectionStatus status);

    @Query("SELECT COUNT(*) FROM inspections")
    LiveData<Integer> observeTotalCount();

    @Query("SELECT COUNT(*) FROM inspections WHERE status = 'COMPLETED'")
    LiveData<Integer> observeCompletedCount();

    @Query("SELECT COUNT(*) FROM inspections WHERE status IN ('CREATED', 'CONNECTING', 'AWAITING_AUTHORIZATION', 'IN_PROGRESS', 'PAUSED_DISCONNECTED')")
    LiveData<Integer> observeActiveCount();

    @Query("UPDATE inspections SET status = :status, connection_summary = :connectionSummary, updated_at_ms = :updatedAtMs WHERE id = :id")
    void updateStatus(String id, InspectionStatus status, String connectionSummary, long updatedAtMs);

    @Query("UPDATE inspections SET status = 'COMPLETED', completed_at_ms = :completedAtMs, updated_at_ms = :completedAtMs WHERE id = :id")
    void markCompleted(String id, long completedAtMs);

    @Query("UPDATE inspections SET device_id = :deviceId, updated_at_ms = :updatedAtMs WHERE id = :id")
    void attachDevice(String id, String deviceId, long updatedAtMs);

    @Query("DELETE FROM inspections WHERE id = :id")
    void deleteById(String id);
}

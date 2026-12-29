package com.phoneproof.core.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.phoneproof.core.database.entity.AttachmentEntity;

import java.util.List;

@Dao
public interface AttachmentDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insert(AttachmentEntity attachment);

    @Query("SELECT * FROM attachments WHERE inspection_id = :inspectionId ORDER BY created_at_ms DESC")
    LiveData<List<AttachmentEntity>> observeForInspection(String inspectionId);

    @Query("SELECT * FROM attachments WHERE inspection_id = :inspectionId ORDER BY created_at_ms ASC")
    List<AttachmentEntity> getForInspectionSync(String inspectionId);

    @Query("DELETE FROM attachments WHERE id = :id")
    void deleteById(String id);
}

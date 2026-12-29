package com.phoneproof.core.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.phoneproof.core.database.entity.TestResultEntity;

import java.util.List;

@Dao
public interface TestResultDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(TestResultEntity result);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insertAllIgnore(List<TestResultEntity> results);

    @Query("SELECT * FROM test_results WHERE inspection_id = :inspectionId ORDER BY category, test_name")
    LiveData<List<TestResultEntity>> observeForInspection(String inspectionId);

    @Query("SELECT * FROM test_results WHERE inspection_id = :inspectionId ORDER BY category, test_name")
    List<TestResultEntity> getForInspectionSync(String inspectionId);

    @Query("SELECT COUNT(*) FROM test_results WHERE status = 'FAIL'")
    LiveData<Integer> observeTotalFailedCount();

    @Query("SELECT COUNT(*) FROM test_results WHERE inspection_id = :inspectionId AND status = 'FAIL'")
    LiveData<Integer> observeFailedCountForInspection(String inspectionId);

    @Query("SELECT COUNT(*) FROM test_results WHERE inspection_id = :inspectionId AND status IN ('PASS', 'FAIL', 'WARNING')")
    LiveData<Integer> observeRecordedCountForInspection(String inspectionId);

    @Query("SELECT * FROM test_results WHERE inspection_id = :inspectionId AND test_id = :testId LIMIT 1")
    TestResultEntity getByInspectionAndTestSync(String inspectionId, String testId);
}

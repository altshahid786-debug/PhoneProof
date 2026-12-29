package com.phoneproof.core.database;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverters;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.phoneproof.core.database.dao.AttachmentDao;
import com.phoneproof.core.database.dao.AuditEventDao;
import com.phoneproof.core.database.dao.CustomerDao;
import com.phoneproof.core.database.dao.DeviceDao;
import com.phoneproof.core.database.dao.DiagnosticTestDao;
import com.phoneproof.core.database.dao.InspectionDao;
import com.phoneproof.core.database.dao.ReportDao;
import com.phoneproof.core.database.dao.ShopSettingsDao;
import com.phoneproof.core.database.dao.TechnicianDao;
import com.phoneproof.core.database.dao.TestResultDao;
import com.phoneproof.core.database.entity.AttachmentEntity;
import com.phoneproof.core.database.entity.AuditEventEntity;
import com.phoneproof.core.database.entity.CustomerEntity;
import com.phoneproof.core.database.entity.DeviceEntity;
import com.phoneproof.core.database.entity.DiagnosticTestEntity;
import com.phoneproof.core.database.entity.InspectionEntity;
import com.phoneproof.core.database.entity.ReportEntity;
import com.phoneproof.core.database.entity.ShopSettingsEntity;
import com.phoneproof.core.database.entity.TechnicianEntity;
import com.phoneproof.core.database.entity.TestResultEntity;
import com.phoneproof.core.model.DiagnosticTestCatalog;
import com.phoneproof.core.model.DiagnosticTestDefinition;
import com.phoneproof.core.model.UuidGenerator;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Offline-first Room database storing all PhoneProof inspections, devices, tests,
 * results, customers, technicians, reports, attachments, shop settings, and audit events.
 */
@Database(
        entities = {
                InspectionEntity.class,
                DeviceEntity.class,
                DiagnosticTestEntity.class,
                TestResultEntity.class,
                CustomerEntity.class,
                TechnicianEntity.class,
                ReportEntity.class,
                AttachmentEntity.class,
                ShopSettingsEntity.class,
                AuditEventEntity.class
        },
        version = 1,
        exportSchema = true
)
@TypeConverters(Converters.class)
public abstract class PhoneProofDatabase extends RoomDatabase {
    private static final String DATABASE_NAME = "phoneproof.db";
    private static volatile PhoneProofDatabase instance;

    private static final ExecutorService IO_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "phoneproof-db-io");
        t.setDaemon(true);
        return t;
    });

    public abstract InspectionDao inspectionDao();

    public abstract DeviceDao deviceDao();

    public abstract DiagnosticTestDao diagnosticTestDao();

    public abstract TestResultDao testResultDao();

    public abstract CustomerDao customerDao();

    public abstract TechnicianDao technicianDao();

    public abstract ReportDao reportDao();

    public abstract AttachmentDao attachmentDao();

    public abstract ShopSettingsDao shopSettingsDao();

    public abstract AuditEventDao auditEventDao();

    public static ExecutorService getIoExecutor() {
        return IO_EXECUTOR;
    }

    public static PhoneProofDatabase getInstance(@NonNull Context context) {
        if (instance == null) {
            synchronized (PhoneProofDatabase.class) {
                if (instance == null) {
                    Context appContext = context.getApplicationContext();
                    instance = Room.databaseBuilder(appContext, PhoneProofDatabase.class, DATABASE_NAME)
                            .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                            .addCallback(new SeedCallback())
                            .build();
                }
            }
        }
        return instance;
    }

    /**
     * Ensures static catalog and default shop row exist even if an existing DB is opened.
     */
    public void ensureSeededAsync() {
        IO_EXECUTOR.execute(() -> {
            seedCatalogIfEmpty(this);
            seedDefaultSettingsIfMissing(this);
        });
    }

    private static void seedCatalogIfEmpty(PhoneProofDatabase db) {
        if (db.diagnosticTestDao().countSync() > 0) {
            return;
        }
        List<DiagnosticTestEntity> entities = new ArrayList<>();
        for (DiagnosticTestDefinition def : DiagnosticTestCatalog.getAllDefinitions()) {
            entities.add(new DiagnosticTestEntity(
                    def.getId(),
                    def.getCategory(),
                    def.getName(),
                    def.getDefaultMethod(),
                    def.isRequiresAdbPhase3(),
                    def.getGuidance(),
                    def.getLimitationNote()
            ));
        }
        db.diagnosticTestDao().insertAll(entities);
    }

    private static void seedDefaultSettingsIfMissing(PhoneProofDatabase db) {
        if (db.shopSettingsDao().getByIdSync(ShopSettingsEntity.DEFAULT_ID) != null) {
            return;
        }
        long now = System.currentTimeMillis();
        ShopSettingsEntity defaults = new ShopSettingsEntity(
                ShopSettingsEntity.DEFAULT_ID,
                "PhoneProof Inspection Desk",
                "",
                "",
                "Lead Technician",
                "This report reflects read-only USB checks and technician observations at the time of inspection. It does not certify hidden internal hardware condition or device authenticity.",
                true,
                now
        );
        db.shopSettingsDao().upsert(defaults);
        db.auditEventDao().insert(new AuditEventEntity(
                UuidGenerator.newId(),
                null,
                "DB_INITIALIZED",
                "Initialized local offline database and seeded diagnostic catalog.",
                now
        ));
    }

    private static final class SeedCallback extends RoomDatabase.Callback {
        @Override
        public void onCreate(@NonNull SupportSQLiteDatabase sqLiteDatabase) {
            super.onCreate(sqLiteDatabase);
            IO_EXECUTOR.execute(() -> {
                PhoneProofDatabase db = instance;
                if (db != null) {
                    seedCatalogIfEmpty(db);
                    seedDefaultSettingsIfMissing(db);
                }
            });
        }
    }
}

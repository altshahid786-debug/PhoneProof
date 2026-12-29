package com.phoneproof.core.model;

import java.util.Objects;

/**
 * Metadata definition for a diagnostic test item in the PhoneProof catalog.
 */
public final class DiagnosticTestDefinition {
    private final String id;
    private final TestCategory category;
    private final String name;
    private final TestMethod defaultMethod;
    private final boolean requiresAdbPhase3;
    private final String guidance;
    private final String limitationNote;

    public DiagnosticTestDefinition(
            String id,
            TestCategory category,
            String name,
            TestMethod defaultMethod,
            boolean requiresAdbPhase3,
            String guidance,
            String limitationNote
    ) {
        this.id = Objects.requireNonNull(id, "id");
        this.category = Objects.requireNonNull(category, "category");
        this.name = Objects.requireNonNull(name, "name");
        this.defaultMethod = Objects.requireNonNull(defaultMethod, "defaultMethod");
        this.requiresAdbPhase3 = requiresAdbPhase3;
        this.guidance = guidance == null ? "" : guidance;
        this.limitationNote = limitationNote == null ? "" : limitationNote;
    }

    public String getId() {
        return id;
    }

    public TestCategory getCategory() {
        return category;
    }

    public String getName() {
        return name;
    }

    public TestMethod getDefaultMethod() {
        return defaultMethod;
    }

    public boolean isRequiresAdbPhase3() {
        return requiresAdbPhase3;
    }

    public String getGuidance() {
        return guidance;
    }

    public String getLimitationNote() {
        return limitationNote;
    }
}

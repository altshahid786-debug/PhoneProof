package com.phoneproof.core.model;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class DiagnosticModelsTest {

    @Test
    public void collectedValueTracksProvenanceAndUnavailability() {
        CollectedValue<String> available = CollectedValue.available("Pixel 8", TestMethod.AUTOMATED_ADB, 1000L);
        assertTrue(available.isAvailable());
        assertEquals("Pixel 8", available.getValue());
        assertEquals(AvailabilityStatus.AVAILABLE, available.getAvailabilityStatus());

        CollectedValue<String> unavailable = CollectedValue.unavailable("ADB disabled", 2000L);
        assertFalse(unavailable.isAvailable());
        assertNull(unavailable.getValue());
        assertEquals(AvailabilityStatus.UNAVAILABLE, unavailable.getAvailabilityStatus());
        assertEquals(TestMethod.UNAVAILABLE, unavailable.getCollectionMethod());
        assertEquals("ADB disabled", unavailable.getLimitations());
    }

    @Test
    public void diagnosticCatalogHasUniqueIdsAcrossAllTenCategories() {
        Set<String> ids = new HashSet<>();
        Set<TestCategory> categories = new HashSet<>();
        for (DiagnosticTestDefinition def : DiagnosticTestCatalog.getAllDefinitions()) {
            assertTrue("Duplicate test ID: " + def.getId(), ids.add(def.getId()));
            categories.add(def.getCategory());
        }
        assertEquals(TestCategory.values().length, categories.size());
    }

    @Test
    public void uuidGeneratorProducesUniqueValidStrings() {
        String a = UuidGenerator.newId();
        String b = UuidGenerator.newId();
        assertFalse(a.equals(b));
        assertEquals(36, a.length());
    }
}

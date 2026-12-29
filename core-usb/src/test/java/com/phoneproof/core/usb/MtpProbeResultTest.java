package com.phoneproof.core.usb;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MtpProbeResultTest {

    @Test
    public void formatsSuccessSummaryWithStorageGiB() {
        long total = 128L * 1024L * 1024L * 1024L;
        long free = 64L * 1024L * 1024L * 1024L;
        MtpProbeResult r = new MtpProbeResult(
                true,
                "Samsung",
                "SM-S928B",
                "1.0",
                total,
                free,
                "Internal: " + MtpProbeResult.formatGiB(total) + " total / " + MtpProbeResult.formatGiB(free) + " free",
                "",
                1000L
        );

        assertTrue(r.isSuccess());
        assertEquals("Samsung SM-S928B", r.getDeviceDisplayName());
        assertTrue(r.toCompactSummary().contains("128.0 GiB total"));
        assertTrue(r.toCompactSummary().contains("64.0 GiB free"));
    }

    @Test
    public void formatsFailureHonestlyWithoutFabricatingValues() {
        MtpProbeResult r = MtpProbeResult.failure("Screen locked", 2000L);
        assertFalse(r.isSuccess());
        assertEquals("Unknown MTP Device", r.getDeviceDisplayName());
        assertEquals(0L, r.getTotalBytes());
        assertTrue(r.toCompactSummary().contains("Screen locked"));
    }
}

package com.phoneproof.core.adb.parser;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class DeviceInfoParserTest {

    @Test
    public void parsesMemInfoAndStorageAndDisplayOutputs() {
        String mem = "MemTotal:        8000000 kB\nMemFree:         1000000 kB\nMemAvailable:    4000000 kB\n";
        assertEquals("7.63 GB total / 3.81 GB available", DeviceInfoParser.parseMemInfoSummary(mem));

        String df = "Filesystem       1K-blocks     Used Available Use% Mounted on\n"
                + "/dev/block/dm-5  115343360 36700160  78643200  32% /data\n";
        assertEquals("110.0 GB total / 75.0 GB free (/data)", DeviceInfoParser.parseStorageDataSummary(df));

        assertEquals("1080x2400", DeviceInfoParser.parseWmValue("Physical size: 1080x2400\n"));
        assertEquals("420", DeviceInfoParser.parseWmValue("Physical density: 420\n"));
    }

    @Test
    public void handlesMalformedOutputsSafely() {
        assertEquals("", DeviceInfoParser.parseMemInfoSummary("unexpected"));
        assertEquals("", DeviceInfoParser.parseStorageDataSummary("header only"));
        assertEquals("", DeviceInfoParser.parseWmValue(""));
    }
}

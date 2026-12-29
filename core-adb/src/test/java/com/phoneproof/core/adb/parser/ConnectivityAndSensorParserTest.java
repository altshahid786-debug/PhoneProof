package com.phoneproof.core.adb.parser;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ConnectivityAndSensorParserTest {

    @Test
    public void parsesSensorInventoryFromAospDump() {
        String dump = "Captured at: 12:00:00\n"
                + "Sensor List:\n"
                + "0x00000001) LSM6DSO Accelerometer         | STMicro         | ver: 1 | type: android.sensor.accelerometer(1)\n"
                + "0x00000002) AK09918 Magnetometer          | AKM             | ver: 1 | type: android.sensor.magnetic_field(2)\n"
                + "0x00000003) TMD3702V Proximity            | AMS             | ver: 1 | type: android.sensor.proximity(8)\n"
                + "Fusion States:\n"
                + "0x00000004) Game Rotation Vector          | AOSP            | ver: 3\n";

        ConnectivityAndSensorParser.SensorSummary s = ConnectivityAndSensorParser.parseSensors(dump);
        assertTrue(s.isAvailable());
        assertEquals(3, s.getSensorCount());
        assertTrue(s.getSummaryText().contains("LSM6DSO Accelerometer"));
        assertFalse(s.getSummaryText().contains("Game Rotation Vector"));
    }

    @Test
    public void parsesWifiAndBluetoothStatesWithoutExposingPii() {
        String wifi = "Wi-Fi is enabled\n"
                + "mWifiInfo SSID: MyPrivateHomeWifi, BSSID: aa:bb:cc:dd:ee:ff, MAC: 11:22:33:44:55:66\n";
        String bt = "Bluetooth Status\n"
                + "  enabled: true\n"
                + "  state: ON\n"
                + "  name: John's Pixel\n";

        ConnectivityAndSensorParser.RadioStatus radios = ConnectivityAndSensorParser.parseRadios(wifi, bt);
        assertTrue(radios.isAnyAvailable());
        assertEquals("Enabled", radios.getWifiState());
        assertEquals("ON", radios.getBluetoothState());
        String summary = radios.toSummary();
        assertFalse(summary.contains("MyPrivateHomeWifi"));
        assertFalse(summary.contains("John's Pixel"));
        assertFalse(summary.contains("aa:bb"));
    }

    @Test
    public void handlesUnavailableAndEmptyDumpsHonesty() {
        ConnectivityAndSensorParser.SensorSummary s = ConnectivityAndSensorParser.parseSensors("");
        assertFalse(s.isAvailable());
        assertEquals(0, s.getSensorCount());
        assertTrue(s.getSummaryText().contains("UNAVAILABLE"));

        ConnectivityAndSensorParser.RadioStatus r = ConnectivityAndSensorParser.parseRadios("", null);
        assertFalse(r.isAnyAvailable());
        assertEquals("UNAVAILABLE", r.getWifiState());
        assertEquals("UNAVAILABLE", r.getBluetoothState());
    }
}

package com.phoneproof.core.model;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AdbCommandAllowlistTest {

    @Test
    public void allowsAllDeclaredReadOnlyOperations() {
        assertFalse(AdbCommandAllowlist.getAllOperations().isEmpty());
        for (AdbCommandAllowlist.Operation op : AdbCommandAllowlist.getAllOperations()) {
            assertTrue("Expected allowed: " + op.getCommand(),
                    AdbCommandAllowlist.isAllowed(op.getCommand()));
            assertEquals(op, AdbCommandAllowlist.requireAllowed(op.getCommand()));
        }
    }

    @Test
    public void blocksDestructiveAndArbitraryCommands() {
        assertFalse(AdbCommandAllowlist.isAllowed(null));
        assertFalse(AdbCommandAllowlist.isAllowed(""));
        assertFalse(AdbCommandAllowlist.isAllowed("rm -rf /sdcard"));
        assertFalse(AdbCommandAllowlist.isAllowed("reboot bootloader"));
        assertFalse(AdbCommandAllowlist.isAllowed("pm uninstall com.example.app"));
        assertFalse(AdbCommandAllowlist.isAllowed("settings put global adb_enabled 0"));
        assertFalse(AdbCommandAllowlist.isAllowed("setprop ro.debuggable 1"));
    }

    @Test
    public void blocksShellInjectionOnAllowlistedPrefixes() {
        assertFalse(AdbCommandAllowlist.isAllowed("getprop ro.product.model; id"));
        assertFalse(AdbCommandAllowlist.isAllowed("getprop ro.product.model && reboot"));
        assertFalse(AdbCommandAllowlist.isAllowed("getprop ro.product.model | cat"));
        assertFalse(AdbCommandAllowlist.isAllowed("dumpsys battery\nrm -rf /"));
        assertFalse(AdbCommandAllowlist.isAllowed("wm size $(id)"));
        assertFalse(AdbCommandAllowlist.isAllowed("dumpsys battery > /sdcard/out.txt"));
    }

    @Test(expected = SecurityException.class)
    public void requireAllowedThrowsSecurityException() {
        AdbCommandAllowlist.requireAllowed("su -c id");
    }
}

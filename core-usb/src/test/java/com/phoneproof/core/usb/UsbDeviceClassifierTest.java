package com.phoneproof.core.usb;

import com.phoneproof.core.model.UsbTransportKind;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class UsbDeviceClassifierTest {

    @Test
    public void detectsCompositeMtpPlusAdbPhoneWithBulkEndpoints() {
        UsbInterfaceSnapshot mtp = new UsbInterfaceSnapshot(
                0, 0, 0x06, 0x01, 0x01, "MTP",
                Arrays.asList(
                        new UsbEndpointSnapshot(0x81, UsbEndpointSnapshot.TYPE_BULK, UsbEndpointSnapshot.DIR_IN, 512),
                        new UsbEndpointSnapshot(0x01, UsbEndpointSnapshot.TYPE_BULK, UsbEndpointSnapshot.DIR_OUT, 512)
                )
        );
        UsbInterfaceSnapshot adb = new UsbInterfaceSnapshot(
                1, 0, 0xFF, 0x42, 0x01, "ADB Interface",
                Arrays.asList(
                        new UsbEndpointSnapshot(0x82, UsbEndpointSnapshot.TYPE_BULK, UsbEndpointSnapshot.DIR_IN, 512),
                        new UsbEndpointSnapshot(0x02, UsbEndpointSnapshot.TYPE_BULK, UsbEndpointSnapshot.DIR_OUT, 512)
                )
        );
        UsbDescriptorSnapshot snapshot = new UsbDescriptorSnapshot(
                "/dev/bus/usb/001/002", 0x18D1, 0x4EE7, 0, 0, 0,
                "Google", "Pixel", true, true, Arrays.asList(mtp, adb)
        );

        UsbDeviceClassifier.Classification c = UsbDeviceClassifier.classify(snapshot);
        assertTrue(c.isAdbInterfacePresent());
        assertTrue(c.isAdbEndpointsValid());
        assertTrue(c.isAdbReady());
        assertEquals(1, c.getAdbInterfaceId());
        assertTrue(c.getDetectedKinds().contains(UsbTransportKind.MTP));
        assertTrue(c.getDetectedKinds().contains(UsbTransportKind.ADB));
        assertEquals("Google", c.getVendorHint());
    }

    @Test
    public void detectsAdbSignatureMissingBulkOutEndpoint() {
        UsbInterfaceSnapshot badAdb = new UsbInterfaceSnapshot(
                0, 0, 0xFF, 0x42, 0x01, "ADB Interface",
                Collections.singletonList(
                        new UsbEndpointSnapshot(0x82, UsbEndpointSnapshot.TYPE_BULK, UsbEndpointSnapshot.DIR_IN, 512)
                )
        );
        UsbDescriptorSnapshot snapshot = new UsbDescriptorSnapshot(
                "/dev/bus/usb/001/003", 0x04E8, 0x6860, 0, 0, 0,
                "Samsung", "Galaxy", true, true, Collections.singletonList(badAdb)
        );

        UsbDeviceClassifier.Classification c = UsbDeviceClassifier.classify(snapshot);
        assertTrue(c.isAdbInterfacePresent());
        assertFalse(c.isAdbEndpointsValid());
        assertFalse(c.isAdbReady());
    }

    @Test
    public void detectsMtpOnlyWhenDebuggingDisabled() {
        UsbInterfaceSnapshot mtp = new UsbInterfaceSnapshot(
                0, 0, 0x06, 0x01, 0x01, "MTP", Collections.emptyList()
        );
        UsbDescriptorSnapshot snapshot = new UsbDescriptorSnapshot(
                "/dev/bus/usb/001/004", 0x2717, 0xFF40, 0, 0, 0,
                "Xiaomi", "Phone", true, false, Collections.singletonList(mtp)
        );

        UsbDeviceClassifier.Classification c = UsbDeviceClassifier.classify(snapshot);
        assertFalse(c.isAdbInterfacePresent());
        assertFalse(c.isAdbReady());
        assertTrue(c.getDetectedKinds().contains(UsbTransportKind.MTP));
        assertEquals("Xiaomi", c.getVendorHint());
    }

    @Test
    public void classifiesZeroInterfaceDeviceAsNone() {
        UsbDescriptorSnapshot snapshot = new UsbDescriptorSnapshot(
                "/dev/bus/usb/001/005", 0x1234, 0x5678, 0, 0, 0,
                "", "", true, false, Collections.emptyList()
        );

        UsbDeviceClassifier.Classification c = UsbDeviceClassifier.classify(snapshot);
        assertEquals(Collections.singletonList(UsbTransportKind.NONE), c.getDetectedKinds());
        assertFalse(c.isLikelyAndroidVendor());
        assertFalse(c.isAdbReady());
    }

    @Test
    public void classifiesHidKeyboardAsNonPhonePeripheral() {
        UsbInterfaceSnapshot hid = new UsbInterfaceSnapshot(
                0, 0, 0x03, 0x01, 0x01, "", Collections.emptyList()
        );
        UsbDescriptorSnapshot snapshot = new UsbDescriptorSnapshot(
                "/dev/bus/usb/001/006", 0x046D, 0xC31C, 0, 0, 0,
                "Logitech", "Keyboard", true, false, Collections.singletonList(hid)
        );

        UsbDeviceClassifier.Classification c = UsbDeviceClassifier.classify(snapshot);
        assertTrue(c.getDetectedKinds().contains(UsbTransportKind.HID));
        assertFalse(c.isAdbInterfacePresent());
        assertTrue(c.getSummary().contains("Non-phone"));
    }

    @Test
    public void identifiesAndroidOpenAccessoryRange() {
        UsbDescriptorSnapshot snapshot = new UsbDescriptorSnapshot(
                "/dev/bus/usb/001/007", 0x18D1, 0x2D01, 0, 0, 0,
                "Google", "Accessory", true, false, Collections.emptyList()
        );

        UsbDeviceClassifier.Classification c = UsbDeviceClassifier.classify(snapshot);
        assertTrue(c.getDetectedKinds().contains(UsbTransportKind.ACCESSORY));
    }

    @Test
    public void identifiesAppleDeviceWithoutLabelingAsAndroid() {
        UsbDescriptorSnapshot snapshot = new UsbDescriptorSnapshot(
                "/dev/bus/usb/001/008", 0x05AC, 0x12A8, 0, 0, 0,
                "Apple Inc.", "iPhone", true, true, Collections.emptyList()
        );

        UsbDeviceClassifier.Classification c = UsbDeviceClassifier.classify(snapshot);
        assertFalse(c.isLikelyAndroidVendor());
        assertFalse(c.isAdbReady());
        assertTrue(c.getVendorHint().contains("Apple"));
        assertTrue(c.getSummary().contains("0x05AC"));
    }
}

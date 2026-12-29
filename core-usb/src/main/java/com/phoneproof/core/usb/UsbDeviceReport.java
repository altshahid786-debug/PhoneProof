package com.phoneproof.core.usb;

/**
 * Combines a UsbDescriptorSnapshot with its honest classification and permission status.
 */
public final class UsbDeviceReport {
    private final UsbDescriptorSnapshot descriptor;
    private final UsbDeviceClassifier.Classification classification;

    public UsbDeviceReport(
            UsbDescriptorSnapshot descriptor,
            UsbDeviceClassifier.Classification classification
    ) {
        this.descriptor = descriptor;
        this.classification = classification;
    }

    public UsbDescriptorSnapshot getDescriptor() {
        return descriptor;
    }

    public UsbDeviceClassifier.Classification getClassification() {
        return classification;
    }

    public String getDisplayTitle() {
        String product = descriptor.getProductName();
        String manufacturer = descriptor.getManufacturerName();
        if (!product.isEmpty()) {
            if (!manufacturer.isEmpty() && !product.toLowerCase().contains(manufacturer.toLowerCase())) {
                return manufacturer + " " + product;
            }
            return product;
        }
        if (!manufacturer.isEmpty()) {
            return manufacturer + " USB Device";
        }
        return classification.getVendorHint() + " (" + getFormattedVidPid() + ")";
    }

    public String getFormattedVidPid() {
        return String.format("0x%04X:0x%04X", descriptor.getVendorId(), descriptor.getProductId());
    }
}

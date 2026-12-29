package com.phoneproof.core.usb;

/**
 * Immutable snapshot of a USB endpoint descriptor for classification and unit testing.
 */
public final class UsbEndpointSnapshot {
    public static final int TYPE_BULK = 2;
    public static final int DIR_OUT = 0x00;
    public static final int DIR_IN = 0x80;

    private final int address;
    private final int type;
    private final int direction;
    private final int maxPacketSize;

    public UsbEndpointSnapshot(int address, int type, int direction, int maxPacketSize) {
        this.address = address;
        this.type = type;
        this.direction = direction;
        this.maxPacketSize = maxPacketSize;
    }

    public int getAddress() {
        return address;
    }

    public int getType() {
        return type;
    }

    public int getDirection() {
        return direction;
    }

    public int getMaxPacketSize() {
        return maxPacketSize;
    }

    public boolean isBulkIn() {
        return type == TYPE_BULK && direction == DIR_IN;
    }

    public boolean isBulkOut() {
        return type == TYPE_BULK && direction == DIR_OUT;
    }
}

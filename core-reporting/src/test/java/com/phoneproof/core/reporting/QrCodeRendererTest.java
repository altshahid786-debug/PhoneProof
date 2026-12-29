package com.phoneproof.core.reporting;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.LuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class QrCodeRendererTest {

    @Test
    public void buildsCompactVerificationPayloadAndRoundTripsThroughQrReader() throws Exception {
        String payload = QrCodeRenderer.buildVerificationPayload(
                "PP-12345678-ABC",
                "0123456789abcdef9999999999999999"
        );
        assertEquals("PHONEPROOF:V1:PP-12345678-ABC:0123456789abcdef", payload);

        BitMatrix matrix = QrCodeRenderer.encodeMatrix(payload, 240);
        assertTrue(matrix.getWidth() >= 240);
        assertTrue(matrix.getHeight() >= 240);

        // Convert BitMatrix back into a grayscale LuminanceSource and independently decode it
        LuminanceSource source = new BitMatrixLuminanceSource(matrix);
        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(source));
        Result decoded = new QRCodeReader().decode(bitmap);
        assertEquals(payload, decoded.getText());
    }

    private static final class BitMatrixLuminanceSource extends LuminanceSource {
        private final byte[] rowBuffer;

        BitMatrixLuminanceSource(BitMatrix matrix) {
            super(matrix.getWidth(), matrix.getHeight());
            int w = matrix.getWidth();
            int h = matrix.getHeight();
            rowBuffer = new byte[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    rowBuffer[y * w + x] = matrix.get(x, y) ? (byte) 0 : (byte) 0xFF;
                }
            }
        }

        @Override
        public byte[] getRow(int y, byte[] row) {
            int w = getWidth();
            if (row == null || row.length < w) {
                row = new byte[w];
            }
            System.arraycopy(rowBuffer, y * w, row, 0, w);
            return row;
        }

        @Override
        public byte[] getMatrix() {
            return rowBuffer;
        }
    }
}

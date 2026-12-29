package com.phoneproof.core.reporting;

import android.graphics.Bitmap;
import android.graphics.Color;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.util.EnumMap;
import java.util.Map;

/**
 * Generates standards-compliant ISO/IEC 18004 QR verification matrices and bitmaps
 * using Apache-2.0 ZXing Core (zero transitive dependencies).
 */
public final class QrCodeRenderer {
    private QrCodeRenderer() {
    }

    public static String buildVerificationPayload(String verificationId, String sha256Hex) {
        String shortHash = (sha256Hex != null && sha256Hex.length() >= 16)
                ? sha256Hex.substring(0, 16)
                : (sha256Hex == null ? "" : sha256Hex);
        return "PHONEPROOF:V1:" + verificationId + ":" + shortHash;
    }

    public static BitMatrix encodeMatrix(String payload, int sizePx) throws WriterException {
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.MARGIN, 2);
        return new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints);
    }

    public static Bitmap renderBitmap(String payload, int sizePx) throws WriterException {
        BitMatrix matrix = encodeMatrix(payload, sizePx);
        int width = matrix.getWidth();
        int height = matrix.getHeight();
        int[] pixels = new int[width * height];
        for (int y = 0; y < height; y++) {
            int offset = y * width;
            for (int x = 0; x < width; x++) {
                pixels[offset + x] = matrix.get(x, y) ? Color.BLACK : Color.WHITE;
            }
        }
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height);
        return bitmap;
    }

    public static Bitmap renderBitmapOrNull(String payload, int sizePx) {
        try {
            return renderBitmap(payload, sizePx);
        } catch (WriterException ex) {
            return null;
        }
    }
}

package com.phoneproof.app.ui.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Renders full-bleed solid colors, grey levels, gradients, and alignment grid patterns
 * strictly as a controller-side visual reference (never claims automated target-screen testing).
 */
public class ReferencePatternView extends View {

    public enum Pattern {
        BLACK("Black (Backlight Bleed / Stuck Pixels)", Color.BLACK),
        WHITE("White (Uniformity / Burn-In)", Color.WHITE),
        RED("Red (Sub-Pixel Reference)", Color.rgb(255, 0, 0)),
        GREEN("Green (Sub-Pixel Reference)", Color.rgb(0, 255, 0)),
        BLUE("Blue (Sub-Pixel Reference)", Color.rgb(0, 0, 255)),
        MID_GREY("50% Grey (OLED Banding / Retention)", Color.rgb(128, 128, 128)),
        GRADIENT("Luminance Gradient (Banding Check)", Color.BLACK),
        GRID("Edge & Corner Alignment Grid", Color.rgb(18, 24, 38));

        private final String label;
        private final int solidColor;

        Pattern(String label, int solidColor) {
            this.label = label;
            this.solidColor = solidColor;
        }

        public String getLabel() {
            return label;
        }
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Pattern currentPattern = Pattern.BLACK;
    @Nullable
    private Shader gradientShader;

    public ReferencePatternView(Context context) {
        super(context);
    }

    public ReferencePatternView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public ReferencePatternView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public Pattern getCurrentPattern() {
        return currentPattern;
    }

    public void setPattern(@NonNull Pattern pattern) {
        this.currentPattern = pattern;
        invalidate();
    }

    public Pattern nextPattern() {
        Pattern[] values = Pattern.values();
        currentPattern = values[(currentPattern.ordinal() + 1) % values.length];
        invalidate();
        return currentPattern;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            gradientShader = new LinearGradient(
                    0, 0, w, 0,
                    Color.BLACK, Color.WHITE,
                    Shader.TileMode.CLAMP
            );
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        if (currentPattern == Pattern.GRADIENT && gradientShader != null) {
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(gradientShader);
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
            return;
        }

        if (currentPattern == Pattern.GRID) {
            canvas.drawColor(currentPattern.solidColor);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f);
            paint.setColor(Color.rgb(45, 212, 191));
            int step = Math.max(48, Math.min(w, h) / 8);
            for (int x = 0; x <= w; x += step) {
                canvas.drawLine(x, 0, x, h, paint);
            }
            for (int y = 0; y <= h; y += step) {
                canvas.drawLine(0, y, w, y, paint);
            }
            paint.setStrokeWidth(6f);
            paint.setColor(Color.rgb(245, 158, 11));
            canvas.drawRect(3, 3, w - 3, h - 3, paint);
            return;
        }

        paint.setShader(null);
        canvas.drawColor(currentPattern.solidColor);
    }
}

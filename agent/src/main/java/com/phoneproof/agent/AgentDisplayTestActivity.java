package com.phoneproof.agent;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

/**
 * Fullscreen 8-pattern display test running natively ON the inspected target phone.
 */
public class AgentDisplayTestActivity extends AppCompatActivity {
    private static final String[] NAMES = {
            "Black (Backlight Bleed)",
            "White (Dead Pixels / Tint)",
            "Red Sub-Pixel",
            "Green Sub-Pixel",
            "Blue Sub-Pixel",
            "50% Grey (Uniformity / Burn-In)",
            "Greyscale Gradient (Banding)",
            "Alignment Grid"
    };

    private int index = 0;
    private PatternView patternView;
    private TextView hud;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);

        FrameLayout root = new FrameLayout(this);
        patternView = new PatternView(this);
        root.addView(patternView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        hud = new TextView(this);
        hud.setTextColor(Color.WHITE);
        hud.setBackgroundColor(0xAA000000);
        hud.setPadding(32, 18, 32, 18);
        hud.setGravity(Gravity.CENTER);
        hud.setOnClickListener(v -> finish());
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.bottomMargin = 48;
        root.addView(hud, lp);

        patternView.setOnClickListener(v -> {
            index = (index + 1) % NAMES.length;
            update();
        });
        update();
        setContentView(root);
    }

    private void update() {
        patternView.setPattern(index);
        hud.setText((index + 1) + "/" + NAMES.length + ": " + NAMES[index] + "  •  Tap screen to cycle • Tap here to Close");
    }

    private static final class PatternView extends View {
        private int mode = 0;
        private final Paint paint = new Paint();

        PatternView(android.content.Context ctx) {
            super(ctx);
        }

        void setPattern(int mode) {
            this.mode = mode;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            paint.setShader(null);
            switch (mode) {
                case 0: canvas.drawColor(Color.BLACK); break;
                case 1: canvas.drawColor(Color.WHITE); break;
                case 2: canvas.drawColor(Color.RED); break;
                case 3: canvas.drawColor(Color.GREEN); break;
                case 4: canvas.drawColor(Color.BLUE); break;
                case 5: canvas.drawColor(Color.rgb(128, 128, 128)); break;
                case 6:
                    paint.setShader(new LinearGradient(0, 0, w, 0, Color.BLACK, Color.WHITE, Shader.TileMode.CLAMP));
                    canvas.drawRect(0, 0, w, h, paint);
                    break;
                default:
                    canvas.drawColor(Color.BLACK);
                    paint.setColor(Color.argb(120, 255, 255, 255));
                    paint.setStrokeWidth(2f);
                    for (int x = 0; x <= w; x += 64) canvas.drawLine(x, 0, x, h, paint);
                    for (int y = 0; y <= h; y += 64) canvas.drawLine(0, y, w, y, paint);
                    paint.setColor(Color.rgb(45, 212, 191));
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(4f);
                    canvas.drawCircle(w / 2f, h / 2f, Math.min(w, h) * 0.25f, paint);
                    paint.setStyle(Paint.Style.FILL);
                    break;
            }
        }
    }
}

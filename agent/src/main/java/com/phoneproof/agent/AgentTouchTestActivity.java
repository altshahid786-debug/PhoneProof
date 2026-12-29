package com.phoneproof.agent;

import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

/**
 * Native 5x8 touchscreen dead-zone grid + simultaneous multi-touch finger counter.
 */
public class AgentTouchTestActivity extends AppCompatActivity {
    public static final String EXTRA_COVERAGE_PCT = "coveragePct";
    public static final String EXTRA_MAX_TOUCHES = "maxTouches";

    private static final int COLS = 5;
    private static final int ROWS = 8;

    private TextView hud;
    private TouchGridView gridView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);

        FrameLayout root = new FrameLayout(this);
        gridView = new TouchGridView(this);
        root.addView(gridView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        hud = new TextView(this);
        hud.setTextColor(Color.WHITE);
        hud.setBackgroundColor(0xCC000000);
        hud.setPadding(32, 18, 32, 18);
        hud.setGravity(Gravity.CENTER);
        hud.setText("Drag across all 40 tiles • Tap here when Done");
        hud.setOnClickListener(v -> finishWithResult());
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.topMargin = 36;
        root.addView(hud, lp);

        setContentView(root);
    }

    private void finishWithResult() {
        Intent data = new Intent();
        data.putExtra(EXTRA_COVERAGE_PCT, gridView.getCoveragePct());
        data.putExtra(EXTRA_MAX_TOUCHES, gridView.getMaxTouches());
        setResult(RESULT_OK, data);
        finish();
    }

    private final class TouchGridView extends View {
        private final boolean[] hit = new boolean[COLS * ROWS];
        private int hitCount = 0;
        private int maxTouches = 0;
        private final Paint cellPaint = new Paint();
        private final Paint borderPaint = new Paint();

        TouchGridView(android.content.Context ctx) {
            super(ctx);
            borderPaint.setColor(Color.rgb(11, 15, 23));
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(4f);
        }

        int getCoveragePct() {
            return (int) Math.round((hitCount * 100.0) / (COLS * ROWS));
        }

        int getMaxTouches() {
            return maxTouches;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float cw = getWidth() / (float) COLS;
            float ch = getHeight() / (float) ROWS;
            for (int r = 0; r < ROWS; r++) {
                for (int c = 0; c < COLS; c++) {
                    int idx = r * COLS + c;
                    cellPaint.setColor(hit[idx] ? Color.rgb(34, 197, 94) : Color.rgb(25, 34, 52));
                    float l = c * cw, t = r * ch;
                    canvas.drawRect(l, t, l + cw, t + ch, cellPaint);
                    canvas.drawRect(l, t, l + cw, t + ch, borderPaint);
                }
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int pCount = event.getPointerCount();
            if (pCount > maxTouches) {
                maxTouches = pCount;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN
                    || event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN
                    || event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                float cw = getWidth() / (float) COLS;
                float ch = getHeight() / (float) ROWS;
                for (int i = 0; i < pCount; i++) {
                    int col = Math.min(COLS - 1, Math.max(0, (int) (event.getX(i) / cw)));
                    int row = Math.min(ROWS - 1, Math.max(0, (int) (event.getY(i) / ch)));
                    int idx = row * COLS + col;
                    if (!hit[idx]) {
                        hit[idx] = true;
                        hitCount++;
                    }
                }
                invalidate();
                hud.setText("Coverage: " + getCoveragePct() + "% (" + hitCount + "/40) • Max fingers: "
                        + maxTouches + " • Tap here when Done");
            }
            return true;
        }
    }
}

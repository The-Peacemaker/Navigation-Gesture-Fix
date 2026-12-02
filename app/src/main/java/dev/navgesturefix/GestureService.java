package dev.navgesturefix;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.Color;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.graphics.drawable.GradientDrawable;
import android.view.animation.DecelerateInterpolator;

public class GestureService extends AccessibilityService {

    private WindowManager wm;
    private View bottomBar;
    private View leftEdge;
    private View rightEdge;
    private View bottomCover;
    private View leftIndicator;
    private View rightIndicator;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        createOverlays();
        applyNavSettings();
        Toast.makeText(this, "GestureGuard active", Toast.LENGTH_SHORT).show();
    }

    private void createOverlays() {
        removeOverlays();
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int bottomH = dp(28);
        int edgeW = dp(18);
        int screenH = dm.heightPixels;

        bottomBar = makeTouchView();
        bottomBar.setOnTouchListener(new BottomGestureListener());
        addOverlay(bottomBar, WindowManager.LayoutParams.MATCH_PARENT, bottomH,
                Gravity.BOTTOM | Gravity.START, 0, 0, false);

        leftIndicator = makeIndicator(true);
        addOverlay(leftIndicator, dp(36), dp(120),
                Gravity.CENTER_VERTICAL | Gravity.START, -dp(40), 0, true);

        rightIndicator = makeIndicator(false);
        addOverlay(rightIndicator, dp(36), dp(120),
                Gravity.CENTER_VERTICAL | Gravity.END, -dp(40), 0, true);

        leftEdge = makeTouchView();
        leftEdge.setOnTouchListener(new EdgeGestureListener(true, leftIndicator));
        addOverlay(leftEdge, edgeW, screenH - dp(120),
                Gravity.BOTTOM | Gravity.START, 0, dp(60), false);

        rightEdge = makeTouchView();
        rightEdge.setOnTouchListener(new EdgeGestureListener(false, rightIndicator));
        addOverlay(rightEdge, edgeW, screenH - dp(120),
                Gravity.BOTTOM | Gravity.END, 0, dp(60), false);

        attachInsetsListener(leftEdge);
        attachInsetsListener(rightEdge);
    }

    private void attachInsetsListener(final View edge) {
        edge.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int imeBottom = 0;
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    imeBottom = insets.getInsets(WindowInsets.Type.ime()).bottom;
                } else {
                    imeBottom = insets.getSystemWindowInsetBottom();
                }
                adjustEdgeForIme(edge, imeBottom);
                return insets;
            }
        });
        edge.requestApplyInsets();
    }

    private void adjustEdgeForIme(View edge, int imeBottom) {
        if (edge == null || !edge.isAttachedToWindow()) return;
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int screenH = dm.heightPixels;
        int bottomMargin = dp(60);
        int topMargin = dp(60);
        int availableH = screenH - topMargin - bottomMargin - imeBottom;
        if (availableH < dp(120)) availableH = dp(120);
        int newY = bottomMargin + imeBottom;
        WindowManager.LayoutParams lp = (WindowManager.LayoutParams) edge.getLayoutParams();
        if (lp.height != availableH || lp.y != newY) {
            lp.height = availableH;
            lp.y = newY;
            try { wm.updateViewLayout(edge, lp); } catch (Exception ignored) {}
        }
    }

    private View makeTouchView() {
        FrameLayout v = new FrameLayout(this);
        v.setBackgroundColor(Color.TRANSPARENT);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }

    private View makeIndicator(boolean left) {
        TextView tv = new TextView(this);
        tv.setText(left ? "<" : ">");
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(20);
        tv.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#CC202020"));
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), Color.parseColor("#55FFFFFF"));
        tv.setBackground(bg);
        tv.setAlpha(0f);
        tv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return tv;
    }

    private void addOverlay(View v, int w, int h, int gravity, int x, int y, boolean notTouchable) {
        int type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
        if (notTouchable) flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(w, h, type, flags, PixelFormat.TRANSLUCENT);
        lp.gravity = gravity;
        lp.x = x;
        lp.y = y;
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        wm.addView(v, lp);
    }

    private void removeOverlays() {
        removeView(bottomCover); bottomCover = null;
        removeView(bottomBar); bottomBar = null;
        removeView(leftEdge); leftEdge = null;
        removeView(rightEdge); rightEdge = null;
        removeView(leftIndicator); leftIndicator = null;
        removeView(rightIndicator); rightIndicator = null;
    }

    private void removeView(View v) {
        if (v != null && v.isAttachedToWindow()) {
            try { wm.removeView(v); } catch (Exception ignored) {}
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    public void applyNavSettings() {
        // Disable Oplus gesture pipeline (nav mode 0 = 3-button) and hide the bar.
        // The companion provides gesture UX via accessibility overlays.
        tryWriteSecure("navigation_mode", "0");
        tryWriteGlobal("policy_control", "immersive.navigation=*");
        tryWriteSecure("hide_navigationbar_enable", "1");
    }

    private void tryWriteSecure(String key, String value) {
        try { Settings.Secure.putString(getContentResolver(), key, value); } catch (Exception ignored) {}
    }
    private void tryWriteGlobal(String key, String value) {
        try { Settings.Global.putString(getContentResolver(), key, value); } catch (Exception ignored) {}
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override
    public void onInterrupt() { }

    @Override
    public boolean onUnbind(Intent intent) {
        removeOverlays();
        handler.removeCallbacksAndMessages(null);
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        removeOverlays();
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private class BottomGestureListener implements View.OnTouchListener {
        float downX, downY;
        long downTime;
        boolean triggered;
        boolean recentsArmed;
        final Runnable fireRecents = new Runnable() {
            @Override public void run() {
                if (!triggered && recentsArmed) {
                    triggered = true;
                    recentsArmed = false;
                    performGlobalAction(GLOBAL_ACTION_RECENTS);
                }
            }
        };

        @Override public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX(); downY = e.getRawY();
                    downTime = System.currentTimeMillis();
                    triggered = false;
                    recentsArmed = false;
                    handler.removeCallbacks(fireRecents);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    if (triggered) return true;
                    float dy = downY - e.getRawY();
                    float dx = Math.abs(e.getRawX() - downX);
                    if (dy > dp(48) && dy > dx * 1.2f) {
                        if (!recentsArmed) {
                            recentsArmed = true;
                            long elapsed = System.currentTimeMillis() - downTime;
                            long delay = Math.max(0, 420 - elapsed);
                            handler.postDelayed(fireRecents, delay);
                        }
                    } else if (dx > dp(40) || e.getRawY() > downY + dp(24)) {
                        recentsArmed = false;
                        handler.removeCallbacks(fireRecents);
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    handler.removeCallbacks(fireRecents);
                    if (triggered) return true;
                    float dy = downY - e.getRawY();
                    float dx = Math.abs(e.getRawX() - downX);
                    long elapsed = System.currentTimeMillis() - downTime;
                    if (dy > dp(48) && dy > dx * 1.2f) {
                        if (elapsed >= 380) {
                            performGlobalAction(GLOBAL_ACTION_RECENTS);
                        } else {
                            performGlobalAction(GLOBAL_ACTION_HOME);
                        }
                        triggered = true;
                    }
                    recentsArmed = false;
                    return true;
                }
            }
            return false;
        }
    }

    private class EdgeGestureListener implements View.OnTouchListener {
        final boolean left;
        final View indicator;
        float downX, downY;
        boolean triggered;
        boolean showing;
        EdgeGestureListener(boolean left, View indicator) { this.left = left; this.indicator = indicator; }
        @Override public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX(); downY = e.getRawY(); triggered = false; showing = false;
                    hideIndicator();
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    if (triggered) return true;
                    float dx = e.getRawX() - downX;
                    float dy = Math.abs(e.getRawY() - downY);
                    float inward = left ? dx : -dx;
                    if (inward > dp(8) && inward > dy * 0.7f) {
                        showIndicator(inward);
                    } else if (inward <= dp(4)) {
                        hideIndicator();
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    float dx = e.getRawX() - downX;
                    float dy = Math.abs(e.getRawY() - downY);
                    float inward = left ? dx : -dx;
                    boolean commit = !triggered && inward > dp(72) && inward > dy * 0.8f;
                    animateIndicatorOut(commit);
                    if (commit) {
                        performGlobalAction(GLOBAL_ACTION_BACK);
                        triggered = true;
                    }
                    return true;
                }
            }
            return false;
        }

        private void showIndicator(float inward) {
            if (indicator == null || !indicator.isAttachedToWindow()) return;
            showing = true;
            float progress = Math.min(1f, inward / dp(72));
            float tx = (left ? 1f : -1f) * dp(52) * progress;
            indicator.setTranslationX(tx);
            indicator.setAlpha(Math.min(1f, 0.3f + progress * 0.9f));
            float scale = 0.85f + 0.15f * progress;
            indicator.setScaleX(scale);
            indicator.setScaleY(scale);
        }

        private void hideIndicator() {
            if (indicator == null) return;
            showing = false;
            indicator.animate().cancel();
            indicator.setAlpha(0f);
            indicator.setTranslationX(0f);
            indicator.setScaleX(0.85f);
            indicator.setScaleY(0.85f);
        }

        private void animateIndicatorOut(boolean commit) {
            if (indicator == null) return;
            showing = false;
            if (commit) {
                indicator.animate().alpha(0f).scaleX(1.1f).scaleY(1.1f)
                    .setDuration(150).setInterpolator(new DecelerateInterpolator()).start();
            } else {
                indicator.animate().alpha(0f).translationX(0f).scaleX(0.85f).scaleY(0.85f)
                    .setDuration(120).setInterpolator(new DecelerateInterpolator()).start();
            }
        }
    }
}

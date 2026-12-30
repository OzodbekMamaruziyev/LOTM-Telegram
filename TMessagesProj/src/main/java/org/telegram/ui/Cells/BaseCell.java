/*
 * This is the source code of Telegram for Android v. 1.3.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.ui.Cells;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.FileLog;

public abstract class BaseCell extends ViewGroup {

    private final class CheckForTap implements Runnable {
        public void run() {
            if (pendingCheckForLongPress == null) {
                pendingCheckForLongPress = new CheckForLongPress();
            }
            pendingCheckForLongPress.currentPressCount = ++pressCount;
            postDelayed(pendingCheckForLongPress, ViewConfiguration.getLongPressTimeout() - ViewConfiguration.getTapTimeout());
        }
    }

    class CheckForLongPress implements Runnable {
        public int currentPressCount;

        public void run() {
            if (checkingForLongPress && getParent() != null && currentPressCount == pressCount) {
                checkingForLongPress = false;
                if (onLongPress()) {
                    try {
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    } catch (Exception ignore) {}
                    MotionEvent event = MotionEvent.obtain(0, 0, MotionEvent.ACTION_CANCEL, 0, 0, 0);
                    onTouchEvent(event);
                    event.recycle();
                }
            }
        }
    }

    private boolean checkingForLongPress = false;
    private CheckForLongPress pendingCheckForLongPress = null;
    private int pressCount = 0;
    private CheckForTap pendingCheckForTap = null;

    public BaseCell(Context context) {
        super(context);
        setWillNotDraw(false);
        setFocusable(true);
        setHapticFeedbackEnabled(true);
    }

    public static void setDrawableBounds(Drawable drawable, int x, int y) {
        setDrawableBounds(drawable, x, y, drawable.getIntrinsicWidth(), drawable.getIntrinsicHeight());
    }

    public static void setDrawableBounds(Drawable drawable, float x, float y) {
        setDrawableBounds(drawable, (int) x, (int) y, drawable.getIntrinsicWidth(), drawable.getIntrinsicHeight());
    }

    public static float setDrawableBounds(Drawable drawable, float x, float y, float h) {
        float w = drawable.getIntrinsicWidth() * h / drawable.getIntrinsicHeight();
        setDrawableBounds(drawable, (int) x, (int) y, (int) w, (int) h);
        return w;
    }

    public static void setDrawableBounds(Drawable drawable, int x, int y, int w, int h) {
        if (drawable != null) {
            drawable.setBounds(x, y, x + w, y + h);
        }
    }

    public static void setDrawableBounds(Drawable drawable, float x, float y, int w, int h) {
        if (drawable != null) {
            drawable.setBounds((int) x, (int) y, (int) x + w, (int) y + h);
        }
    }

    protected void startCheckLongPress() {
        if (checkingForLongPress) {
            return;
        }
        checkingForLongPress = true;
        if (pendingCheckForTap == null) {
            pendingCheckForTap = new CheckForTap();
        }
        postDelayed(pendingCheckForTap, ViewConfiguration.getTapTimeout());
    }

    protected void cancelCheckLongPress() {
        checkingForLongPress = false;
        if (pendingCheckForLongPress != null) {
            removeCallbacks(pendingCheckForLongPress);
        }
        if (pendingCheckForTap != null) {
            removeCallbacks(pendingCheckForTap);
        }
    }

    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }

    protected boolean onLongPress() {
        return true;
    }

    public int getBoundsLeft() {
        return 0;
    }

    public int getBoundsRight() {
        return getWidth();
    }

    /** Redraws the cell past the subclass invalidate() guards; spoiler animation ticks rely on it. */
    public void invalidateLite() {
        super.invalidate();
    }

    private boolean jellyPressedState = false;

    protected boolean allowJellyPress() {
        return !(this instanceof ChatMessageCell);
    }

    @Override
    public void setPressed(boolean pressed) {
        super.setPressed(pressed);
        if (allowJellyPress() && org.telegram.ui.liquidglass.LiquidGlassJellyAnimator.isJellyEnabled()) {
            if (pressed != jellyPressedState) {
                jellyPressedState = pressed;
                animate().cancel();
                if (pressed) {
                    if (getWidth() > 0 && getHeight() > 0) {
                        setPivotX(getWidth() * 0.5f);
                        setPivotY(getHeight() * 0.5f);
                    }
                    animate()
                            .scaleX(0.986f)
                            .scaleY(0.968f)
                            .setDuration(75L)
                            .setInterpolator(new android.view.animation.DecelerateInterpolator())
                            .start();
                } else {
                    animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(340L)
                            .setInterpolator(new android.view.animation.OvershootInterpolator(1.9f))
                            .start();
                }
            }
        } else if (jellyPressedState) {
            jellyPressedState = false;
            animate().cancel();
            setScaleX(1f);
            setScaleY(1f);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (jellyPressedState || getScaleX() != 1f || getScaleY() != 1f) {
            jellyPressedState = false;
            animate().cancel();
            setScaleX(1f);
            setScaleY(1f);
        }
    }

    public static class RippleDrawableSafe extends RippleDrawable {
        private static final long RIPPLE_DURATION_MS = 460L;
        private final boolean hasOwnWaterRipple;
        private boolean isPressedState;
        private float hotspotX = Float.NaN;
        private float hotspotY = Float.NaN;
        private long rippleStartMs = 0L;

        public RippleDrawableSafe(@NonNull ColorStateList color, @Nullable Drawable content, @Nullable Drawable mask) {
            super(color, content, mask);
            hasOwnWaterRipple = content instanceof org.telegram.ui.liquidglass.LiquidGlassButtonDrawable;
        }

        @Override
        public void setHotspot(float x, float y) {
            hotspotX = x;
            hotspotY = y;
            super.setHotspot(x, y);
        }

        @Override
        protected boolean onStateChange(@NonNull int[] stateSet) {
            boolean pressed = false;
            for (int s : stateSet) {
                if (s == android.R.attr.state_pressed) {
                    pressed = true;
                    break;
                }
            }
            if (pressed != isPressedState) {
                if (!isPressedState && pressed && !hasOwnWaterRipple) {
                    rippleStartMs = android.os.SystemClock.uptimeMillis();
                }
                isPressedState = pressed;
            }
            return super.onStateChange(stateSet);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            final int save = canvas.save();
            try {
                super.draw(canvas);
                if (!hasOwnWaterRipple && rippleStartMs > 0L
                        && org.telegram.ui.liquidglass.LiquidGlassPreferences.effectiveWaterIntensity() > 0.01f) {
                    long elapsed = android.os.SystemClock.uptimeMillis() - rippleStartMs;
                    if (elapsed >= 0L && elapsed < RIPPLE_DURATION_MS) {
                        android.graphics.Rect b = getBounds();
                        if (b.width() > 4 && b.height() > 4) {
                            float cx = (!Float.isNaN(hotspotX) && hotspotX >= b.left && hotspotX <= b.right)
                                ? hotspotX : b.exactCenterX();
                            float cy = (!Float.isNaN(hotspotY) && hotspotY >= b.top && hotspotY <= b.bottom)
                                ? hotspotY : b.exactCenterY();
                            float maxR = Math.min(Math.max(b.width(), b.height()) * 0.75f, org.telegram.messenger.AndroidUtilities.dp(150));
                            canvas.save();
                            canvas.clipRect(b);
                            org.telegram.ui.liquidglass.LiquidGlassPaintHelper.drawWaterTouchRipple(
                                canvas,
                                cx,
                                cy,
                                maxR,
                                elapsed / (float) RIPPLE_DURATION_MS,
                                0xFF7FD9FF,
                                org.telegram.ui.ActionBar.Theme.isCurrentThemeDark(),
                                0.75f
                            );
                            canvas.restore();
                            invalidateSelf();
                        }
                    } else if (elapsed >= RIPPLE_DURATION_MS) {
                        rippleStartMs = 0L;
                    }
                }
            } catch (Exception e) {
                FileLog.e("probably forgot to put setCallback", e);
            } finally {
                canvas.restoreToCount(save);
            }
        }
    }
}

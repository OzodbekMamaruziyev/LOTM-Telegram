package org.telegram.ui.Components;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.StateListAnimator;
import android.view.View;
import android.view.animation.OvershootInterpolator;

public class ScaleStateListAnimator {

    public static void apply(View view) {
        apply(view, .1f, 1.5f);
    }

    public static void apply(View view, float scale, float tension) {
        if (view == null) {
            return;
        }

        AnimatorSet pressedAnimator = new AnimatorSet();
        AnimatorSet defaultAnimator = new AnimatorSet();
        if (org.telegram.ui.liquidglass.LiquidGlassJellyAnimator.isJellyEnabled()) {
            final float s = Math.max(scale, 0.055f);
            pressedAnimator.playTogether(
                    ObjectAnimator.ofFloat(view, View.SCALE_X, 1f + s * 0.45f),
                    ObjectAnimator.ofFloat(view, View.SCALE_Y, 1f - s * 1.35f)
            );
            pressedAnimator.setDuration(85);

            ObjectAnimator releaseX = ObjectAnimator.ofFloat(view, View.SCALE_X, 1f);
            releaseX.setDuration(380);
            releaseX.setInterpolator(new OvershootInterpolator(tension * 1.45f));

            ObjectAnimator releaseY = ObjectAnimator.ofFloat(view, View.SCALE_Y, 1f);
            releaseY.setDuration(450);
            releaseY.setInterpolator(new OvershootInterpolator(tension * 1.65f));

            defaultAnimator.playTogether(releaseX, releaseY);
        } else {
            pressedAnimator.playTogether(
                    ObjectAnimator.ofFloat(view, View.SCALE_X, 1f - scale),
                    ObjectAnimator.ofFloat(view, View.SCALE_Y, 1f - scale)
            );
            pressedAnimator.setDuration(80);

            defaultAnimator.playTogether(
                    ObjectAnimator.ofFloat(view, View.SCALE_X, 1f),
                    ObjectAnimator.ofFloat(view, View.SCALE_Y, 1f)
            );
            defaultAnimator.setInterpolator(new OvershootInterpolator(tension));
            defaultAnimator.setDuration(350);
        }

        StateListAnimator scaleStateListAnimator = new StateListAnimator();

        scaleStateListAnimator.addState(new int[]{android.R.attr.state_pressed}, pressedAnimator);
        scaleStateListAnimator.addState(new int[0], defaultAnimator);

        view.setStateListAnimator(scaleStateListAnimator);
    }

    public static void reset(View view) {
        view.setStateListAnimator(null);
    }

}

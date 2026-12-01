package com.github.xfalcon.vhosts.util;

import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import com.github.xfalcon.vhosts.R;

public final class SystemBarInsets {
    private SystemBarInsets() { }

    public static void apply(AppCompatActivity activity) {
        Window window = activity.getWindow();
        int toolbarColor = ContextCompat.getColor(activity, R.color.primary);
        if (Build.VERSION.SDK_INT < 30) {
            if (Build.VERSION.SDK_INT >= 21) window.setStatusBarColor(toolbarColor);
            return;
        }
        window.setDecorFitsSystemWindows(false);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setStatusBarContrastEnforced(false);
        // Extend the toolbar color under the clock and cutout, keeping its controls below them.
        View root = (View) activity.findViewById(android.R.id.content).getParent();
        ColorDrawable statusBackground = new ColorDrawable(toolbarColor);
        root.getOverlay().add(statusBackground);
        int left = root.getPaddingLeft(), top = root.getPaddingTop();
        int right = root.getPaddingRight(), bottom = root.getPaddingBottom();
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets safe = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            view.setPadding(left + safe.left, top + safe.top, right + safe.right, bottom + safe.bottom);
            statusBackground.setBounds(0, 0, view.getWidth(), safe.top);
            return WindowInsets.CONSUMED;
        });
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                statusBackground.setBounds(0, 0, r - l, v.getPaddingTop() - top));
        WindowInsetsController controller = window.getInsetsController();
        if (controller != null) {
            controller.setSystemBarsAppearance(WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
        }
        root.requestApplyInsets();
    }
}

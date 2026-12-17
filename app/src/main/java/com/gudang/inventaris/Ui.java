package com.gudang.inventaris;

import android.app.Activity;
import android.os.Build;
import android.view.View;
import android.view.WindowInsets;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Locale;

/** Utilitas tampilan bersama. */
final class Ui {

    static final Locale ID = Locale.forLanguageTag("id-ID");

    private Ui() {
    }

    static NumberFormat num() {
        return NumberFormat.getIntegerInstance(ID);
    }

    static SimpleDateFormat date(String pattern) {
        return new SimpleDateFormat(pattern, ID);
    }

    /** Header memanjang di belakang status bar; bar bawah tidak tertutup navigasi/keyboard. */
    @SuppressWarnings("deprecation")
    static void edgeToEdge(Activity a, final View root, final View header, final View bottom) {
        if (Build.VERSION.SDK_INT >= 30) {
            a.getWindow().setDecorFitsSystemWindows(false);
        } else {
            a.getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        final int headerTop = header.getPaddingTop();
        final int bottomPad = bottom.getPaddingBottom();

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bot, left, right;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                android.graphics.Insets ime = insets.getInsets(WindowInsets.Type.ime());
                top = bars.top;
                bot = Math.max(bars.bottom, ime.bottom);
                left = bars.left;
                right = bars.right;
            } else {
                top = insets.getSystemWindowInsetTop();
                bot = insets.getSystemWindowInsetBottom();
                left = insets.getSystemWindowInsetLeft();
                right = insets.getSystemWindowInsetRight();
            }
            root.setPadding(left, 0, right, 0);
            header.setPadding(header.getPaddingLeft(), headerTop + top,
                    header.getPaddingRight(), header.getPaddingBottom());
            bottom.setPadding(bottom.getPaddingLeft(), bottom.getPaddingTop(),
                    bottom.getPaddingRight(), bottomPad + bot);
            return insets;
        });
        root.requestApplyInsets();
    }

    static long startOfDay(java.util.Calendar c) {
        c.set(java.util.Calendar.HOUR_OF_DAY, 0);
        c.set(java.util.Calendar.MINUTE, 0);
        c.set(java.util.Calendar.SECOND, 0);
        c.set(java.util.Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    static int dp(Activity a, int v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }
}

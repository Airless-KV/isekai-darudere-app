package com.airlesskv.isekaidarudere.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.bumptech.glide.Glide;
import com.airlesskv.isekaidarudere.R;

/**
 * Shared programmatic View helpers and styling palette for the Android UI.
 */
public final class UiKit {

    public static final int WHITE = 0xFFFFFFFF;

    public final Activity activity;
    public final int blue, dark, body, muted, pale, cardBg, border, success, skeleton;

    public UiKit(Activity activity) {
        this.activity = activity;
        this.blue = activity.getColor(R.color.brand_primary);
        this.dark = activity.getColor(R.color.text_primary);
        this.body = activity.getColor(R.color.text_body);
        this.muted = activity.getColor(R.color.text_secondary);
        this.pale = activity.getColor(R.color.soft_blue);
        this.cardBg = activity.getColor(R.color.card_background);
        this.border = activity.getColor(R.color.card_border);
        this.success = activity.getColor(R.color.status_text);
        this.skeleton = activity.getColor(R.color.skeleton);
    }

    public int dp(int value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density + 0.5f);
    }

    public LinearLayout.LayoutParams params(int widthDp, int heightDp) {
        return new LinearLayout.LayoutParams(
                widthDp < 0 ? widthDp : dp(widthDp),
                heightDp < 0 ? heightDp : dp(heightDp)
        );
    }

    public LinearLayout card() {
        LinearLayout layout = column();
        layout.setBackground(roundDrawable(cardBg, 16, border));
        return layout;
    }

    public LinearLayout row() {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        return layout;
    }

    public LinearLayout column() {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    public TextView text(CharSequence value, int sizeSp, int color, boolean bold) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        view.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        view.setIncludeFontPadding(true);
        return view;
    }

    public TextView badge(String label, int fgColor, int bgColor) {
        TextView tv = text(label, 10, fgColor, true);
        tv.setPadding(dp(8), dp(3), dp(8), dp(3));
        tv.setBackground(roundDrawable(bgColor, 12));
        return tv;
    }

    public void addView(LinearLayout parent, View child, int topDp, int bottomDp) {
        LinearLayout.LayoutParams p = params(-1, -2);
        p.topMargin = dp(topDp);
        p.bottomMargin = dp(bottomDp);
        parent.addView(child, p);
    }

    public GradientDrawable roundDrawable(int color, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        return drawable;
    }

    public GradientDrawable roundDrawable(int color, int radiusDp, int strokeColor) {
        GradientDrawable drawable = roundDrawable(color, radiusDp);
        drawable.setStroke(dp(1), strokeColor);
        return drawable;
    }

    public void animateIn(View v, long delayMs) {
        v.setAlpha(0f);
        v.setTranslationY(dp(10));
        v.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(delayMs)
                .setDuration(180)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    public void showFullImage(String url) {
        if (url == null || url.trim().isEmpty()) return;
        Dialog dialog = new Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen);

        FrameLayout frame = new FrameLayout(activity);
        frame.setBackgroundColor(0xFF000000);

        ImageView full = new ImageView(activity);
        full.setScaleType(ImageView.ScaleType.FIT_CENTER);
        full.setContentDescription("Full screen cover poster");
        frame.addView(full, new FrameLayout.LayoutParams(-1, -1));

        TextView close = text("✕", 22, WHITE, true);
        close.setPadding(dp(20), dp(16), dp(20), dp(16));
        close.setContentDescription("Close");
        FrameLayout.LayoutParams clp =
                new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        clp.topMargin = dp(24);
        frame.addView(close, clp);

        View.OnClickListener dismiss = v -> dialog.dismiss();
        frame.setOnClickListener(dismiss);
        full.setOnClickListener(dismiss);
        close.setOnClickListener(dismiss);

        dialog.setContentView(frame);
        dialog.show();
        Glide.with(activity).load(url).fitCenter().into(full);
    }

    public void openUrl(String url) {
        openUrl(activity, url);
    }

    public static void openUrl(Context context, String url) {
        if (url == null || url.trim().isEmpty()) return;
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url.trim()));
            if (!(context instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(i);
        } catch (Exception ignored) {
        }
    }

    public void toast(String msg) {
        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
    }
}

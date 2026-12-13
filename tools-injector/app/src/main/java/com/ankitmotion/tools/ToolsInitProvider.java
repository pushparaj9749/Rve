package com.ankitmotion.tools;

import android.app.Activity;
import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * Injected into the original APK. Adds a small AI-tools shortcut to the existing
 * home and editor windows without replacing their original activities/layouts.
 */
public final class ToolsInitProvider extends ContentProvider {
    private static final String HOME_ACTIVITY =
            "com.alightcreative.app.motion.activities.main.MainActivity";
    private static final String EDIT_ACTIVITY =
            "com.alightcreative.app.motion.activities.EditActivity";
    private static final String BUTTON_TAG = "ankit_motion_ai_tools_fab";

    @Override
    public boolean onCreate() {
        if (getContext() == null) return false;
        Application application = (Application) getContext().getApplicationContext();
        application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(Activity activity, android.os.Bundle state) { }

            @Override
            public void onActivityStarted(Activity activity) { }

            @Override
            public void onActivityResumed(Activity activity) {
                String className = activity.getClass().getName();
                final boolean isHome = HOME_ACTIVITY.equals(className);
                if (!isHome && !EDIT_ACTIVITY.equals(className)) return;
                View content = activity.findViewById(android.R.id.content);
                if (!(content instanceof FrameLayout)) return;
                FrameLayout root = (FrameLayout) content;
                if (root.findViewWithTag(BUTTON_TAG) != null) return;

                TextView button = new TextView(activity);
                button.setTag(BUTTON_TAG);
                button.setText("+");
                button.setTextColor(Color.WHITE);
                button.setTextSize(28f);
                button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                button.setGravity(Gravity.CENTER);
                button.setContentDescription("AI tools");
                button.setElevation(dp(activity, 8));
                button.setBackground(buttonBackground(activity));
                button.setOnClickListener(view -> {
                    Intent intent = new Intent(activity, ToolsHubActivity.class);
                    activity.startActivity(intent);
                });

                FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                        dp(activity, 54), dp(activity, 54), Gravity.BOTTOM | Gravity.END);
                params.rightMargin = dp(activity, isHome ? 88 : 16);
                params.bottomMargin = dp(activity, isHome ? 20 : 104);
                root.addView(button, params);
            }

            @Override
            public void onActivityPaused(Activity activity) { }

            @Override
            public void onActivityStopped(Activity activity) { }

            @Override
            public void onActivitySaveInstanceState(Activity activity, android.os.Bundle state) { }

            @Override
            public void onActivityDestroyed(Activity activity) { }
        });
        return true;
    }

    private static GradientDrawable buttonBackground(Activity activity) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(Color.rgb(77, 163, 255));
        drawable.setStroke(dp(activity, 2), Color.WHITE);
        return drawable;
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection,
                                  String[] selectionArgs, String sortOrder) { return null; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection,
                                String[] selectionArgs) { return 0; }
}

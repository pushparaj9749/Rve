package com.ankitmotion.tools;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Entry screen opened by the injected + button. */
public final class ToolsHubActivity extends Activity {
    private static final int NAVY = Color.rgb(11, 16, 32);
    private static final int BLUE = Color.rgb(77, 163, 255);
    private static final int TEXT = Color.rgb(238, 242, 250);
    private static final int SUBTLE = Color.rgb(167, 180, 202);
    private static final String[] NOTICE_ASSETS = {
            "ai-tools-licenses.txt",
            "LICENSE-Depth-Anything-V2-Apache-2.0.txt",
            "LICENSE-Depth-Anything-Android-Apache-2.0.txt",
            "LICENSE-ONNXRuntime-MIT.txt",
            "ONNXRuntime-ThirdPartyNotices.txt"
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Window window = getWindow();
        window.setStatusBarColor(NAVY);
        window.setNavigationBarColor(NAVY);
        window.getDecorView().setSystemUiVisibility(0);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(NAVY);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        final int horizontalPadding = dp(20);
        final int topPadding = dp(18);
        final int bottomPadding = dp(28);
        page.setPadding(horizontalPadding, topPadding, horizontalPadding, bottomPadding);
        scroll.addView(page);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            page.setPadding(
                    horizontalPadding + insets.getSystemWindowInsetLeft(),
                    topPadding + insets.getSystemWindowInsetTop(),
                    horizontalPadding + insets.getSystemWindowInsetRight(),
                    bottomPadding + insets.getSystemWindowInsetBottom());
            return insets;
        });

        TextView back = text("‹   Back", 17, BLUE, false);
        back.setPadding(0, dp(4), 0, dp(16));
        back.setContentDescription("Back to previous screen");
        back.setOnClickListener(v -> finish());
        page.addView(back);

        TextView title = text("AI Tools", 30, TEXT, true);
        page.addView(title);
        TextView intro = text(
                "On-device tools for Ankit motion+. The depth prototype processes your selected photo locally.",
                15, SUBTLE, false);
        intro.setPadding(0, dp(8), 0, dp(20));
        page.addView(intro);

        TextView available = text("AVAILABLE", 12, BLUE, true);
        available.setPadding(0, dp(4), 0, dp(8));
        page.addView(available);

        Button depth = new Button(this);
        depth.setAllCaps(false);
        depth.setText("Depth Map · create from image");
        depth.setTextColor(Color.WHITE);
        depth.setBackgroundTintList(ColorStateList.valueOf(BLUE));
        depth.setOnClickListener(v -> startActivity(new Intent(this, DepthMapActivity.class)));
        page.addView(depth, new LinearLayout.LayoutParams(-1, dp(54)));
        TextView depthNote = text(
                "Depth Anything V2-Small · 256px uint8 model. This estimates relative depth only; it does not measure real-world distance.",
                14, SUBTLE, false);
        depthNote.setPadding(0, dp(8), 0, dp(22));
        page.addView(depthNote);

        TextView next = text("PLANNED INTEGRATIONS", 12, BLUE, true);
        next.setPadding(0, dp(6), 0, dp(8));
        page.addView(next);
        page.addView(text(
                "Cutout and video matting · Object masks and tracking · Frame interpolation · Upscaling and restoration · Video inpainting · Reverse playback · Transcription and captions",
                15, TEXT, false));
        TextView note = text(
                "These are roadmap items, not active tools. Each engine and model will be added only after device testing and license review.",
                13, SUBTLE, false);
        note.setPadding(0, dp(8), 0, dp(20));
        page.addView(note);

        TextView licenses = text("MODEL & RUNTIME LICENSES", 12, BLUE, true);
        licenses.setPadding(0, dp(4), 0, dp(8));
        page.addView(licenses);
        page.addView(text(
                "Depth Anything V2-Small and its Android ONNX export use Apache-2.0; ONNX Runtime uses MIT. Base/Large/Giant and non-commercial model variants are not bundled.",
                13, SUBTLE, false));
        Button notices = new Button(this);
        notices.setAllCaps(false);
        notices.setText("Read full third-party notices");
        notices.setTextColor(Color.WHITE);
        notices.setBackgroundTintList(ColorStateList.valueOf(Color.rgb(43, 57, 81)));
        notices.setOnClickListener(v -> showNotices());
        LinearLayout.LayoutParams noticesParams = new LinearLayout.LayoutParams(-1, dp(48));
        noticesParams.topMargin = dp(10);
        page.addView(notices, noticesParams);

        setContentView(scroll);
    }

    private void showNotices() {
        try {
            StringBuilder noticesText = new StringBuilder();
            for (String asset : NOTICE_ASSETS) {
                noticesText.append(readAsset(asset)).append("\n\n");
            }
            ScrollView scroll = new ScrollView(this);
            TextView contents = text(noticesText.toString(), 12, TEXT, false);
            contents.setTextIsSelectable(true);
            contents.setPadding(dp(12), dp(12), dp(12), dp(12));
            scroll.addView(contents, new ScrollView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            AlertDialog dialog = new AlertDialog.Builder(this)
                    .setTitle("Third-party notices")
                    .setView(scroll)
                    .setPositiveButton("Done", null)
                    .create();
            dialog.show();
            if (dialog.getWindow() != null) {
                dialog.getWindow().setLayout(
                        (int) (getResources().getDisplayMetrics().widthPixels * 0.92f),
                        (int) (getResources().getDisplayMetrics().heightPixels * 0.78f));
            }
        } catch (IOException error) {
            Toast.makeText(this, "License notices could not be opened.", Toast.LENGTH_LONG).show();
        }
    }

    private String readAsset(String name) throws IOException {
        try (InputStream input = getAssets().open(name);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[16 * 1024];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}

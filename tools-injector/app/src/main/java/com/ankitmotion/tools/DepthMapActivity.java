package com.ankitmotion.tools;

import ai.onnxruntime.OnnxJavaType;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.Window;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Local depth-map inference using the Apache-2.0 Depth Anything V2-Small ONNX model. */
public final class DepthMapActivity extends Activity {
    private static final String TAG = "AnkitDepthMap";
    private static final String MODEL_ASSET = "fused_model_uint8_256.onnx";
    private static final int INPUT_DIM = 256;
    private static final int OUTPUT_DIM = 252;
    private static final int REQUEST_IMAGE = 41;
    private static final int NAVY = Color.rgb(11, 16, 32);
    private static final int BLUE = Color.rgb(77, 163, 255);

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private TextView status;
    private ImageView preview;
    private ProgressBar progress;
    private Button saveButton;
    private Bitmap depthBitmap;
    private OrtEnvironment environment;
    private OrtSession session;
    private volatile boolean destroyed;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Window window = getWindow();
        window.setStatusBarColor(NAVY);
        window.setNavigationBarColor(NAVY);
        window.getDecorView().setSystemUiVisibility(0);

        ScrollView scroll = new ScrollView(this);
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

        TextView title = new TextView(this);
        title.setText("Depth Map");
        title.setTextSize(28);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER_VERTICAL);
        page.addView(title);

        TextView description = new TextView(this);
        description.setText("Choose a photo to create a relative depth map on this device.");
        description.setTextSize(15);
        description.setTextColor(Color.LTGRAY);
        description.setPadding(0, dp(8), 0, dp(16));
        page.addView(description);

        Button choose = new Button(this);
        choose.setAllCaps(false);
        choose.setText("Choose photo");
        choose.setTextColor(Color.WHITE);
        choose.setBackgroundTintList(android.content.res.ColorStateList.valueOf(BLUE));
        choose.setOnClickListener(v -> chooseImage());
        page.addView(choose, new LinearLayout.LayoutParams(-1, dp(52)));

        status = new TextView(this);
        status.setText("The model runs offline after this app is installed.");
        status.setTextSize(14);
        status.setTextColor(Color.LTGRAY);
        status.setPadding(0, dp(12), 0, dp(12));
        page.addView(status);

        progress = new ProgressBar(this);
        progress.setIndeterminate(true);
        progress.setVisibility(ProgressBar.GONE);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(-2, -2);
        progressParams.gravity = Gravity.CENTER_HORIZONTAL;
        progressParams.bottomMargin = dp(12);
        page.addView(progress, progressParams);

        preview = new ImageView(this);
        preview.setAdjustViewBounds(true);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setBackgroundColor(Color.rgb(23, 31, 50));
        page.addView(preview, new LinearLayout.LayoutParams(-1, dp(360)));

        saveButton = new Button(this);
        saveButton.setAllCaps(false);
        saveButton.setText("Save depth map");
        saveButton.setTextColor(Color.WHITE);
        saveButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(BLUE));
        saveButton.setVisibility(Button.GONE);
        saveButton.setOnClickListener(v -> saveDepthMap());
        LinearLayout.LayoutParams saveParams = new LinearLayout.LayoutParams(-1, dp(52));
        saveParams.topMargin = dp(12);
        page.addView(saveButton, saveParams);

        setContentView(scroll);
    }

    private void chooseImage() {
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("image/*");
        startActivityForResult(picker, REQUEST_IMAGE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_IMAGE || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        status.setText("Loading photo…");
        saveButton.setVisibility(Button.GONE);
        progress.setVisibility(ProgressBar.VISIBLE);
        worker.execute(() -> {
            try {
                Bitmap decoded = decodeImage(uri);
                if (destroyed) {
                    decoded.recycle();
                    return;
                }
                postToUi(() -> {
                    preview.setImageBitmap(decoded);
                    status.setText("Photo ready. Creating depth map…");
                });
                long elapsedMs = inferDepth(decoded);
                if (destroyed && depthBitmap != null && !depthBitmap.isRecycled()) {
                    depthBitmap.recycle();
                    depthBitmap = null;
                    return;
                }
                postToUi(() -> {
                    preview.setImageBitmap(depthBitmap);
                    progress.setVisibility(ProgressBar.GONE);
                    saveButton.setVisibility(Button.VISIBLE);
                    status.setText("Depth map ready · " + elapsedMs + " ms · relative depth");
                });
            } catch (Throwable error) {
                Log.e(TAG, "Depth-map inference failed", error);
                postToUi(() -> {
                    progress.setVisibility(ProgressBar.GONE);
                    status.setText("Could not create depth map: " + safeMessage(error));
                });
            }
        });
    }

    private Bitmap decodeImage(Uri uri) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream stream = getContentResolver().openInputStream(uri)) {
            if (stream == null) throw new IOException("Photo could not be opened");
            BitmapFactory.decodeStream(stream, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IOException("Unsupported or invalid photo");
        }
        int sample = 1;
        int largest = Math.max(bounds.outWidth, bounds.outHeight);
        while (largest / sample > 2048) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap bitmap;
        try (InputStream stream = getContentResolver().openInputStream(uri)) {
            if (stream == null) throw new IOException("Photo could not be opened");
            bitmap = BitmapFactory.decodeStream(stream, null, options);
        }
        if (bitmap == null) throw new IOException("Unsupported or invalid photo");

        int orientation = ExifInterface.ORIENTATION_NORMAL;
        try (InputStream stream = getContentResolver().openInputStream(uri)) {
            if (stream != null) {
                orientation = new ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            }
        } catch (IOException ignored) {
            // Some document providers omit EXIF or do not support a second stream.
        }
        int rotationDegrees = orientation == ExifInterface.ORIENTATION_ROTATE_90 ? 90
                : orientation == ExifInterface.ORIENTATION_ROTATE_180 ? 180
                : orientation == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
        if (rotationDegrees == 0) return bitmap;
        Matrix rotation = new Matrix();
        rotation.setRotate(rotationDegrees);
        Bitmap oriented = Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), rotation, true);
        if (oriented != bitmap) bitmap.recycle();
        return oriented;
    }

    private long inferDepth(Bitmap source) throws Exception {
        if (session == null) {
            environment = OrtEnvironment.getEnvironment();
            byte[] model;
            try (InputStream stream = getAssets().open(MODEL_ASSET)) {
                model = readAll(stream);
            }
            OrtSession.SessionOptions options = new OrtSession.SessionOptions();
            try {
                session = environment.createSession(model, options);
            } finally {
                options.close();
            }
        }

        Bitmap resized = Bitmap.createScaledBitmap(source, INPUT_DIM, INPUT_DIM, true);
        ByteBuffer pixels = ByteBuffer.allocateDirect(INPUT_DIM * INPUT_DIM * 3);
        for (int x = 0; x < INPUT_DIM; x++) {
            for (int y = 0; y < INPUT_DIM; y++) {
                int color = resized.getPixel(x, y);
                // Match the Android ONNX demo's raster order and input channel order.
                pixels.put((byte) Color.red(color));
                pixels.put((byte) Color.blue(color));
                pixels.put((byte) Color.green(color));
            }
        }
        pixels.rewind();

        String inputName = session.getInputNames().iterator().next();
        long start = System.currentTimeMillis();
        try (OnnxTensor input = OnnxTensor.createTensor(
                environment, pixels, new long[]{1, INPUT_DIM, INPUT_DIM, 3}, OnnxJavaType.UINT8);
             OrtSession.Result outputs = session.run(Collections.singletonMap(inputName, input))) {
            long elapsed = System.currentTimeMillis() - start;
            OnnxTensor output = (OnnxTensor) outputs.get(0);
            ByteBuffer depthBytes = output.getByteBuffer().duplicate();
            depthBytes.rewind();
            int pixelCount = OUTPUT_DIM * OUTPUT_DIM;
            if (depthBytes.remaining() < pixelCount) {
                throw new IOException("Depth model returned an unexpected output size");
            }
            int[] grayscale = new int[pixelCount];
            for (int i = 0; i < pixelCount; i++) {
                int value = depthBytes.get() & 0xff;
                grayscale[i] = Color.rgb(value, value, value);
            }
            Bitmap smallDepth = Bitmap.createBitmap(OUTPUT_DIM, OUTPUT_DIM, Bitmap.Config.ARGB_8888);
            smallDepth.setPixels(grayscale, 0, OUTPUT_DIM, 0, 0, OUTPUT_DIM, OUTPUT_DIM);
            Matrix rotation = new Matrix();
            rotation.postRotate(90f);
            Bitmap rotated = Bitmap.createBitmap(
                    smallDepth, 0, 0, smallDepth.getWidth(), smallDepth.getHeight(), rotation, false);
            depthBitmap = Bitmap.createScaledBitmap(rotated, source.getWidth(), source.getHeight(), true);
            if (resized != source) resized.recycle();
            if (smallDepth != rotated) smallDepth.recycle();
            if (rotated != depthBitmap) rotated.recycle();
            return elapsed;
        }
    }

    private static byte[] readAll(InputStream input) throws IOException {
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[64 * 1024];
        int read;
        while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        return output.toByteArray();
    }

    private void saveDepthMap() {
        if (depthBitmap == null) return;
        Uri destination = null;
        try {
            String fileName = "Ankit_depth_" + System.currentTimeMillis() + ".png";
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Images.Media.DISPLAY_NAME, fileName);
                values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                values.put(MediaStore.Images.Media.RELATIVE_PATH,
                        Environment.DIRECTORY_PICTURES + "/Ankit motion+");
                values.put(MediaStore.Images.Media.IS_PENDING, 1);
                destination = getContentResolver().insert(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                if (destination == null) throw new IOException("Gallery destination is unavailable");
                try (OutputStream stream = getContentResolver().openOutputStream(destination)) {
                    if (stream == null || !depthBitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                        throw new IOException("Depth map could not be saved");
                    }
                }
                ContentValues published = new ContentValues();
                published.put(MediaStore.Images.Media.IS_PENDING, 0);
                getContentResolver().update(destination, published, null, null);
                status.setText("Saved to Pictures/Ankit motion+.");
            } else {
                File pictures = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
                if (pictures == null) throw new IOException("App picture folder is unavailable");
                File folder = new File(pictures, "Ankit motion+");
                if (!folder.exists() && !folder.mkdirs()) {
                    throw new IOException("Output folder could not be created");
                }
                File file = new File(folder, fileName);
                try (OutputStream stream = new java.io.FileOutputStream(file)) {
                    if (!depthBitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                        throw new IOException("Depth map could not be saved");
                    }
                }
                status.setText("Saved to the app's Pictures/Ankit motion+ folder.");
            }
        } catch (Exception error) {
            if (destination != null) getContentResolver().delete(destination, null, null);
            Log.e(TAG, "Could not save depth map", error);
            status.setText("Save failed: " + safeMessage(error));
        }
    }

    private void postToUi(Runnable action) {
        runOnUiThread(() -> {
            if (!destroyed) action.run();
        });
    }

    private static String safeMessage(Throwable error) {
        String message = error.getMessage();
        return message == null || message.trim().isEmpty() ? error.getClass().getSimpleName() : message;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        worker.execute(() -> {
            if (session != null) {
                try { session.close(); } catch (Exception ignored) { }
                session = null;
            }
        });
        worker.shutdown();
        if (depthBitmap != null && !depthBitmap.isRecycled()) depthBitmap.recycle();
        super.onDestroy();
    }
}

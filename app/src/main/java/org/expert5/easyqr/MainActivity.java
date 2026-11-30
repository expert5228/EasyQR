package org.expert5.easyqr;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Camera;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Vibrator;
import android.text.ClipboardManager;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.LuminanceSource;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity implements SurfaceHolder.Callback, Camera.PreviewCallback {

    private Camera camera;
    private SurfaceView surfaceView;
    private MultiFormatReader reader;
    private boolean scanning = true;
    private boolean invertFrame = false;
    private boolean flashOn = false;
    private int currentExposure = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        reader = new MultiFormatReader();
        Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
        hints.put(DecodeHintType.POSSIBLE_FORMATS, Collections.singletonList(BarcodeFormat.QR_CODE));
        hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
        reader.setHints(hints);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        surfaceView = new SurfaceView(this);
        root.addView(surfaceView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        int boxSize = (int) (getResources().getDisplayMetrics().widthPixels * 0.65f);
        View reticle = new View(this);
        GradientDrawable border = new GradientDrawable();
        border.setColor(Color.TRANSPARENT);
        border.setStroke(6, Color.parseColor("#00E5FF"));
        border.setCornerRadius(16);
        reticle.setBackgroundDrawable(border);
        root.addView(reticle, new FrameLayout.LayoutParams(boxSize, boxSize, Gravity.CENTER));

        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER);
        bottomBar.setPadding(16, 24, 16, 48);

        Button btnFocus = new Button(this);
        btnFocus.setText("Фокус / Свет");
        btnFocus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { triggerFocusAndExposure(); }
        });

        Button btnFlash = new Button(this);
        btnFlash.setText("Вспышка");
        btnFlash.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { toggleFlash(); }
        });

        Button btnInfo = new Button(this);
        btnInfo.setText("Info");
        btnInfo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { showInfoDialog(); }
        });

        bottomBar.addView(btnFocus);
        bottomBar.addView(btnFlash);
        bottomBar.addView(btnInfo);
        root.addView(bottomBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        setContentView(root);

        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 101);
        }

        SurfaceHolder holder = surfaceView.getHolder();
        holder.addCallback(this);
        holder.setType(SurfaceHolder.SURFACE_TYPE_PUSH_BUFFERS);

        surfaceView.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) triggerFocusAndExposure();
                return true;
            }
        });
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            showInfoDialog();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void showInfoDialog() {
        scanning = false;
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setIcon(R.drawable.ic_launcher);
        builder.setTitle("EasyQR v1.0");
        builder.setMessage("Легкий оффлайн сканер QR-кодов от expert5 а также моя первая прога.\n\nQR Code is a registered trademark of DENSO WAVE INCORPORATED.");
        builder.setCancelable(false);
        builder.setPositiveButton("Сайт", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("http://expert5.neocities.org")));
                scanning = true;
            }
        });
        builder.setNegativeButton("ОК", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                scanning = true;
            }
        });
        builder.show();
    }

    private void triggerFocusAndExposure() {
        if (camera == null) return;
        try {
            Camera.Parameters params = camera.getParameters();
            int minExp = params.getMinExposureCompensation();
            if (minExp < 0) {
                currentExposure = (currentExposure == 0) ? (minExp / 2) : ((currentExposure == minExp / 2) ? minExp : 0);
                params.setExposureCompensation(currentExposure);
                camera.setParameters(params);
                Toast.makeText(this, "Яркость: " + currentExposure, Toast.LENGTH_SHORT).show();
            }
            camera.autoFocus(null);
        } catch (Exception ignored) {}
    }

    private void toggleFlash() {
        if (camera == null) return;
        try {
            Camera.Parameters params = camera.getParameters();
            flashOn = !flashOn;
            params.setFlashMode(flashOn ? Camera.Parameters.FLASH_MODE_TORCH : Camera.Parameters.FLASH_MODE_OFF);
            camera.setParameters(params);
        } catch (Exception e) {
            Toast.makeText(this, "Вспышка недоступна", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        try {
            camera = Camera.open();
            camera.setDisplayOrientation(90);
            Camera.Parameters params = camera.getParameters();

            List<Camera.Size> sizes = params.getSupportedPreviewSizes();
            Camera.Size best = sizes.get(0);
            for (Camera.Size s : sizes) {
                if (s.width <= 1920 && s.height <= 1080 && (s.width * s.height) > (best.width * best.height)) {
                    best = s;
                }
            }
            params.setPreviewSize(best.width, best.height);

            // Сразу приглушаем пересвет на 1/3 для чёткого чтения с ярких мониторов
            int minExp = params.getMinExposureCompensation();
            if (minExp < 0) {
                currentExposure = minExp / 3;
                params.setExposureCompensation(currentExposure);
            }

            int screenW = getResources().getDisplayMetrics().widthPixels;
            int targetH = (int) (screenW * ((float) best.width / best.height));
            ViewGroup.LayoutParams lp = surfaceView.getLayoutParams();
            lp.width = screenW;
            lp.height = targetH;
            surfaceView.setLayoutParams(lp);

            if (params.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) {
                params.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            } else if (params.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_AUTO)) {
                params.setFocusMode(Camera.Parameters.FOCUS_MODE_AUTO);
            }

            camera.setParameters(params);
            camera.setPreviewDisplay(holder);
            camera.setPreviewCallback(this);
            camera.startPreview();
        } catch (Exception e) {
            Toast.makeText(this, "Ошибка камеры: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        if (camera != null) {
            camera.setPreviewCallback(null);
            camera.stopPreview();
            camera.release();
            camera = null;
        }
    }

    @Override
    public void onPreviewFrame(byte[] data, Camera cam) {
        if (!scanning) return;
        try {
            Camera.Size size = cam.getParameters().getPreviewSize();
            LuminanceSource source = new PlanarYUVLuminanceSource(
                    data, size.width, size.height, 0, 0, size.width, size.height, false);
            if (invertFrame) source = source.invert();
            invertFrame = !invertFrame;

            BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(source));
            Result rawResult = reader.decodeWithState(bitmap);
            if (rawResult != null) {
                scanning = false;
                Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
                if (v != null) v.vibrate(80);
                showResult(rawResult.getText());
            }
        } catch (Exception ignored) {
        } finally {
            reader.reset();
        }
    }

    private void showResult(final String text) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("QR-код распознан");
        builder.setMessage(text);
        builder.setCancelable(false);

        if (text.startsWith("http://") || text.startsWith("https://")) {
            builder.setPositiveButton("Открыть", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(text)));
                    scanning = true;
                }
            });
        }

        builder.setNeutralButton("Копировать", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (clipboard != null) clipboard.setText(text);
                Toast.makeText(MainActivity.this, "Скопировано!", Toast.LENGTH_SHORT).show();
                scanning = true;
            }
        });

        builder.setNegativeButton("Ещё раз", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                scanning = true;
            }
        });

        builder.show();
    }
}

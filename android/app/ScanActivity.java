package org.microcore.genesis.lab;

import android.app.Activity;
import android.content.Intent;
import android.hardware.Camera;
import android.os.Bundle;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.widget.Toast;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.ReaderException;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;

@SuppressWarnings("deprecation")
public final class ScanActivity extends ThemedActivity implements SurfaceHolder.Callback {
    private Camera camera;
    private long nextFrame;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        SurfaceView view = new SurfaceView(this);
        view.getHolder().addCallback(this);
        setContentView(view);
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        try {
            camera = Camera.open();
            if (camera == null) throw new IllegalStateException("No camera");
            Camera.Parameters config = camera.getParameters();
            if (config.getSupportedFocusModes() != null &&
                    config.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) {
                config.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            }
            camera.setParameters(config);
            camera.setDisplayOrientation(90);
            camera.setPreviewDisplay(holder);
            camera.startPreview();
            camera.setPreviewCallback(this::scan);
        } catch (Exception e) {
            closeCamera();
            Toast.makeText(this, "Камера недоступна", Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    private void scan(byte[] frame, Camera source) {
        if (camera != source || frame == null) return;
        long now = android.os.SystemClock.elapsedRealtime();
        if (now < nextFrame) return;
        nextFrame = now + 300;
        Camera.Size size = source.getParameters().getPreviewSize();
        try {
            PlanarYUVLuminanceSource image = new PlanarYUVLuminanceSource(
                frame, size.width, size.height, 0, 0, size.width, size.height, false);
            String value = new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(image))).getText();
            if (value != null && value.length() <= 263) {
                setResult(RESULT_OK, new Intent().putExtra("qr", value));
            } else {
                setResult(RESULT_OK, new Intent());
            }
            closeCamera();
            finish();
        } catch (ReaderException ignored) {
            // A partial frame is normal; wait for the next one.
        }
    }

    private void closeCamera() {
        Camera old = camera;
        camera = null;
        if (old != null) {
            old.setPreviewCallback(null);
            old.release();
        }
    }
    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}
    @Override public void surfaceDestroyed(SurfaceHolder holder) { closeCamera(); }
    @Override protected void onPause() { closeCamera(); super.onPause(); }
}

package ir.jozve.siasatkhareji;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebSettings;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Toast;
import android.util.Base64;

import java.io.OutputStream;
import java.io.IOException;

public class MainActivity extends Activity {
    private static final int CREATE_DOC_REQUEST = 4107;
    private WebView web;
    private byte[] pendingFileBytes;
    private String pendingFileName;
    private String pendingMimeType;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);

        // Keep the Android status/navigation bars outside the WebView content.
        Window window = getWindow();
        window.setStatusBarColor(Color.rgb(16, 27, 52));
        window.setNavigationBarColor(Color.rgb(16, 27, 52));
        window.getDecorView().setSystemUiVisibility(0);

        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(16, 27, 52));
        web.setOnApplyWindowInsetsListener((view, insets) -> {
            int top = insets.getSystemWindowInsetTop();
            int bottom = insets.getSystemWindowInsetBottom();
            view.setPadding(0, top, 0, bottom);
            return insets;
        });
        setContentView(web);
        web.requestApplyInsets();

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);

        web.addJavascriptInterface(new WebAppBridge(), "AndroidBridge");
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient());
        web.loadUrl("file:///android_asset/index.html");
    }

    private class WebAppBridge {
        @JavascriptInterface
        public void saveBase64File(String base64, String filename, String mimeType) {
            try {
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                String safeName = (filename == null || filename.trim().isEmpty())
                        ? "jozve.docx" : filename.replace("/", "_").replace("\\", "_").replace(":", "_").replace("*", "_").replace("?", "_").replace("\"", "_").replace("<", "_").replace(">", "_").replace("|", "_");
                String safeMime = (mimeType == null || mimeType.isEmpty())
                        ? "application/octet-stream" : mimeType;
                runOnUiThread(() -> saveFile(bytes, safeName, safeMime));
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(MainActivity.this,
                        "آماده‌سازی فایل Word ناموفق بود", Toast.LENGTH_LONG).show());
            }
        }
    }

    private void saveFile(byte[] bytes, String filename, String mimeType) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Downloads.DISPLAY_NAME, filename);
            values.put(MediaStore.Downloads.MIME_TYPE, mimeType);
            values.put(MediaStore.Downloads.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/جزوه سیاست خارجی");
            values.put(MediaStore.Downloads.IS_PENDING, 1);
            Uri uri = null;
            try {
                uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) throw new IOException("Unable to create download");
                try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                    if (out == null) throw new IOException("Unable to open download");
                    out.write(bytes);
                    out.flush();
                }
                ContentValues complete = new ContentValues();
                complete.put(MediaStore.Downloads.IS_PENDING, 0);
                getContentResolver().update(uri, complete, null, null);
                Toast.makeText(this, "فایل Word در پوشه دانلودها ذخیره شد", Toast.LENGTH_LONG).show();
            } catch (Exception e) {
                if (uri != null) getContentResolver().delete(uri, null, null);
                Toast.makeText(this, "ذخیره فایل Word ناموفق بود", Toast.LENGTH_LONG).show();
            }
        } else {
            pendingFileBytes = bytes;
            pendingFileName = filename;
            pendingMimeType = mimeType;
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType(mimeType);
            intent.putExtra(Intent.EXTRA_TITLE, filename);
            try {
                startActivityForResult(intent, CREATE_DOC_REQUEST);
            } catch (Exception e) {
                Toast.makeText(this, "برنامه‌ای برای ذخیره فایل در دسترس نیست", Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == CREATE_DOC_REQUEST) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null
                    && pendingFileBytes != null) {
                try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                    if (out == null) throw new IOException("Unable to open destination");
                    out.write(pendingFileBytes);
                    out.flush();
                    Toast.makeText(this, "فایل Word ذخیره شد", Toast.LENGTH_LONG).show();
                } catch (Exception e) {
                    Toast.makeText(this, "ذخیره فایل Word ناموفق بود", Toast.LENGTH_LONG).show();
                }
            }
            pendingFileBytes = null;
            pendingFileName = null;
            pendingMimeType = null;
        }
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && web != null && web.canGoBack()) {
            web.goBack();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override protected void onDestroy() {
        if (web != null) {
            web.removeJavascriptInterface("AndroidBridge");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
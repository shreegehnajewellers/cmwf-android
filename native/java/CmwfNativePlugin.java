package com.cmwf.app;

import static androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK;
import static androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL;

import android.app.DownloadManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.CookieManager;

import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.drawable.IconCompat;
import androidx.fragment.app.FragmentActivity;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

/** Things the ᑕᗰᗯᖴ website can't do on its own: app lock, saving to the gallery / Downloads, home-screen shortcuts. */
@CapacitorPlugin(name = "CmwfNative")
public class CmwfNativePlugin extends Plugin {

    private static final int AUTH = BIOMETRIC_WEAK | DEVICE_CREDENTIAL;

    @PluginMethod
    public void biometricAvailable(PluginCall call) {
        int r = BiometricManager.from(getContext()).canAuthenticate(AUTH);
        JSObject o = new JSObject();
        o.put("available", r == BiometricManager.BIOMETRIC_SUCCESS);
        call.resolve(o);
    }

    @PluginMethod
    public void biometricAuth(PluginCall call) {
        final String title = call.getString("title", "Unlock");
        getActivity().runOnUiThread(() -> {
            try {
                Executor ex = ContextCompat.getMainExecutor(getContext());
                BiometricPrompt prompt = new BiometricPrompt((FragmentActivity) getActivity(), ex, new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                        JSObject o = new JSObject();
                        o.put("ok", true);
                        call.resolve(o);
                    }

                    @Override
                    public void onAuthenticationError(int code, CharSequence msg) {
                        JSObject o = new JSObject();
                        o.put("ok", false);
                        o.put("error", String.valueOf(msg));
                        call.resolve(o);
                    }
                });
                BiometricPrompt.PromptInfo info = new BiometricPrompt.PromptInfo.Builder()
                        .setTitle(title)
                        .setSubtitle("Fingerprint, face or your phone's PIN")
                        .setAllowedAuthenticators(AUTH)
                        .build();
                prompt.authenticate(info);
            } catch (Exception e) {
                JSObject o = new JSObject();
                o.put("ok", false);
                o.put("error", e.getMessage());
                call.resolve(o);
            }
        });
    }

    /** Downloads a photo / video from a web address into Pictures/CMWF or Movies/CMWF (shows in the gallery). */
    @PluginMethod
    public void saveToGallery(PluginCall call) {
        String url = call.getString("url");
        String name = safeName(call.getString("name", "cmwf-" + System.currentTimeMillis() + ".jpg"));
        if (url == null || !url.startsWith("https://")) { call.reject("bad url"); return; }
        try {
            boolean video = name.matches("(?i).*\\.(mp4|webm|mov)$");
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url))
                    .setTitle(name)
                    .setDescription("ᑕᗰᗯᖴ")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(video ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_PICTURES, "CMWF/" + name);
            String cookies = CookieManager.getInstance().getCookie(url);
            if (cookies != null) req.addRequestHeader("Cookie", cookies);
            DownloadManager dm = (DownloadManager) getContext().getSystemService(Context.DOWNLOAD_SERVICE);
            dm.enqueue(req);
            call.resolve();
        } catch (Exception e) {
            call.reject(e.getMessage());
        }
    }

    /** Saves a file the page made itself (base64) into Downloads/CMWF. */
    @PluginMethod
    public void saveFile(PluginCall call) {
        String data = call.getString("data", "");
        String name = safeName(call.getString("name", "cmwf-file"));
        String mime = call.getString("mime", "application/octet-stream");
        try {
            byte[] bytes = Base64.decode(data, Base64.DEFAULT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentResolver cr = getContext().getContentResolver();
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/CMWF");
                Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                if (uri == null) throw new Exception("Couldn't create the file");
                try (OutputStream os = cr.openOutputStream(uri)) { os.write(bytes); }
            } else {
                File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "CMWF");
                if (!dir.exists()) dir.mkdirs();
                try (FileOutputStream os = new FileOutputStream(new File(dir, name))) { os.write(bytes); }
            }
            call.resolve();
        } catch (Exception e) {
            call.reject(e.getMessage());
        }
    }

    /** Long-press the app icon: Messages, Reels, … */
    @PluginMethod
    public void setShortcuts(PluginCall call) {
        try {
            JSArray items = call.getArray("items", new JSArray());
            Context ctx = getContext();
            List<ShortcutInfoCompat> list = new ArrayList<>();
            int max = Math.min(items.length(), ShortcutManagerCompat.getMaxShortcutCountPerActivity(ctx));
            for (int i = 0; i < max; i++) {
                JSONObject it = items.getJSONObject(i);
                String url = it.optString("url", "");
                if (!url.startsWith("https://cmwf-2fo.pages.dev/")) continue;
                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url), ctx, MainActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
                list.add(new ShortcutInfoCompat.Builder(ctx, it.optString("id", "s" + i))
                        .setShortLabel(it.optString("label", "Open"))
                        .setIcon(IconCompat.createWithResource(ctx, R.mipmap.ic_launcher))
                        .setIntent(intent)
                        .build());
            }
            ShortcutManagerCompat.setDynamicShortcuts(ctx, list);
            call.resolve();
        } catch (Exception e) {
            call.reject(e.getMessage());
        }
    }

    private static String safeName(String n) {
        String s = n == null ? "" : n.replaceAll("[^A-Za-z0-9._ -]", "_").trim();
        if (s.isEmpty()) s = "cmwf-" + System.currentTimeMillis();
        return s.length() > 80 ? s.substring(s.length() - 80) : s;
    }
}

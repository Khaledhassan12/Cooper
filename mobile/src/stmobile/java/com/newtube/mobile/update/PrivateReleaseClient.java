package com.newtube.mobile.update;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;

import androidx.annotation.Nullable;

import com.liskovsoft.appupdatechecker2.AppUpdateCheckerListener;
import com.liskovsoft.appupdatechecker2.ReleaseNotes;
import com.liskovsoft.appupdatechecker2.UpdateInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.HttpsURLConnection;

/** Private OrviTube releases. Credentials never leave api.github.com and are not part of the APK. */
final class PrivateReleaseClient {
    private static final String API = "https://api.github.com/repos/guru-mandal/OrviTube-Pro/releases";
    private static final String KEY = "orvitube-private-updates";
    private static final String CIPHER = "AES/GCM/NoPadding";
    private static final String READY = "OrviTube.apk";
    private static final long MAX_APK_SIZE = 300L * 1024 * 1024;
    private static final int MAX_JSON_SIZE = 2 * 1024 * 1024;
    private final Context context;
    private final AppUpdateCheckerListener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final AtomicFile credential;
    private volatile HttpsURLConnection downloadConnection;
    private volatile boolean cancelled;
    private long assetId;
    private long assetSize;
    private int offeredCode;

    PrivateReleaseClient(Context context, AppUpdateCheckerListener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
        // No cloud/device-transfer backup of the token. AndroidKeyStore keeps its AES key on-device.
        credential = new AtomicFile(new File(context.getNoBackupFilesDir(), "orvitube_update_token"));
    }

    private SecretKey secretKey() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (!store.containsAlias(KEY)) {
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(KEY,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            return generator.generateKey();
        }
        return (SecretKey) store.getKey(KEY, null);
    }

    boolean hasToken() {
        return credential.getBaseFile().isFile();
    }

    boolean saveToken(@Nullable String token) {
        if (token == null || token.trim().isEmpty()) {
            credential.delete();
            return true;
        }
        token = token.trim();
        // Only fine-grained GitHub personal access tokens, not classic all-repo tokens.
        if (!token.matches("github_pat_[A-Za-z0-9_]{20,300}")) return false;
        FileOutputStream output = null;
        try {
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey());
            byte[] iv = cipher.getIV();
            byte[] encrypted = cipher.doFinal(token.getBytes(StandardCharsets.UTF_8));
            output = credential.startWrite();
            output.write(iv.length);
            output.write(iv);
            output.write(encrypted);
            credential.finishWrite(output);
            return true;
        } catch (Exception ignored) {
            if (output != null) credential.failWrite(output);
            return false;
        }
    }

    private String token() throws Exception {
        byte[] bytes = credential.readFully();
        if (bytes.length < 14) throw new IOException("Invalid stored update credential");
        int ivLen = bytes[0] & 255;
        if (ivLen != 12 || bytes.length <= ivLen + 1) throw new IOException("Invalid stored update credential");
        Cipher cipher = Cipher.getInstance(CIPHER);
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), new GCMParameterSpec(128, bytes, 1, ivLen));
        return new String(cipher.doFinal(bytes, 1 + ivLen, bytes.length - 1 - ivLen), StandardCharsets.UTF_8);
    }

    /** Explicit redirects: never send the GitHub token to the signed asset-download host. */
    private HttpsURLConnection connect(String address, String token, String accept, boolean downloading) throws IOException {
        URL url = new URL(address);
        for (int redirects = 0; redirects < 5; redirects++) {
            if (downloading && cancelled) throw new IOException("Cancelled");
            String host = url.getHost();
            boolean api = "api.github.com".equalsIgnoreCase(host)
                    && url.getPath().startsWith("/repos/guru-mandal/OrviTube-Pro/releases");
            boolean asset = "release-assets.githubusercontent.com".equalsIgnoreCase(host)
                    || "objects.githubusercontent.com".equalsIgnoreCase(host);
            if (!"https".equals(url.getProtocol()) || url.getUserInfo() != null
                    || (url.getPort() != -1 && url.getPort() != 443) || (!api && !asset)) {
                throw new IOException("Unexpected update host");
            }
            HttpsURLConnection connection = (HttpsURLConnection) url.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(20_000);
            connection.setReadTimeout(30_000);
            connection.setRequestProperty("User-Agent", "OrviTube-PrivateUpdater");
            connection.setRequestProperty("Accept", accept);
            if (api) {
                connection.setRequestProperty("Authorization", "Bearer " + token);
                connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
            }
            if (downloading) downloadConnection = connection;
            int status;
            try {
                status = connection.getResponseCode();
            } catch (IOException error) {
                connection.disconnect();
                throw new IOException("Could not connect to release server");
            }
            if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
                String location = connection.getHeaderField("Location");
                connection.disconnect();
                if (location == null) throw new IOException("Missing asset redirect");
                url = new URL(url, location);
                continue;
            }
            if (status != 200) {
                connection.disconnect();
                throw new IOException("GitHub release request failed (" + status + ")");
            }
            return connection;
        }
        throw new IOException("Too many release redirects");
    }

    private JSONObject json(String url, String token, String accept) throws Exception {
        HttpsURLConnection connection = connect(url, token, accept, false);
        try (InputStream in = connection.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int count;
            while ((count = in.read(buf)) != -1) {
                if (out.size() + count > MAX_JSON_SIZE) throw new IOException("Release metadata too large");
                out.write(buf, 0, count);
            }
            return new JSONObject(out.toString("UTF-8"));
        } finally {
            connection.disconnect();
        }
    }

    private static JSONObject asset(JSONArray assets, String name) throws Exception {
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            if (name.equals(asset.optString("name"))) return asset;
        }
        return null;
    }

    void check(int installedCode) {
        worker.execute(() -> {
            try {
                String token = token();
                JSONObject release = json(API + "/latest", token, "application/vnd.github+json");
                String tag = release.getString("tag_name");
                if (!tag.matches("v[0-9]+\\.[0-9]+\\.[0-9]+") || release.optBoolean("draft")
                        || release.optBoolean("prerelease")) throw new IOException("Invalid release");
                String version = tag.substring(1);
                JSONArray assets = release.getJSONArray("assets");
                JSONObject manifestAsset = asset(assets, "orvitube.json");
                if (manifestAsset == null) throw new IOException("Missing update manifest");
                JSONObject manifest = json(API + "/assets/" + manifestAsset.getLong("id"), token, "application/octet-stream");
                JSONObject current = manifest.getJSONObject(version);
                int code = current.getInt("versionCode");
                String[] components = version.split("\\.");
                int expectedCode = Integer.parseInt(components[0]) * 10000
                        + Integer.parseInt(components[1]) * 100 + Integer.parseInt(components[2]);
                if (code != expectedCode) throw new IOException("Version mismatch");
                List<ReleaseNotes> newer = new ArrayList<>();
                ReleaseNotes installed = null;
                java.util.Iterator<String> names = manifest.keys();
                while (names.hasNext()) {
                    String name = names.next();
                    if (!name.matches("[0-9]+\\.[0-9]+\\.[0-9]+")) continue;
                    JSONObject entry = manifest.getJSONObject(name);
                    int entryCode = entry.getInt("versionCode");
                    JSONArray lines = entry.optJSONArray("changelog_" + Locale.getDefault().getLanguage());
                    if (lines == null) lines = entry.optJSONArray("changelog");
                    List<String> notes = new ArrayList<>();
                    if (lines != null) for (int i = 0; i < lines.length(); i++) notes.add(lines.getString(i));
                    ReleaseNotes note = new ReleaseNotes(name, entryCode, notes);
                    if (entryCode > installedCode && entryCode <= code) newer.add(note);
                    if (entryCode == installedCode) installed = note;
                }
                newer.sort(Comparator.comparingInt((ReleaseNotes n) -> n.versionCode).reversed());
                JSONObject apk = null;
                for (String abi : Build.SUPPORTED_ABIS) {
                    apk = asset(assets, "OrviTube_" + version + "_" + abi + ".apk");
                    if (apk != null) break;
                }
                if (apk == null) apk = asset(assets, "OrviTube_" + version + "_universal.apk");
                if (apk == null) throw new IOException("No compatible APK");
                long size = apk.getLong("size");
                long id = apk.getLong("id");
                if (size <= 0 || size > MAX_APK_SIZE || id <= 0) throw new IOException("Invalid APK asset");
                UpdateInfo info = new UpdateInfo(version, code, newer, installed, size, null);
                main.post(() -> {
                    assetId = id;
                    assetSize = size;
                    offeredCode = code;
                    if (code > installedCode) listener.onUpdateAvailable(info);
                    else listener.onUpToDate(info);
                });
            } catch (Exception ignored) {
                // Do not log credentials, authenticated URLs, signed redirect URLs or response bodies.
                main.post(() -> listener.onUpdateError(new IOException("Private release check failed")));
            }
        });
    }

    private File folder() {
        return new File(context.getCacheDir(), "orvitube_updates");
    }

    @SuppressWarnings("deprecation")
    private PackageInfo verified(File file, int installedCode, int wantedCode) {
        try {
            PackageManager pm = context.getPackageManager();
            PackageInfo own = pm.getPackageInfo(context.getPackageName(), PackageManager.GET_SIGNATURES);
            PackageInfo apk = pm.getPackageArchiveInfo(file.getAbsolutePath(), PackageManager.GET_SIGNATURES);
            if (apk == null || !context.getPackageName().equals(apk.packageName)
                    || apk.versionCode <= installedCode || (wantedCode != 0 && apk.versionCode != wantedCode)
                    || own.signatures == null || apk.signatures == null
                    || !Arrays.equals(own.signatures, apk.signatures)) return null;
            return apk;
        } catch (Exception ignored) {
            return null;
        }
    }

    @Nullable UpdateInfo restore(int installedCode, List<ReleaseNotes> notes) {
        File file = new File(folder(), READY);
        if (!file.isFile()) return null;
        PackageInfo apk = verified(file, installedCode, 0);
        if (apk == null) { file.delete(); return null; }
        String name = apk.versionName.split(" ")[0];
        return new UpdateInfo(name, apk.versionCode, notes, null, file.length(), file.getAbsolutePath());
    }

    void download(UpdateInfo info, int installedCode) {
        final long id = assetId, size = assetSize;
        if (id <= 0 || info.versionCode != offeredCode) {
            listener.onDownloadError(new IOException("Check for updates again"));
            return;
        }
        cancelled = false;
        worker.execute(() -> {
            File dir = folder();
            File temp = new File(dir, "download.part.apk");
            File ready = new File(dir, READY);
            HttpsURLConnection connection = null;
            try {
                if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cannot create update directory");
                connection = connect(API + "/assets/" + id, token(), "application/octet-stream", true);
                try (InputStream in = connection.getInputStream(); FileOutputStream out = new FileOutputStream(temp)) {
                    byte[] buffer = new byte[65536];
                    long received = 0;
                    long last = 0;
                    int count;
                    while ((count = in.read(buffer)) != -1) {
                        if (cancelled || received + count > size) throw new IOException("Cancelled or invalid APK");
                        out.write(buffer, 0, count);
                        received += count;
                        long now = android.os.SystemClock.elapsedRealtime();
                        if (now - last >= 200 || received == size) {
                            long progress = received;
                            main.post(() -> listener.onDownloadProgress(progress, size));
                            last = now;
                        }
                    }
                    if (cancelled || received != size) throw new IOException("Incomplete APK");
                }
                if (verified(temp, installedCode, info.versionCode) == null) throw new IOException("APK signature or version mismatch");
                if (cancelled || !temp.renameTo(ready)) throw new IOException("Could not stage verified APK");
                main.post(() -> {
                    if (cancelled) listener.onDownloadError(new IOException("Cancelled"));
                    else listener.onUpdateFound(info.versionName, java.util.Collections.emptyList(), ready.getAbsolutePath());
                });
            } catch (Exception ignored) {
                main.post(() -> listener.onDownloadError(new IOException("Private update download or signature check failed")));
            } finally {
                if (connection != null) connection.disconnect();
                downloadConnection = null;
                temp.delete();
            }
        });
    }

    void cancel() {
        cancelled = true;
        HttpsURLConnection connection = downloadConnection;
        if (connection != null) workerCancel(connection);
    }

    private void workerCancel(HttpsURLConnection connection) {
        new Thread(connection::disconnect, "orvitube-update-cancel").start();
    }
}

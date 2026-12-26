package com.wavplayer.app;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.DocumentsContract;
import android.util.Base64;

import androidx.activity.result.ActivityResult;
import androidx.documentfile.provider.DocumentFile;

import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;

@CapacitorPlugin(
    name = "SafPlugin",
    permissions = {
        @Permission(alias = "storage", strings = { Manifest.permission.WRITE_EXTERNAL_STORAGE })
    }
)
public class SafPlugin extends Plugin {

    private static final String PREFS_NAME = "saf_folders";
    private static final String PREFS_KEY = "folders";

    // The WebView's clipboard APIs can reject a write during a long press.
    @PluginMethod
    public void copyTranscript(PluginCall call) {
        String text = call.getString("text");
        if (text == null || text.isEmpty()) {
            call.reject("No text to copy");
            return;
        }
        try {
            ClipboardManager clipboard = getContext().getSystemService(ClipboardManager.class);
            clipboard.setPrimaryClip(ClipData.newPlainText("Transcript", text));
            call.resolve();
        } catch (RuntimeException e) {
            call.reject("Copy failed");
        }
    }

    // ── Pick a directory via SAF ──
    @PluginMethod
    public void pickDirectory(PluginCall call) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION |
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION |
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
        );
        startActivityForResult(call, intent, "onPickDirectoryResult");
    }

    @ActivityCallback
    private void onPickDirectoryResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
            Uri treeUri = result.getData().getData();
            if (treeUri == null) {
                call.reject("No URI returned");
                return;
            }
            // Persist permission across reboots
            getContext().getContentResolver().takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            );

            DocumentFile dir = DocumentFile.fromTreeUri(getContext(), treeUri);
            String name = (dir != null && dir.getName() != null) ? dir.getName() : "Unknown";

            if (call.getBoolean("saveToLegacy", true)) saveFolderToPrefs(treeUri.toString(), name);

            JSObject ret = new JSObject();
            ret.put("uri", treeUri.toString());
            ret.put("name", name);
            call.resolve(ret);
        } else {
            call.reject("cancelled");
        }
    }

    // ── Get saved folders from SharedPreferences ──
    @PluginMethod
    public void getSavedFolders(PluginCall call) {
        JSONArray arr = loadFoldersFromPrefs();
        JSObject ret = new JSObject();
        ret.put("folders", arr);
        call.resolve(ret);
    }

    // ── Remove a saved folder ──
    @PluginMethod
    public void removeSavedFolder(PluginCall call) {
        String uri = call.getString("uri");
        if (uri == null) { call.reject("uri required"); return; }
        try {
            Uri removed = Uri.parse(uri);
            JSONArray retained = call.getArray("retainedUris");
            boolean shared = false;
            if (retained != null) {
                for (int i = 0; i < retained.length(); i++) {
                    Uri other = Uri.parse(retained.getString(i));
                    if (removed.equals(other) || (java.util.Objects.equals(removed.getAuthority(), other.getAuthority()) &&
                        DocumentsContract.getTreeDocumentId(removed).equals(DocumentsContract.getTreeDocumentId(other)))) {
                        shared = true;
                        break;
                    }
                }
            }
            if (!shared) getContext().getContentResolver().releasePersistableUriPermission(
                Uri.parse(uri),
                Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            );
        } catch (Exception ignored) {}
        removeFolderFromPrefs(uri);
        call.resolve();
    }

    // List direct child directories without changing the saved directory list.
    @PluginMethod
    public void listDirectories(PluginCall call) {
        String uri = call.getString("uri");
        if (uri == null) { call.reject("uri required"); return; }
        try {
            DocumentFile dir = DocumentFile.fromTreeUri(getContext(), Uri.parse(uri));
            if (dir == null || !dir.isDirectory() || !dir.canRead()) {
                call.reject("Cannot read directory"); return;
            }
            JSONArray folders = new JSONArray();
            for (DocumentFile child : dir.listFiles()) {
                if (child.isDirectory() && child.getName() != null) {
                    JSONObject folder = new JSONObject();
                    folder.put("uri", child.getUri().toString());
                    folder.put("name", child.getName());
                    folders.put(folder);
                }
            }
            JSObject result = new JSObject();
            result.put("folders", folders);
            call.resolve(result);
        } catch (Exception e) { call.reject("listDirectories failed: " + e.getMessage()); }
    }

    // Reuse an existing child directory, or create it when absent.
    @PluginMethod
    public void ensureDirectory(PluginCall call) {
        String uri = call.getString("uri");
        String name = call.getString("name");
        if (uri == null || name == null || !name.matches("[1-4]")) {
            call.reject("A directory URI and favorite name 1-4 are required"); return;
        }
        try {
            DocumentFile dir = DocumentFile.fromTreeUri(getContext(), Uri.parse(uri));
            if (dir == null || !dir.isDirectory()) { call.reject("Cannot open directory"); return; }
            DocumentFile child = dir.findFile(name);
            if (child != null && !child.isDirectory()) {
                call.reject("A file already uses the folder name " + name); return;
            }
            if (child == null) child = dir.createDirectory(name);
            if (child == null) { call.reject("Cannot create directory " + name); return; }
            JSObject result = new JSObject();
            result.put("uri", child.getUri().toString());
            result.put("name", child.getName());
            call.resolve(result);
        } catch (Exception e) { call.reject("ensureDirectory failed: " + e.getMessage()); }
    }

    // ── List .wav files in a directory ──
    @PluginMethod
    public void listWavFiles(PluginCall call) {
        String uriStr = call.getString("uri");
        if (uriStr == null) { call.reject("uri required"); return; }
        try {
            JSObject ret = new JSObject();
            ret.put("files", queryChildFiles(Uri.parse(uriStr), call.getBoolean("includeText", false),
                    call.getBoolean("withModified", false)));
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("listWavFiles failed: " + e.getMessage());
        }
    }

    // Lists direct child files with ONE provider query. DocumentFile.listFiles() followed by
    // isFile()/getName() costs a separate provider query for every file, which gets slow
    // in large folders.
    private JSONArray queryChildFiles(Uri treeUri, boolean includeText, boolean withModified) throws Exception {
        String parentDocId = DocumentsContract.isDocumentUri(getContext(), treeUri)
            ? DocumentsContract.getDocumentId(treeUri) : DocumentsContract.getTreeDocumentId(treeUri);
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId);
        JSONArray files = new JSONArray();
        String[] columns = {DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE};
        if (withModified) {
            columns = Arrays.copyOf(columns, 4);
            columns[3] = DocumentsContract.Document.COLUMN_LAST_MODIFIED;
        }
        try (Cursor cursor = getContext().getContentResolver().query(childrenUri, columns, null, null, null)) {
            if (cursor == null) throw new Exception("Cannot read directory");
            if (withModified && cursor.getExtras().getBoolean(DocumentsContract.EXTRA_LOADING, false))
                throw new Exception("Folder still loading");
            int date = withModified ? cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED) : -1;
            while (cursor.moveToNext()) {
                String name = cursor.getString(1);
                if (name == null || DocumentsContract.Document.MIME_TYPE_DIR.equals(cursor.getString(2))) continue;
                String lower = name.toLowerCase(java.util.Locale.ROOT);
                if (!lower.endsWith(".wav") && !(includeText && lower.endsWith(".txt"))) continue;
                JSONObject obj = new JSONObject();
                obj.put("name", name);
                obj.put("uri", DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(0)).toString());
                if (date >= 0 && lower.endsWith(".txt") && !cursor.isNull(date))
                    obj.put("modified", cursor.getLong(date));
                files.put(obj);
            }
        }
        return files;
    }

    @PluginMethod
    public void findFile(PluginCall call) {
        try {
            Uri treeUri = Uri.parse(call.getString("uri"));
            String name = call.getString("name");
            Uri found = lookupChild(treeUri, name);
            JSObject result = new JSObject();
            result.put("found", found != null);
            if (found != null) {
                result.put("uri", found.toString());
                result.put("name", name);
            }
            call.resolve(result);
        } catch (Exception e) {
            call.reject("findFile failed: " + e.getMessage());
        }
    }

    // Find a direct child by exact name. Returns its document URI, or null when absent.
    // Shared by findFile and writeFile so neither has to list the whole directory in the common case.
    private Uri lookupChild(Uri treeUri, String name) {
        String parentDocId = DocumentsContract.isDocumentUri(getContext(), treeUri)
            ? DocumentsContract.getDocumentId(treeUri) : DocumentsContract.getTreeDocumentId(treeUri);
        // A storage root ID ends with ":" (e.g. "primary:") and takes no "/" before the child name.
        String childDocId = parentDocId.endsWith(":") ? parentDocId + name : parentDocId + "/" + name;
        Uri documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childDocId);
        boolean threw = false;
        try (Cursor cursor = getContext().getContentResolver().query(documentUri,
                new String[] {DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && name.equals(cursor.getString(0))) return documentUri;
        } catch (Exception ignored) {
            // Providers with opaque document IDs require the child query below.
            threw = true;
        }
        // Built-in storage builds IDs from paths, so an empty answer means the file really is absent.
        // Skipping the directory scan here keeps "does it exist?" cheap when the answer is no.
        if (!threw && "com.android.externalstorage.documents".equals(treeUri.getAuthority())) return null;
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId);
        try (Cursor cursor = getContext().getContentResolver().query(childrenUri,
                new String[] {DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            while (cursor != null && cursor.moveToNext()) {
                if (name.equals(cursor.getString(1))) {
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(0));
                }
            }
        }
        return null;
    }

    // ── Copy file to cache for playback, return accessible path ──
    @PluginMethod
    public void getFileForPlayback(PluginCall call) {
        String fileUri = call.getString("uri");
        if (fileUri == null) { call.reject("uri required"); return; }
        try {
            Uri uri = Uri.parse(fileUri);
            InputStream is = getContext().getContentResolver().openInputStream(uri);
            if (is == null) { call.reject("Cannot open file"); return; }

            // Use unique temp file to avoid conflicts during track switching
            File cacheFile = new File(getContext().getCacheDir(), "play_" + System.currentTimeMillis() + ".wav");
            FileOutputStream fos = new FileOutputStream(cacheFile);
            byte[] buf = new byte[16384];
            int len;
            while ((len = is.read(buf)) != -1) fos.write(buf, 0, len);
            fos.close();
            is.close();

            // Clean up old cache files (keep only last 3)
            cleanPlaybackCache(cacheFile.getName());

            JSObject ret = new JSObject();
            ret.put("path", cacheFile.getAbsolutePath());
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("getFileForPlayback failed: " + e.getMessage());
        }
    }

    // ── Read file data as Base64 (for WAV processing in JS) ──
    @PluginMethod
    public void readFileData(PluginCall call) {
        String fileUri = call.getString("uri");
        if (fileUri == null) { call.reject("uri required"); return; }
        try {
            Uri uri = Uri.parse(fileUri);
            InputStream is = getContext().getContentResolver().openInputStream(uri);
            if (is == null) { call.reject("Cannot open file"); return; }

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int len;
            while ((len = is.read(buf)) != -1) baos.write(buf, 0, len);
            is.close();

            String base64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
            JSObject ret = new JSObject();
            ret.put("data", base64);
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("readFileData failed: " + e.getMessage());
        }
    }

    private byte[] readSyncText(Uri uri) throws Exception {
        try (InputStream in = getContext().getContentResolver().openInputStream(uri);
             ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            if (in == null) throw new Exception("Cannot read TXT");
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) bytes.write(buffer, 0, n);
            return bytes.toByteArray();
        }
    }

    private void replaceSyncText(Uri uri, byte[] data) throws Exception {
        try (OutputStream out = getContext().getContentResolver().openOutputStream(uri, "wt")) {
            if (out == null) throw new Exception("Cannot open TXT for writing");
            out.write(data);
        }
        if (!Arrays.equals(readSyncText(uri), data)) throw new Exception("TXT verification failed");
    }

    // Bulk sync never deletes an existing document to overwrite it. Recheck the snapshot before
    // writing, keep its bytes for recovery, and remove only a new document we created on failure.
    @PluginMethod
    public void writeSyncedText(PluginCall call) {
        try {
            Uri directory = Uri.parse(call.getString("dirUri"));
            String name = call.getString("fileName");
            if (name == null || !name.toLowerCase(java.util.Locale.ROOT).endsWith(".txt")
                    || name.contains("/") || name.contains("\\")) throw new Exception("Invalid TXT name");
            byte[] data = Base64.decode(call.getString("data"), Base64.NO_WRAP);
            String expected = call.getString("expected");
            Uri target = lookupChild(directory, name);
            if ((expected == null) != (target == null)) throw new Exception("TXT changed during sync");
            if (target == null) {
                DocumentFile parent = DocumentFile.fromTreeUri(getContext(), directory);
                DocumentFile created = parent == null ? null : parent.createFile("text/plain", name);
                if (created == null) throw new Exception("Cannot create TXT");
                try {
                    if (!name.equals(created.getName())) throw new Exception("TXT name changed");
                    replaceSyncText(created.getUri(), data);
                } catch (Exception failure) {
                    created.delete();
                    throw failure;
                }
            } else {
                if (!target.toString().equals(call.getString("targetUri")))
                    throw new Exception("TXT replaced during sync");
                try (Cursor c = getContext().getContentResolver().query(target,
                        new String[]{DocumentsContract.Document.COLUMN_LAST_MODIFIED}, null, null, null)) {
                    if (c == null || !c.moveToFirst() || c.isNull(0)
                            || c.getLong(0) != call.getData().optLong("modified", 0L))
                        throw new Exception("TXT changed during sync");
                }
                byte[] prior = readSyncText(target);
                if (!Arrays.equals(prior, Base64.decode(expected, Base64.NO_WRAP)))
                    throw new Exception("TXT changed during sync");
                try {
                    replaceSyncText(target, data);
                } catch (Exception failure) {
                    replaceSyncText(target, prior);
                    throw failure;
                }
            }
            call.resolve();
        } catch (Exception e) {
            call.reject("TXT sync failed: " + e.getMessage());
        }
    }

    // ── Write a file (Base64 data) into a directory ──
    @PluginMethod
    public void writeFile(PluginCall call) {
        String dirUri = call.getString("dirUri");
        String fileName = call.getString("fileName");
        String base64Data = call.getString("data");
        if (dirUri == null || fileName == null || base64Data == null) {
            call.reject("dirUri, fileName, data required");
            return;
        }
        try {
            DocumentFile dir = DocumentFile.fromTreeUri(getContext(), Uri.parse(dirUri));
            if (dir == null) { call.reject("Cannot open directory"); return; }

            // Delete existing file with same name first
            Uri existingUri = lookupChild(Uri.parse(dirUri), fileName);
            if (existingUri != null) {
                try { DocumentsContract.deleteDocument(getContext().getContentResolver(), existingUri); }
                catch (Exception ignored) {}
            }

            String mimeType = fileName.toLowerCase(java.util.Locale.ROOT).endsWith(".txt") ? "text/plain" : "audio/x-wav";
            DocumentFile newFile = dir.createFile(mimeType, fileName);
            if (newFile == null) { call.reject("Cannot create file"); return; }

            OutputStream os = getContext().getContentResolver().openOutputStream(newFile.getUri());
            if (os == null) { call.reject("Cannot write to file"); return; }

            byte[] data = Base64.decode(base64Data, Base64.NO_WRAP);
            os.write(data);
            os.close();

            JSObject ret = new JSObject();
            ret.put("uri", newFile.getUri().toString());
            ret.put("name", newFile.getName());
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("writeFile failed: " + e.getMessage());
        }
    }

    // ── Save a generated file directly into the system Downloads folder ──
    @PluginMethod
    public void saveToDownloads(PluginCall call) {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P && getPermissionState("storage") != PermissionState.GRANTED) {
            requestPermissionForAlias("storage", call, "storagePermissionCallback");
            return;
        }
        saveToDownloadsAfterPermission(call);
    }

    @PermissionCallback
    public void storagePermissionCallback(PluginCall call) {
        if (getPermissionState("storage") == PermissionState.GRANTED) {
            saveToDownloadsAfterPermission(call);
        } else {
            call.reject("Storage permission is required to save into Downloads");
        }
    }

    private void saveToDownloadsAfterPermission(PluginCall call) {
        String fileName = call.getString("fileName");
        String mimeType = call.getString("mimeType", "application/octet-stream");
        String base64Data = call.getString("data");
        if (fileName == null || base64Data == null) {
            call.reject("fileName and data required");
            return;
        }
        if (fileName.contains("/") || fileName.contains("\\") || fileName.contains("..")) {
            call.reject("Invalid file name");
            return;
        }

        try {
            byte[] data = Base64.decode(base64Data, Base64.NO_WRAP);
            JSObject ret = new JSObject();

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
                values.put(MediaStore.MediaColumns.MIME_TYPE, mimeType);
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                values.put(MediaStore.MediaColumns.IS_PENDING, 1);

                Uri uri = getContext().getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) {
                    call.reject("Cannot create file in Downloads");
                    return;
                }
                try {
                    OutputStream os = getContext().getContentResolver().openOutputStream(uri, "w");
                    if (os == null) throw new Exception("Cannot open output stream");
                    os.write(data);
                    os.close();
                    values.clear();
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0);
                    getContext().getContentResolver().update(uri, values, null, null);
                    ret.put("uri", uri.toString());
                } catch (Exception e) {
                    getContext().getContentResolver().delete(uri, null, null);
                    throw e;
                }
            } else {
                File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                if (!downloads.exists() && !downloads.mkdirs()) {
                    call.reject("Cannot open Downloads folder");
                    return;
                }
                File outputFile = new File(downloads, fileName);
                FileOutputStream fos = new FileOutputStream(outputFile);
                fos.write(data);
                fos.close();
                ret.put("path", outputFile.getAbsolutePath());
            }

            ret.put("name", fileName);
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("saveToDownloads failed: " + e.getMessage());
        }
    }

    // ── Delete a file ──
    @PluginMethod
    public void deleteFile(PluginCall call) {
        String fileUri = call.getString("uri");
        if (fileUri == null) { call.reject("uri required"); return; }
        try {
            // Use DocumentFile.fromSingleUri for document URIs from SAF tree
            Uri uri = Uri.parse(fileUri);
            DocumentFile file = DocumentFile.fromSingleUri(getContext(), uri);
            if (file != null && file.exists() && file.delete()) {
                call.resolve();
            } else {
                // Try tree-based approach
                // The URI might be a tree document URI
                call.reject("Failed to delete file");
            }
        } catch (Exception e) {
            call.reject("deleteFile failed: " + e.getMessage());
        }
    }

    // ── SharedPreferences helpers ──
    private void saveFolderToPrefs(String uri, String name) {
        SharedPreferences prefs = getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String json = prefs.getString(PREFS_KEY, "[]");
        try {
            JSONArray arr = new JSONArray(json);
            // Check duplicate
            for (int i = 0; i < arr.length(); i++) {
                if (arr.getJSONObject(i).getString("uri").equals(uri)) return;
            }
            JSONObject obj = new JSONObject();
            obj.put("uri", uri);
            obj.put("name", name);
            arr.put(obj);
            prefs.edit().putString(PREFS_KEY, arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    private void removeFolderFromPrefs(String uri) {
        SharedPreferences prefs = getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String json = prefs.getString(PREFS_KEY, "[]");
        try {
            JSONArray arr = new JSONArray(json);
            JSONArray filtered = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                if (!arr.getJSONObject(i).getString("uri").equals(uri)) {
                    filtered.put(arr.getJSONObject(i));
                }
            }
            prefs.edit().putString(PREFS_KEY, filtered.toString()).apply();
        } catch (Exception ignored) {}
    }

    private JSONArray loadFoldersFromPrefs() {
        SharedPreferences prefs = getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String json = prefs.getString(PREFS_KEY, "[]");
        try {
            return new JSONArray(json);
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private void cleanPlaybackCache(String keepName) {
        try {
            File cacheDir = getContext().getCacheDir();
            File[] playFiles = cacheDir.listFiles((d, name) -> name.startsWith("play_") && name.endsWith(".wav"));
            if (playFiles != null && playFiles.length > 3) {
                // Sort by modified time, delete oldest
                java.util.Arrays.sort(playFiles, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
                for (int i = 0; i < playFiles.length - 3; i++) {
                    if (!playFiles[i].getName().equals(keepName)) {
                        playFiles[i].delete();
                    }
                }
            }
        } catch (Exception ignored) {}
    }
}

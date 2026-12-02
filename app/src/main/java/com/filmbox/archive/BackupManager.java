package com.filmbox.archive;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Enumeration;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * 整库备份与恢复（纯本地 ZIP 归档，不经过任何服务器）。
 *
 * 打包内容：doc.json 以及 photos/、thumbs/、gear/、originals/ 目录。
 * 跳过 tmp/ 与 .bak/.tmp 临时文件。恢复前先校验归档内包含 doc.json 且
 * 所有路径均在 filesDir 之内（防 zip-slip），确认有效后再替换本地数据。
 */
public class BackupManager {

    private static final String TAG = "FilmboxBackup";
    public static final int REQ_EXPORT = 1005;
    public static final int REQ_IMPORT = 1006;

    private static final String[] MEDIA_DIRS = {"photos", "thumbs", "gear", "originals"};

    public interface Callback {
        void onBackupExported(String fileName, int files, long bytes);
        void onBackupRestored(int files);
        void onBackupError(String message);
        void onBackupCancelled();
    }

    private final Activity act;
    private final DocStore store;
    private final PhotoStore photos;
    private final Callback cb;

    public BackupManager(Activity act, DocStore store, PhotoStore photos, Callback cb) {
        this.act = act;
        this.store = store;
        this.photos = photos;
        this.cb = cb;
    }

    /** 打开系统保存对话框，让用户选备份包存放位置。 */
    public void beginExport() {
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date());
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/zip");
        i.putExtra(Intent.EXTRA_TITLE, "filmbox_backup_" + stamp + ".zip");
        try {
            act.startActivityForResult(i, REQ_EXPORT);
        } catch (ActivityNotFoundException e) {
            cb.onBackupError("设备上没有可用的文件保存器");
        }
    }

    /** 打开文件选择器，选取之前导出的备份 ZIP。 */
    public void beginImport() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "application/zip", "application/x-zip-compressed",
                "application/x-zip", "application/octet-stream"});
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            act.startActivityForResult(i, REQ_IMPORT);
        } catch (ActivityNotFoundException e) {
            cb.onBackupError("设备上没有可用的文件选择器");
        }
    }

    public void onActivityResult(int req, int res, Intent data) {
        if (req != REQ_EXPORT && req != REQ_IMPORT) return;
        if (res != Activity.RESULT_OK || data == null || data.getData() == null) {
            cb.onBackupCancelled();
            return;
        }
        final Uri uri = data.getData();
        if (req == REQ_EXPORT) {
            new Thread(() -> runExport(uri), "backup-export").start();
        } else {
            new Thread(() -> runImport(uri), "backup-import").start();
        }
    }

    private void runExport(Uri uri) {
        // 先把内存中可能还在 500ms 防抖里的 doc.json 同步刷盘
        store.flush();
        File base = act.getFilesDir();
        int count = 0;
        long totalBytes = 0;

        try (OutputStream rawOut = act.getContentResolver().openOutputStream(uri)) {
            if (rawOut == null) throw new IOException("打不开输出文件");
            try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(rawOut, 64 * 1024))) {
                File doc = new File(base, "doc.json");
                if (doc.isFile()) {
                    totalBytes += writeEntry(zos, doc, "doc.json");
                    count++;
                }
                for (String dirName : MEDIA_DIRS) {
                    File d = new File(base, dirName);
                    if (d.isDirectory()) {
                        int[] stat = new int[]{0};
                        totalBytes += writeDir(zos, d, dirName, stat);
                        count += stat[0];
                    }
                }
            }
            String name = displayName(uri);
            cb.onBackupExported(name, count, totalBytes);
        } catch (Exception e) {
            Log.e(TAG, "导出备份失败", e);
            cb.onBackupError("导出备份失败：" + e.getMessage());
        }
    }

    private void runImport(Uri uri) {
        File staged = null;
        try {
            staged = ZipImporter.stage(act.getContentResolver(), uri, photos.tmp, null);
            if (staged == null) {
                cb.onBackupCancelled();
                return;
            }

            File base = act.getFilesDir();
            String baseCanonical = base.getCanonicalPath();

            // 1. 预检：必须是有效 ZIP 且根目录含 doc.json，无路径穿越
            boolean hasDoc = false;
            try (ZipFile zf = new ZipFile(staged)) {
                Enumeration<? extends ZipEntry> en = zf.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    if (e.isDirectory()) continue;
                    String nm = normalizeEntry(e.getName());
                    if (nm == null) continue;
                    if ("doc.json".equals(nm)) hasDoc = true;
                    File target = new File(base, nm);
                    String tc = target.getCanonicalPath();
                    if (!tc.startsWith(baseCanonical + File.separator)) {
                        throw new IOException("备份包包含非法路径：" + nm);
                    }
                }
            }
            if (!hasDoc) {
                throw new IOException("这不是有效的菲林档案备份包（缺少 doc.json）");
            }

            // 2. 清空现有媒体目录并提取新数据
            store.flush();
            for (String dirName : MEDIA_DIRS) {
                wipeContents(new File(base, dirName));
            }
            File bak = new File(base, "doc.json.bak");
            if (bak.exists()) bak.delete();

            int restored = 0;
            byte[] buf = new byte[64 * 1024];
            try (ZipFile zf = new ZipFile(staged)) {
                Enumeration<? extends ZipEntry> en = zf.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    if (e.isDirectory()) continue;
                    String nm = normalizeEntry(e.getName());
                    if (nm == null) continue;
                    if (!isAllowedRestorePath(nm)) continue;

                    File target = new File(base, nm);
                    String tc = target.getCanonicalPath();
                    if (!tc.startsWith(baseCanonical + File.separator)) continue;
                    File parent = target.getParentFile();
                    if (parent != null && !parent.isDirectory()) parent.mkdirs();

                    try (InputStream in = new BufferedInputStream(zf.getInputStream(e), 64 * 1024);
                         OutputStream out = new BufferedOutputStream(new FileOutputStream(target), 64 * 1024)) {
                        int k;
                        while ((k = in.read(buf)) > 0) out.write(buf, 0, k);
                    }
                    restored++;
                }
            }

            cb.onBackupRestored(restored);
        } catch (Exception e) {
            Log.e(TAG, "恢复备份失败", e);
            cb.onBackupError("恢复备份失败：" + e.getMessage());
        } finally {
            ZipImporter.deleteQuietly(staged);
        }
    }

    private static String normalizeEntry(String raw) {
        if (raw == null) return null;
        String nm = raw.replace('\\', '/');
        while (nm.startsWith("/")) nm = nm.substring(1);
        if (nm.isEmpty() || nm.contains("..") || nm.indexOf('\0') >= 0) return null;
        return nm;
    }

    private static boolean isAllowedRestorePath(String nm) {
        if ("doc.json".equals(nm)) return true;
        for (String d : MEDIA_DIRS) {
            if (nm.startsWith(d + "/")) return true;
        }
        return false;
    }

    private static long writeDir(ZipOutputStream zos, File dir, String prefix, int[] count) throws IOException {
        File[] kids = dir.listFiles();
        if (kids == null) return 0;
        long bytes = 0;
        for (File f : kids) {
            String path = prefix + "/" + f.getName();
            if (f.isDirectory()) {
                bytes += writeDir(zos, f, path, count);
            } else if (f.isFile()) {
                bytes += writeEntry(zos, f, path);
                count[0]++;
            }
        }
        return bytes;
    }

    private static long writeEntry(ZipOutputStream zos, File f, String entryName) throws IOException {
        ZipEntry ze = new ZipEntry(entryName);
        ze.setTime(f.lastModified());
        zos.putNextEntry(ze);
        long bytes = 0;
        byte[] buf = new byte[64 * 1024];
        try (InputStream in = new BufferedInputStream(new FileInputStream(f), 64 * 1024)) {
            int k;
            while ((k = in.read(buf)) > 0) {
                zos.write(buf, 0, k);
                bytes += k;
            }
        }
        zos.closeEntry();
        return bytes;
    }

    private static void wipeContents(File dir) {
        File[] kids = dir.listFiles();
        if (kids == null) return;
        for (File f : kids) {
            if (f.isDirectory()) wipeContents(f);
            f.delete();
        }
    }

    private String displayName(Uri uri) {
        try (android.database.Cursor c = act.getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (i >= 0) {
                    String n = c.getString(i);
                    if (n != null && !n.isEmpty()) return n;
                }
            }
        } catch (Exception ignored) {}
        return "backup.zip";
    }
}

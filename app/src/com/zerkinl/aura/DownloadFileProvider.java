package com.zerkinl.aura;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.UriMatcher;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/** Даёт другим приложениям открыть скачанный файл без file:// исключения. */
public class DownloadFileProvider extends ContentProvider {

    public static final String AUTHORITY = "com.zerkinl.aura.files";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        // getLastPathSegment() уже декодирует имя: второй Uri.decode() ломал
        // файлы с «%» в названии и пропускал «../» за пределы Downloads.
        String name = uri.getLastPathSegment();
        if (name == null) throw new FileNotFoundException("Нет имени файла");
        File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        File f = new File(dir, name);
        try {
            String root = dir.getCanonicalPath() + File.separator;
            if (!f.getCanonicalPath().startsWith(root)) {
                throw new FileNotFoundException("Путь вне Downloads");
            }
        } catch (java.io.IOException e) {
            throw new FileNotFoundException("Путь вне Downloads");
        }
        if (!f.exists() || f.isDirectory()) throw new FileNotFoundException(f.getAbsolutePath());
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        return "*/*";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}

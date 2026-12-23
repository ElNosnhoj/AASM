package com.mag.anyauto;

import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import java.util.Map;

/** AASM can pull the nine live preferences. No writes, credentials or other state. */
public final class RuntimeProvider extends ContentProvider {
    @Override public boolean onCreate() { LauncherConfig.initialize(getContext()); return true; }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        if (!"dev.aas.patcher".equals(getCallingPackage()) || !"/settings".equals(uri.getPath()))
            throw new SecurityException("Only AAS Manager may read wrapper settings");
        Map<String,?> prefs = getContext().getSharedPreferences("anyauto", Context.MODE_PRIVATE).getAll();
        MatrixCursor result = new MatrixCursor(new String[]{"setting","value"});
        for (String key : LauncherConfig.RUNTIME) {
            Object value = prefs.get(key);
            if (value != null) result.addRow(new Object[]{key, value.toString()});
        }
        return result;
    }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String where, String[] args) { throw new UnsupportedOperationException(); }
}

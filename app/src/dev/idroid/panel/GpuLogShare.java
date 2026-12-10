// SPDX-License-Identifier: GPL-3.0-or-later

package dev.idroid.panel;

import android.app.Activity;
import android.content.ClipData;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.widget.Toast;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.ArrayList;

public final class GpuLogShare extends Activity {
    private static final String AUTHORITY = "dev.idroid.panel.gpu-logs";
    static final String PROBE_LOG = "gpu-probe.log";
    static final String HOST_LOG = "gpu-host.log";
    private static final String[] NAMES = { PROBE_LOG, HOST_LOG };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state == null) share(this);
        finish();
    }

    private static File log(Context context, String name) {
        if (!PROBE_LOG.equals(name) && !HOST_LOG.equals(name)) return null;
        try {
            File file = new File(context.getFilesDir().getCanonicalFile(), name);
            return file.equals(file.getCanonicalFile()) && file.isFile() ? file : null;
        } catch (IOException e) {
            return null;
        }
    }

    static boolean hasLogs(Context context) {
        for (String name : NAMES) if (log(context, name) != null) return true;
        return false;
    }

    static void share(Activity activity) {
        ArrayList<Uri> files = new ArrayList<>();
        for (String name : NAMES) {
            if (log(activity, name) != null)
                files.add(new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(name).build());
        }
        if (files.isEmpty()) {
            Toast.makeText(activity, R.string.gpu_no_logs, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent send = new Intent(files.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE);
        send.setType("text/plain");
        if (files.size() == 1) send.putExtra(Intent.EXTRA_STREAM, files.get(0));
        else send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, files);
        ClipData clip = ClipData.newUri(activity.getContentResolver(), activity.getString(R.string.gpu_share_logs),
                files.get(0));
        for (int i = 1; i < files.size(); ++i) clip.addItem(new ClipData.Item(files.get(i)));
        send.setClipData(clip);
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        activity.startActivity(Intent.createChooser(send, activity.getString(R.string.gpu_share_logs)));
    }

    public static final class Logs extends ContentProvider {
        @Override public boolean onCreate() { return true; }

        private File log(Uri uri) {
            if (!AUTHORITY.equals(uri.getAuthority()) || uri.getPathSegments().size() != 1) return null;
            return GpuLogShare.log(getContext(), uri.getLastPathSegment());
        }

        @Override public String getType(Uri uri) { return log(uri) == null ? null : "text/plain"; }

        @Override
        public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
            File file = log(uri);
            if (file == null || !"r".equals(mode)) throw new FileNotFoundException();
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
        }

        @Override
        public Cursor query(Uri uri, String[] columns, String selection, String[] args, String sort) {
            File file = log(uri);
            if (file == null) return null;
            if (columns == null) columns = new String[] { OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE };
            MatrixCursor cursor = new MatrixCursor(columns, 1);
            Object[] values = new Object[columns.length];
            for (int i = 0; i < columns.length; ++i) {
                if (OpenableColumns.DISPLAY_NAME.equals(columns[i])) values[i] = file.getName();
                if (OpenableColumns.SIZE.equals(columns[i])) values[i] = file.length();
            }
            cursor.addRow(values);
            return cursor;
        }

        @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
        @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
        @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    }
}

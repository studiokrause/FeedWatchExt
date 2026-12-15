package de.daubli.feedwatch.view.overlays.lut;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

/**
 * Keeps the chosen LUT in the app's own storage, so it stays available when the file it came from moves or the
 * access to it ends.
 */
public final class LutStore {

    private static final String FILE_NAME = "lut.cube";

    // a 65 point table is about 6 MB as text
    private static final long MAX_BYTES = 16L * 1024 * 1024;

    private LutStore() {
    }

    /**
     * Reads the table from {@code uri} and, if it is valid, keeps a copy.
     *
     * @return the display name of the file
     * @throws IOException if the file cannot be read or is no valid {@code .cube} table; a stored table is then kept
     */
    public static String importFrom(Context context, Uri uri) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        File target = new File(context.getFilesDir(), FILE_NAME);
        File temp = new File(context.getFilesDir(), FILE_NAME + ".tmp");
        try (InputStream in = resolver.openInputStream(uri); OutputStream out = new FileOutputStream(temp)) {
            if (in == null) {
                throw new IOException("Cannot open the file");
            }
            byte[] buffer = new byte[64 * 1024];
            long total = 0;
            int read;
            while ((read = in.read(buffer)) > 0) {
                total += read;
                if (total > MAX_BYTES) {
                    throw new CubeLut.ParseException("The file is too large");
                }
                out.write(buffer, 0, read);
            }
        }
        try (InputStream in = new FileInputStream(temp)) {
            CubeLut.parse(in);
        } catch (IOException | RuntimeException e) {
            temp.delete();
            throw e instanceof IOException ? (IOException) e : new IOException(e);
        }
        if (!temp.renameTo(target)) {
            target.delete();
            if (!temp.renameTo(target)) {
                throw new IOException("Cannot store the file");
            }
        }
        return displayName(resolver, uri);
    }

    /** @return the stored table, or null if there is none or it cannot be read */
    public static CubeLut load(Context context) {
        File file = new File(context.getFilesDir(), FILE_NAME);
        if (!file.isFile()) {
            return null;
        }
        try (InputStream in = new FileInputStream(file)) {
            return CubeLut.parse(in);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    public static void delete(Context context) {
        new File(context.getFilesDir(), FILE_NAME).delete();
    }

    private static String displayName(ContentResolver resolver, Uri uri) {
        try (Cursor cursor = resolver.query(uri, new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) {
                return cursor.getString(0);
            }
        } catch (RuntimeException e) {
            // the name is only for display
        }
        String last = uri.getLastPathSegment();
        return last != null ? last : "LUT";
    }
}

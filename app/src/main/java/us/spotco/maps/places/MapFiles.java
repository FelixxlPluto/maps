/*
 * Ultimate Maps - Copyright (c) 2026 FelixxlPluto
 * Licensed under the GNU Affero General Public License, version 3 or later. See LICENSE.
 */
package us.spotco.maps.places;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;

/** Reading and writing of offline map files (PMTiles). No Android code, so it can be tested. */
final class MapFiles {

    interface Progress {
        /** @return false to cancel */
        boolean report(long done);
    }

    private MapFiles() {
    }

    /** The bytes at offset; shorter at the end of the file. */
    static byte[] slice(File file, long offset, int length) throws IOException {
        if (offset < 0 || length < 0 || length > 32 * 1024 * 1024) throw new IOException("Bad range");
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            byte[] data = new byte[(int) Math.max(0, Math.min(length, in.length() - offset))];
            in.seek(offset);
            in.readFully(data);
            return data;
        }
    }

    /**
     * Writes a download to the target. The target only appears if the data is complete and
     * really a map file; an older file at this place stays untouched otherwise.
     */
    static void save(InputStream in, File target, long expected, Progress progress) throws IOException {
        File part = new File(target.getPath() + ".part");
        boolean complete = false;
        try {
            long done = 0;
            try (FileOutputStream out = new FileOutputStream(part)) {
                byte[] buffer = new byte[64 * 1024];
                for (int n; (n = in.read(buffer)) != -1; ) {
                    out.write(buffer, 0, n);
                    done += n;
                    if (!progress.report(done)) throw new IOException("Cancelled");
                }
                out.getFD().sync();
            }
            if (expected >= 0 && done != expected) throw new IOException("Incomplete");
            if (done < 127 || !"PMTiles".equals(new String(slice(part, 0, 7), "US-ASCII"))) {
                throw new IOException("Not a map file");
            }
            if (!part.renameTo(target)) throw new IOException("Could not store " + target);
            complete = true;
        } finally {
            if (!complete) part.delete();
        }
    }
}

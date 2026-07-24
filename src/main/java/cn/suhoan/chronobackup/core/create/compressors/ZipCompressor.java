/*
 * A simple backup mod for Fabric
 * Copyright (C)  2022   Szum123321
 * Modifications Copyright (C) 2026 suhoan
 * This is a derivative work of Textile Backup by Szum123321.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package cn.suhoan.chronobackup.core.create.compressors;

import cn.suhoan.chronobackup.config.ConfigHelper;
import cn.suhoan.chronobackup.core.Utilities;
import cn.suhoan.chronobackup.core.create.ExecutableBackup;
import cn.suhoan.chronobackup.core.create.InputSupplier;
import org.apache.commons.compress.archivers.zip.Zip64Mode;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.apache.commons.compress.utils.IOUtils;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.zip.CRC32;
import java.util.zip.Checksum;
import java.util.zip.ZipEntry;

public class ZipCompressor extends AbstractCompressor {
    private final static ConfigHelper config = ConfigHelper.INSTANCE;
    // .dat files small enough to read into memory for single-pass CRC + write.
    private static final long IN_MEMORY_CRC_THRESHOLD = 16 * 1024 * 1024; // 16 MiB

    public static ZipCompressor getInstance() {
        return new ZipCompressor();
    }

    @Override
    protected OutputStream createArchiveOutputStream(OutputStream stream, ExecutableBackup ctx, int coreLimit) {
        ZipArchiveOutputStream arc =  new ZipArchiveOutputStream(stream);

        arc.setMethod(ZipArchiveOutputStream.DEFLATED);
        arc.setUseZip64(Zip64Mode.AsNeeded);
        arc.setLevel(config.get().compression);
        arc.setComment("Created on: " + Utilities.getDateTimeFormatter().format(LocalDateTime.now()));

        return arc;
    }

    @Override
    protected void addEntry(InputSupplier input, OutputStream arc) throws IOException {
        try (InputStream fileInputStream = input.getInputStream()) {
            ZipArchiveEntry entry;

            if(input.getPath().isEmpty()) {
                entry = new ZipArchiveEntry(input.getName());

                //It's basically just
                byte[] buff = new byte[(int)input.size()];
                int len = input.getInputStream().read(buff);
                Checksum sum = new CRC32();
                sum.update(buff, 0, len);
                entry.setCrc(sum.getValue());

                entry.setMethod(ZipEntry.STORED);
                entry.setSize(input.size());

                ((ZipArchiveOutputStream)arc).putArchiveEntry(entry);

                arc.write(buff, 0, len);
            } else {
                Path file = input.getPath().get();
                entry = (ZipArchiveEntry) ((ZipArchiveOutputStream) arc).createArchiveEntry(file, input.getName());
                if (isDotDat(file.toString())) {
                    // .dat files are already gzip-compressed, so store them verbatim.
                    // For STORED entries the CRC must be known up-front, but instead of
                    // reading the file a second time just for CRC (like the old getCRC did),
                    // we read once through the HashingInputStream into memory and derive
                    // both the CRC and the archive payload from the same bytes.
                    entry.setMethod(ZipEntry.STORED);
                    long size = Files.size(file);
                    entry.setSize(size);
                    entry.setCompressedSize(size);

                    if (size <= IN_MEMORY_CRC_THRESHOLD) {
                        byte[] data = readAllBytes(fileInputStream, (int) size);
                        Checksum sum = new CRC32();
                        sum.update(data, 0, data.length);
                        entry.setCrc(sum.getValue());
                        ((ZipArchiveOutputStream) arc).putArchiveEntry(entry);
                        arc.write(data, 0, data.length);
                    } else {
                        // Fallback for unexpectedly large .dat: keep old two-pass behaviour.
                        entry.setCrc(getCRC(file));
                        ((ZipArchiveOutputStream) arc).putArchiveEntry(entry);
                        IOUtils.copy(fileInputStream, arc);
                    }
                } else {
                    entry.setMethod(ZipEntry.DEFLATED);
                    ((ZipArchiveOutputStream) arc).putArchiveEntry(entry);
                    IOUtils.copy(fileInputStream, arc);
                }
            }

            ((ZipArchiveOutputStream)arc).closeArchiveEntry();
        }
    }

    // Read fully from a stream into a byte[] of the expected size.
    private static byte[] readAllBytes(InputStream in, int expectedSize) throws IOException {
        byte[] data = new byte[expectedSize];
        int read = 0;
        while (read < expectedSize) {
            int n = in.read(data, read, expectedSize - read);
            if (n < 0) break;
            read += n;
        }
        return data;
    }

    //*.dat files are already compressed with gzip which uses the same algorithm as zip so there's no point in compressing it again
    protected static boolean isDotDat(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0) return false;
        String ext = filename.substring(dot + 1);
        return ext.equals("dat") || ext.equals("dat_old"); // exact match, no regex
    }

    protected static long getCRC(Path file) throws IOException {
        Checksum sum = new CRC32();
        byte[] buffer = new byte[65536];
        int len;

        try (InputStream stream = new BufferedInputStream(Files.newInputStream(file), 65536)) {
            while ((len = stream.read(buffer)) != -1) sum.update(buffer, 0, len);
        } catch (IOException e) {
            throw new IOException("Error while calculating CRC of: " + file.toAbsolutePath(), e);
        }

        return sum.getValue();
    }
}

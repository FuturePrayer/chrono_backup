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

package cn.suhoan.chronobackup.core.digest;

import cn.suhoan.chronobackup.Globals;
import cn.suhoan.chronobackup.ChronoBackup;
import cn.suhoan.chronobackup.ChronoLogger;
import cn.suhoan.chronobackup.core.CompressionStatus;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * What this class does is it collects the hashed files and combines them into a single number,
 * thus we can verify file tree integrity
 */
public class FileTreeHashBuilder {
    private final static ChronoLogger log = new ChronoLogger(ChronoBackup.MOD_NAME);
    // Lock-free accumulators: update() is called from ParallelZip scatter worker threads,
    // so we avoid synchronized in favour of atomics. XOR is commutative & associative,
    // so the final combined hash is independent of the per-file arrival order.
    private final AtomicLong hash = new AtomicLong();
    private final LongAdder filesProcessed = new LongAdder();
    private final LongAdder filesTotalSize = new LongAdder();

    private final CountDownLatch latch;

    public FileTreeHashBuilder(int filesToProcess) {
        latch = new CountDownLatch(filesToProcess);
    }

    public void update(Path path, long newHash, long bytes) throws IOException {
        latch.countDown();

        hash.accumulateAndGet(newHash, (a, b) -> a ^ b);
        filesTotalSize.add(bytes);
        filesProcessed.increment();
    }

    public int getRemaining() { return (int) latch.getCount(); }

    public long getValue(boolean lock) throws InterruptedException {
        long leftover = latch.getCount();
        if(lock) latch.await();
        else if(leftover != 0) log.warn("Finishing with {} files unprocessed!", leftover);

        var hasher = Globals.CHECKSUM_SUPPLIER.get();

        long h = hash.get();
        long fp = filesProcessed.sum();
        long fts = filesTotalSize.sum();
        log.debug("Closing: files: {}, bytes {}, raw hash {}", fp, fts, h);
        hasher.update(h);
        hasher.update(fp);
        hasher.update(fts);

        return hasher.getValue();
    }
}

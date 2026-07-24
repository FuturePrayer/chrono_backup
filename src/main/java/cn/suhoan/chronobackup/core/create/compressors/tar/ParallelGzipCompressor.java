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

package cn.suhoan.chronobackup.core.create.compressors.tar;

import cn.suhoan.chronobackup.core.create.ExecutableBackup;
import org.anarres.parallelgzip.ParallelGZIPOutputStream;

import java.io.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ParallelGzipCompressor extends AbstractTarArchiver {
	private ExecutorService executorService;

	public static ParallelGzipCompressor getInstance() {
		return new ParallelGzipCompressor();
	}

	@Override
	protected OutputStream getCompressorOutputStream(OutputStream stream, ExecutableBackup ctx, int coreLimit) throws IOException {
		executorService = Executors.newFixedThreadPool(coreLimit);

		return new ParallelGZIPOutputStream(stream, executorService);
	}

	@Override
	protected void close() {
		//it seems like ParallelGZIPOutputStream doesn't shut down its ExecutorService, so to not leave garbage I shut it down
		executorService.shutdown();
	}
}

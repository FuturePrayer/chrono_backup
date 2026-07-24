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

package cn.suhoan.chronobackup.core.create;

import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class BrokenFileHandler {
    // Concurrent: ParallelZip scatter worker threads call handle() concurrently
    // (via HashingInputStream.close), so this map must be thread-safe.
    private final Map<String, Exception> store = new ConcurrentHashMap<>();
    public void handle(Path file, Exception e) { store.put(file.toString(), e); }

    public boolean valid() { return store.isEmpty(); }

    public Map<String, Exception> get() {
        return Map.copyOf(store);
    }
}

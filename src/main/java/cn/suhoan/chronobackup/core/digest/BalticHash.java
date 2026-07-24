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

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/**
 * This algorithm copies the construction of <a href="https://ticki.github.io/blog/seahash-explained/">SeaHash</a> including its IV.
 * What it differs in is that it uses Xoroshift64* instead of PCG as its pseudo-random function. Although it might lower
 * the output quality, I don't think it matters that much, honestly. One advantage of xoroshift is that it should be
 * easier to implement with AVX. Java should soon ship its vector api by default.
 */
public class BalticHash implements Hash {
    //SeaHash IV
    protected final static long[] IV = { 0x16f11fe89b0d677cL, 0xb480a793d8e6c86cL, 0x6fe2e5aaf078ebc9L, 0x14f994a4c5259381L };
    private final long[] state = Arrays.copyOf(IV, IV.length);
    private static final int BUFFER_LIMIT = IV.length * Long.BYTES; // 32
    private final byte[] _byte_buffer = new byte[(IV.length + 1) * Long.BYTES]; // 40
    //Enforce endianness
    private final ByteBuffer buffer = ByteBuffer.wrap(_byte_buffer).order(ByteOrder.LITTLE_ENDIAN);
    private long hashed_data_length = 0;

    public void update(int b) {
        buffer.put((byte)b);
        hashed_data_length += 1;
        if (buffer.position() >= BUFFER_LIMIT) round();
    }

    public void update(long b) {
        buffer.putLong(b);
        hashed_data_length += Long.BYTES;
        if(buffer.position() >= BUFFER_LIMIT) round();
    }

    public void update(byte[] data, int off, int len) {
        int pos = 0;

        // Fast path: when the internal buffer is empty, process full 32-byte blocks
        // directly from the source array without copying into _byte_buffer. This skips
        // the per-32-byte System.arraycopy + ByteBuffer position gymnastics, which was
        // the dominant cost for large bulk updates (e.g. 8 KB read buffers). The result
        // is mathematically identical to the slow path.
        if (buffer.position() == 0) {
            int blocksEnd = len - (len % BUFFER_LIMIT);
            while (pos < blocksEnd) {
                int o = off + pos;
                state[0] ^= getLongLE(data, o);      state[0] = xorshift64star(state[0]);
                state[1] ^= getLongLE(data, o + 8);  state[1] = xorshift64star(state[1]);
                state[2] ^= getLongLE(data, o + 16); state[2] = xorshift64star(state[2]);
                state[3] ^= getLongLE(data, o + 24); state[3] = xorshift64star(state[3]);
                pos += BUFFER_LIMIT;
            }
        }

        // Slow path: handle the remaining tail (< 32 bytes) via the internal buffer.
        while(pos < len) {
            int n = Math.min(len - pos, BUFFER_LIMIT - buffer.position());
            System.arraycopy(data, off + pos, _byte_buffer, buffer.position(), n);
            pos += n;
            buffer.position(buffer.position() + n);
            if(buffer.position() >= BUFFER_LIMIT) round();
        }

        hashed_data_length += len;
    }

    // Read a little-endian long directly from a byte array (matches ByteBuffer order).
    private static long getLongLE(byte[] d, int i) {
        return  (long)(d[i]    & 0xff)
             | ((long)(d[i+1] & 0xff) << 8)
             | ((long)(d[i+2] & 0xff) << 16)
             | ((long)(d[i+3] & 0xff) << 24)
             | ((long)(d[i+4] & 0xff) << 32)
             | ((long)(d[i+5] & 0xff) << 40)
             | ((long)(d[i+6] & 0xff) << 48)
             | ((long)(d[i+7] & 0xff) << 56);
    }

    public long getValue() {
        if(buffer.position() != 0) {
            while(buffer.position() < BUFFER_LIMIT) buffer.put((byte)0);
            round();
        }

        long result = state[0];
        result ^= state[1];
        result ^= state[2];
        result ^= state[3];
        result ^= hashed_data_length;

        return xorshift64star(result);
    }

    protected void round() {
        int p = buffer.position();
        buffer.rewind();

        // Merge the XOR and xorshift into a single loop so each state[i] stays
        // in a register instead of being reloaded from the array in a second pass.
        for(int i = 0; i < 4; i++) state[i] = xorshift64star(state[i] ^ buffer.getLong());

        if(p > BUFFER_LIMIT) {
            // Carry over the overflow bytes (update(long) can push position past 32).
            System.arraycopy(_byte_buffer, BUFFER_LIMIT, _byte_buffer, 0, buffer.limit() - p);
            buffer.position(buffer.limit() - p);
        } else {
            // p == BUFFER_LIMIT: nothing to carry, reset position to 0 for the next block.
            buffer.rewind();
        }
    }

    long xorshift64star(long s) {
        s ^= (s >> 12);
        s ^= (s << 25);
        s ^= (s >> 27);
        return s * 0x2545F4914F6CDD1DL;
    }
}

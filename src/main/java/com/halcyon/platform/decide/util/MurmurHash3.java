package com.halcyon.platform.decide.util;

import java.nio.charset.StandardCharsets;

/**
 * MurmurHash3_x86_32 algorithm by Austin Appleby
 */
public final class MurmurHash3 {

    private static final int C1 = 0xcc9e2d51;
    private static final int C2 = 0x1b873593;
    private static final int SEED = 0;

    private MurmurHash3() {}

    public static int hash32(String input) {
        byte[] data = input.getBytes(StandardCharsets.UTF_8);
        return hash32(data, data.length, SEED);
    }

    public static int hash32(byte[] data, int length, int seed) {
        int h1 = seed;
        int nblocks = length >> 2;

        for (int i = 0; i < nblocks; i++) {
            int i4 = i << 2;
            int k1 = (data[i4] & 0xff)
                    | ((data[i4 + 1] & 0xff) << 8)
                    | ((data[i4 + 2] & 0xff) << 16)
                    | ((data[i4 + 3] & 0xff) << 24);

            k1 *= C1;
            k1 = Integer.rotateLeft(k1, 15);
            k1 *= C2;

            h1 ^= k1;
            h1 = Integer.rotateLeft(h1, 13);
            h1 = h1 * 5 + 0xe6546b64;
        }

        int tail = nblocks << 2;
        int k1 = 0;

        switch (length - tail) {
            case 3:
                k1 ^= (data[tail + 2] & 0xff) << 16;
            case 2:
                k1 ^= (data[tail + 1] & 0xff) << 8;
            case 1:
                k1 ^= (data[tail] & 0xff);
                k1 *= C1;
                k1 = Integer.rotateLeft(k1, 15);
                k1 *= C2;
                h1 ^= k1;
        }

        h1 ^= length;
        h1 = fmix32(h1);

        return h1;
    }

    private static int fmix32(int h) {
        h ^= h >>> 16;
        h *= 0x85ebca6b;
        h ^= h >>> 13;
        h *= 0xc2b2ae35;
        h ^= h >>> 16;
        return h;
    }

    public static int bucket(String salt, String subjectId) {
        String input = salt + ":" + subjectId;
        int hash = hash32(input);
        return (hash & 0x7fffffff) % 10_000;
    }

    public static double percentage(String salt, String subjectId) {
        return bucket(salt, subjectId) / 10_000.0;
    }
}

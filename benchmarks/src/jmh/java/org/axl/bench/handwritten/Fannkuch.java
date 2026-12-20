package org.axl.bench.handwritten;

import java.nio.IntBuffer;

public final class Fannkuch {

    private Fannkuch() {}

    private static int flips(int[] perm, int[] work, int n) {
        System.arraycopy(perm, 0, work, 0, n);
        int count = 0;
        int k = work[0];
        while (k != 0) {
            int lo = 0;
            int hi = k;
            while (lo < hi) {
                int t = work[lo];
                work[lo] = work[hi];
                work[hi] = t;
                lo++;
                hi--;
            }
            count++;
            k = work[0];
        }
        return count;
    }

    /** The checksum times 1000 plus the maximum number of flips over the permutations of 0 until n. */
    public static long run(int n) {
        int[] perm1 = new int[n];
        int[] work = new int[n];
        int[] count = new int[n];
        for (int i = 0; i < n; i++) {
            perm1[i] = i;
        }
        int maxFlips = 0;
        long checksum = 0;
        int permCount = 0;
        int r = n;
        boolean more = true;
        while (more) {
            while (r != 1) {
                count[r - 1] = r;
                r--;
            }
            int f = flips(perm1, work, n);
            if (f > maxFlips) {
                maxFlips = f;
            }
            if (permCount % 2 == 0) {
                checksum += f;
            } else {
                checksum -= f;
            }
            boolean rotating = true;
            while (rotating) {
                if (r == n) {
                    more = false;
                    rotating = false;
                } else {
                    int first = perm1[0];
                    for (int i = 0; i < r; i++) {
                        perm1[i] = perm1[i + 1];
                    }
                    perm1[r] = first;
                    count[r]--;
                    if (count[r] > 0) {
                        rotating = false;
                    } else {
                        r++;
                    }
                }
            }
            permCount++;
        }
        return checksum * 1000 + maxFlips;
    }

    private static int flipsBuffer(IntBuffer perm, IntBuffer work, int n) {
        for (int i = 0; i < n; i++) {
            work.put(i, perm.get(i));
        }
        int count = 0;
        int k = work.get(0);
        while (k != 0) {
            int lo = 0;
            int hi = k;
            while (lo < hi) {
                int t = work.get(lo);
                work.put(lo, work.get(hi));
                work.put(hi, t);
                lo++;
                hi--;
            }
            count++;
            k = work.get(0);
        }
        return count;
    }

    /** The same over {@code IntBuffer}s, as the Axolotl side has it. */
    public static long runBuffer(int n) {
        IntBuffer perm1 = IntBuffer.allocate(n);
        IntBuffer work = IntBuffer.allocate(n);
        IntBuffer count = IntBuffer.allocate(n);
        for (int i = 0; i < n; i++) {
            perm1.put(i, i);
        }
        int maxFlips = 0;
        long checksum = 0;
        int permCount = 0;
        int r = n;
        boolean more = true;
        while (more) {
            while (r != 1) {
                count.put(r - 1, r);
                r--;
            }
            int f = flipsBuffer(perm1, work, n);
            if (f > maxFlips) {
                maxFlips = f;
            }
            if (permCount % 2 == 0) {
                checksum += f;
            } else {
                checksum -= f;
            }
            boolean rotating = true;
            while (rotating) {
                if (r == n) {
                    more = false;
                    rotating = false;
                } else {
                    int first = perm1.get(0);
                    for (int i = 0; i < r; i++) {
                        perm1.put(i, perm1.get(i + 1));
                    }
                    perm1.put(r, first);
                    count.put(r, count.get(r) - 1);
                    if (count.get(r) > 0) {
                        rotating = false;
                    } else {
                        r++;
                    }
                }
            }
            permCount++;
        }
        return checksum * 1000 + maxFlips;
    }
}

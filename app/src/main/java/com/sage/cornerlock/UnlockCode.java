package com.sage.cornerlock;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * The 6-digit code the Menologio shows after the day's readings.
 * code = first 4 bytes (big endian) of SHA-256("secret|YYYY-MM-DD"), modulo 1,000,000.
 * The Menologio page (JavaScript) and the Windows script (PowerShell) compute the same number.
 *
 * It is a speed bump, not security: the secret sits in the page's source. It stops a code from
 * one day working on another day, and it means you have to go and do the readings.
 */
final class UnlockCode {
    static final String SECRET = "menologio-cornerlock-8f3a1c";

    private UnlockCode() {}

    static String forDate(String isoDate) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest((SECRET + "|" + isoDate).getBytes(StandardCharsets.UTF_8));
            long v = ((h[0] & 0xffL) << 24) | ((h[1] & 0xffL) << 16) | ((h[2] & 0xffL) << 8) | (h[3] & 0xffL);
            return String.format("%06d", v % 1_000_000L);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static boolean matches(String typed, String isoDate) {
        return typed != null && typed.trim().equals(forDate(isoDate));
    }

    /** Quick check from the command line: java UnlockCode 2026-12-21 */
    public static void main(String[] args) {
        for (String d : args) System.out.println(d + " " + forDate(d));
    }
}

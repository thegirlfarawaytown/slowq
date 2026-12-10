package io.github.slowq.core;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 指纹生成：{@code "v1:" + sha256(template) 前 16 位 hex}。
 *
 * <p>携带算法版本号，保证未来升级归一化算法时历史 fingerprint 可识别、可迁移（规划 §8.5）。</p>
 */
public final class Fingerprint {

    public static final String VERSION = "v1";

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private Fingerprint() {
    }

    public static String of(String template) {
        return VERSION + ":" + sha256HexPrefix(template, 16);
    }

    private static String sha256HexPrefix(String text, int hexChars) {
        MessageDigest md;
        try {
            md = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            // JDK 必然提供 SHA-256，视为不可恢复错误。
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
        byte[] digest = md.digest(text.getBytes(StandardCharsets.UTF_8));
        int bytes = hexChars / 2;
        StringBuilder sb = new StringBuilder(hexChars);
        for (int i = 0; i < bytes && i < digest.length; i++) {
            int v = digest[i] & 0xff;
            sb.append(HEX[v >>> 4]).append(HEX[v & 0x0f]);
        }
        return sb.toString();
    }
}
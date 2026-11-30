package cn.njuit.data.domain.ingest;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * 招聘信息去重策略：同一来源内按指纹合并，跨来源不合并（INV-08 的前置规则）。
 *
 * <p>实现来源：T013。
 */
public final class DedupPolicy {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    /** 返回 32 位小写十六进制去重键。 */
    public String dedupeKey(PostingFingerprint fingerprint) {
        String raw = normalize(fingerprint.enterprise()) + "|"
                + normalize(fingerprint.job()) + "|"
                + normalize(fingerprint.city()) + "|"
                + (fingerprint.date() == null ? "" : fingerprint.date().format(DATE));
        return md5(raw);
    }

    /**
     * 两条记录能否合并：来源相同且去重键相同。
     * 同一内容来自不同来源时保留各来源记录，便于溯源。
     */
    public boolean mergeable(String sourceCodeA, PostingFingerprint a, String sourceCodeB, PostingFingerprint b) {
        if (sourceCodeA == null || !sourceCodeA.equals(sourceCodeB)) {
            return false;
        }
        return dedupeKey(a).equals(dedupeKey(b));
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static String md5(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            byte[] bytes = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(32);
            for (byte b : bytes) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 不可用", e);
        }
    }
}

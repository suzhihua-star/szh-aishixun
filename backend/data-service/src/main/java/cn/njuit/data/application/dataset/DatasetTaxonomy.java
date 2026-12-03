package cn.njuit.data.application.dataset;

import java.util.regex.Pattern;

/**
 * 智联招聘数据集字段归一的纯函数集合（T076/T078）。
 *
 * <p>把来源原文（学历、经验、招聘类别、带 HTML 的职位描述）映射为
 * 数据库枚举 / 区间；映射规则集中在这里，便于单测与回溯。</p>
 */
public final class DatasetTaxonomy {

    private static final Pattern SCRIPT = Pattern.compile("(?is)<(script|style)[^>]*>.*?</\\1>");
    private static final Pattern TAG = Pattern.compile("<[^>]+>");
    private static final Pattern DANGLING = Pattern.compile("<[^>]*$");
    private static final Pattern SPACES = Pattern.compile("[\\s\\u00a0]+");
    private static final Pattern ENTITY = Pattern.compile("&[a-zA-Z][a-zA-Z0-9]*;");

    private DatasetTaxonomy() {
    }

    /** 去掉 HTML 标签与常见实体，压缩空白；空串返回 null。 */
    public static String cleanText(String raw) {
        if (raw == null) {
            return null;
        }
        String text = SCRIPT.matcher(raw).replaceAll(" ");
        text = TAG.matcher(text).replaceAll(" ");
        text = text.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<")
                .replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")
                .replace("&ldquo;", "“").replace("&rdquo;", "”");
        text = ENTITY.matcher(text).replaceAll(" ");
        // 实体解码后可能重新出现标签（如 &lt;div&gt;），再清一遍；末尾未闭合的 <div 也去掉。
        text = TAG.matcher(text).replaceAll(" ");
        text = DANGLING.matcher(text).replaceAll(" ");
        text = SPACES.matcher(text).replaceAll(" ").trim();
        return text.isEmpty() ? null : text;
    }

    /** 学历原文 → job_posting.education 枚举。 */
    public static String education(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.contains("博士")) {
            return "DOCTOR";
        }
        if (value.contains("硕士") || value.contains("研究生")) {
            return "MASTER";
        }
        if (value.contains("本科")) {
            return "BACHELOR";
        }
        if (value.contains("大专") || value.contains("专科")) {
            return "COLLEGE";
        }
        if (value.contains("中专") || value.contains("中技")) {
            return "SECONDARY";
        }
        if (value.contains("高中")) {
            return "HIGH_SCHOOL";
        }
        if (value.contains("初中")) {
            return "JUNIOR";
        }
        if (value.toUpperCase().contains("EMBA") || value.contains("MBA")) {
            return "EMBA";
        }
        return "UNLIMITED";
    }

    /** 招聘类别原文 → job_posting.posting_type 枚举。 */
    public static String postingType(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.contains("实习")) {
            return "INTERNSHIP";
        }
        if (value.contains("兼职") || value.contains("临时")) {
            return "PART_TIME";
        }
        if (value.contains("校园")) {
            return "CAMPUS";
        }
        if (value.contains("全职")) {
            return "FULL_TIME";
        }
        return "OTHER";
    }

    /**
     * 经验原文 → [下限, 上限]（年）；未知一端用 null。
     * “无经验”返回 [0,0]，“不限”返回 [null,null]。
     */
    public static Integer[] experience(String raw) {
        String value = raw == null ? "" : raw.trim().replace(" ", "");
        if (value.isEmpty() || value.contains("不限")) {
            return new Integer[] {null, null};
        }
        if (value.contains("无经验") || value.contains("应届")) {
            return new Integer[] {Integer.valueOf(0), Integer.valueOf(0)};
        }
        if (value.contains("年以上")) {
            Integer min = leadingInt(value);
            return new Integer[] {min, null};
        }
        if (value.contains("年以下") || value.contains("以内")) {
            Integer max = leadingInt(value);
            return new Integer[] {null, max};
        }
        int dash = value.indexOf('-');
        if (dash > 0) {
            Integer min = parse(value.substring(0, dash));
            Integer max = parse(value.substring(dash + 1));
            if (min != null && max != null && min > max) {
                Integer swap = min;
                min = max;
                max = swap;
            }
            return new Integer[] {min, max};
        }
        Integer single = leadingInt(value);
        return new Integer[] {single, single};
    }

    private static Integer leadingInt(String value) {
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch >= '0' && ch <= '9') {
                digits.append(ch);
            } else if (digits.length() > 0) {
                break;
            }
        }
        return digits.length() == 0 ? null : Integer.valueOf(digits.toString());
    }

    private static Integer parse(String value) {
        String trimmed = value.replace("年", "").trim();
        return trimmed.isEmpty() ? null : leadingInt(trimmed);
    }
}

package com.zlay.sw.notes.service;

import java.util.List;
import java.util.Locale;

/**
 * 从 Markdown 正文提取标题、摘要与搜索命中片段的纯文本工具。
 * 标题由服务端提取（规格书第 5 节），不信任客户端传来的标题。
 */
public final class NoteTextHelper {

    private static final int TITLE_MAX = 100;
    private static final int EXCERPT_MAX = 120;
    private static final int SNIPPET_RADIUS = 40;

    private NoteTextHelper() {
    }

    /**
     * 取正文第一行并去掉常见 Markdown 标记，截断 100 字作为标题。
     *
     * @param contentMd Markdown 正文
     * @return 标题字符串，可能为空
     */
    public static String extractTitle(String contentMd) {
        if (contentMd == null || contentMd.isEmpty()) {
            return "";
        }
        String firstLine = contentMd.split("\r?\n", 2)[0];
        String plain = cleanMarkdown(firstLine);
        return truncate(plain, TITLE_MAX);
    }

    /**
     * 生成列表项摘要：去标记后压成单行，截断 120 字。
     *
     * @param contentMd Markdown 正文
     * @return 摘要字符串
     */
    public static String extractExcerpt(String contentMd) {
        if (contentMd == null || contentMd.isEmpty()) {
            return "";
        }
        String plain = cleanMarkdown(contentMd).replaceAll("\\s+", " ").trim();
        return truncate(plain, EXCERPT_MAX);
    }

    /**
     * 生成搜索命中上下文片段；若正文未直接命中，退回普通摘要。
     *
     * @param contentMd Markdown 正文
     * @param keywords 搜索关键词列表
     * @return 命中上下文片段
     */
    public static String buildSnippet(String contentMd, List<String> keywords) {
        String plain = cleanMarkdown(contentMd == null ? "" : contentMd)
            .replaceAll("\\s+", " ")
            .trim();
        String lower = plain.toLowerCase(Locale.ROOT);
        for (String keyword : keywords) {
            int hit = lower.indexOf(keyword.toLowerCase(Locale.ROOT));
            if (hit >= 0) {
                int start = Math.max(0, hit - SNIPPET_RADIUS);
                int end = Math.min(plain.length(), hit + keyword.length() + SNIPPET_RADIUS);
                String prefix = start > 0 ? "..." : "";
                String suffix = end < plain.length() ? "..." : "";
                return prefix + plain.substring(start, end) + suffix;
            }
        }
        return truncate(plain, EXCERPT_MAX);
    }

    /** 去掉标题符号、列表符号、引用符号、链接/图片语法与代码反引号。 */
    private static String cleanMarkdown(String text) {
        return text
            .replaceAll("!\\[([^\\]]*)\\]\\([^)]*\\)", "[图片]")
            .replaceAll("\\[([^\\]]*)\\]\\([^)]*\\)", "$1")
            .replaceAll("```[A-Za-z0-9_+-]*", "")
            .replaceAll("^\\s*#{1,6}\\s+", "")
            .replaceAll("^\\s*>\\s?", "")
            .replaceAll("^\\s*([-*+]|\\d+\\.)\\s+", "")
            .replace("[", "")
            .replace("]", "")
            .replace("**", "")
            .replace("__", "")
            .replace("*", "")
            .replace("_", "")
            .replace("`", "")
            .trim();
    }

    /** 按 Unicode 字符截断，避免中文被截成半个代理对。 */
    private static String truncate(String text, int maxChars) {
        return text.length() <= maxChars ? text : text.substring(0, maxChars);
    }
}

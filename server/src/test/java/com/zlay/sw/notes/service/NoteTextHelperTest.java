package com.zlay.sw.notes.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** 纯文本提取单元测试：标题、摘要与搜索片段不依赖数据库，可随时运行。 */
class NoteTextHelperTest {

    @Test
    void extractTitleRemovesMarkdownAndTruncates() {
        String title = NoteTextHelper.extractTitle("#  **重要** 会议纪要 `v2`\n正文第二行");
        assertThat(title).isEqualTo("重要 会议纪要 v2");

        String longTitle = NoteTextHelper.extractTitle("一".repeat(150));
        assertThat(longTitle).hasSize(100);
    }

    @Test
    void extractExcerptFlattensLines() {
        String excerpt = NoteTextHelper.extractExcerpt("> 第一行\n- 第二行\n![图](attachment://abc)");
        assertThat(excerpt).contains("第一行", "第二行", "[图片]");
    }

    @Test
    void buildSnippetReturnsContextAroundKeyword() {
        String content = "前面若干字 ".repeat(10) + "目标关键词" + " 后面若干字".repeat(10);
        String snippet = NoteTextHelper.buildSnippet(content, List.of("目标关键词"));
        assertThat(snippet).contains("目标关键词").startsWith("...").endsWith("...");
    }
}

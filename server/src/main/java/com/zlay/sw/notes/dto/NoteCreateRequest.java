package com.zlay.sw.notes.dto;

/** 新建笔记请求；folderId 为 null 表示未分类，contentMd 可为空（空笔记不落库）。 */
public record NoteCreateRequest(Long folderId, String contentMd) {
}

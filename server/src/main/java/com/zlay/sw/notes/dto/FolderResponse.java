package com.zlay.sw.notes.dto;

/** 文件夹列表项，带当前用户在该文件夹内的笔记数。 */
public record FolderResponse(Long id, String name, int sort, long noteCount) {
}

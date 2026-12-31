package com.zlay.sw.notes.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 新建/重命名文件夹请求；名称 1-64 位，首尾空格由服务层去除。 */
public record FolderRequest(@NotBlank @Size(min = 1, max = 64) String name) {
}

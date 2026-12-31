package com.zlay.sw.notes.dto;

import java.util.List;

/** 分页响应统一格式：{items, total}。 */
public record PagedResponse<T>(List<T> items, long total) {
}

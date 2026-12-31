package com.zlay.sw.notes.dto;

import jakarta.validation.constraints.NotNull;

/** 置顶状态切换请求。 */
public record PinRequest(@NotNull Boolean pinned) {
}

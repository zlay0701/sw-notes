package com.zlay.sw.notes.dto;

import jakarta.validation.constraints.NotNull;

/** 收藏状态切换请求。 */
public record FavoriteRequest(@NotNull Boolean favorite) {
}

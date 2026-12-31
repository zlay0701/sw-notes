package com.zlay.sw.notes.storage;

import java.time.Duration;

/**
 * 图片存储抽象层：两个实现分别对应 Cloudflare R2 与本地磁盘，由 STORAGE_TYPE 切换。
 * 正文只保存 attachment://{id}，签名 URL 由本接口在渲染前临时生成（有效期 1 小时）。
 */
public interface StorageService {

    /**
     * 写入图片对象。
     *
     * @param storageKey 对象路径
     * @param data 图片字节
     * @param mime 图片 MIME 类型
     */
    void store(String storageKey, byte[] data, String mime);

    /**
     * 生成临时签名访问 URL。
     *
     * @param storageKey 对象路径
     * @param userId 请求签名的用户 ID，本地实现会把它写入签名以校验归属
     * @param ttl 有效期
     * @return 签名 URL
     */
    String createSignedUrl(String storageKey, long userId, Duration ttl);

    /**
     * 删除图片对象。
     *
     * @param storageKey 对象路径
     */
    void delete(String storageKey);
}

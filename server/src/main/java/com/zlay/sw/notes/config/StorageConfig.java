package com.zlay.sw.notes.config;

import com.zlay.sw.notes.storage.LocalStorageService;
import com.zlay.sw.notes.storage.R2StorageService;
import com.zlay.sw.notes.storage.StorageService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 根据 STORAGE_TYPE 选择唯一存储实现，避免多实现注入歧义。 */
@Configuration
public class StorageConfig {

    /**
     * 构造存储服务 Bean。
     *
     * @param properties 应用配置
     * @return R2 或本地磁盘存储实现
     */
    @Bean
    public StorageService storageService(AppProperties properties) {
        return properties.storage().isR2()
            ? new R2StorageService(properties.storage().r2())
            : new LocalStorageService(properties);
    }
}

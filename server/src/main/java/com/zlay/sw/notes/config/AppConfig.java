package com.zlay.sw.notes.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 启用配置属性绑定、定时任务（孤儿附件清理）与异步删图。 */
@Configuration
@EnableConfigurationProperties(AppProperties.class)
@EnableScheduling
@EnableAsync
public class AppConfig {
}

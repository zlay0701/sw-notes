package com.zlay.sw.notes;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 后端服务启动入口。
 * M0 阶段仅提供健康检查；M1 将在此包下逐步补齐 controller / service / repository / security / storage。
 */
@SpringBootApplication
public class SwNotesApplication {

    /**
     * 启动 Spring Boot 应用。
     *
     * @param args 命令行参数，交给 Spring Boot 解析
     */
    public static void main(String[] args) {
        SpringApplication.run(SwNotesApplication.class, args);
    }
}

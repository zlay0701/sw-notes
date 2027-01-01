package com.zlay.sw.notes;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;

/**
 * 后端服务启动入口。
 * 排除默认内存用户自动配置：认证全部走 JWT 过滤器，避免启动日志打印随机密码。
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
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

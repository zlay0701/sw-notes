package com.zlay.sw.notes.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 孤儿附件每日定时清理入口，定时表达式由 CLEANUP_CRON 配置。 */
@Component
public class OrphanCleanupScheduler {

    private final AttachmentService attachmentService;

    /**
     * 构造调度器。
     *
     * @param attachmentService 附件服务
     */
    public OrphanCleanupScheduler(AttachmentService attachmentService) {
        this.attachmentService = attachmentService;
    }

    /** 每天执行一次孤儿扫描，不阻塞业务请求。 */
    @Scheduled(cron = "${sw-notes.cleanup-cron:0 0 3 * * *}")
    public void cleanup() {
        attachmentService.cleanupOrphans();
    }
}

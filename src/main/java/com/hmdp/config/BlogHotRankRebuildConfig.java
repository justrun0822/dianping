package com.hmdp.config;

import com.hmdp.service.BlogHotRankService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BlogHotRankRebuildConfig {

    private final BlogHotRankService blogHotRankService;

    @Scheduled(cron = "0 0/30 * * * ?")
    public void scheduledRebuild() {
        blogHotRankService.rebuildAllRanks();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void rebuildOnStartup() {
        blogHotRankService.rebuildAllRanks();
    }
}

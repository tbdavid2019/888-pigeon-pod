package top.asimov.pigeon.scheduler;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import top.asimov.pigeon.model.entity.SystemConfig;
import top.asimov.pigeon.model.response.YtDlpRuntimeInfoResponse;
import top.asimov.pigeon.service.SystemConfigService;
import top.asimov.pigeon.service.YtDlpRuntimeService;

@Slf4j
@Component
public class YtDlpUpdateScheduler {

  private final SystemConfigService systemConfigService;
  private final YtDlpRuntimeService ytDlpRuntimeService;

  public YtDlpUpdateScheduler(SystemConfigService systemConfigService,
      YtDlpRuntimeService ytDlpRuntimeService) {
    this.systemConfigService = systemConfigService;
    this.ytDlpRuntimeService = ytDlpRuntimeService;
  }

  @Scheduled(initialDelay = 2, fixedRate = 30, timeUnit = TimeUnit.MINUTES)
  public void checkAndAutoUpdate() {
    try {
      SystemConfig config = systemConfigService.getCurrentConfig();
      if (config == null || !Boolean.TRUE.equals(config.getYtDlpAutoUpdateEnabled())) {
        return;
      }

      int intervalHours = config.getYtDlpAutoUpdateIntervalHours() != null
          && config.getYtDlpAutoUpdateIntervalHours() > 0
          ? config.getYtDlpAutoUpdateIntervalHours()
          : 24;
      LocalDateTime lastCheckedAt = config.getYtDlpLastCheckedAt();
      if (lastCheckedAt != null && lastCheckedAt.plusHours(intervalHours).isAfter(LocalDateTime.now())) {
        return;
      }

      String channel = StringUtils.hasText(config.getYtDlpAutoUpdateChannel())
          ? config.getYtDlpAutoUpdateChannel()
          : "stable";
      log.info("[yt-dlp-scheduler] checking for updates: channel={}", channel);
      YtDlpRuntimeInfoResponse info = ytDlpRuntimeService.checkLatestVersion(channel);
      if (Boolean.TRUE.equals(info.getUpdateAvailable()) && !Boolean.TRUE.equals(info.getUpdating())) {
        log.info("[yt-dlp-scheduler] update available ({} -> {}), triggering update",
            info.getVersion(), info.getLatestVersion());
        ytDlpRuntimeService.submitUpdate(channel);
      }
    } catch (Exception e) {
      log.warn("[yt-dlp-scheduler] scheduled check failed: {}", e.getMessage());
    }
  }
}

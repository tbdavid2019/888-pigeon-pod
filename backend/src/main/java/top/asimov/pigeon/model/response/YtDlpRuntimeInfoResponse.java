package top.asimov.pigeon.model.response;

import java.time.LocalDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class YtDlpRuntimeInfoResponse {

  private String managedRoot;
  private Boolean managedReady;
  private String mode;
  private String version;
  private String channel;
  private String activeRuntimeKey;
  private Boolean updating;
  private List<YtDlpRuntimeOptionResponse> availableRuntimes;
  private YtDlpUpdateStatusResponse status;

  private Boolean autoUpdateEnabled;
  private String autoUpdateChannel;
  private Integer autoUpdateIntervalHours;
  private LocalDateTime lastCheckedAt;
  private String latestVersion;
  private Boolean updateAvailable;
}

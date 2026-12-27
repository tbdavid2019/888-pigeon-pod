package top.asimov.pigeon.model.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Builder.Default;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Custom aggregation feed (bundle) combining multiple channels/playlists manually or via rules.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("feed_bundle")
public class FeedBundle {

  public static final int DEFAULT_MAX_EPISODES = 300;
  public static final String MODE_MANUAL = "MANUAL";
  public static final String MODE_AUTO = "AUTO";
  public static final String MODE_HYBRID = "HYBRID";

  @TableId
  private String id;

  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String slug;

  private String title;

  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String description;

  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String language;

  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String customCoverExt;

  @Default
  private String mode = MODE_AUTO;

  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String ruleSources;

  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String ruleFeedTypes;

  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String ruleDownloadTypes;

  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String ruleLanguages;

  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String ruleTitleInclude;

  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String ruleTitleExclude;

  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String ruleTagIds;

  @Default
  private Boolean ruleAutoDownloadOnly = Boolean.FALSE;

  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String includeFeedKeys;

  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String excludeFeedKeys;

  @Default
  private Integer maxEpisodes = DEFAULT_MAX_EPISODES;

  @Default
  private String accessMode = "INHERIT";

  private LocalDateTime createdAt;

  private LocalDateTime updatedAt;

  @TableField(exist = false)
  private transient String customCoverUrl;

  @TableField(exist = false)
  private transient Integer matchedFeedCount;

  @TableField(exist = false)
  private transient List<String> matchedFeedKeys;

  @TableField(exist = false)
  private transient List<String> matchedFeedTitles;
}

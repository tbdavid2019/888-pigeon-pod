package top.asimov.pigeon.model.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Builder.Default;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("feed_tag_mapping")
public class FeedTagMapping {

  @TableId
  private String id;

  private String feedType;

  private String feedId;

  private String tagId;

  @Default
  private String source = "MANUAL";

  private LocalDateTime createdAt;
}

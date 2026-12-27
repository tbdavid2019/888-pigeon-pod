package top.asimov.pigeon.model.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Builder.Default;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Closed-vocabulary tag definition used to categorize feeds consistently.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("feed_tag")
public class FeedTag {

  @TableId
  private String id;

  private String slug;

  private String name;

  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String description;

  @Default
  private String color = "indigo";

  private LocalDateTime createdAt;

  private LocalDateTime updatedAt;
}

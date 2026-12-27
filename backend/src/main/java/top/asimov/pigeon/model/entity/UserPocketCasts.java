package top.asimov.pigeon.model.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("user_pocketcasts")
public class UserPocketCasts {

  @TableId
  private String id;
  private String userId;
  private String email;

  @JsonIgnore
  private String token;

  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}

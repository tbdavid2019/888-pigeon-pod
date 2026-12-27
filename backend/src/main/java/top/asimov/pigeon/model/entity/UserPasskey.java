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
@TableName("user_passkey")
public class UserPasskey {

  @TableId
  private String id;
  private String userId;
  private String credentialId;

  @JsonIgnore
  private String publicKeyCose;

  private String aaguid;
  private Long signCount;
  private String transports;
  private String label;
  private LocalDateTime createdAt;
  private LocalDateTime lastUsedAt;
}

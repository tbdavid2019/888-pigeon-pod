package top.asimov.pigeon.controller;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import top.asimov.pigeon.service.AgentDiscoveryService;

/**
 * Exposes machine-readable SKILL.md and llms.txt discovery documents for AI agents
 * (e.g., Muse, OpenClaw) without leaking any secrets or user credentials.
 */
@RestController
public class AgentDiscoveryController {

  private static final MediaType TEXT_MARKDOWN_UTF8 =
      new MediaType("text", "markdown", StandardCharsets.UTF_8);
  private static final MediaType TEXT_PLAIN_UTF8 =
      new MediaType("text", "plain", StandardCharsets.UTF_8);

  private final AgentDiscoveryService agentDiscoveryService;

  public AgentDiscoveryController(AgentDiscoveryService agentDiscoveryService) {
    this.agentDiscoveryService = agentDiscoveryService;
  }

  @GetMapping(value = {"/skill.md", "/api/skill.md", "/.well-known/skill.md"})
  public ResponseEntity<String> getSkillMarkdown(HttpServletRequest request) {
    return ResponseEntity.ok()
        .contentType(TEXT_MARKDOWN_UTF8)
        .body(agentDiscoveryService.buildSkillMarkdown(request));
  }

  @GetMapping("/llms.txt")
  public ResponseEntity<String> getLlmsTxt(HttpServletRequest request) {
    return ResponseEntity.ok()
        .contentType(TEXT_PLAIN_UTF8)
        .body(agentDiscoveryService.buildLlmsTxt(request));
  }
}

package top.asimov.pigeon.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import top.asimov.pigeon.service.McpService;

/**
 * Streamable HTTP MCP endpoint (/mcp) implementing JSON-RPC 2.0 for Muse, OpenClaw, and other
 * MCP-compatible clients authenticated via PigeonPod API Key.
 */
@SaCheckLogin
@RestController
@RequestMapping("/mcp")
public class McpController {

  private static final String HEADER_MCP_SESSION_ID = "Mcp-Session-Id";

  private final McpService mcpService;

  public McpController(McpService mcpService) {
    this.mcpService = mcpService;
  }

  @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<?> handlePost(
      @RequestBody(required = false) Map<String, Object> body,
      @RequestHeader(value = HEADER_MCP_SESSION_ID, required = false) String sessionId,
      HttpServletRequest request) {
    if (body == null || !(body.get("method") instanceof String method)) {
      return ResponseEntity.badRequest().body(jsonRpcError(null, -32600, "Invalid JSON-RPC request"));
    }

    Object id = body.get("id");
    @SuppressWarnings("unchecked")
    Map<String, Object> params = body.get("params") instanceof Map<?, ?> raw
        ? castStringMap(raw)
        : Map.of();

    // JSON-RPC notifications (method starts with "notifications/" and id is omitted): acknowledge with 202 Accepted
    if (id == null) {
      if (method.startsWith("notifications/")) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).build();
      }
      return ResponseEntity.badRequest()
          .body(jsonRpcError(null, -32600, "Invalid Request: missing id for method " + method));
    }

    String resolvedSessionId = StringUtils.hasText(sessionId)
        ? sessionId.trim()
        : "mcp-" + UUID.randomUUID();

    try {
      Object result = switch (method) {
        case "initialize" -> mcpService.buildInitializeResult(params);
        case "ping" -> Map.of();
        case "tools/list" -> Map.of("tools", mcpService.listTools());
        case "tools/call" -> {
          String toolName = params.get("name") instanceof String s ? s : "";
          @SuppressWarnings("unchecked")
          Map<String, Object> args = params.get("arguments") instanceof Map<?, ?> m
              ? castStringMap(m)
              : Map.of();
          yield mcpService.callTool(toolName, args);
        }
        case "resources/list" -> Map.of("resources", mcpService.listResources(request));
        case "resources/read" -> {
          String uri = params.get("uri") instanceof String s ? s : "";
          yield mcpService.readResource(uri, request);
        }
        case "prompts/list" -> Map.of("prompts", java.util.List.of());
        default -> null;
      };

      if (result == null) {
        return ResponseEntity.ok()
            .header(HEADER_MCP_SESSION_ID, resolvedSessionId)
            .body(jsonRpcError(id, -32601, "Method not found: " + method));
      }

      return ResponseEntity.ok()
          .header(HEADER_MCP_SESSION_ID, resolvedSessionId)
          .body(jsonRpcResult(id, result));
    } catch (Exception e) {
      return ResponseEntity.ok()
          .header(HEADER_MCP_SESSION_ID, resolvedSessionId)
          .body(jsonRpcError(id, -32602, e.getMessage() != null ? e.getMessage() : "Invalid params"));
    }
  }

  @GetMapping
  public ResponseEntity<?> handleGet(
      @RequestHeader(value = HttpHeaders.ACCEPT, required = false) String accept) {
    if (accept != null && accept.contains(MediaType.TEXT_EVENT_STREAM_VALUE)) {
      return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
          .header(HttpHeaders.ALLOW, "POST, DELETE")
          .build();
    }
    return ResponseEntity.ok(Map.of(
        "name", "pigeonpod-mcp",
        "transport", "streamable-http",
        "endpoint", "/mcp",
        "status", "ready"));
  }

  @DeleteMapping
  public ResponseEntity<Void> handleDelete() {
    return ResponseEntity.noContent().build();
  }

  private Map<String, Object> jsonRpcResult(Object id, Object result) {
    Map<String, Object> response = new LinkedHashMap<>();
    response.put("jsonrpc", "2.0");
    response.put("id", id);
    response.put("result", result);
    return response;
  }

  private Map<String, Object> jsonRpcError(Object id, int code, String message) {
    Map<String, Object> response = new LinkedHashMap<>();
    response.put("jsonrpc", "2.0");
    response.put("id", id);
    response.put("error", Map.of("code", code, "message", message));
    return response;
  }

  private Map<String, Object> castStringMap(Map<?, ?> raw) {
    Map<String, Object> res = new LinkedHashMap<>();
    raw.forEach((k, v) -> {
      if (k != null) {
        res.put(String.valueOf(k), v);
      }
    });
    return res;
  }
}

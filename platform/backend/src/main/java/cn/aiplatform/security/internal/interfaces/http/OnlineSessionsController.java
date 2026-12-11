package cn.aiplatform.security.internal.interfaces.http;

import cn.aiplatform.security.contract.SecurityPermissions;
import cn.aiplatform.security.internal.application.SessionManager;
import cn.aiplatform.shared.security.ApiAccess;
import cn.aiplatform.shared.web.PageResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 在线目录与强退接口，ID始终是非凭据管理ID。 */
@RestController
public class OnlineSessionsController {
  /** 目录分页及撤销协调。 */
  private final SessionManager sessions;

  public OnlineSessionsController(SessionManager sessions) {
    this.sessions = sessions;
  }

  /**
   * 分页查看在线会话。
   *
   * @param authAccountId 可空主体
   * @param keyword 账号/姓名
   * @param subjectKind 可空身份域
   * @param loginMethod 可空登录方式
   * @param ip 可空IP
   * @param pageNum 页码
   * @param pageSize 条数
   * @param request 当前会话
   * @return 不含真实ID的目录
   */
  @GetMapping("/api/v1/auth/online-sessions")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = SecurityPermissions.AUTH_SESSION_READ,
      name = "分页查看在线会话。")
  public PageResult<Map<String, Object>> sessions(
      @RequestParam(required = false) String authAccountId,
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) String subjectKind,
      @RequestParam(required = false) String loginMethod,
      @RequestParam(required = false) String ip,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "20") int pageSize,
      HttpServletRequest request) {
    return sessions.page(
        false,
        authAccountId,
        keyword,
        subjectKind,
        loginMethod,
        ip,
        pageNum,
        pageSize,
        request.getSession().getId());
  }

  /**
   * 按认证主体去重的在线用户页。
   *
   * @param keyword 账号/姓名
   * @param subjectKind 身份域
   * @param loginMethod 登录方式
   * @param ip IP
   * @param pageNum 页码
   * @param pageSize 条数
   * @param request 当前会话
   * @return 在线用户页
   */
  @GetMapping("/api/v1/auth/online-users")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = SecurityPermissions.AUTH_SESSION_READ,
      name = "按认证主体去重的在线用户页。")
  public PageResult<Map<String, Object>> users(
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) String subjectKind,
      @RequestParam(required = false) String loginMethod,
      @RequestParam(required = false) String ip,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "20") int pageSize,
      HttpServletRequest request) {
    return sessions.page(
        true,
        null,
        keyword,
        subjectKind,
        loginMethod,
        ip,
        pageNum,
        pageSize,
        request.getSession().getId());
  }

  /**
   * 单会话强退。
   *
   * @param id 管理ID
   * @param input 原因/版本/自身确认
   * @param request 最近重新认证上下文
   * @return 处理结果
   */
  @PostMapping("/api/v1/auth/online-sessions/{id}/force-logout")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = SecurityPermissions.AUTH_SESSION_FORCE,
      name = "单会话强退。")
  public Map<String, String> force(
      @PathVariable String id,
      @Valid @RequestBody SessionRequests.Force input,
      HttpServletRequest request) {
    RecentAuthentication.require(request);
    sessions.forceOne(
        id, input.version(), input.reason(), request.getSession().getId(), input.confirmSelf());
    return Map.of("result", "REVOKED");
  }

  /**
   * 用户当前所有会话强退。
   *
   * @param id 认证主体ID
   * @param input 版本/原因/自身确认
   * @param request 最近重新认证上下文
   * @return 撤销数
   */
  @PostMapping("/api/v1/auth/online-users/{id}/force-logout-all")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = SecurityPermissions.AUTH_SESSION_FORCE,
      name = "用户当前所有会话强退。")
  public Map<String, Integer> forceAll(
      @PathVariable String id,
      @Valid @RequestBody SessionRequests.Force input,
      HttpServletRequest request) {
    RecentAuthentication.require(request);
    return Map.of(
        "revokedCount",
        sessions.forceAll(id, input.version(), input.reason(), input.confirmSelf()));
  }
}

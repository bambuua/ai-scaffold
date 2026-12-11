package cn.aiplatform.authorization.internal.catalog.infrastructure;

import cn.aiplatform.authorization.contract.PermissionCatalog;
import cn.aiplatform.authorization.contract.PermissionContributor;
import cn.aiplatform.authorization.contract.PermissionDefinition;
import cn.aiplatform.shared.security.ApiAccess;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** 模块权限定义与实际MVC声明组成唯一目录，不读取人工维护的接口URL副本。 */
@Component
public class PublishedPermissionCatalog implements PermissionCatalog {
  /** 各模块公开的定义，重复代码拒绝启动。 */
  private final Map<String, PermissionDefinition> permissions;

  /** 延迟至上下文就绪读取MVC，避免安全链初始化循环。 */
  private final ApplicationContext context;

  /** 当前制品不可变接口快照，不按请求扫描。 */
  private volatile List<Binding> bindings;

  public PublishedPermissionCatalog(
      List<PermissionContributor> modules, ApplicationContext context) {
    this.context = context;
    permissions =
        modules.stream()
            .flatMap(m -> m.definitions().stream())
            .collect(Collectors.toUnmodifiableMap(PermissionDefinition::code, Function.identity()));
    for (var p : permissions.values())
      if (!permissions.keySet().containsAll(p.requires()))
        throw new IllegalStateException("权限依赖未定义：" + p.code());
    var complete = new java.util.HashSet<String>();
    for (var code : permissions.keySet())
      validateDependencies(code, new java.util.HashSet<>(), complete);
  }

  @Override
  public int version() {
    return 2;
  }

  @Override
  public Map<String, PermissionDefinition> permissions() {
    return permissions;
  }

  @Override
  public synchronized List<Binding> bindings() {
    if (bindings == null) {
      var mapping =
          context.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class);
      bindings = scan(mapping, permissions);
    }
    return bindings;
  }

  private void validateDependencies(
      String code, java.util.Set<String> visiting, java.util.Set<String> complete) {
    if (complete.contains(code)) return;
    if (!visiting.add(code)) throw new IllegalStateException("权限依赖存在环：" + code);
    for (var dependency : permissions.get(code).requires())
      validateDependencies(dependency, visiting, complete);
    visiting.remove(code);
    complete.add(code);
  }

  /**
   * 根据真实映射和显式声明登记，缺失或歧义失败关闭。
   *
   * @param mapping 框架实际映射
   * @param definitions 模块权限定义
   * @return 当前制品接口快照
   */
  public static List<Binding> scan(
      RequestMappingHandlerMapping mapping, Map<String, PermissionDefinition> definitions) {
    var result = new java.util.ArrayList<Binding>();
    mapping
        .getHandlerMethods()
        .forEach(
            (info, handler) -> {
              var paths =
                  info.getPatternValues().stream().filter(p -> p.startsWith("/api/")).toList();
              if (paths.isEmpty()) return;
              var declaration =
                  AnnotatedElementUtils.findMergedAnnotation(handler.getMethod(), ApiAccess.class);
              if (declaration == null
                  || declaration.name().isBlank()
                  || declaration.name().length() > 128
                  || info.getMethodsCondition().isEmpty()
                  || !info.getParamsCondition().isEmpty()
                  || !info.getHeadersCondition().isEmpty()
                  || !info.getConsumesCondition().isEmpty()
                  || !info.getProducesCondition().isEmpty()
                  || info.getCustomCondition() != null)
                throw new IllegalStateException("接口缺少明确声明或包含不支持的安全映射条件：" + handler);
              var kind = AccessKind.valueOf(declaration.kind().name());
              String permission = declaration.permission();
              if (kind == AccessKind.PROTECTED
                  ? !definitions.containsKey(permission)
                  : !permission.isBlank()) throw new IllegalStateException("接口权限声明无效：" + handler);
              for (var path : paths)
                for (var method : info.getMethodsCondition().getMethods())
                  result.add(
                      new Binding(
                          method.name(),
                          path,
                          permission.isBlank() ? null : permission,
                          kind,
                          handler.getBeanType().getName() + "." + handler.getMethod().getName(),
                          declaration.name()));
            });
    if (result.stream().map(b -> b.method() + " " + b.path()).distinct().count() != result.size())
      throw new IllegalStateException("同方法/路径存在多个安全映射，必须消除歧义");
    return result.stream()
        .sorted(java.util.Comparator.comparing(Binding::path).thenComparing(Binding::method))
        .toList();
  }
}

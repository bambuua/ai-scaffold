package cn.aiplatform.shared.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 业务接口显式访问声明；框架扫描实际映射，不能按方法名猜测公开级别。 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ApiAccess {
  /** 明确访问类别，无默认公开。 @return 访问类别 */
  Kind kind();

  /** 受保护接口引用的稳定业务权限。 @return 权限代码，其他类别为空 */
  String permission() default "";

  /** 接口中文用途，不影响权限判定。 @return 维护者可读的接口名称 */
  String name() default "";

  /** 接口访问类别，和安全执行层对应。 */
  enum Kind {
    PUBLIC,
    SELF,
    PROTECTED
  }
}

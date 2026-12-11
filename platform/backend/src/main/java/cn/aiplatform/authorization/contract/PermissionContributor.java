package cn.aiplatform.authorization.contract;

import java.util.List;

/** 模块公开的权限声明，元信息汇集不读取其他模块内部实现。 */
public interface PermissionContributor {
  /**
   * 返回本模块完整定义，不包含HTTP路径。
   *
   * @return 不可变权限定义
   */
  List<PermissionDefinition> definitions();
}

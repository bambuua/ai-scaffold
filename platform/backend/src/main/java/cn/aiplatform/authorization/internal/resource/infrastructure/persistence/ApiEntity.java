package cn.aiplatform.authorization.internal.resource.infrastructure.persistence;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/** 实际接口目录持久化；不接收任意前端URL作为可调用接口。 */
@Data
@TableName("sys_api_resource")
public class ApiEntity {
  /** 接口稳定ID。 */
  private String id;

  /** HTTP方法。 */
  private String method;

  /** MVC路径模板。 */
  private String path;

  /** 接口中文用途。 */
  private String name;

  /** 代码声明的业务边界。 */
  private String permissionCode;

  /** 启用状态。 */
  private Boolean enabled;
}

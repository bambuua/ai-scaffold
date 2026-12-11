package cn.aiplatform.organization.internal.application.model;

/** 预检错误不包含文件原文或数据库异常，只报告必要定位信息。 */
public record ImportError(
    /** 对应工作表的组织类型标识。 */
    String kind,
    /** Excel显示行号，从1开始，包含表头偏移。 */
    int row,
    /** 稳定校验错误码，不包含数据库细节。 */
    String code,
    /** 可安全展示的原因，不含整行敏感原文。 */
    String message) {}

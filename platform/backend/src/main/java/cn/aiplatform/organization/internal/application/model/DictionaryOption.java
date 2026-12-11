package cn.aiplatform.organization.internal.application.model;

/** 组织字典选项，包括历史停用项。 */
public record DictionaryOption(
    /** 字典所属组织类型，机构和部门独立。 */
    String kind,
    /** 写入使用的稳定字典编码。 */
    String code,
    /** 界面显示文案，不作为业务判断依据。 */
    String label,
    /** 是否可用于新建或换绑。 */
    boolean enabled) {}

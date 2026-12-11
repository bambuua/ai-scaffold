package cn.aiplatform.systemmanagement.internal.dictionary.application;

import static cn.aiplatform.systemmanagement.contract.SystemManagementPermissions.DICTIONARY_READ;
import static cn.aiplatform.systemmanagement.contract.SystemManagementPermissions.DICTIONARY_WRITE;

import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.security.ActionGuard;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 维护字典类型目录及条目。 */
@Service
public class Dictionaries {
  /** 字典数据及版本。 */
  private final DictionaryStore store;

  /** 公共动作权限。 */
  private final ActionGuard actions;

  /** 公共操作审计。 */
  private final AuditTrail audit;

  /**
   * @param store 字典存储
   * @param actions 动作授权入口
   * @param audit 公共审计
   */
  public Dictionaries(DictionaryStore store, ActionGuard actions, AuditTrail audit) {
    this.store = store;
    this.actions = actions;
    this.audit = audit;
  }

  /**
   * @return 已接入业务的字典分类
   */
  public List<String> types() {
    return catalog().stream().map(DictionaryStore.Type::code).toList();
  }

  /**
   * @return 字典类型目录
   */
  public List<DictionaryStore.Type> catalog() {
    actions.requireCurrent(DICTIONARY_READ);
    return store.types();
  }

  /**
   * @param type 类型资料，新增时版本为零
   * @return 保存后的类型
   */
  @Transactional(rollbackFor = Exception.class)
  public DictionaryStore.Type saveType(DictionaryStore.Type type) {
    actions.requireCurrent(DICTIONARY_WRITE);
    String description = type.description() == null ? "" : type.description().strip();
    if (type.code() == null
        || !type.code().matches("[A-Z][A-Z0-9_]{0,31}")
        || type.name() == null
        || type.name().isBlank()
        || type.name().strip().length() > 64
        || description.length() > 200
        || type.sortOrder() < 0)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "请检查类型编码、名称、排序和说明");
    var clean =
        new DictionaryStore.Type(
            type.code(), type.name().strip(), description, type.sortOrder(), type.version());
    if (clean.version() == 0) {
      try {
        store.insertType(clean);
      } catch (DuplicateKeyException duplicate) {
        throw new BusinessException(CommonCode.DATA_CONFLICT, "字典类型编码已存在");
      }
    } else {
      requireType(clean.code());
      if (!store.updateType(clean))
        throw new BusinessException(CommonCode.ETAG_MISMATCH, "字典类型已更新，请重新读取");
    }
    audit.record(
        AuditEvent.success(
            "systemmanagement",
            "DICTIONARY_TYPE_CHANGE",
            "DICTIONARY_TYPE",
            clean.code(),
            Map.of("name", clean.name(), "sortOrder", clean.sortOrder())));
    return store.type(clean.code());
  }

  /**
   * @param kind 分类
   * @param number 页码，从一开始
   * @param size 每页行数
   * @return 含已停用条目的分页
   */
  public DictionaryStore.Items list(String kind, int number, int size) {
    actions.requireCurrent(DICTIONARY_READ);
    if (number < 1 || size < 1 || size > 100)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "筛选或分页参数不符合要求");
    requireType(kind);
    return store.page(kind, number, size);
  }

  /**
   * @param item 更新后的字典属性和原版本，新增时版本为零
   * @param reason 业务变更原因
   * @return 保存后的条目
   */
  @Transactional(rollbackFor = Exception.class)
  public DictionaryStore.Item save(DictionaryStore.Item item, String reason) {
    actions.requireCurrent(DICTIONARY_WRITE);
    requireType(item.kind());
    if (item.code() == null
        || !item.code().matches("[A-Z][A-Z0-9_]{0,63}")
        || item.label() == null
        || item.label().isBlank()
        || item.label().strip().length() > 80
        || item.sortOrder() < 0
        || reason == null
        || reason.isBlank()
        || reason.strip().length() > 200)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "请检查编码、标签、排序及变更原因");
    var normalized =
        new DictionaryStore.Item(
            item.kind(),
            item.code(),
            item.label().strip(),
            item.enabled(),
            item.sortOrder(),
            item.version());
    var saved =
        new DictionaryStore.Item(
            normalized.kind(),
            normalized.code(),
            normalized.label(),
            normalized.enabled(),
            normalized.sortOrder(),
            normalized.version() + 1);
    if (item.version() == 0) {
      try {
        store.insert(saved);
      } catch (DuplicateKeyException duplicate) {
        throw new BusinessException(CommonCode.DATA_CONFLICT, "该字典编码已存在");
      }
    } else if (!store.update(normalized)) {
      throw new BusinessException(CommonCode.ETAG_MISMATCH, "字典条目已更新，请重新读取");
    }
    audit.record(
        AuditEvent.success(
            "systemmanagement",
            "DICTIONARY_CHANGE",
            "DICTIONARY",
            item.kind() + ":" + item.code(),
            Map.of("reason", reason.strip(), "enabled", item.enabled())));
    return saved;
  }

  private void requireType(String code) {
    if (code == null || !code.matches("[A-Z][A-Z0-9_]{0,31}") || store.type(code) == null)
      throw new BusinessException(CommonCode.RESOURCE_NOT_FOUND, "字典类型不存在");
  }
}

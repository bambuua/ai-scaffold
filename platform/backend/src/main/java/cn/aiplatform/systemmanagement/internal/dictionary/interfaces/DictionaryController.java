package cn.aiplatform.systemmanagement.internal.dictionary.interfaces;

import static cn.aiplatform.systemmanagement.contract.SystemManagementPermissions.DICTIONARY_READ;
import static cn.aiplatform.systemmanagement.contract.SystemManagementPermissions.DICTIONARY_WRITE;

import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.security.ApiAccess;
import cn.aiplatform.systemmanagement.internal.dictionary.application.Dictionaries;
import cn.aiplatform.systemmanagement.internal.dictionary.application.DictionaryStore;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 系统管理中的组织类型字典接口。 */
@RestController
public class DictionaryController {
  /** 字典维护用例。 */
  private final Dictionaries dictionaries;

  /**
   * @param dictionaries 字典维护用例
   */
  public DictionaryController(Dictionaries dictionaries) {
    this.dictionaries = dictionaries;
  }

  /**
   * @return 可维护的字典分类
   */
  @GetMapping("/api/v1/dictionary-types")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = DICTIONARY_READ, name = "查看字典分类")
  public List<String> types() {
    return dictionaries.types();
  }

  /**
   * @return 可维护的字典类型资料
   */
  @GetMapping("/api/v1/dictionary-types/catalog")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = DICTIONARY_READ, name = "查看字典类型资料")
  public List<DictionaryStore.Type> catalog() {
    return dictionaries.catalog();
  }

  /**
   * @param input 新类型资料
   * @return 保存的类型
   */
  @PostMapping("/api/v1/dictionary-types")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = DICTIONARY_WRITE, name = "新增字典类型")
  public DictionaryStore.Type createType(@RequestBody TypeChange input) {
    return saveType(input.code(), 0, input);
  }

  /**
   * @param code 类型稳定编码
   * @param tag 客户端所见版本
   * @param input 更新的类型资料
   * @return 更新后的类型
   */
  @PatchMapping("/api/v1/dictionary-types/{code}")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = DICTIONARY_WRITE, name = "编辑字典类型")
  public DictionaryStore.Type editType(
      @PathVariable String code,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @RequestBody TypeChange input) {
    return saveType(code, version(tag), input);
  }

  private DictionaryStore.Type saveType(String code, long version, TypeChange input) {
    if (input.sortOrder() == null)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "排序为必填项");
    return dictionaries.saveType(
        new DictionaryStore.Type(
            code, input.name(), input.description(), input.sortOrder(), version));
  }

  /** 新增与编辑类型的输入，编码只用于新增。 */
  public record TypeChange(String code, String name, String description, Integer sortOrder) {}

  /**
   * @param type 字典分类
   * @param pageNum 页码
   * @param pageSize 每页行数
   * @return 条目分页
   */
  @GetMapping("/api/v1/dictionaries/{type}/items")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = DICTIONARY_READ, name = "查看字典条目")
  public DictionaryStore.Items list(
      @PathVariable String type,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "20") int pageSize) {
    return dictionaries.list(type, pageNum, pageSize);
  }

  /**
   * @param type 字典分类
   * @param input 新条目
   * @return 保存后的条目
   */
  @PostMapping("/api/v1/dictionaries/{type}/items")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = DICTIONARY_WRITE, name = "新增字典条目")
  public DictionaryStore.Item add(@PathVariable String type, @RequestBody Change input) {
    return save(type, input.code(), 0, input);
  }

  /**
   * @param type 字典分类
   * @param code 固定编码
   * @param tag 客户端读取的版本
   * @param input 更新后的条目属性
   * @return 保存后的条目
   */
  @PatchMapping("/api/v1/dictionaries/{type}/items/{code}")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = DICTIONARY_WRITE, name = "更新字典条目")
  public DictionaryStore.Item update(
      @PathVariable String type,
      @PathVariable String code,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @RequestBody Change input) {
    return save(type, code, version(tag), input);
  }

  /** 删除原因随变更写入公共审计。 */
  public record Deletion(String reason) {}

  /**
   * @param code 类型编码
   * @param tag 原版本
   * @param input 删除原因
   */
  @DeleteMapping("/api/v1/dictionary-types/{code}")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = DICTIONARY_WRITE, name = "删除字典类型")
  public void deleteType(
      @PathVariable String code,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @RequestBody Deletion input) {
    dictionaries.deleteType(code, version(tag), input.reason());
  }

  /**
   * @param type 所属类型
   * @param code 条目编码
   * @param tag 原版本
   * @param input 删除原因
   */
  @DeleteMapping("/api/v1/dictionaries/{type}/items/{code}")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = DICTIONARY_WRITE, name = "删除字典条目")
  public void deleteItem(
      @PathVariable String type,
      @PathVariable String code,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @RequestBody Deletion input) {
    dictionaries.deleteItem(type, code, version(tag), input.reason());
  }

  private static long version(String tag) {
    if (tag == null) throw new BusinessException(CommonCode.ETAG_REQUIRED, "请刷新详情后再提交");
    if (!tag.matches("\"[1-9][0-9]{0,17}\""))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "If-Match版本格式无效");
    return Long.parseLong(tag.substring(1, tag.length() - 1));
  }

  private DictionaryStore.Item save(String type, String code, long version, Change input) {
    if (input.enabled() == null || input.sortOrder() == null)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "启用状态和排序为必填项");
    return dictionaries.save(
        new DictionaryStore.Item(
            type, code, input.label(), input.enabled(), input.sortOrder(), version),
        input.reason());
  }

  /** 字典条目写入内容，编码仅在新增时使用。 */
  public record Change(
      String code, String label, Boolean enabled, Integer sortOrder, String reason) {}
}

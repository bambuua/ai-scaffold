package cn.aiplatform.systemmanagement.internal.dictionary.infrastructure;

import cn.aiplatform.systemmanagement.internal.dictionary.application.DictionaryStore;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.util.List;
import org.springframework.stereotype.Repository;

/** MyBatis-Plus 字典存储适配。 */
@Repository
public class MybatisDictionaryStore implements DictionaryStore {
  /** 数据库字典映射。 */
  private final DictionaryMapper mapper;

  /**
   * @param mapper 字典映射
   */
  public MybatisDictionaryStore(DictionaryMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public List<Type> types() {
    return mapper.types();
  }

  @Override
  public Type type(String code) {
    return mapper.type(code);
  }

  @Override
  public void insertType(Type type) {
    mapper.insertType(type);
  }

  @Override
  public boolean updateType(Type type) {
    return mapper.updateType(type) == 1;
  }

  @Override
  public Items page(String kind, int number, int size) {
    var result = mapper.page(new Page<>(number, size), kind);
    return new Items(result.getRecords(), result.getTotal(), number, size);
  }

  @Override
  public void insert(Item item) {
    mapper.insert(item);
  }

  @Override
  public boolean update(Item item) {
    return mapper.update(item) == 1;
  }

  @Override
  public Type lockType(String kind) {
    return mapper.lockType(kind);
  }

  @Override
  public boolean deleteEmptyType(String kind, long version) {
    return mapper.deleteEmptyType(kind, version);
  }

  @Override
  public boolean deleteUnusedItem(String kind, String code, long version) {
    if ("INSTITUTION".equals(kind) || "DEPARTMENT".equals(kind)) mapper.lockStructure();
    return mapper.deleteUnusedItem(kind, code, version);
  }
}

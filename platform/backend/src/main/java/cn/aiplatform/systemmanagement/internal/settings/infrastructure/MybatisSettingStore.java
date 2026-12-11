package cn.aiplatform.systemmanagement.internal.settings.infrastructure;

import cn.aiplatform.systemmanagement.internal.settings.application.SettingStore;
import java.util.List;
import org.springframework.stereotype.Repository;

/** MyBatis 配置存储适配。 */
@Repository
public class MybatisSettingStore implements SettingStore {
  /** 配置行读写。 */
  private final SettingMapper mapper;

  public MybatisSettingStore(SettingMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public List<Value> all() {
    return mapper.all();
  }

  @Override
  public boolean save(String key, String value, long version, String actor) {
    try {
      return (version == 0
              ? mapper.insert(key, value, actor)
              : mapper.update(key, value, version, actor))
          == 1;
    } catch (org.springframework.dao.DuplicateKeyException raced) {
      return false;
    }
  }
}

package cn.aiplatform.systemmanagement.internal.branding.infrastructure;

import cn.aiplatform.systemmanagement.internal.branding.application.BrandStore;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

/** 乐观更新当前品牌图片；并发首次配置使用数据库唯一键仲裁。 */
@Repository
public class MybatisBrandStore implements BrandStore {
  /** 轻量状态和完整对象查询。 */
  private final BrandImageMapper mapper;

  /**
   * @param mapper 图片数据映射
   */
  public MybatisBrandStore(BrandImageMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public List<State> states() {
    return mapper.states();
  }

  @Override
  public Image image(String slot, long version) {
    return mapper.image(slot, version);
  }

  @Override
  public boolean save(String slot, long version, Image image) {
    String media = image == null ? null : image.mediaType();
    byte[] bytes = image == null ? null : image.bytes();
    try {
      return (version == 0
              ? mapper.insert(slot, media, bytes)
              : mapper.update(slot, version, media, bytes))
          == 1;
    } catch (DuplicateKeyException duplicate) {
      return false;
    }
  }
}

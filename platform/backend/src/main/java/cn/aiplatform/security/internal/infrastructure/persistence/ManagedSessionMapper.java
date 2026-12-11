package cn.aiplatform.security.internal.infrastructure.persistence;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/** ManagedSession基础存储映射。 */
@Mapper
public interface ManagedSessionMapper extends BaseMapper<ManagedSessionEntity> {}

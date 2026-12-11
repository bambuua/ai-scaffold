package cn.aiplatform.organization.internal.infrastructure.persistence.mapper;

import cn.aiplatform.organization.internal.infrastructure.persistence.entity.InstitutionEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/** 使用 MyBatis-Plus 提供参数化的基础增删改查。 */
@Mapper
public interface InstitutionMapper extends BaseMapper<InstitutionEntity> {}

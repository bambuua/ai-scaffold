package cn.aiplatform.user.internal.infrastructure;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/** 用户表MyBatis-Plus映射。 */
@Mapper
public interface UserMapper extends BaseMapper<UserEntity> {}

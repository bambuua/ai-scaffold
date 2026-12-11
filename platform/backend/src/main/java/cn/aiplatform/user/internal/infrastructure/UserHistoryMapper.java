package cn.aiplatform.user.internal.infrastructure;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/** 归属历史表基础映射。 */
@Mapper
public interface UserHistoryMapper extends BaseMapper<UserHistoryEntity> {}

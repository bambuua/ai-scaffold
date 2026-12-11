package cn.aiplatform.security.internal.infrastructure.persistence;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/** PasswordTicket基础存储映射。 */
@Mapper
public interface PasswordTicketMapper extends BaseMapper<PasswordTicketEntity> {}

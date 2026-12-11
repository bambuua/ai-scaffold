package cn.aiplatform.security.internal.infrastructure.persistence;

import cn.aiplatform.security.internal.application.port.TicketStore;
import cn.aiplatform.security.internal.domain.AuthError;
import cn.aiplatform.security.internal.domain.PasswordTicket;
import cn.aiplatform.security.internal.domain.TicketState;
import cn.aiplatform.shared.error.BusinessException;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.stereotype.Repository;

/** Ticket存储适配，只在基础设施使用Mapper/SQL。 */
@Repository
public class MybatisTicketStore implements TicketStore {
  /** 当前聚合Mapper。 */
  private final PasswordTicketMapper mapper;

  public MybatisTicketStore(PasswordTicketMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public PasswordTicket byHash(byte[] hash) {
    return domain(
        mapper.selectOne(new QueryWrapper<PasswordTicketEntity>().eq("token_hash", hash)));
  }

  @Override
  public PasswordTicket lock(String id) {
    return domain(
        mapper.selectOne(new QueryWrapper<PasswordTicketEntity>().eq("id", id).last("FOR UPDATE")));
  }

  @Override
  public void insert(PasswordTicket value) {
    mapper.insert(entity(value));
  }

  @Override
  public void save(PasswordTicket value, long expected) {
    if (mapper.update(
            entity(value),
            new QueryWrapper<PasswordTicketEntity>().eq("id", value.id()).eq("version", expected))
        != 1) throw new BusinessException(AuthError.AUTH_TICKET_INVALID, "设置链接已失效");
  }

  @Override
  public void revokeUnused(String id) {
    mapper.update(
        new UpdateWrapper<PasswordTicketEntity>()
            .eq("auth_account_id", id)
            .eq("state", TicketState.UNUSED)
            .set("state", TicketState.REVOKED)
            .setSql("version=version+1"));
  }

  private PasswordTicket domain(PasswordTicketEntity e) {
    if (e == null) return null;
    return new PasswordTicket(
        e.getId(),
        e.getAuthAccountId(),
        e.getPurpose(),
        e.getTokenHash(),
        e.getState(),
        e.getAuthEpoch(),
        e.getExpiresAt(),
        e.getConsumedAt(),
        e.getIssuedBy(),
        e.getReason(),
        e.getVersion());
  }

  private PasswordTicketEntity entity(PasswordTicket value) {
    var e = new PasswordTicketEntity();
    e.setId(value.id());
    e.setAuthAccountId(value.authAccountId());
    e.setPurpose(value.purpose());
    e.setTokenHash(value.tokenHash());
    e.setState(value.state());
    e.setAuthEpoch(value.authEpoch());
    e.setExpiresAt(value.expiresAt());
    e.setConsumedAt(value.consumedAt());
    e.setIssuedBy(value.issuedBy());
    e.setReason(value.reason());
    e.setVersion(value.version());
    return e;
  }
}

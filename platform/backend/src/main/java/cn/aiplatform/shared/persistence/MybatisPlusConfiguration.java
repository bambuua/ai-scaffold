package cn.aiplatform.shared.persistence;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 统一数据库分页配置：MySQL物理分页，禁止越界页自动回到首页。 */
@Configuration
public class MybatisPlusConfiguration {
  /**
   * 装配分页拦截器，由框架生成COUNT及LIMIT/OFFSET，不在业务层拼分页SQL。
   *
   * @return 单页最多100条的数据库分页拦截器
   */
  @Bean
  public MybatisPlusInterceptor mybatisPlusInterceptor() {
    var interceptor = new MybatisPlusInterceptor();
    var pagination = new PaginationInnerInterceptor(DbType.MYSQL);
    pagination.setMaxLimit(100L);
    pagination.setOverflow(false);
    interceptor.addInnerInterceptor(pagination);
    return interceptor;
  }
}

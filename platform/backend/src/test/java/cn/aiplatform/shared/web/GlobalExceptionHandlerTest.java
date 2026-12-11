package cn.aiplatform.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;

/** 验证异常诊断具备定位信息，同时不泄露异常消息中的敏感原文。 */
class GlobalExceptionHandlerTest {
  @Test
  void unexpectedFailureLogsCallSiteWithoutSensitiveMessage() {
    var logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
    var appender = new ListAppender<ILoggingEvent>();
    appender.start();
    logger.addAppender(appender);
    try {
      var handler = new GlobalExceptionHandler((action, code) -> {});
      var request = new MockHttpServletRequest("GET", "/api/v1/institutions");
      var response = handler.internal(new IllegalStateException("SENSITIVE_TEST_SECRET"), request);
      assertThat(response.getStatusCode().value()).isEqualTo(500);
      var diagnostic =
          appender.list.stream()
              .map(ILoggingEvent::getFormattedMessage)
              .filter(message -> message.contains("请求内部失败"))
              .findFirst()
              .orElseThrow();
      assertThat(diagnostic)
          .contains("INTERNAL_ERROR", "IllegalStateException", "GlobalExceptionHandlerTest.java")
          .doesNotContain("SENSITIVE_TEST_SECRET");
    } finally {
      logger.detachAppender(appender);
      appender.stop();
    }
  }
}

package cn.aiplatform.authorization;

import static org.assertj.core.api.Assertions.assertThat;

import cn.aiplatform.shared.web.BoundedJsonBodyFilter;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

/** JSON字节边界直接验证流行为，不以声明Content-Length作为唯一保护。 */
class BoundedJsonBodyFilterTest {
  @Test
  void acceptedBodyIsReplayedExactlyOnceWithoutChangingBytes() throws Exception {
    var filter = new BoundedJsonBodyFilter(new ObjectMapper(), r -> true, 128);
    byte[] input = "{\"名称\":\"中文\"}".getBytes(StandardCharsets.UTF_8);
    var request = new MockHttpServletRequest("POST", "/fixture");
    request.setContentType("application/json");
    request.setContent(input);
    var response = new MockHttpServletResponse();
    filter.doFilter(
        request,
        response,
        (req, res) -> assertThat(req.getInputStream().readAllBytes()).isEqualTo(input));
    assertThat(response.getStatus()).isEqualTo(200);
  }

  @Test
  void missingLengthCannotBypassBoundedReading() throws Exception {
    var filter = new BoundedJsonBodyFilter(new ObjectMapper(), r -> true, 128);
    var request =
        new MockHttpServletRequest("POST", "/fixture") {
          @Override
          public long getContentLengthLong() {
            return -1;
          }

          @Override
          public int getContentLength() {
            return -1;
          }
        };
    request.setContentType("application/json");
    request.setContent(new byte[129]);
    var response = new MockHttpServletResponse();
    filter.doFilter(
        request,
        response,
        (req, res) -> {
          throw new AssertionError("超限请求不得到达控制器");
        });
    assertThat(response.getStatus()).isEqualTo(413);
    assertThat(response.getContentAsString()).contains("FILE_TOO_LARGE");
  }

  @Test
  void vendorJsonSubtypeIsLimitedAndUnrelatedPathsRemainUntouched() throws Exception {
    var filter =
        new BoundedJsonBodyFilter(
            new ObjectMapper(), r -> r.getRequestURI().equals("/bounded"), 128);
    var request = new MockHttpServletRequest("POST", "/bounded");
    request.setContentType("application/vnd.platform+json");
    request.setContent(new byte[129]);
    var response = new MockHttpServletResponse();
    filter.doFilter(
        request,
        response,
        (req, res) -> {
          throw new AssertionError("JSON子类型同样必须受限");
        });
    assertThat(response.getStatus()).isEqualTo(413);
    var ordinary = new MockHttpServletRequest("POST", "/unrelated");
    ordinary.setContentType("application/json");
    ordinary.setContent(new byte[129]);
    var untouched = new MockHttpServletResponse();
    filter.doFilter(
        ordinary,
        untouched,
        (req, res) -> assertThat(req.getInputStream().readAllBytes()).hasSize(129));
    assertThat(untouched.getStatus()).isEqualTo(200);
  }
}

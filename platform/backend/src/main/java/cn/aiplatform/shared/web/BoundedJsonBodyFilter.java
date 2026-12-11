package cn.aiplatform.shared.web;

import cn.aiplatform.shared.error.CommonCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

/** JSON请求在反序列化前限长；JDK有界读取同样限制无Content-Length的传输。 */
public class BoundedJsonBodyFilter extends OncePerRequestFilter {
  /** 最大JSON字节数；在反序列化分配集合前执行，单位字节。 */
  private final int maxBodyBytes;

  /** 仅作用于调用方明确指定的路由，不在公共设施维护业务白名单。 */
  private final java.util.function.Predicate<HttpServletRequest> paths;

  /** 全局响应编码器。 */
  private final ObjectMapper json;

  public BoundedJsonBodyFilter(
      ObjectMapper json, java.util.function.Predicate<HttpServletRequest> paths, int maxBodyBytes) {
    if (maxBodyBytes < 1) throw new IllegalArgumentException("JSON体积上限必须为正数");
    this.json = json;
    this.paths = paths;
    this.maxBodyBytes = maxBodyBytes;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    var type = request.getContentType();
    if (!paths.test(request) || type == null) return true;
    try {
      var media = org.springframework.http.MediaType.parseMediaType(type);
      return !org.springframework.http.MediaType.APPLICATION_JSON.isCompatibleWith(media)
          && !media.getSubtype().endsWith("+json");
    } catch (org.springframework.http.InvalidMediaTypeException invalid) {
      return false;
    }
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws IOException, ServletException {
    if (request.getContentLengthLong() > maxBodyBytes) {
      oversized(request, response);
      return;
    }
    byte[] bytes = request.getInputStream().readNBytes(maxBodyBytes + 1);
    if (bytes.length > maxBodyBytes) {
      oversized(request, response);
      return;
    }
    chain.doFilter(new JsonRequest(request, bytes), response);
  }

  private void oversized(HttpServletRequest request, HttpServletResponse response)
      throws IOException {
    response.setStatus(413);
    response.setContentType("application/json;charset=UTF-8");
    json.writeValue(
        response.getOutputStream(),
        ApiResponse.failure(
            CommonCode.FILE_TOO_LARGE,
            "JSON请求不能超过" + (maxBodyBytes / 1024) + "KB",
            (String) request.getAttribute(RequestTraceFilter.ATTRIBUTE),
            java.util.Map.of()));
  }

  /** 仅为同步JSON入口恢复已限长的请求流，不参与业务解析。 */
  private static final class JsonRequest extends HttpServletRequestWrapper {
    /** 已通过体积限制的JSON字节。 */
    private final byte[] bytes;

    /** 供框架消息转换器消费的同步流。 */
    private final ServletInputStream input;

    private JsonRequest(HttpServletRequest request, byte[] bytes) {
      super(request);
      this.bytes = bytes;
      var stream = new ByteArrayInputStream(bytes);
      input =
          new ServletInputStream() {
            @Override
            public int read() {
              return stream.read();
            }

            @Override
            public int read(byte[] target, int offset, int length) {
              return stream.read(target, offset, length);
            }

            @Override
            public boolean isFinished() {
              return stream.available() == 0;
            }

            @Override
            public boolean isReady() {
              return true;
            }

            @Override
            public void setReadListener(ReadListener listener) {
              throw new IllegalStateException("认证JSON端点采用同步读取");
            }
          };
    }

    @Override
    public ServletInputStream getInputStream() {
      return input;
    }

    @Override
    public BufferedReader getReader() {
      return new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
    }

    @Override
    public int getContentLength() {
      return bytes.length;
    }

    @Override
    public long getContentLengthLong() {
      return bytes.length;
    }
  }
}

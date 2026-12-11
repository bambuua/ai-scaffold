package cn.aiplatform.authorization;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import jakarta.servlet.http.Cookie;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

/** F04测试客户端只操作测试类固定的独立库，真实经过会话、CSRF与登录链。 */
final class RbacTestClient {
  private final MockMvc mvc;
  private final ObjectMapper json;
  private Cookie cookie;
  private String csrfHeader;
  private String csrfToken;

  RbacTestClient(MockMvc mvc, ObjectMapper json) {
    this.mvc = mvc;
    this.json = json;
  }

  private void remember(MvcResult result) {
    var next = result.getResponse().getCookie("SESSION");
    if (next != null) cookie = next;
  }

  private void csrf() throws Exception {
    var result = get("/api/v1/session/csrf");
    if (cookie != null) result.cookie(cookie);
    org.springframework.security.test.context.TestSecurityContextHolder.clearContext();
    var response = mvc.perform(result).andReturn();
    remember(response);
    var data = json.readTree(response.getResponse().getContentAsString()).get("data");
    csrfHeader = data.get("headerName").asText();
    csrfToken = data.get("token").asText();
  }

  MvcResult login(String domain, String username, String password) throws Exception {
    csrf();
    var request =
        post("/api/v1/session/login")
            .cookie(cookie)
            .header(csrfHeader, csrfToken)
            .contentType("application/x-www-form-urlencoded")
            .param("realm", domain)
            .param("username", username)
            .param("password", password);
    org.springframework.security.test.context.TestSecurityContextHolder.clearContext();
    var result = mvc.perform(request).andReturn();
    remember(result);
    return result;
  }

  MvcResult getPath(String path) throws Exception {
    var request = get(path);
    if (cookie != null) request.cookie(cookie);
    org.springframework.security.test.context.TestSecurityContextHolder.clearContext();
    var result = mvc.perform(request).andReturn();
    remember(result);
    return result;
  }

  MvcResult write(String method, String path, Object body, String etag) throws Exception {
    csrf();
    var request =
        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request(
                org.springframework.http.HttpMethod.valueOf(method), path)
            .cookie(cookie)
            .header(csrfHeader, csrfToken)
            .contentType("application/json")
            .content(json.writeValueAsString(body));
    if (etag != null) request.header("If-Match", etag);
    org.springframework.security.test.context.TestSecurityContextHolder.clearContext();
    var result = mvc.perform(request).andReturn();
    remember(result);
    return result;
  }

  tools.jackson.databind.JsonNode data(MvcResult result) throws Exception {
    return json.readTree(result.getResponse().getContentAsString()).get("data");
  }
}

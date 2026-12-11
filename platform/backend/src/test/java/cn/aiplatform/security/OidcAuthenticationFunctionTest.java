package cn.aiplatform.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

/** 使用本地真实协议提供方验证框架OIDC链路，不用模拟认证主体代替协议验证。 */
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:mysql://127.0.0.1:43316/f03_oidc_function_test?connectionTimeZone=UTC",
      "platform.security.oidc.enabled=true",
      "platform.security.oidc.client-id=functional-client",
      "platform.security.oidc.client-secret=functional-secret"
    })
class OidcAuthenticationFunctionTest extends AuthenticationFunctionTest {
  static final LocalOidcProvider PROVIDER = new LocalOidcProvider();

  @DynamicPropertySource
  static void issuer(DynamicPropertyRegistry registry) {
    registry.add("platform.security.oidc.issuer", () -> PROVIDER.issuer);
  }

  @AfterAll
  static void closeProvider() {
    PROVIDER.server.stop(0);
  }

  private org.springframework.test.web.servlet.MvcResult oidc(Client client, boolean wrongState)
      throws Exception {
    var start = mvc.perform(get("/oauth2/authorization/enterprise")).andReturn();
    client.remember(start);
    URI authorization = URI.create(start.getResponse().getRedirectedUrl());
    var query = LocalOidcProvider.parameters(authorization.getRawQuery());
    assertThat(query.get("code_challenge_method")).isEqualTo("S256");
    assertThat(query.get("nonce")).isNotBlank();
    var consent =
        HttpClient.newHttpClient()
            .send(
                HttpRequest.newBuilder(authorization).GET().build(),
                HttpResponse.BodyHandlers.discarding());
    URI callback = URI.create(consent.headers().firstValue("Location").orElseThrow());
    var values = LocalOidcProvider.parameters(callback.getRawQuery());
    var result =
        mvc.perform(
                get(callback.getPath())
                    .param("code", values.get("code"))
                    .param("state", wrongState ? "unexpected-state" : values.get("state"))
                    .cookie(client.cookie))
            .andReturn();
    client.remember(result);
    return result;
  }

  @Test
  void boundOidcLoginIsBasicAndInvalidClaimsNeverAuthenticate() throws Exception {
    var user = newUser();
    var admin = admin();
    var summary = data(admin.getPath("/api/v1/users/" + user.id() + "/authentication"));
    assertThat(
            admin
                .write(
                    "POST",
                    "/api/v1/users/" + user.id() + "/oidc-binding",
                    Map.of(
                        "version",
                        summary.get("version").asLong(),
                        "subject",
                        PROVIDER.subject,
                        "reason",
                        "本地OIDC功能绑定"))
                .getResponse()
                .getStatus())
        .isEqualTo(200);
    PROVIDER.variant = "valid";
    var client = new Client();
    assertThat(oidc(client, false).getResponse().getRedirectedUrl()).endsWith("/#account");
    var me = data(client.getPath("/api/v1/me"));
    assertThat(me.get("userId").asText()).isEqualTo(user.id());
    assertThat(me.get("loginMethod").asText()).isEqualTo("OIDC");
    assertThat(client.getPath("/api/v1/users").getResponse().getStatus()).isEqualTo(403);
    for (String variant : java.util.List.of("nonce", "issuer", "audience", "expired")) {
      PROVIDER.variant = variant;
      var invalid = new Client();
      assertThat(oidc(invalid, false).getResponse().getRedirectedUrl())
          .contains("enterprise_login_failed");
      assertThat(data(invalid.getPath("/api/v1/session")).get("authenticated").asBoolean())
          .isFalse();
    }
    PROVIDER.variant = "valid";
    assertThat(oidc(new Client(), true).getResponse().getRedirectedUrl())
        .contains("enterprise_login_failed");
    PROVIDER.subject = "unbound-subject";
    assertThat(oidc(new Client(), false).getResponse().getRedirectedUrl())
        .contains("enterprise_login_failed");
  }
}

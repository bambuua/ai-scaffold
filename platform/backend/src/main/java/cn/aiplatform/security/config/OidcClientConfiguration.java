package cn.aiplatform.security.config;

import cn.aiplatform.security.internal.application.SecuritySettings;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenDecoderFactory;
import org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenValidator;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.ClientRegistrations;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.converter.ClaimTypeConverter;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.security.oauth2.jwt.JwtDecoderFactory;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;

/** 仅enabled时发现可信OIDC元数据，配置关闭不会建立外部依赖。 */
@Configuration
@ConditionalOnProperty(prefix = "platform.security.oidc", name = "enabled", havingValue = "true")
public class OidcClientConfiguration {
  private SimpleClientHttpRequestFactory requests() {
    var factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(Duration.ofSeconds(3));
    factory.setReadTimeout(Duration.ofSeconds(5));
    return factory;
  }

  private void trusted(String value) {
    var uri = java.net.URI.create(value);
    if (!"https".equals(uri.getScheme())
        && !("http".equals(uri.getScheme())
            && Set.of("127.0.0.1", "localhost", "::1", "[::1]").contains(uri.getHost())))
      throw new IllegalStateException("OIDC端点须HTTPS，本地测试回环例外");
  }

  @Bean
  ClientRegistrationRepository oidcClients(SecuritySettings settings) {
    var value = settings.getOidc();
    if (value.getIssuer() == null
        || value.getIssuer().isBlank()
        || value.getClientId() == null
        || value.getClientId().isBlank()
        || value.getClientSecret() == null
        || value.getClientSecret().isBlank())
      throw new IllegalStateException("开启OIDC须提供完整发行者、客户端ID及秘密");
    trusted(value.getIssuer());
    var metadata =
        RestClient.builder()
            .requestFactory(requests())
            .build()
            .get()
            .uri(value.getIssuer().replaceAll("/$", "") + "/.well-known/openid-configuration")
            .retrieve()
            .body(new ParameterizedTypeReference<Map<String, Object>>() {});
    if (metadata == null || !value.getIssuer().equals(metadata.get("issuer")))
      throw new IllegalStateException("OIDC发现发行者与受信配置不一致");
    for (String key : List.of("authorization_endpoint", "token_endpoint", "jwks_uri"))
      trusted(metadata.get(key).toString());
    if (metadata.get("end_session_endpoint") != null)
      trusted(metadata.get("end_session_endpoint").toString());
    var registration =
        ClientRegistrations.fromOidcConfiguration(metadata)
            .registrationId("enterprise")
            .clientId(value.getClientId())
            .clientSecret(value.getClientSecret())
            .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
            .scope("openid", "profile")
            .redirectUri(settings.getPublicBaseUrl() + "/login/oauth2/code/enterprise")
            .clientName(value.getDisplayName())
            .build();
    return new InMemoryClientRegistrationRepository(registration);
  }

  @Bean
  RestClientAuthorizationCodeTokenResponseClient oidcTokenClient() {
    var client = new RestClientAuthorizationCodeTokenResponseClient();
    client.setRestClient(
        RestClient.builder()
            .requestFactory(requests())
            .messageConverters(
                converters -> {
                  converters.clear();
                  converters.add(new FormHttpMessageConverter());
                  converters.add(new OAuth2AccessTokenResponseHttpMessageConverter());
                })
            .defaultStatusHandler(new OAuth2ErrorResponseErrorHandler())
            .build());
    return client;
  }

  @Bean
  JwtDecoderFactory<ClientRegistration> idTokenDecoderFactory() {
    return registration -> {
      var decoder =
          NimbusJwtDecoder.withJwkSetUri(registration.getProviderDetails().getJwkSetUri())
              .restOperations(new RestTemplate(requests()))
              .build();
      decoder.setClaimSetConverter(
          new ClaimTypeConverter(OidcIdTokenDecoderFactory.createDefaultClaimTypeConverters()));
      decoder.setJwtValidator(
          new DelegatingOAuth2TokenValidator<>(
              JwtValidators.createDefaultWithIssuer(
                  registration.getProviderDetails().getIssuerUri()),
              new OidcIdTokenValidator(registration)));
      return decoder;
    };
  }
}

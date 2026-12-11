package cn.aiplatform.security;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import tools.jackson.databind.ObjectMapper;

/** 仅测试使用的OIDC协议夹具；真实签名、JWKS、授权码一次消费与PKCE校验。 */
final class LocalOidcProvider {
  final HttpServer server;
  final RSAKey key;
  final String issuer;
  final Map<String, Map<String, String>> codes = new ConcurrentHashMap<>();
  volatile String subject = "functional-" + UUID.randomUUID();
  volatile String variant = "valid";
  private final ObjectMapper json = new ObjectMapper();

  LocalOidcProvider() {
    try {
      key = new RSAKeyGenerator(2048).keyID("functional-key").generate();
      server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      issuer = "http://127.0.0.1:" + server.getAddress().getPort();
      server.createContext(
          "/.well-known/openid-configuration",
          exchange ->
              respond(
                  exchange,
                  200,
                  Map.of(
                      "issuer",
                      issuer,
                      "authorization_endpoint",
                      issuer + "/authorize",
                      "token_endpoint",
                      issuer + "/token",
                      "jwks_uri",
                      issuer + "/jwks",
                      "response_types_supported",
                      java.util.List.of("code"),
                      "subject_types_supported",
                      java.util.List.of("public"),
                      "id_token_signing_alg_values_supported",
                      java.util.List.of("RS256"),
                      "token_endpoint_auth_methods_supported",
                      java.util.List.of("client_secret_basic"),
                      "code_challenge_methods_supported",
                      java.util.List.of("S256"))));
      server.createContext(
          "/jwks",
          exchange -> respond(exchange, 200, new JWKSet(key.toPublicJWK()).toJSONObject()));
      server.createContext(
          "/authorize",
          exchange -> {
            var params = parameters(exchange.getRequestURI().getRawQuery());
            String code = UUID.randomUUID().toString();
            codes.put(code, params);
            exchange
                .getResponseHeaders()
                .set(
                    "Location",
                    params.get("redirect_uri")
                        + "?code="
                        + code
                        + "&state="
                        + URLEncoder.encode(params.get("state"), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
          });
      server.createContext("/token", this::token);
      server.start();
    } catch (Exception ex) {
      throw new IllegalStateException("本地OIDC夹具启动失败", ex);
    }
  }

  private void token(HttpExchange exchange) throws java.io.IOException {
    try {
      var params =
          parameters(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
      var auth = codes.remove(params.get("code"));
      String expectedAuth =
          "Basic "
              + Base64.getEncoder()
                  .encodeToString(
                      "functional-client:functional-secret".getBytes(StandardCharsets.UTF_8));
      String challenge =
          Base64.getUrlEncoder()
              .withoutPadding()
              .encodeToString(
                  MessageDigest.getInstance("SHA-256")
                      .digest(
                          params
                              .getOrDefault("code_verifier", "")
                              .getBytes(StandardCharsets.US_ASCII)));
      if (auth == null
          || !expectedAuth.equals(exchange.getRequestHeaders().getFirst("Authorization"))
          || !challenge.equals(auth.get("code_challenge"))
          || !auth.get("redirect_uri").equals(params.get("redirect_uri"))) {
        respond(exchange, 400, Map.of("error", "invalid_grant"));
        return;
      }
      var now = Instant.now();
      var claims =
          new JWTClaimsSet.Builder()
              .issuer(variant.equals("issuer") ? issuer + "/wrong" : issuer)
              .subject(subject)
              .audience(variant.equals("audience") ? "other-client" : "functional-client")
              .issueTime(Date.from(now.minusSeconds(1)))
              .expirationTime(Date.from(now.plusSeconds(variant.equals("expired") ? -300 : 300)))
              .claim("nonce", variant.equals("nonce") ? "wrong-nonce" : auth.get("nonce"))
              .build();
      var jwt =
          new SignedJWT(
              new JWSHeader.Builder(JWSAlgorithm.RS256)
                  .type(JOSEObjectType.JWT)
                  .keyID(key.getKeyID())
                  .build(),
              claims);
      jwt.sign(new RSASSASigner(key));
      respond(
          exchange,
          200,
          Map.of(
              "access_token",
              "fixture-access-token",
              "token_type",
              "Bearer",
              "expires_in",
              300,
              "id_token",
              jwt.serialize()));
    } catch (Exception ex) {
      respond(exchange, 500, Map.of("error", "fixture_failed"));
    }
  }

  private void respond(HttpExchange exchange, int status, Object body) throws java.io.IOException {
    byte[] bytes = json.writeValueAsBytes(body);
    exchange.getResponseHeaders().set("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }

  static Map<String, String> parameters(String query) {
    var result = new java.util.LinkedHashMap<String, String>();
    if (query != null)
      for (String part : query.split("&")) {
        String[] item = part.split("=", 2);
        result.put(
            URLDecoder.decode(item[0], StandardCharsets.UTF_8),
            item.length == 2 ? URLDecoder.decode(item[1], StandardCharsets.UTF_8) : "");
      }
    return result;
  }
}

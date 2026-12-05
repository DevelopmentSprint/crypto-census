package com.developmentsprint.cryptocensus.delivery;

import java.util.Locale;
import java.util.Set;
import org.slf4j.LoggerFactory;

/** Refuses credential-bearing transport when process logging would expose headers or bodies. */
public final class TransportLogging {
  /**
   * JDK HttpClient log categories that can record request lines, headers, HTTP/2 frames or bodies.
   */
  private static final Set<String> UNSAFE_JDK_LOG_TOKENS =
      Set.of("all", "headers", "content", "requests", "trace", "frames");

  private TransportLogging() {}

  /** Logging is trusted process configuration; Census never mutates global logger settings. */
  public static boolean safe(boolean apache) {
    // JSSE debug output dumps decrypted TLS records, including authorization headers and bodies,
    // for both the JDK and Apache transports. Any non-blank value enables some JSSE tracing.
    if (!System.getProperty("javax.net.debug", "").isBlank()) {
      return false;
    }
    if (apache) {
      return !LoggerFactory.getLogger("org.apache.hc.client5.http.wire").isDebugEnabled()
          && !LoggerFactory.getLogger("org.apache.hc.client5.http.headers").isDebugEnabled()
          && !LoggerFactory.getLogger("org.apache.hc.client5.http.impl.auth.AuthenticationHandler")
              .isDebugEnabled()
          && !LoggerFactory.getLogger("org.apache.hc.client5.http.impl.auth.BasicScheme")
              .isDebugEnabled();
    }
    String logging =
        System.getProperty("jdk.httpclient.HttpClient.log", "").toLowerCase(Locale.ROOT);
    for (String part : logging.split(",", -1)) {
      String token = part.strip();
      if (UNSAFE_JDK_LOG_TOKENS.contains(token) || token.startsWith("frames:")) {
        return false;
      }
    }
    return true;
  }
}

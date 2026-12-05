package com.developmentsprint.cryptocensus.delivery.profile;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class RetryPolicyTest {
  @Test
  void respectsSecondsAndHttpDatesWithoutShorteningAdvice() {
    Instant now = Instant.parse("2026-10-12T12:00:00Z");
    assertThat(RetryPolicy.delayMillis("2", 1, now, 60_000)).isEqualTo(2000);
    assertThat(RetryPolicy.delayMillis("Mon, 12 Oct 2026 12:00:03 GMT", 1, now, 60_000))
        .isEqualTo(3000);
    assertThat(RetryPolicy.delayMillis("Mon, 12 Oct 2026 11:59:00 GMT", 1, now, 60_000))
        .isBetween(250L, 500L);
    assertThat(RetryPolicy.delayMillis(null, 2, now, 60_000)).isBetween(500L, 1000L);
    for (String value :
        new String[] {"999999999", "9999999999999999999999999", "invalid", "-1", "1.5"}) {
      assertThat(RetryPolicy.delayMillis(value, 1, now, 60_000)).isEqualTo(-1);
    }
  }

  @Test
  void backoffIsCappedExponentialWithEqualJitter() {
    Instant now = Instant.parse("2026-10-12T12:00:00Z");
    RetryPolicy.Jitter lowest = (low, high) -> low;
    RetryPolicy.Jitter highest = (low, high) -> high;
    long[] ceilings = {500, 1000, 2000, 4000, 8000, 8000, 8000};
    for (int attempt = 1; attempt <= ceilings.length; attempt++) {
      long ceiling = ceilings[attempt - 1];
      assertThat(RetryPolicy.delayMillis(null, attempt, now, 60_000, lowest))
          .isEqualTo(ceiling / 2);
      assertThat(RetryPolicy.delayMillis(null, attempt, now, 60_000, highest)).isEqualTo(ceiling);
    }
    assertThat(RetryPolicy.delayMillis(null, Integer.MAX_VALUE, now, 60_000, highest))
        .isEqualTo(RetryPolicy.CAP_MILLIS);
    // A misbehaving jitter source cannot escape the [ceiling/2, ceiling] window.
    assertThat(RetryPolicy.delayMillis(null, 2, now, 60_000, (low, high) -> -5)).isEqualTo(500);
    assertThat(RetryPolicy.delayMillis(null, 2, now, 60_000, (low, high) -> 1_000_000))
        .isEqualTo(1000);
    for (int i = 0; i < 200; i++) {
      assertThat(RetryPolicy.delayMillis(null, 3, now, 60_000)).isBetween(1000L, 2000L);
    }
  }

  @Test
  void backoffIsClampedToTheRemainingDeadline() {
    Instant now = Instant.parse("2026-10-12T12:00:00Z");
    RetryPolicy.Jitter highest = (low, high) -> high;
    // Never consume more than half of what is left, so the retried attempt can still run.
    assertThat(RetryPolicy.delayMillis(null, 4, now, 3000, highest)).isEqualTo(1500);
    assertThat(RetryPolicy.delayMillis(null, 4, now, 3000, highest)).isLessThan(3000);
    assertThat(RetryPolicy.delayMillis(null, 1, now, 0, highest)).isEqualTo(-1);
    assertThat(RetryPolicy.delayMillis(null, 1, now, -5, highest)).isEqualTo(-1);
    // Server advice is never shortened; if it cannot fit, delivery stops instead.
    assertThat(RetryPolicy.delayMillis("5", 1, now, 4000, highest)).isEqualTo(-1);
    assertThat(RetryPolicy.delayMillis("2", 1, now, 4000, highest)).isEqualTo(2000);
  }

  @Test
  void onlyTransientResponsesAndAmbiguousNetworkFailuresAreEligible() {
    for (int status : new int[] {408, 429, 500, 502, 503, 504}) {
      assertThat(RetryPolicy.eligible(new ProtocolResponse(status, new byte[0], null))).isTrue();
    }
    for (int status : new int[] {200, 202, 302, 401, 403, 409, 501}) {
      assertThat(RetryPolicy.eligible(new ProtocolResponse(status, new byte[0], null))).isFalse();
    }
    for (String code : new String[] {"TIMEOUT", "TRANSPORT_FAILURE"}) {
      assertThat(RetryPolicy.eligible(new ProtocolResponse(0, new byte[0], code))).isTrue();
    }
    for (String code :
        new String[] {
          "INTERRUPTED",
          "DEADLINE_BEFORE_SEND",
          "TLS_FAILURE",
          "RESPONSE_TOO_LARGE",
          "INVALID_PROTOCOL_REQUEST",
          "INVALID_AUTHENTICATION_SECRET",
          "OPERATION_TIMEOUT",
          "UNSAFE_TRANSPORT_LOGGING",
          "UNSAFE_AUTOMATIC_RETRY"
        }) {
      assertThat(RetryPolicy.eligible(new ProtocolResponse(0, new byte[0], code))).isFalse();
    }
  }
}

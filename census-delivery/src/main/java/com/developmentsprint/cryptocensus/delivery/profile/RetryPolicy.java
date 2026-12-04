package com.developmentsprint.cryptocensus.delivery.profile;

import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Bounded retries require an explicit receiver deduplication contract; never inferred from HTTP.
 */
final class RetryPolicy {
  private RetryPolicy() {}

  static boolean eligible(ProtocolResponse response) {
    return response.failureCode() == null
        ? Set.of(408, 429, 500, 502, 503, 504).contains(response.statusCode())
        : Set.of("TIMEOUT", "TRANSPORT_FAILURE").contains(response.failureCode());
  }

  /** First backoff ceiling; each later attempt doubles it up to {@link #CAP_MILLIS}. */
  static final long BASE_MILLIS = 500;

  /** Upper bound of any single computed backoff, before Retry-After advice is applied. */
  static final long CAP_MILLIS = 8_000;

  /** Source of jitter; returns a value in the inclusive range, replaceable for tests. */
  @FunctionalInterface
  interface Jitter {
    long between(long lowInclusive, long highInclusive);
  }

  /** Uses process randomness for jitter. */
  static long delayMillis(String retryAfter, int attempts, Instant now, long remainingMillis) {
    return delayMillis(retryAfter, attempts, now, remainingMillis, RetryPolicy::random);
  }

  /**
   * Capped exponential backoff with equal jitter, never longer than half the remaining budget so
   * the retried attempt still has time to run. Retry-After advice is honored without shortening;
   * returns -1 for invalid or excessive advice, or when no wait fits in the remaining budget.
   */
  static long delayMillis(
      String retryAfter, int attempts, Instant now, long remainingMillis, Jitter jitter) {
    if (attempts < 1 || remainingMillis <= 0) {
      return -1;
    }
    long ceiling = Math.min(CAP_MILLIS, BASE_MILLIS << Math.min(attempts - 1, 20));
    long jittered = Math.max(ceiling / 2, Math.min(ceiling, jitter.between(ceiling / 2, ceiling)));
    long backoff = Math.min(jittered, remainingMillis / 2);
    if (retryAfter == null) {
      return backoff;
    }
    try {
      long delay;
      if (retryAfter.matches("[0-9]{1,9}")) {
        delay = Math.multiplyExact(Long.parseLong(retryAfter), 1000L);
      } else {
        delay =
            Math.max(
                0,
                Duration.between(
                        now,
                        ZonedDateTime.parse(retryAfter, DateTimeFormatter.RFC_1123_DATE_TIME)
                            .toInstant())
                    .toMillis());
      }
      return delay > 60_000 || delay >= remainingMillis ? -1 : Math.max(delay, backoff);
    } catch (DateTimeParseException | ArithmeticException error) {
      return -1;
    }
  }

  @edu.umd.cs.findbugs.annotations.SuppressFBWarnings(
      value = "PREDICTABLE_RANDOM",
      justification =
          "Scheduling jitter is not a security token and carries no confidentiality guarantee")
  private static long random(long lowInclusive, long highInclusive) {
    return ThreadLocalRandom.current().nextLong(lowInclusive, highInclusive + 1);
  }
}

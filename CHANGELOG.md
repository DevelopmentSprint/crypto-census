# Changelog

All notable changes to Crypto Census. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/). Removing a row from the
[conformance matrix](docs/CONFORMANCE.md) requires a "Deprecated" entry here first.

## [Unreleased]

## [0.1.0] — 2026-12-05

### Added

- Optional `census-annotations` Java API and bounded synchronous flow evidence with explicit
  deployment identity, provenance and independent enrichment health.
- Offline `census-assessment` advisory reports, preserved context sources, reviewed resolutions,
  managed context change sets and a self-contained guided HTML workflow.
- Maven `assess` and `context-apply` goals, opt-in enrichment/reporting, explicit source catalogs
  and saved-input reassessment without rerunning application tests.
- Optional capability-qualified TLS attempt correlation with separate confidentiality and
  authentication findings and conservative PSK lineage handling.

- Enterprise CBOM preparation and explicit delivery through the Maven plugin and standalone CLI, with pluggable destination profiles, offline plans, preflight checks and private delivery receipts. Original cryptographic evidence remains available separately from derived software-BOM combinations.
- Experimental Sonatype SBOM Manager, JFrog Artifactory and Anchore Enterprise delivery adapters. They are contract-tested against local HTTPS fixtures derived from vendor documentation and have not been validated against a live commercial tenant; their options and capability declarations may change in a later release.
- A guarded Dependency-Track 5.2 integration for dedicated crypto-only projects, with explicit acknowledgement of documented fidelity losses and preservation of the original CBOM. It does not replace a general software inventory or provide full-fidelity cryptographic ingestion.
- A public repository with protected integration/release branches and [private vulnerability reporting](https://github.com/DevelopmentSprint/crypto-census/security/advisories/new).

- Project license/notice resources in each published main JAR, with project and Byte Buddy notices merged in the shaded agent. Release-profile checks reject snapshot project/dependency versions, and candidate SCM metadata identifies the intended `v0.1.0` tag.

- Validated `prepare-agent` parameters `maxAssets` (1–2000), `maxSites` (1–100), and `debug`, with collection limits recorded in agent CBOM metadata.
- Executable README quickstart regression coverage, standalone acquisition instructions, Maven/agent parameter references, integration recipes, operator guidance, and a staged release runbook.
- A security policy defining support and response targets, with GitHub private reporting and a private security email address.

- Conformance matrix, enforced in CI on every build: Eclipse Temurin 17, 21, 25, 26 and 27 on Linux;
  Temurin 17, 25 and 27 on Windows; IBM Semeru 17, 21 and 25 on Linux; the next JDK's early-access
  build as an advisory job. See [docs/CONFORMANCE.md](docs/CONFORMANCE.md).
- Conformance tests: the OpenTelemetry Java agent 2.31.1 in both `-javaagent` orders; embedded
  Tomcat 11 serving HTTPS; Open Liberty 26.0.0.8 on IBM Semeru 25 and WildFly 41.0.1 in containers
  (`-P app-servers`).
- Agent option `experimental=true`, and support for `-Dnet.bytebuddy.experimental=true`, to run on a
  JDK newer than the bundled Byte Buddy supports. Recorded as `cryptocensus:byteBuddyExperimental`.
- CBOM metadata `cryptocensus:targets` and `cryptocensus:missingTargets`: whether each JDK class the
  agent always instruments was instrumented, not loaded, absent, not transformed, or had no matching
  methods. The agent prints gaps on stderr; `census:check` merges them over all test JVMs and warns,
  or fails with the new `failOnMissingTargets=true`.

### Changed

- Policy `cryptocensus-default/6` treats raw `NONEwith*` signatures as unknown when the external hash is not observable. Definite broken key or hash findings still win when the other signature component is unknown; RSA key findings also survive unknown modes or padding.
- Policy `cryptocensus-default/7` gives every spelling of an algorithm one verdict: `RSA-PSS`/`RSAPSS` signatures (bare or `<hash>with`) are canonicalized to `RSASSA-PSS`, so RSA-1024 PSS signing is `broken` instead of `unknown`; `SHAwith*` signatures are judged as SHA-1 and `MD4with*` as `broken`; dash-free Bouncy Castle OAEP paddings (`OAEPWithSHA256AndMGF1Padding`) get the same verdict as their dashed names. Malformed cipher key-size suffixes (`AES_-128`, `AES_0`) are now `unknown` instead of approved, and an unrecognized MAC name is `unknown` regardless of key length. DTLS sessions are written with CycloneDX protocol type `other` instead of `tls`.
- Generated CBOMs enforce an 8 MiB UTF-8 budget and a 32 MiB estimated parser-memory budget. When needed, whole call-site groups fold into `<overflow>` while preserving assets, verdicts, and observation counts; impossible asset/metadata payloads fail without replacing existing output. `overflowedSites` continues to count observations that lost attribution, including serialization trimming.
- Standalone collection limits now have supported upper bounds: 2000 assets and 100 sites per asset. Invalid options warn and fall back; Maven rejects invalid limits before test launch.

- An RSASSA-PSS signature whose hash could not be observed is now `unknown` instead of being judged
  on its RSA key alone (SHA-1 is a valid PSS hash). When the PSS parameters are set before `init`,
  the hash is recorded (`SHA256withRSASSA-PSS`) and judged like `SHA256withRSA`, so SHA-1 PSS
  signing is `broken`.
- `census:check` treats a test JVM whose CBOM has no `cryptocensus:targets` (an older agent, or one
  that could not determine its targets) as an instrumentation gap: a warning, or a failure with
  `failOnMissingTargets=true`.
- `census:check` no longer accepts `-DskipITs` alone as proof that no tests ran; it skips only
  Failsafe.
- CI: the app-server conformance job fails when Docker is unavailable or either app-server test did
  not run, instead of passing on a skip. Testcontainers' Ryuk image is pinned by digest.

### Fixed

- `census-assessment` JARs now include `META-INF/LICENSE` and `META-INF/NOTICE`, like every other published JAR.
- The `census-cli` executable JAR publishes a dependency-reduced POM, so Maven consumers no longer receive both the shaded classes and the same dependencies transitively. It no longer carries a stray SLF4J `module-info.class`, declares `Multi-Release: true` and `Implementation-Version`, keeps third-party license and notice content, and uses the same SLF4J version as the rest of the build.
- Delivery no longer retries, or reports as an ambiguous possible upload, failures where nothing was sent: local request or credential validation now fails with `INVALID_PROTOCOL_REQUEST` or `INVALID_AUTHENTICATION_SECRET`. Every TLS failure, including peer-verification and protocol errors, is reported as `TLS_FAILURE` and is not retried. Retries use capped exponential backoff with jitter within the remaining deadline instead of a linear delay.
- Authenticated-proxy delivery accepts `HTTPS://` endpoints written in upper case, and delivery refuses to run with `javax.net.debug` or verbose JDK HTTP client logging, which would write credentials and CBOM content to the console.
- The release bundle verifier reports the real artifact count and checks JAR contents (license and notice files, agent relocation and manifest, CLI contents, plugin descriptor, report assets) and POM metadata.
- CI dogfooding and snapshot publishing keep working after `develop` moves to the next `-SNAPSHOT` version.

- Unknown signature hashes no longer hide independently broken signing keys when unknown verdicts are permitted. Raw signatures no longer bypass the default unknown-hash safeguard.
- The quickstart no longer hardcodes a policy threshold or silently permits SHA-1; documented command-line overrides now change enforcement.
- Oversized default-limit inventories remain readable by compacting attribution, with consistent console/CBOM reporting and conservative JDK-only filtering.
- CBOM parsing rejects malformed UTF-8 and non-ASCII hexadecimal digits in JSON Unicode escapes.
- The pre-commit hook selects Java consistently with Maven Wrapper using `JAVA_HOME` before PATH.

- Recording a key generation disabled the JDK's provider failover: the agent called
  `KeyGenerator.getProvider()` / `KeyPairGenerator.getProvider()`, which turn it off, so a provider
  failing after the first key made the application's next `generateKey()` throw instead of falling
  back. The provider is now read from the field.
- Call sites on IBM Semeru: OpenJCEPlus provider frames (defined by the application class loader)
  were reported as the application's call site. Provider frames of IBM (IBMJCE, IBMJCEFIPS,
  IBMJCEPlus, OpenJCEPlus), SunMSCAPI, Apple, ACCP, AWS CloudHSM, Thales Luna, Entrust nShield,
  wolfCrypt and Conscrypt are now skipped, and Bouncy Castle's TLS stack (BCJSSE) is attributed like
  JSSE.
- `-Dnet.bytebuddy.experimental=true` had no effect, because shading relocated the property name.
- The Maven plugin's own Invoker tests failed on JDK 27 (Groovy 4.0.31 could not read Java 27 class
  files); they now use Groovy 6.0.1.

### Deprecated

- Nothing.

### Deferred

- Production overhead benchmarks (startup, allocation, throughput, latency, concurrency, virtual threads, shutdown); periodic/on-demand CBOM output and live collection health.
- Artifact SBOMs, source-linked provenance, reproducible-build configuration, and release automation.
- Evidence from one instrumented test execution still cannot establish attachment in another execution; see [Maven evidence coverage](docs/SAFETY.md#maven-evidence-coverage).

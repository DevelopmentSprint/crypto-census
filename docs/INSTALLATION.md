# Installation

Crypto Census `0.1.0` is published to Maven Central; see [release installation](#after-010-is-published). For development artifacts, see [public snapshots](SNAPSHOTS.md). To build the current development source yourself, follow the steps below.

## From source

Use Git and JDK 21+ for the full build; Maven Wrapper downloads its pinned Maven distribution and verifies the distribution checksum. The agent runs on Java 17+; see [compatibility](COMPATIBILITY.md). The first lifecycle build installs [local Git hooks](CONTRIBUTING.md#toolchain-and-local-configuration).

```sh
git clone https://github.com/DevelopmentSprint/crypto-census.git
cd crypto-census
./mvnw --version
./mvnw -B -ntp clean install
```

`install` includes the complete verification lifecycle and puts the parent POM, core, annotations, assessment, agent, delivery library, CLI and Maven plugin in your local Maven repository. Use version `0.2.0-SNAPSHOT` in the [quickstart](../README.md#quick-start) in your application; installing in one user account does not install into another account or CI runner's repository. On Windows, use `mvnw.cmd`.

## Standalone agent

After the source build, copy the shaded agent to the application directory (run from the Census checkout, substituting your application directory):

```sh
cp census-agent/target/census-agent-0.2.0-SNAPSHOT.jar /path/to/application/census-agent.jar
```

The shaded main JAR contains its dependencies; do not use `original-census-agent-*.jar`, a sources JAR, or a Javadoc JAR. Run from the application directory:

```sh
java -javaagent:census-agent.jar=output=cbom.json,app=payments-api -jar payments-api.jar
```

The destination directory must allow the JVM user to create and rename files. The agent writes the report at graceful shutdown. See [operations](OPERATIONS.md) for options and output security.

<a id="after-010-is-published"></a>

## Install 0.1.0 from Maven Central

Before switching from a source-installed candidate to the public release, remove the `0.1.0` directory for **each** of `census-parent`, `census-core`, `census-annotations`, `census-assessment`, `census-agent`, `census-delivery`, `census-cli`, and `census-maven-plugin` under your configured local repository (normally `~/.m2/repository/com/developmentsprint/`). Maven otherwise keeps using locally installed candidate bytes under those release coordinates; `-U` is not a substitute for clearing them. For an isolated comparison, pass `-Dmaven.repo.local=/path/to/a/new-empty-directory` on every verification command instead of changing your existing cache.

Use `<version>0.1.0</version>` in the plugin snippet. To acquire the standalone artifact through Maven from an empty working directory:

```sh
mvn org.apache.maven.plugins:maven-dependency-plugin:3.11.0:copy \
  -Dartifact=com.developmentsprint:census-agent:0.1.0 \
  -DoutputDirectory=.
mv census-agent-0.1.0.jar census-agent.jar
```

For manual download and verification, download the JAR and detached signature from the same release. Obtain the maintainer's signing-key fingerprint through an independently trusted channel and confirm the imported key matches it before trusting a signature:

```sh
curl --fail --location --remote-name https://repo.maven.apache.org/maven2/com/developmentsprint/census-agent/0.1.0/census-agent-0.1.0.jar
curl --fail --location --remote-name https://repo.maven.apache.org/maven2/com/developmentsprint/census-agent/0.1.0/census-agent-0.1.0.jar.asc
gpg --verify census-agent-0.1.0.jar.asc census-agent-0.1.0.jar
```

A matching checksum detects corruption; a signature proves identity only when you trust the signing key. Release artifacts are signed by `Development Sprint, LLC <security@developmentsprint.com>`, fingerprint `D4F121738B460C6ACD58AD90E67411F625D5227F`; the [v0.1.0 GitHub release](https://github.com/DevelopmentSprint/crypto-census/releases/tag/v0.1.0) lists the SHA-256 of every published artifact.

## Optional business context

The passive `census-annotations` dependency is needed only in applications using Java annotations;
no agent or framework dependency is added to it. The Maven plugin brings `census-assessment` for
offline report generation. Follow the [guided workflow](ADVISORY-WORKFLOW.md) for configuration and
private context storage. Publishing these additional artifacts remains a separate release action.

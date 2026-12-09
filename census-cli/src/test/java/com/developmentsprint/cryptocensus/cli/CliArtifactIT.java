package com.developmentsprint.cryptocensus.cli;

import static org.assertj.core.api.Assertions.assertThat;

import com.developmentsprint.cryptocensus.delivery.testing.ProfileFixture;
import com.developmentsprint.cryptocensus.delivery.testing.TlsFixture;
import java.io.IOException;
import java.io.InputStream;
import java.lang.module.ModuleFinder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;

/** Inspects the packaged executable JAR and the POM that is published beside it. */
class CliArtifactIT {
  private static final String VERSIONS = "META-INF/versions/";

  @TempDir private Path temporary;

  @Test
  void manifestIdentifiesTheExecutableAndItsRelease() throws IOException {
    try (var jar = new JarFile(artifact().toFile())) {
      Attributes main = jar.getManifest().getMainAttributes();
      assertThat(main.getValue("Main-Class"))
          .isEqualTo("com.developmentsprint.cryptocensus.cli.CensusCli");
      assertThat(main.getValue("Implementation-Title")).isEqualTo("Crypto Census CLI");
      assertThat(main.getValue("Implementation-Version")).isEqualTo(version());
      assertThat(main.getValue("Multi-Release")).isEqualTo("true");
    }
  }

  @Test
  void jarIsAClassPathExecutableNotANamedModule() throws IOException {
    try (var jar = new JarFile(artifact().toFile())) {
      assertThat(jar.stream().map(entry -> entry.getName()))
          .noneMatch(name -> name.endsWith("module-info.class"));
      // every JDK-specific variant overrides a base class, so no class exists only for one JDK
      List<String> orphans = new ArrayList<>();
      jar.stream()
          .map(entry -> entry.getName())
          .filter(name -> name.startsWith(VERSIONS) && name.endsWith(".class"))
          .map(name -> name.substring(name.indexOf('/', VERSIONS.length()) + 1))
          .filter(base -> jar.getEntry(base) == null)
          .forEach(orphans::add);
      assertThat(orphans).isEmpty();
    }
    var module = ModuleFinder.of(artifact()).findAll().iterator().next();
    assertThat(module.descriptor().isAutomatic()).isTrue();
  }

  @Test
  void projectLicenseAndThirdPartyNoticesArePreserved() throws IOException {
    try (var jar = new JarFile(artifact().toFile())) {
      assertThat(read(jar, "META-INF/LICENSE"))
          .contains("Apache License")
          .contains("Version 2.0, January 2004");
      assertThat(read(jar, "META-INF/licenses/SLF4J"))
          .contains("Copyright (c) 2004-2023 QOS.ch")
          .contains("Permission is hereby granted, free  of charge");
      assertThat(read(jar, "META-INF/FastDoubleParser-LICENSE")).contains("MIT License");
      assertThat(read(jar, "META-INF/Schubfach-LICENSE")).contains("Raffaello Giulietti");
      String notice = read(jar, "META-INF/NOTICE");
      assertThat(notice)
          .startsWith("Crypto Census")
          .contains("SLF4J API and NOP binding (MIT License")
          .contains("Apache HttpClient")
          .contains("Jackson JSON processor")
          .contains("CycloneDX 1.6.1 JSON schemas");
      assertThat(notice.split("Copyright 2026 Development Sprint, LLC", -1))
          .as("the project header is not repeated for every bundled module")
          .hasSizeLessThanOrEqualTo(3);
      assertThat(jar.getEntry("META-INF/LICENSE.txt")).isNull();
    }
  }

  @Test
  void publishedPomDoesNotRepeatTheBundledDependencies()
      throws IOException, ParserConfigurationException, SAXException {
    var factory = DocumentBuilderFactory.newInstance();
    factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
    factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    var pom = factory.newDocumentBuilder().parse(reducedPom().toFile());
    var dependencies = pom.getElementsByTagName("dependency");
    List<String> transitive = new ArrayList<>();
    for (int index = 0; index < dependencies.getLength(); index++) {
      var dependency = (Element) dependencies.item(index);
      var scopes = dependency.getElementsByTagName("scope");
      String scope = scopes.getLength() == 0 ? "compile" : scopes.item(0).getTextContent().trim();
      if (!"test".equals(scope) && !"provided".equals(scope)) {
        transitive.add(dependency.getElementsByTagName("artifactId").item(0).getTextContent());
      }
    }
    assertThat(transitive).isEmpty();
  }

  @Test
  void executableStartsFromTheJarAlone() throws IOException, InterruptedException {
    var result = runJar("--help");
    assertThat(result.exit()).isZero();
    assertThat(result.output()).contains("Usage: java -jar census-cli.jar publish");
  }

  @Test
  void bundledJsonSchemaAndLoggingLibrariesWorkFromTheJarAlone() throws Exception {
    // plan parses the profile and validates the CycloneDX artifact (Jackson, json-schema-validator)
    var tls = new TlsFixture(Files.createDirectories(temporary.resolve("tls")));
    Path profile =
        ProfileFixture.write(
            temporary,
            ProfileFixture.configuration(temporary, "https://localhost:9/upload", tls.caBundle()));
    var result = runJar("delivery", "--action", "plan", "--profile", profile.toString());
    assertThat(result.exit()).as(result.output()).isZero();
    assertThat(result.output()).doesNotContain("SLF4J(W)").doesNotContain("Exception");
  }

  private Run runJar(String... arguments) throws IOException, InterruptedException {
    Path output = Files.createTempFile(temporary, "cli", ".txt");
    String executable = System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java";
    List<String> command = new ArrayList<>();
    command.add(Path.of(System.getProperty("java.home"), "bin", executable).toString());
    command.add("-jar");
    command.add(artifact().toString());
    command.addAll(List.of(arguments));
    var process =
        new ProcessBuilder(command)
            .directory(temporary.toFile())
            .redirectErrorStream(true)
            .redirectOutput(output.toFile())
            .start();
    try {
      assertThat(process.waitFor(60, TimeUnit.SECONDS)).as("CLI JVM completes").isTrue();
      return new Run(process.exitValue(), Files.readString(output));
    } finally {
      if (process.isAlive()) {
        process.destroyForcibly();
      }
    }
  }

  private record Run(int exit, String output) {}

  private static String read(JarFile jar, String name) throws IOException {
    var entry = jar.getEntry(name);
    assertThat(entry).as(name).isNotNull();
    try (InputStream input = jar.getInputStream(entry)) {
      return new String(input.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  private static Path artifact() {
    return Path.of(System.getProperty("cli.artifact"));
  }

  private static Path reducedPom() {
    return Path.of(System.getProperty("cli.reducedPom"));
  }

  private static String version() {
    return System.getProperty("cli.version");
  }
}

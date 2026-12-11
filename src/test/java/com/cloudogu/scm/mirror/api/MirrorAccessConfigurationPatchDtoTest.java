/*
 * Copyright (c) 2020 - present Cloudogu GmbH
 *
 * This program is free software: you can redistribute it and/or modify it under
 * the terms of the GNU Affero General Public License as published by the Free
 * Software Foundation, version 3.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU Affero General Public License for more
 * details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see https://www.gnu.org/licenses/.
 */

package com.cloudogu.scm.mirror.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MirrorAccessConfigurationPatchDtoTest {

  private MirrorAccessConfigurationPatchDto patch;
  private MirrorAccessConfigurationDto current;
  private MirrorAccessConfigurationDto expected;

  @BeforeEach
  void setup() {
    patch = new MirrorAccessConfigurationPatchDto();
    current = createConfiguration();
    expected = createConfiguration();
  }

  @Test
  void shouldApplyOnlyUrl() {
    patch.setUrl("https://example.org/new-repository");
    expected.setUrl("https://example.org/new-repository");

    patch.applyTo(current);

    assertThat(current).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldApplyOnlySynchronizationPeriod() {
    patch.setSynchronizationPeriod(30);
    expected.setSynchronizationPeriod(30);

    patch.applyTo(current);

    assertThat(current).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldApplyOnlyManagingUsers() {
    patch.setManagingUsers(List.of("ford", "trillian"));
    expected.setManagingUsers(List.of("ford", "trillian"));

    patch.applyTo(current);

    assertThat(current).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldApplyOnlyUsernamePasswordCredential() {
    UsernamePasswordCredentialPatchDto credentialPatch = new UsernamePasswordCredentialPatchDto();
    credentialPatch.setUsername("trillian");
    patch.setUsernamePasswordCredential(credentialPatch);
    expected.getUsernamePasswordCredential().setUsername("trillian");

    patch.applyTo(current);

    assertThat(current).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldApplyOnlyCertificateCredential() {
    CertificateCredentialPatchDto credentialPatch = new CertificateCredentialPatchDto();
    credentialPatch.setCertificate("AwQ=");
    patch.setCertificateCredential(credentialPatch);
    expected.getCertificateCredential().setCertificate("AwQ=");

    patch.applyTo(current);

    assertThat(current).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldApplyOnlyProxyConfiguration() {
    MirrorProxyConfigurationPatchDto proxyPatch = new MirrorProxyConfigurationPatchDto();
    proxyPatch.setHost("new-proxy.example.org");
    patch.setProxyConfiguration(proxyPatch);
    expected.getProxyConfiguration().setHost("new-proxy.example.org");

    patch.applyTo(current);

    assertThat(current).usingRecursiveComparison().isEqualTo(expected);
  }

  private static MirrorAccessConfigurationDto createConfiguration() {
    MirrorProxyConfigurationDto proxy = new MirrorProxyConfigurationDto();
    proxy.setHost("proxy.example.org");
    proxy.setPort(8080);
    proxy.setUsername("proxy-user");
    proxy.setPassword("proxy-password");
    proxy.setOverwriteGlobalConfiguration(true);

    MirrorAccessConfigurationDto configuration = new MirrorAccessConfigurationDto();
    configuration.setUrl("https://example.org/repository");
    configuration.setUrlModifiable(true);
    configuration.setSynchronizationPeriod(15);
    configuration.setManagingUsers(List.of("dent"));
    configuration.setUsernamePasswordCredential(new UsernamePasswordCredentialDto("dent", "mirror-password"));
    configuration.setCertificateCredential(new CertificateCredentialDto("AQI=", "certificate-password"));
    configuration.setProxyConfiguration(proxy);
    return configuration;
  }
}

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

import static org.assertj.core.api.Assertions.assertThat;

class MirrorProxyConfigurationPatchDtoTest {

  private MirrorProxyConfigurationPatchDto patch;
  private MirrorProxyConfigurationDto current;
  private MirrorProxyConfigurationDto expected;

  @BeforeEach
  void setup() {
    patch = new MirrorProxyConfigurationPatchDto();
    current = createConfiguration();
    expected = createConfiguration();
  }

  @Test
  void shouldApplyForNonExistingProxyConfig() {
    current = null;

    patch.setHost("new-host");
    patch.setPort(80);
    patch.setUsername("new-username");
    patch.setPassword("new-password");
    patch.setOverwriteGlobalConfiguration(false);

    expected.setHost("new-host");
    expected.setPort(80);
    expected.setUsername("new-username");
    expected.setPassword("new-password");
    expected.setOverwriteGlobalConfiguration(false);

    MirrorProxyConfigurationDto result = patch.applyTo(current);

    assertThat(result).isNotSameAs(current);
    assertThat(result).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldApplyOnlyHost() {
    patch.setHost("new-host");
    expected.setHost("new-host");

    MirrorProxyConfigurationDto result = patch.applyTo(current);

    assertThat(result).isSameAs(current);
    assertThat(result).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldApplyOnlyPort() {
    patch.setPort(80);
    expected.setPort(80);

    MirrorProxyConfigurationDto result = patch.applyTo(current);

    assertThat(result).isSameAs(current);
    assertThat(result).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldApplyOnlyUsername() {
    patch.setUsername("new-username");
    expected.setUsername("new-username");

    MirrorProxyConfigurationDto result = patch.applyTo(current);

    assertThat(result).isSameAs(current);
    assertThat(result).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldApplyOnlyPassword() {
    patch.setPassword("new-password");
    expected.setPassword("new-password");

    MirrorProxyConfigurationDto result = patch.applyTo(current);

    assertThat(result).isSameAs(current);
    assertThat(result).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldApplyOnlyOverwriteGlobalConfiguration() {
    patch.setOverwriteGlobalConfiguration(false);
    expected.setOverwriteGlobalConfiguration(false);

    MirrorProxyConfigurationDto result = patch.applyTo(current);

    assertThat(result).isSameAs(current);
    assertThat(result).usingRecursiveComparison().isEqualTo(expected);
  }

  private static MirrorProxyConfigurationDto createConfiguration() {
    MirrorProxyConfigurationDto configuration = new MirrorProxyConfigurationDto();
    configuration.setHost("current-host");
    configuration.setPort(443);
    configuration.setUsername("current-username");
    configuration.setPassword("current-password");
    configuration.setOverwriteGlobalConfiguration(true);
    return configuration;
  }
}

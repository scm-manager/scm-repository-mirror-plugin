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

class UsernamePasswordCredentialPatchDtoTest {

  private UsernamePasswordCredentialPatchDto patch;
  private UsernamePasswordCredentialDto current;

  @BeforeEach
  void setup() {
    patch = new UsernamePasswordCredentialPatchDto();
    current = new UsernamePasswordCredentialDto("current-username", "current-password");
  }

  @Test
  void shouldApplyForNonExistingUsernameAndPassword() {
    current = null;
    patch.setUsername("new-username");
    patch.setPassword("new-password");

    UsernamePasswordCredentialDto result = patch.applyTo(current);

    assertThat(result).isNotSameAs(current);
    assertThat(result.getUsername()).isEqualTo("new-username");
    assertThat(result.getPassword()).isEqualTo("new-password");
  }

  @Test
  void shouldApplyOnlyUsername() {
    patch.setUsername("new-username");

    UsernamePasswordCredentialDto result = patch.applyTo(current);

    assertThat(result).isSameAs(current);
    assertThat(result.getUsername()).isEqualTo("new-username");
    assertThat(result.getPassword()).isEqualTo("current-password");
  }

  @Test
  void shouldApplyOnlyPassword() {
    patch.setPassword("new-password");

    UsernamePasswordCredentialDto result = patch.applyTo(current);

    assertThat(result).isSameAs(current);
    assertThat(result.getUsername()).isEqualTo("current-username");
    assertThat(result.getPassword()).isEqualTo("new-password");
  }
}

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

class CertificateCredentialPatchDtoTest {

  private CertificateCredentialPatchDto patch;
  private CertificateCredentialDto current;

  @BeforeEach
  void setup() {
    patch = new CertificateCredentialPatchDto();
    current = new CertificateCredentialDto("current-certificate", "current-password");
  }

  @Test
  void shouldApplyForNonExistingCertificate() {
    current = null;
    patch.setCertificate("new-certificate");
    patch.setPassword("new-password");

    CertificateCredentialDto result = patch.applyTo(current);

    assertThat(result).isNotSameAs(current);
    assertThat(result.getCertificate()).isEqualTo("new-certificate");
    assertThat(result.getPassword()).isEqualTo("new-password");
  }

  @Test
  void shouldApplyOnlyCertificate() {
    patch.setCertificate("new-certificate");

    CertificateCredentialDto result = patch.applyTo(current);

    assertThat(result).isSameAs(current);
    assertThat(result.getCertificate()).isEqualTo("new-certificate");
    assertThat(result.getPassword()).isEqualTo("current-password");
  }

  @Test
  void shouldApplyOnlyPassword() {
    patch.setPassword("new-password");

    CertificateCredentialDto result = patch.applyTo(current);

    assertThat(result).isSameAs(current);
    assertThat(result.getCertificate()).isEqualTo("current-certificate");
    assertThat(result.getPassword()).isEqualTo("new-password");
  }
}

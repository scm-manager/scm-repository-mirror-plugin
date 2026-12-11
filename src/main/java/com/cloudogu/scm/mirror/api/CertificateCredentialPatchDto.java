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

import com.fasterxml.jackson.annotation.JsonSetter;
import org.openapitools.jackson.nullable.JsonNullable;

class CertificateCredentialPatchDto {
  private JsonNullable<String> certificate = JsonNullable.undefined();
  private JsonNullable<String> password = JsonNullable.undefined();

  @JsonSetter
  void setCertificate(String value) {
    certificate = JsonNullable.of(value);
  }

  @JsonSetter
  void setPassword(String value) {
    password = JsonNullable.of(value);
  }

  CertificateCredentialDto applyTo(CertificateCredentialDto current) {
    CertificateCredentialDto target = current == null ? new CertificateCredentialDto() : current;
    certificate.ifPresent(target::setCertificate);
    password.ifPresent(target::setPassword);
    return target;
  }
}

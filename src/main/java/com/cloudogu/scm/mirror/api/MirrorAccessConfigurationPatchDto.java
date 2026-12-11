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

import java.util.List;
import java.util.function.Consumer;

public class MirrorAccessConfigurationPatchDto {
  private JsonNullable<String> url = JsonNullable.undefined();
  private JsonNullable<Integer> synchronizationPeriod = JsonNullable.undefined();
  private JsonNullable<List<String>> managingUsers = JsonNullable.undefined();
  private JsonNullable<UsernamePasswordCredentialPatchDto> usernamePasswordCredential = JsonNullable.undefined();
  private JsonNullable<CertificateCredentialPatchDto> certificateCredential = JsonNullable.undefined();
  private JsonNullable<MirrorProxyConfigurationPatchDto> proxyConfiguration = JsonNullable.undefined();

  @JsonSetter
  void setUrl(String value) {
    url = JsonNullable.of(value);
  }

  void consumeSynchronizationPeriod(Consumer<Integer> consumer) {
    synchronizationPeriod.ifPresent(consumer);
  }

  @JsonSetter
  void setSynchronizationPeriod(Integer value) {
    synchronizationPeriod = JsonNullable.of(value);
  }

  @JsonSetter
  void setManagingUsers(List<String> value) {
    managingUsers = JsonNullable.of(value);
  }

  @JsonSetter
  void setUsernamePasswordCredential(UsernamePasswordCredentialPatchDto value) {
    usernamePasswordCredential = JsonNullable.of(value);
  }

  @JsonSetter
  void setCertificateCredential(CertificateCredentialPatchDto value) {
    certificateCredential = JsonNullable.of(value);
  }

  @JsonSetter
  void setProxyConfiguration(MirrorProxyConfigurationPatchDto value) {
    proxyConfiguration = JsonNullable.of(value);
  }

  void applyTo(MirrorAccessConfigurationDto target) {
    url.ifPresent(target::setUrl);

    synchronizationPeriod.ifPresent(patch -> target.setSynchronizationPeriod(
      patch == null ? 0 : patch
    ));

    managingUsers.ifPresent(target::setManagingUsers);

    usernamePasswordCredential.ifPresent(patch -> target.setUsernamePasswordCredential(
      patch == null ? null : patch.applyTo(target.getUsernamePasswordCredential())
    ));

    certificateCredential.ifPresent(patch -> target.setCertificateCredential(
      patch == null ? null : patch.applyTo(target.getCertificateCredential())
    ));

    proxyConfiguration.ifPresent(patch -> target.setProxyConfiguration(
      patch == null ? null : patch.applyTo(target.getProxyConfiguration())
    ));
  }
}

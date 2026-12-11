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

class MirrorProxyConfigurationPatchDto {
  private JsonNullable<String> host = JsonNullable.undefined();
  private JsonNullable<Integer> port = JsonNullable.undefined();
  private JsonNullable<String> username = JsonNullable.undefined();
  private JsonNullable<String> password = JsonNullable.undefined();
  private JsonNullable<Boolean> overwriteGlobalConfiguration = JsonNullable.undefined();

  @JsonSetter
  void setHost(String value) {
    host = JsonNullable.of(value);
  }

  @JsonSetter
  void setPort(Integer value) {
    port = JsonNullable.of(value);
  }

  @JsonSetter
  void setUsername(String value) {
    username = JsonNullable.of(value);
  }

  @JsonSetter
  void setPassword(String value) {
    password = JsonNullable.of(value);
  }

  @JsonSetter
  void setOverwriteGlobalConfiguration(Boolean value) {
    overwriteGlobalConfiguration = JsonNullable.of(value);
  }

  MirrorProxyConfigurationDto applyTo(MirrorProxyConfigurationDto current) {
    MirrorProxyConfigurationDto target = current == null ? new MirrorProxyConfigurationDto() : current;
    host.ifPresent(target::setHost);
    port.ifPresent(value -> target.setPort(value == null ? 0 : value));
    username.ifPresent(target::setUsername);
    password.ifPresent(target::setPassword);
    overwriteGlobalConfiguration.ifPresent(value -> target.setOverwriteGlobalConfiguration(Boolean.TRUE.equals(value)));
    return target;
  }
}

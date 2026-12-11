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

class UsernamePasswordCredentialPatchDto {
  private JsonNullable<String> username = JsonNullable.undefined();
  private JsonNullable<String> password = JsonNullable.undefined();

  @JsonSetter
  void setUsername(String value) {
    username = JsonNullable.of(value);
  }

  @JsonSetter
  void setPassword(String value) {
    password = JsonNullable.of(value);
  }

  UsernamePasswordCredentialDto applyTo(UsernamePasswordCredentialDto current) {
    UsernamePasswordCredentialDto target = current == null ? new UsernamePasswordCredentialDto() : current;
    username.ifPresent(target::setUsername);
    password.ifPresent(target::setPassword);
    return target;
  }
}

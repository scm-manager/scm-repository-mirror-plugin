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

package com.cloudogu.scm.mirror;

import java.util.regex.Pattern;

public final class MirrorSourceUrl {

  public static final String HTTP_OR_HTTPS = "^(http://.+|https://.+)";
  public static final String UNSUPPORTED_MESSAGE = "Mirror source URL must use HTTP or HTTPS";

  private static final Pattern SUPPORTED_URL = Pattern.compile(HTTP_OR_HTTPS);

  private MirrorSourceUrl() {
  }

  static boolean isSupported(String url) {
    return url != null && SUPPORTED_URL.matcher(url).matches();
  }
}

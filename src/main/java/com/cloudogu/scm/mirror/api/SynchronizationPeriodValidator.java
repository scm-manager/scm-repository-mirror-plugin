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

import java.util.Arrays;

import static sonia.scm.ScmConstraintViolationException.Builder.doThrow;

public class SynchronizationPeriodValidator {

  private static final int[] VALID_SYNCHRONIZATION_PERIODS_IN_MINUTES = new int[]{0, 1, 2, 3, 5, 15, 30, 60, 120, 240, 720, 1440};
  public static final String ERROR_MESSAGE = String.format(
    "Synchronization period must match one of those values: %s",
    Arrays.toString(VALID_SYNCHRONIZATION_PERIODS_IN_MINUTES)
  );

  public static void check(Integer value) {
    int primitive = value == null ? 0 : value;

    doThrow().violation(ERROR_MESSAGE)
      .when(
        Arrays.stream(VALID_SYNCHRONIZATION_PERIODS_IN_MINUTES)
          .filter(allowedValue -> allowedValue == primitive)
          .findFirst()
          .isEmpty()
      );
  }
}

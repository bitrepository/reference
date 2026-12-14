/*
 * #%L
 * Bitrepository Integrity Service
 * %%
 * Copyright (C) 2010 - 2026 The Royal Danish Library and The State Archives, Denmark
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as
 * published by the Free Software Foundation, either version 2.1 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Lesser Public License for more details.
 *
 * You should have received a copy of the GNU General Lesser Public
 * License along with this program.  If not, see
 * <http://www.gnu.org/licenses/lgpl-2.1.html>.
 * #L%
 */

package org.bitrepository.integrityservice.alerter;

import java.util.ArrayList;
import java.util.List;

/**
 * Hand-written alerter for unit tests. Records every alert in the order it was raised.
 */
public final class RecordingIntegrityAlerter implements IntegrityAlerter {
    public enum Kind { INTEGRITY_FAILED, OPERATION_FAILED, COMPONENT_FAILURE }

    public record Alert(Kind kind, String text, String collectionID) {
    }

    public final List<Alert> alerts = new ArrayList<>();

    @Override
    public void integrityFailed(String summary, String collectionID) {
        alerts.add(new Alert(Kind.INTEGRITY_FAILED, summary, collectionID));
    }

    @Override
    public void operationFailed(String issue, String collectionID) {
        alerts.add(new Alert(Kind.OPERATION_FAILED, issue, collectionID));
    }

    @Override
    public void integrityComponentFailure(String summary, String collectionID) {
        alerts.add(new Alert(Kind.COMPONENT_FAILURE, summary, collectionID));
    }
}

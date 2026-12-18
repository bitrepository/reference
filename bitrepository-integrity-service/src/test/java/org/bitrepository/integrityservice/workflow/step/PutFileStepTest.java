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
package org.bitrepository.integrityservice.workflow.step;

import org.bitrepository.TestGroups;
import org.bitrepository.client.eventhandler.CompleteEvent;
import org.bitrepository.client.eventhandler.OperationFailedEvent;
import org.bitrepository.common.utils.Base16Utils;
import org.bitrepository.integrityservice.alerter.RecordingIntegrityAlerter;
import org.bitrepository.integrityservice.collector.ScriptedIntegrityInformationCollector;
import org.bitrepository.integrityservice.collector.ScriptedIntegrityInformationCollector.PutFileCall;
import org.bitrepository.integrityservice.workflow.IntegrityWorkflowContext;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.URL;
import java.util.List;

import static org.bitrepository.common.utils.AllureTestUtils.addDescription;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class PutFileStepTest extends WorkflowstepTest {
    public static final String TEST_PILLAR_1 = "test-pillar-1";
    public static final String TEST_FILE_1 = "test-file-1";
    public static final String TEST_CHECKSUM = "1234567890abba0987654321";

    private final ScriptedIntegrityInformationCollector collector = new ScriptedIntegrityInformationCollector();
    private final StubIntegrityModel model = new StubIntegrityModel();
    private final RecordingIntegrityAlerter alerter = new RecordingIntegrityAlerter();

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void testPositiveReply() throws Exception {
        addDescription("Test the step for getting the file can handle COMPLETE operation event.");
        collector.putFileResponder = (call, eventHandler) ->
                eventHandler.handleEvent(new CompleteEvent(TEST_COLLECTION, null));

        URL uploadUrl = new URI("http://localhost/dav/test.txt").toURL();
        PutFileStep step = new PutFileStep(createContext(), TEST_COLLECTION, TEST_FILE_1, uploadUrl, TEST_CHECKSUM);

        step.performStep();
        assertEquals(1, collector.putFileCalls.size());
        PutFileCall call = collector.putFileCalls.getFirst();
        assertEquals(TEST_COLLECTION, call.collectionID());
        assertEquals(TEST_FILE_1, call.fileID());
        assertEquals(uploadUrl, call.uploadUrl());
        assertEquals(TEST_CHECKSUM, Base16Utils.decodeBase16(call.checksumValidationData().getChecksumValue()));
        assertEquals("IntegrityService: " + step.getName(), call.auditTrailInformation());
        assertEquals(List.of(), alerter.alerts);
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void testNegativeReply() throws Exception {
        addDescription("Test the step for getting the file can handle FAILURE operation event.");
        collector.putFileResponder = (call, eventHandler) ->
                eventHandler.handleEvent(new OperationFailedEvent(TEST_COLLECTION, "Problem encountered", null));

        URL uploadUrl = new URI("http://localhost/dav/test.txt").toURL();
        PutFileStep step = new PutFileStep(createContext(), TEST_COLLECTION, TEST_FILE_1, uploadUrl, TEST_CHECKSUM);

        assertThrows(IllegalStateException.class, step::performStep);
        assertEquals(1, collector.putFileCalls.size());
    }

    // The step does not use the audit manager.
    private IntegrityWorkflowContext createContext() {
        return new IntegrityWorkflowContext(settings, collector, model, alerter, null);
    }
}

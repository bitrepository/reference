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
package org.bitrepository.integrityservice.collector;

import org.bitrepository.TestGroups;
import org.bitrepository.access.ContributorQuery;
import org.bitrepository.access.ContributorQueryUtils;
import org.bitrepository.access.getchecksums.GetChecksumsClient;
import org.bitrepository.access.getfile.GetFileClient;
import org.bitrepository.access.getfileids.GetFileIDsClient;
import org.bitrepository.bitrepositoryelements.ChecksumDataForFileTYPE;
import org.bitrepository.bitrepositoryelements.ChecksumSpecTYPE;
import org.bitrepository.bitrepositoryelements.ChecksumType;
import org.bitrepository.bitrepositoryelements.FilePart;
import org.bitrepository.client.eventhandler.EventHandler;
import org.bitrepository.client.eventhandler.OperationEvent;
import org.bitrepository.modify.putfile.PutFileClient;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

import static org.bitrepository.common.utils.AllureTestUtils.addDescription;
import static org.bitrepository.common.utils.AllureTestUtils.addStep;

/**
 * Test that collecting integrity information has the desired effect.
 */
public class IntegrityInformationCollectorTest {

    public final static String collectionID = "dummy-collection";
    public final static String fileId = "FILE_ID";

    private final List<OperationEvent> receivedEvents = new ArrayList<>();
    private final EventHandler eventHandler = receivedEvents::add;

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    @Tag("integritytest")
    void testCollectorGetFileIDs() throws Exception {
        addDescription("Tests that the collector calls the GetFileClient");
        addStep("Define variables", "No errors");
        String pillarID = "TEST-PILLAR";
        List<ContributorQuery> contributorQueries = ContributorQueryUtils.createFullContributorQuery(List.of(pillarID));
        String auditTrailInformation = "audit trail for this test";

        addStep("Setup a GetFileIDsClient for test purpose.", "Should be OK.");
        RecordingGetFileIDsClient getFileIDsClient = new RecordingGetFileIDsClient();
        IntegrityInformationCollector collector =
                new DelegatingIntegrityInformationCollector(getFileIDsClient, null, null, null);

        addStep("Call the getFileIDs on the collector.", "Should go directly to the GetFileIDsClient");
        collector.getFileIDs(collectionID, List.of(pillarID), auditTrailInformation, contributorQueries, eventHandler);
        Assertions.assertEquals(
                List.of(new RecordingGetFileIDsClient.Call(collectionID, contributorQueries, null, null, eventHandler)),
                getFileIDsClient.calls);

        addStep("Call the getFileIDs on the collector four times more.",
                "The GetFileIDsClient should have been called 5 times.");
        collector.getFileIDs(collectionID, List.of(pillarID), auditTrailInformation, contributorQueries, null);
        collector.getFileIDs(collectionID, List.of(pillarID), auditTrailInformation, contributorQueries, null);
        collector.getFileIDs(collectionID, List.of(pillarID), auditTrailInformation, contributorQueries, null);
        collector.getFileIDs(collectionID, List.of(pillarID), auditTrailInformation, contributorQueries, null);
        Assertions.assertEquals(5, getFileIDsClient.calls.size());

        Assertions.assertEquals(List.of(), receivedEvents);
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    @Tag("integritytest")
    void testCollectorGetChecksums() throws Exception {
        addDescription("Tests that the collector calls the GetChecksumsClient");
        addStep("Define variables", "No errors");
        String pillarID = "TEST-PILLAR";
        List<ContributorQuery> contributorQueries = ContributorQueryUtils.createFullContributorQuery(
                List.of(pillarID));
        ChecksumSpecTYPE csType = new ChecksumSpecTYPE();
        csType.setChecksumType(ChecksumType.MD5);
        String auditTrailInformation = "audit trail for this test";

        addStep("Setup a GetChecksumsClient for test purpose.", "Should be OK.");
        RecordingGetChecksumsClient getChecksumsClient = new RecordingGetChecksumsClient();
        IntegrityInformationCollector collector = new DelegatingIntegrityInformationCollector(
                null, getChecksumsClient, null, null);

        addStep("Call the getChecksumsClient on the collector.",
                "Should go directly to the GetChecksumsClient");
        collector.getChecksums(collectionID, List.of(pillarID), csType, null, auditTrailInformation,
                contributorQueries, eventHandler);
        Assertions.assertEquals(List.of(new RecordingGetChecksumsClient.Call(collectionID, contributorQueries, null,
                csType, null, eventHandler, auditTrailInformation)), getChecksumsClient.calls);

        addStep("Call the getChecksumsClient on the collector four times more.",
                "The GetChecksumsClient should have been called 5 times.");
        collector.getChecksums(collectionID, List.of(pillarID), csType, null, auditTrailInformation,
                contributorQueries, null);
        collector.getChecksums(collectionID, List.of(pillarID), csType, null, auditTrailInformation,
                contributorQueries, null);
        collector.getChecksums(collectionID, List.of(pillarID), csType, null, auditTrailInformation,
                contributorQueries, null);
        collector.getChecksums(collectionID, List.of(pillarID), csType, null, auditTrailInformation,
                contributorQueries, null);
        Assertions.assertEquals(5, getChecksumsClient.calls.size());

        Assertions.assertEquals(List.of(), receivedEvents);
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    @Tag("integritytest")
    void testCollectorGetFile() throws Exception {
        addDescription("Tests that the collector calls the GetFileClient");
        addStep("Define variables", "No errors");
        String auditTrailInformation = "audit trail for this test";
        URL uploadUrl = new URI("http://localhost:80/dav/test.txt").toURL();

        addStep("Setup a GetFileClient for test purpose.", "Should be OK.");
        RecordingGetFileClient getFileClient = new RecordingGetFileClient();
        IntegrityInformationCollector collector = new DelegatingIntegrityInformationCollector(
                null, null, getFileClient, null);

        addStep("Call the GetFileClient on the collector.", "Should go directly to the GetFileClient");
        collector.getFile(collectionID, fileId, uploadUrl, eventHandler, auditTrailInformation);
        RecordingGetFileClient.Call expectedCall = new RecordingGetFileClient.Call(collectionID, fileId, null,
                uploadUrl, eventHandler, auditTrailInformation);
        Assertions.assertEquals(List.of(expectedCall), getFileClient.calls);

        addStep("Call the GetFileClient on the collector four times more.",
                "The GetFileClient should have been called 5 times.");
        collector.getFile(collectionID, fileId, uploadUrl, eventHandler, auditTrailInformation);
        collector.getFile(collectionID, fileId, uploadUrl, eventHandler, auditTrailInformation);
        collector.getFile(collectionID, fileId, uploadUrl, eventHandler, auditTrailInformation);
        collector.getFile(collectionID, fileId, uploadUrl, eventHandler, auditTrailInformation);
        Assertions.assertEquals(List.of(expectedCall, expectedCall, expectedCall, expectedCall, expectedCall),
                getFileClient.calls);
        Assertions.assertEquals(List.of(), receivedEvents);
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    @Tag("integritytest")
    void testCollectorPutFile() throws Exception {
        addDescription("Tests that the collector calls the PutFileClient");
        addStep("Define variables", "No errors");
        String auditTrailInformation = "audit trail for this test";
        URL uploadUrl = new URI("http://localhost:80/dav/test.txt").toURL();
        ChecksumDataForFileTYPE csForValidation = new ChecksumDataForFileTYPE();

        addStep("Setup a PutFileClient for test purpose.", "Should be OK.");
        RecordingPutFileClient putFileClient = new RecordingPutFileClient();
        IntegrityInformationCollector collector = new DelegatingIntegrityInformationCollector(
                null, null, null, putFileClient);

        addStep("Call the PutFileClient on the collector.", "Should go directly to the PutFileClient");
        collector.putFile(collectionID, fileId, uploadUrl, csForValidation, eventHandler, auditTrailInformation);
        RecordingPutFileClient.Call expectedCall = new RecordingPutFileClient.Call(collectionID, uploadUrl, fileId,
                csForValidation, null, eventHandler, auditTrailInformation);
        Assertions.assertEquals(List.of(expectedCall), putFileClient.calls);

        addStep("Call the PutFileClient on the collector four times more.",
                "The PutFileClient should have been called 5 times.");
        collector.putFile(collectionID, fileId, uploadUrl, csForValidation, eventHandler, auditTrailInformation);
        collector.putFile(collectionID, fileId, uploadUrl, csForValidation, eventHandler, auditTrailInformation);
        collector.putFile(collectionID, fileId, uploadUrl, csForValidation, eventHandler, auditTrailInformation);
        collector.putFile(collectionID, fileId, uploadUrl, csForValidation, eventHandler, auditTrailInformation);
        Assertions.assertEquals(List.of(expectedCall, expectedCall, expectedCall, expectedCall, expectedCall),
                putFileClient.calls);
        Assertions.assertEquals(List.of(), receivedEvents);
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    @Tag("integritytest")
    void testCollectorHandleChecksumClientFailures() throws Exception {
        addDescription("Test that the IntegrityInformationCollector works as a fault-barrier.");
        addStep("Setup variables for the test", "Should be OK");
        String pillarID = "TEST-PILLAR";
        List<ContributorQuery> contributorQueries = ContributorQueryUtils.createFullContributorQuery(
                List.of(pillarID));
        ChecksumSpecTYPE csType = new ChecksumSpecTYPE();
        csType.setChecksumType(ChecksumType.MD5);
        String auditTrailInformation = "audit trail for this test";

        addStep("Setup a failing GetChecksumClient for test purpose.", "Should be OK.");
        RecordingGetChecksumsClient getChecksumsClient = new RecordingGetChecksumsClient();
        getChecksumsClient.failure = new RuntimeException("GetChecksumsClient failure");

        IntegrityInformationCollector collector =
                new DelegatingIntegrityInformationCollector(null, getChecksumsClient, null, null);

        addStep("Verify that the collector does not fail, just because the GetChecksumClient does so",
                "Should not throw an unexpected exception");
        collector.getChecksums(collectionID, List.of(pillarID), csType, null, auditTrailInformation,
                contributorQueries, null);
        Assertions.assertEquals(1, getChecksumsClient.calls.size(), "The failing client should have been called");
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    @Tag("integritytest")
    void testCollectorHandleGetFileIDsClientFailures() throws Exception {
        addDescription("Test that the IntegrityInformationCollector works as a fault-barrier.");
        addStep("Setup variables for the test", "Should be OK");
        String pillarID = "TEST-PILLAR";
        List<ContributorQuery> contributorQueries = ContributorQueryUtils.createFullContributorQuery(
                List.of(pillarID));
        String auditTrailInformation = "audit trail for this test";

        addStep("Setup a DyingGetFileIDsClient for test purpose.", "Should be OK.");
        RecordingGetFileIDsClient getFileIDsClient = new RecordingGetFileIDsClient();
        getFileIDsClient.failure = new RuntimeException("GetFileIDsClient failure");
        IntegrityInformationCollector collector = new DelegatingIntegrityInformationCollector(getFileIDsClient,
                null, null, null);

        addStep("Verify that the collector does not fail, just because the GetChecksumClient does so",
                "Should not throw an unexpected exception");
        collector.getFileIDs(collectionID, List.of(pillarID), auditTrailInformation, contributorQueries, null);
        Assertions.assertEquals(1, getFileIDsClient.calls.size(), "The failing client should have been called");
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    @Tag("integritytest")
    void testCollectorHandleGetFileClientFailures() throws Exception {
        addDescription("Test that the IntegrityInformationCollector works as a fault-barrier.");
        addStep("Define variables", "No errors");
        String auditTrailInformation = "audit trail for this test";
        URL uploadUrl = new URI("http://localhost:80/dav/test.txt").toURL();

        addStep("Setup a GetFileClient for test purpose, and ensure that it throws an error when called.",
                "Should be OK.");
        RecordingGetFileClient getFileClient = new RecordingGetFileClient();
        getFileClient.failure = new RuntimeException("GetFileClient failure");
        IntegrityInformationCollector collector = new DelegatingIntegrityInformationCollector(
                null, null, getFileClient, null);

        addStep("Verify that the collector does not fail, just because the GetFileClient does so",
                "Should not throw an unexpected exception");
        collector.getFile(collectionID, fileId, uploadUrl, eventHandler, auditTrailInformation);
        Assertions.assertEquals(1, getFileClient.calls.size(), "The failing client should have been called");
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    @Tag("integritytest")
    void testCollectorHandlePutFileClientFailures() throws Exception {
        addDescription("Test that the IntegrityInformationCollector works as a fault-barrier.");
        addStep("Define variables", "No errors");
        String auditTrailInformation = "audit trail for this test";
        URL uploadUrl = new URI("http://localhost:80/dav/test.txt").toURL();
        ChecksumDataForFileTYPE csForValidation = new ChecksumDataForFileTYPE();

        addStep("Setup a PutFileClient for test purpose, and ensure that it throws an error when called.",
                "Should be OK.");
        RecordingPutFileClient putFileClient = new RecordingPutFileClient();
        putFileClient.failure = new RuntimeException("PutFileClient failure");
        IntegrityInformationCollector collector = new DelegatingIntegrityInformationCollector(
                null, null, null, putFileClient);

        addStep("Verify that the collector does not fail, just because the PutFileClient does so",
                "Should not throw an unexpected exception");
        collector.putFile(collectionID, fileId, uploadUrl, csForValidation, eventHandler, auditTrailInformation);
        Assertions.assertEquals(1, putFileClient.calls.size(), "The failing client should have been called");
    }

    /**
     * Records each call, then throws {@link #failure} if the test has set one.
     */
    private static final class RecordingGetFileIDsClient implements GetFileIDsClient {
        record Call(String collectionID, List<ContributorQuery> contributorQueries, String fileID,
                    URL addressForResult, EventHandler eventHandler) {
        }

        final List<Call> calls = new ArrayList<>();
        RuntimeException failure;

        @Override
        public void getFileIDs(String collectionID, List<ContributorQuery> contributorQueries, String fileID,
                               URL addressForResult, EventHandler eventHandler) {
            calls.add(new Call(collectionID, contributorQueries, fileID, addressForResult, eventHandler));
            if (failure != null) {
                throw failure;
            }
        }
    }

    /**
     * Records each call, then throws {@link #failure} if the test has set one.
     */
    private static final class RecordingGetChecksumsClient implements GetChecksumsClient {
        record Call(String collectionID, List<ContributorQuery> contributorQueries, String fileID,
                    ChecksumSpecTYPE checksumSpec, URL addressForResult, EventHandler eventHandler,
                    String auditTrailInformation) {
        }

        final List<Call> calls = new ArrayList<>();
        RuntimeException failure;

        @Override
        public void getChecksums(String collectionID, List<ContributorQuery> contributorQueries, String fileID,
                                 ChecksumSpecTYPE checksumSpec, URL addressForResult, EventHandler eventHandler,
                                 String auditTrailInformation) {
            calls.add(new Call(collectionID, contributorQueries, fileID, checksumSpec, addressForResult, eventHandler,
                    auditTrailInformation));
            if (failure != null) {
                throw failure;
            }
        }
    }

    /**
     * Records each call to getFileFromFastestPillar, then throws {@link #failure} if the test has set one.
     */
    private static final class RecordingGetFileClient implements GetFileClient {
        record Call(String collectionID, String fileID, FilePart filePart, URL uploadUrl, EventHandler eventHandler,
                    String auditTrailInformation) {
        }

        final List<Call> calls = new ArrayList<>();
        RuntimeException failure;

        @Override
        public void getFileFromFastestPillar(String collectionID, String fileID, FilePart filePart, URL uploadUrl,
                                             EventHandler eventHandler, String auditTrailInformation) {
            calls.add(new Call(collectionID, fileID, filePart, uploadUrl, eventHandler, auditTrailInformation));
            if (failure != null) {
                throw failure;
            }
        }

        @Override
        public void getFileFromSpecificPillar(String collectionID, String fileID, FilePart filePart, URL uploadUrl,
                                              String pillarID, EventHandler eventHandler,
                                              String auditTrailInformation) {
            throw new UnsupportedOperationException("The collector only gets files from the fastest pillar");
        }
    }

    /**
     * Records each call, then throws {@link #failure} if the test has set one. The file size is not recorded, as the
     * collector does not know it.
     */
    private static final class RecordingPutFileClient implements PutFileClient {
        record Call(String collectionID, URL url, String fileID, ChecksumDataForFileTYPE checksumForValidation,
                    ChecksumSpecTYPE checksumRequestForValidation, EventHandler eventHandler,
                    String auditTrailInformation) {
        }

        final List<Call> calls = new ArrayList<>();
        RuntimeException failure;

        @Override
        public void putFile(String collectionID, URL url, String fileID, long sizeOfFile,
                            ChecksumDataForFileTYPE checksumForValidationAtPillar,
                            ChecksumSpecTYPE checksumRequestsForValidation, EventHandler eventHandler,
                            String auditTrailInformation) {
            calls.add(new Call(collectionID, url, fileID, checksumForValidationAtPillar,
                    checksumRequestsForValidation, eventHandler, auditTrailInformation));
            if (failure != null) {
                throw failure;
            }
        }
    }
}

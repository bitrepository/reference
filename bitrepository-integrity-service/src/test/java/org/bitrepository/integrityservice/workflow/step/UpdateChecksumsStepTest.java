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

import org.apache.commons.codec.DecoderException;
import org.bitrepository.TestGroups;
import org.bitrepository.access.ContributorQuery;
import org.bitrepository.access.getchecksums.conversation.ChecksumsCompletePillarEvent;
import org.bitrepository.bitrepositoryelements.ChecksumDataForChecksumSpecTYPE;
import org.bitrepository.bitrepositoryelements.ChecksumSpecTYPE;
import org.bitrepository.bitrepositoryelements.ChecksumType;
import org.bitrepository.bitrepositoryelements.ResponseCode;
import org.bitrepository.bitrepositoryelements.ResultingChecksums;
import org.bitrepository.client.eventhandler.CompleteEvent;
import org.bitrepository.client.eventhandler.ContributorFailedEvent;
import org.bitrepository.client.eventhandler.IdentificationCompleteEvent;
import org.bitrepository.client.eventhandler.OperationFailedEvent;
import org.bitrepository.common.utils.Base16Utils;
import org.bitrepository.common.utils.CalendarUtils;
import org.bitrepository.common.utils.SettingsUtils;
import org.bitrepository.integrityservice.alerter.RecordingIntegrityAlerter;
import org.bitrepository.integrityservice.cache.IntegrityModel;
import org.bitrepository.integrityservice.collector.ScriptedIntegrityInformationCollector;
import org.bitrepository.integrityservice.workflow.IntegrityContributors;
import org.bitrepository.integrityservice.workflow.step.StubIntegrityModel.AddedChecksums;
import org.bitrepository.service.exception.WorkflowAbortedException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.bitrepository.common.utils.AllureTestUtils.addDescription;
import static org.bitrepository.common.utils.AllureTestUtils.addStep;

public class UpdateChecksumsStepTest extends WorkflowstepTest {
    public static final String TEST_PILLAR_1 = "test-pillar-1";
    public static final String TEST_FILE_1 = "test-file-1";
    public static final String DEFAULT_CHECKSUM = "0123456789";

    private final ScriptedIntegrityInformationCollector collector = new ScriptedIntegrityInformationCollector();
    private final StubIntegrityModel model = new StubIntegrityModel();
    private final RecordingIntegrityAlerter alerter = new RecordingIntegrityAlerter();

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void testPositiveReply() throws WorkflowAbortedException {
        addDescription("Test the step for updating the checksums can handle COMPLETE operation event.");
        collector.checksumsResponder = (call, eventHandler) -> {
            eventHandler.handleEvent(new ChecksumsCompletePillarEvent(TEST_PILLAR_1, TEST_COLLECTION,
                    createResultingChecksums(DEFAULT_CHECKSUM), createChecksumSpecTYPE(), false));
            eventHandler.handleEvent(new CompleteEvent(TEST_COLLECTION, null));
        };
        IntegrityContributors integrityContributors = new IntegrityContributors(List.of(TEST_PILLAR_1), 1);

        UpdateChecksumsStep step = new IncrementalUpdateChecksumsStep(collector, model, alerter, createChecksumSpecTYPE(),
                settings, TEST_COLLECTION, integrityContributors);
        step.performStep();
        Assertions.assertEquals(1, collector.checksumsCalls.size());
        Assertions.assertEquals(TEST_COLLECTION, collector.checksumsCalls.getFirst().collectionID());
        Assertions.assertEquals(List.of(), alerter.alerts);
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void testAbortWorkflowWhenNegativeReply() {
        addDescription("Test the step for updating the checksums will abort the workflow in case "
               + "of FAILURE operation event and AbortOnFailedContributor = true .");
        collector.checksumsResponder = (call, eventHandler) -> {
            eventHandler.handleEvent(new ContributorFailedEvent(TEST_PILLAR_1, TEST_COLLECTION, ResponseCode.FAILURE));
            eventHandler.handleEvent(new OperationFailedEvent(TEST_COLLECTION, "Problem encountered", null));
        };
        // A single failure marks the pillar as failed.
        IntegrityContributors integrityContributors = new IntegrityContributors(List.of(TEST_PILLAR_1), 1);

        settings.getReferenceSettings().getIntegrityServiceSettings().setAbortOnFailedContributor(true);
        UpdateChecksumsStep step = new IncrementalUpdateChecksumsStep(collector, model, alerter, createChecksumSpecTYPE(),
                settings, TEST_COLLECTION, integrityContributors);

        Assertions.assertThrows(WorkflowAbortedException.class, step::performStep);
        Assertions.assertEquals(1, collector.checksumsCalls.size());
        Assertions.assertEquals(Set.of(TEST_PILLAR_1), integrityContributors.getFailedContributors());
        assertOneIntegrityFailedAlert();
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void testRetryCollectionWhenNegativeReply() throws WorkflowAbortedException {
        addDescription("Test the step for updating the file ids will retry on a FAILED event");

        final ResultingChecksums resultingChecksums = createResultingChecksums(DEFAULT_CHECKSUM, TEST_FILE_1);
        collector.checksumsResponder = (call, eventHandler) -> {
            if (call == 1) {
                eventHandler.handleEvent(new ContributorFailedEvent(TEST_PILLAR_1, TEST_COLLECTION, ResponseCode.FAILURE));
                eventHandler.handleEvent(new OperationFailedEvent(TEST_COLLECTION, "Problem encountered", null));
            } else {
                eventHandler.handleEvent(new IdentificationCompleteEvent(TEST_COLLECTION, List.of(TEST_PILLAR_1)));
                eventHandler.handleEvent(new ChecksumsCompletePillarEvent(TEST_PILLAR_1, TEST_COLLECTION,
                        resultingChecksums, createChecksumSpecTYPE(), false));
                eventHandler.handleEvent(new CompleteEvent(TEST_COLLECTION, null));
            }
        };
        // A single failure leaves the pillar active, so the step collects from it again.
        IntegrityContributors integrityContributors = new IntegrityContributors(List.of(TEST_PILLAR_1), 2);

        UpdateChecksumsStep step = new IncrementalUpdateChecksumsStep(collector, model, alerter, createChecksumSpecTYPE(),
                settings, TEST_COLLECTION, integrityContributors);
        step.performStep();
        Assertions.assertEquals(2, collector.checksumsCalls.size());
        Assertions.assertEquals(
                List.of(new AddedChecksums(resultingChecksums.getChecksumDataItems(), TEST_PILLAR_1, TEST_COLLECTION)),
                model.addedChecksums);
        Assertions.assertEquals(List.of(), alerter.alerts);
        Assertions.assertEquals(Set.of(TEST_PILLAR_1), integrityContributors.getFinishedContributors());
        Assertions.assertEquals(Set.of(), integrityContributors.getFailedContributors());
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void testContinueWorkflowNegativeReply() throws WorkflowAbortedException {
        addDescription("Test the step for updating the checksums will continue the workflow in case "
                + "of FAILURE operation event and AbortOnFailedContributor = false .");
        collector.checksumsResponder = (call, eventHandler) -> {
            eventHandler.handleEvent(new ContributorFailedEvent(TEST_PILLAR_1, TEST_COLLECTION, ResponseCode.FAILURE));
            eventHandler.handleEvent(new OperationFailedEvent(TEST_COLLECTION, "Problem encountered", null));
        };
        // A single failure marks the pillar as failed.
        IntegrityContributors integrityContributors = new IntegrityContributors(List.of(TEST_PILLAR_1), 1);

        settings.getReferenceSettings().getIntegrityServiceSettings().setAbortOnFailedContributor(false);
        UpdateChecksumsStep step = new IncrementalUpdateChecksumsStep(collector, model, alerter, createChecksumSpecTYPE(),
                settings, TEST_COLLECTION, integrityContributors);
        step.performStep();

        Assertions.assertEquals(Set.of(TEST_PILLAR_1), integrityContributors.getFailedContributors());
        Assertions.assertEquals(1, collector.checksumsCalls.size());
        assertOneIntegrityFailedAlert();
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void testIngestOfResults() throws WorkflowAbortedException {
        addDescription("Test the step for updating the checksums delivers the results to the integrity model.");
        final ResultingChecksums resultingChecksums = createResultingChecksums(DEFAULT_CHECKSUM, TEST_FILE_1);
        collector.checksumsResponder = (call, eventHandler) -> {
            eventHandler.handleEvent(new IdentificationCompleteEvent(TEST_COLLECTION, List.of(TEST_PILLAR_1)));
            eventHandler.handleEvent(new ChecksumsCompletePillarEvent(TEST_PILLAR_1, TEST_COLLECTION,
                      resultingChecksums, createChecksumSpecTYPE(), false));
            eventHandler.handleEvent(new CompleteEvent(TEST_COLLECTION, null));
        };
        IntegrityContributors integrityContributors = new IntegrityContributors(List.of(TEST_PILLAR_1), 1);

        UpdateChecksumsStep step = new IncrementalUpdateChecksumsStep(collector, model, alerter, createChecksumSpecTYPE(),
                settings, TEST_COLLECTION, integrityContributors);
        step.performStep();
        Assertions.assertEquals(1, collector.checksumsCalls.size());
        Assertions.assertEquals(
                List.of(new AddedChecksums(resultingChecksums.getChecksumDataItems(), TEST_PILLAR_1, TEST_COLLECTION)),
                model.addedChecksums);
        Assertions.assertEquals(List.of(), alerter.alerts);
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void testCallForChangingChecksumStates() throws WorkflowAbortedException {
        addDescription("Test the step for updating the checksums delivers the results to the integrity model.");
        final ResultingChecksums resultingChecksums = createResultingChecksums(DEFAULT_CHECKSUM, TEST_FILE_1);
        collector.checksumsResponder = (call, eventHandler) -> {
            eventHandler.handleEvent(new IdentificationCompleteEvent(TEST_COLLECTION, List.of(TEST_PILLAR_1)));
            eventHandler.handleEvent(new ChecksumsCompletePillarEvent(TEST_PILLAR_1, TEST_COLLECTION,
                      resultingChecksums, createChecksumSpecTYPE(), false));
            eventHandler.handleEvent(new CompleteEvent(TEST_COLLECTION, null));
        };
        IntegrityContributors integrityContributors = new IntegrityContributors(List.of(TEST_PILLAR_1), 1);

        UpdateChecksumsStep step = new FullUpdateChecksumsStep(collector, model, alerter, createChecksumSpecTYPE(),
                settings, TEST_COLLECTION, integrityContributors);
        step.performStep();
        Assertions.assertEquals(1, collector.checksumsCalls.size());
        Assertions.assertEquals(List.of(TEST_COLLECTION), model.checksumCollectionResets);
        Assertions.assertEquals(
                List.of(new AddedChecksums(resultingChecksums.getChecksumDataItems(), TEST_PILLAR_1, TEST_COLLECTION)),
                model.addedChecksums);
        Assertions.assertEquals(List.of(), alerter.alerts);
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void testPartialResults() throws WorkflowAbortedException {
        addDescription("Test that the number of partial is used for generating more than one request.");
        final ResultingChecksums resultingChecksums = createResultingChecksums(DEFAULT_CHECKSUM, TEST_FILE_1);

        addStep("Setup the collector to generate a isPartialResult=true event the first time and a " +
                        "isPartialResult=false the second time",
                "The collectors getFileIDs should be called 2 time. The same goes for the 'models' addFileIDs");
        collector.checksumsResponder = (call, eventHandler) -> {
            eventHandler.handleEvent(new IdentificationCompleteEvent(TEST_COLLECTION, List.of(TEST_PILLAR_1)));
            eventHandler.handleEvent(new ChecksumsCompletePillarEvent(TEST_PILLAR_1, TEST_COLLECTION,
                    resultingChecksums, createChecksumSpecTYPE(), call == 1));
            eventHandler.handleEvent(new CompleteEvent(TEST_COLLECTION, null));
        };
        IntegrityContributors integrityContributors = new IntegrityContributors(List.of(TEST_PILLAR_1), 1);

        UpdateChecksumsStep step = new IncrementalUpdateChecksumsStep(collector, model, alerter, createChecksumSpecTYPE(),
                settings, TEST_COLLECTION, integrityContributors);

        step.performStep();
        AddedChecksums page = new AddedChecksums(resultingChecksums.getChecksumDataItems(), TEST_PILLAR_1,
                TEST_COLLECTION);
        Assertions.assertEquals(List.of(page, page), model.addedChecksums);
        Assertions.assertEquals(2, collector.checksumsCalls.size());
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void testFullChecksumCollection() throws WorkflowAbortedException {
        addDescription("Test that the full list of checksums is requested.");

        collector.checksumsResponder = (call, eventHandler) -> {
            eventHandler.handleEvent(new ChecksumsCompletePillarEvent(TEST_PILLAR_1, TEST_COLLECTION,
                    createResultingChecksums(DEFAULT_CHECKSUM), createChecksumSpecTYPE(), false));
            eventHandler.handleEvent(new CompleteEvent(TEST_COLLECTION, null));
        };
        model.newestChecksumEntries.put(TEST_PILLAR_1, Instant.MIN);
        IntegrityContributors integrityContributors = new IntegrityContributors(List.of(TEST_PILLAR_1), 1);

        UpdateChecksumsStep step = new FullUpdateChecksumsStep(collector, model, alerter, createChecksumSpecTYPE(),
                settings, TEST_COLLECTION, integrityContributors);
        step.performStep();

        List<ContributorQuery> expectedContributorQueries =
                makeFullQueries(settings.getRepositorySettings().getCollections().getCollection().getFirst().getPillarIDs().getPillarID());

        Assertions.assertEquals(1, collector.checksumsCalls.size());
        Assertions.assertEquals(TEST_COLLECTION, collector.checksumsCalls.getFirst().collectionID());
        Assertions.assertEquals(expectedContributorQueries, collector.checksumsCalls.getFirst().queries());
        Assertions.assertEquals(List.of(), alerter.alerts);
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void testIncrementalChecksumCollection() throws WorkflowAbortedException {
        addDescription("Test that only the list of new checksums is requested.");

        collector.checksumsResponder = (call, eventHandler) -> {
            eventHandler.handleEvent(new ChecksumsCompletePillarEvent(TEST_PILLAR_1, TEST_COLLECTION,
                    createResultingChecksums(DEFAULT_CHECKSUM), createChecksumSpecTYPE(), false));
            eventHandler.handleEvent(new CompleteEvent(TEST_COLLECTION, null));
        };
        IntegrityContributors integrityContributors = new IntegrityContributors(List.of(TEST_PILLAR_1), 1);

        UpdateChecksumsStep step = new IncrementalUpdateChecksumsStep(collector, model, alerter, createChecksumSpecTYPE(),
                settings, TEST_COLLECTION, integrityContributors);
        step.performStep();

        List<ContributorQuery> expectedContributorQueries =
                makeQueries(settings.getRepositorySettings().getCollections().getCollection().getFirst().getPillarIDs().getPillarID(), model);

        Assertions.assertEquals(1, collector.checksumsCalls.size());
        Assertions.assertEquals(TEST_COLLECTION, collector.checksumsCalls.getFirst().collectionID());
        Assertions.assertEquals(expectedContributorQueries, collector.checksumsCalls.getFirst().queries());
        Assertions.assertEquals(List.of(), alerter.alerts);
    }

    private void assertOneIntegrityFailedAlert() {
        Assertions.assertEquals(List.of(RecordingIntegrityAlerter.Kind.INTEGRITY_FAILED),
                alerter.alerts.stream().map(RecordingIntegrityAlerter.Alert::kind).toList());
        Assertions.assertEquals(TEST_COLLECTION, alerter.alerts.getFirst().collectionID());
    }

    private List<ContributorQuery> makeFullQueries(List<String> pillars) {
        List<ContributorQuery> res = new ArrayList<>();
        for (String pillar : pillars) {
            Instant latestChecksumDate = Instant.MIN;
            res.add(new ContributorQuery(pillar, latestChecksumDate, null, SettingsUtils.DEFAULT_MAX_CLIENT_PAGE_SIZE));
        }

        return res;
    }

    private List<ContributorQuery> makeQueries(List<String> pillars, IntegrityModel store) {
        List<ContributorQuery> res = new ArrayList<>();
        for (String pillar : pillars) {
            Instant latestChecksumDate = store.getDateForNewestChecksumEntryForPillarInstant(pillar, TEST_COLLECTION);
            res.add(new ContributorQuery(pillar, latestChecksumDate, null, SettingsUtils.DEFAULT_MAX_CLIENT_PAGE_SIZE));
        }

        return res;
    }


    private ResultingChecksums createResultingChecksums(String checksum, String... fileIDs) {
        ResultingChecksums res = new ResultingChecksums();
        res.getChecksumDataItems().addAll(createChecksumData(checksum, fileIDs));
        return res;
    }

    private List<ChecksumDataForChecksumSpecTYPE> createChecksumData(String checksum, String... fileIDs) {
        List<ChecksumDataForChecksumSpecTYPE> res = new ArrayList<>();
        for (String fileID : fileIDs) {
            ChecksumDataForChecksumSpecTYPE csData = new ChecksumDataForChecksumSpecTYPE();
            csData.setCalculationTimestamp(CalendarUtils.getXmlGregorianCalendar(Instant.now()));
            try {
                csData.setChecksumValue(Base16Utils.encodeBase16(checksum));
            } catch (DecoderException e) {
                System.err.println(e.getMessage());
            }
            csData.setFileID(fileID);
            res.add(csData);
        }
        return res;
    }

    private ChecksumSpecTYPE createChecksumSpecTYPE() {
        ChecksumSpecTYPE res = new ChecksumSpecTYPE();
        res.setChecksumType(ChecksumType.MD5);
        return res;
    }
}

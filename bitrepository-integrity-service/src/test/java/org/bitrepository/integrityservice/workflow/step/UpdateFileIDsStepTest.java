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
import org.bitrepository.access.ContributorQuery;
import org.bitrepository.access.getfileids.conversation.FileIDsCompletePillarEvent;
import org.bitrepository.bitrepositoryelements.FileIDsData;
import org.bitrepository.bitrepositoryelements.FileIDsData.FileIDsDataItems;
import org.bitrepository.bitrepositoryelements.FileIDsDataItem;
import org.bitrepository.bitrepositoryelements.ResponseCode;
import org.bitrepository.bitrepositoryelements.ResultingFileIDs;
import org.bitrepository.client.eventhandler.CompleteEvent;
import org.bitrepository.client.eventhandler.ContributorFailedEvent;
import org.bitrepository.client.eventhandler.IdentificationCompleteEvent;
import org.bitrepository.client.eventhandler.OperationFailedEvent;
import org.bitrepository.common.utils.CalendarUtils;
import org.bitrepository.common.utils.SettingsUtils;
import org.bitrepository.integrityservice.alerter.RecordingIntegrityAlerter;
import org.bitrepository.integrityservice.collector.ScriptedIntegrityInformationCollector;
import org.bitrepository.integrityservice.workflow.IntegrityContributors;
import org.bitrepository.integrityservice.workflow.step.StubIntegrityModel.AddedFileIDs;
import org.bitrepository.service.exception.WorkflowAbortedException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import static org.bitrepository.common.utils.AllureTestUtils.addDescription;
import static org.bitrepository.common.utils.AllureTestUtils.addStep;

public class UpdateFileIDsStepTest extends WorkflowstepTest {
    public static final String TEST_PILLAR_1 = "test-pillar-1";
    public static final String TEST_FILE_1 = "test-file-1";

    private final ScriptedIntegrityInformationCollector collector = new ScriptedIntegrityInformationCollector();
    private final StubIntegrityModel model = new StubIntegrityModel();
    private final RecordingIntegrityAlerter alerter = new RecordingIntegrityAlerter();

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void testPositiveReply() throws WorkflowAbortedException {
        addDescription("Test the step for updating the file ids can handle COMPLETE operation event.");
        collector.fileIDsResponder = (call, eventHandler) -> {
            eventHandler.handleEvent(new FileIDsCompletePillarEvent(
                    TEST_PILLAR_1, TEST_COLLECTION, createResultingFileIDs(), false));
            eventHandler.handleEvent(new CompleteEvent(TEST_COLLECTION, null));
        };
        IntegrityContributors integrityContributors = new IntegrityContributors(List.of(TEST_PILLAR_1), 1);

        UpdateFileIDsStep step = new FullUpdateFileIDsStep(collector, model, alerter, settings, TEST_COLLECTION,
                integrityContributors);
        step.performStep();
        Assertions.assertEquals(1, collector.fileIDsCalls.size());
        Assertions.assertEquals(TEST_COLLECTION, collector.fileIDsCalls.getFirst().collectionID());
        Assertions.assertEquals(List.of(), alerter.alerts);
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void testQueryIsCreatedForEachActivePillarFromItsNewestFileEntry() throws WorkflowAbortedException {
        addDescription("Test that the step queries every active pillar, each starting from its own newest file entry.");
        String testPillar2 = "test-pillar-2";
        Instant newestEntryPillar1 = Instant.ofEpochMilli(1_000_000L);
        Instant newestEntryPillar2 = Instant.ofEpochMilli(2_000_000L);
        model.newestFileEntries.put(TEST_PILLAR_1, newestEntryPillar1);
        model.newestFileEntries.put(testPillar2, newestEntryPillar2);
        collector.fileIDsResponder = (call, eventHandler) -> {
            for (String pillar : List.of(TEST_PILLAR_1, testPillar2)) {
                eventHandler.handleEvent(new FileIDsCompletePillarEvent(
                        pillar, TEST_COLLECTION, createResultingFileIDs(), false));
            }
            eventHandler.handleEvent(new CompleteEvent(TEST_COLLECTION, null));
        };
        IntegrityContributors integrityContributors =
                new IntegrityContributors(List.of(TEST_PILLAR_1, testPillar2), 1);

        UpdateFileIDsStep step = new FullUpdateFileIDsStep(collector, model, alerter, settings, TEST_COLLECTION,
                integrityContributors);
        step.performStep();

        Assertions.assertEquals(1, collector.fileIDsCalls.size());
        Assertions.assertEquals(TEST_COLLECTION, collector.fileIDsCalls.getFirst().collectionID());
        Integer pageSize = SettingsUtils.getMaxClientPageSize();
        Assertions.assertEquals(List.of(
                new ContributorQuery(TEST_PILLAR_1, newestEntryPillar1, null, pageSize),
                new ContributorQuery(testPillar2, newestEntryPillar2, null, pageSize)
        ), sortedByPillar(collector.fileIDsCalls.getFirst().queries()));
    }

    private static List<ContributorQuery> sortedByPillar(List<ContributorQuery> queries) {
        return queries.stream().sorted(Comparator.comparing(ContributorQuery::getComponentID)).toList();
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void testAbortWorkflowWhenNegativeReply() {
        addDescription("Test the step for updating the file ids will throw an WorkflowAbortedException"
                + "when AbortOnFailedContributor is set to true and a FAILED event is received.");
        collector.fileIDsResponder = (call, eventHandler) -> {
            eventHandler.handleEvent(new ContributorFailedEvent(TEST_PILLAR_1, TEST_COLLECTION, ResponseCode.FAILURE));
            eventHandler.handleEvent(new OperationFailedEvent(TEST_COLLECTION, "Operation failed", null));
        };
        // A single failure marks the pillar as failed.
        IntegrityContributors integrityContributors = new IntegrityContributors(List.of(TEST_PILLAR_1), 1);

        settings.getReferenceSettings().getIntegrityServiceSettings().setAbortOnFailedContributor(true);
        UpdateFileIDsStep step = new FullUpdateFileIDsStep(collector, model, alerter, settings, TEST_COLLECTION,
                integrityContributors);

        Assertions.assertThrows(WorkflowAbortedException.class, step::performStep);
        Assertions.assertEquals(1, collector.fileIDsCalls.size());
        Assertions.assertEquals(Set.of(TEST_PILLAR_1), integrityContributors.getFailedContributors());
        assertOneIntegrityFailedAlert();
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void testRetryCollectionWhenNegativeReply() throws WorkflowAbortedException {
        addDescription("Test the step for updating the file ids will retry on a FAILED event");
        final ResultingFileIDs resultingFileIDs = createResultingFileIDs(TEST_FILE_1);
        collector.fileIDsResponder = (call, eventHandler) -> {
            if (call == 1) {
                eventHandler.handleEvent(new ContributorFailedEvent(TEST_PILLAR_1, TEST_COLLECTION, ResponseCode.FAILURE));
                eventHandler.handleEvent(new OperationFailedEvent(TEST_COLLECTION, "Operation failed", null));
            } else {
                eventHandler.handleEvent(new IdentificationCompleteEvent(TEST_COLLECTION, List.of(TEST_PILLAR_1)));
                eventHandler.handleEvent(new FileIDsCompletePillarEvent(
                        TEST_PILLAR_1, TEST_COLLECTION, resultingFileIDs, false));
                eventHandler.handleEvent(new CompleteEvent(TEST_COLLECTION, null));
            }
        };
        // A single failure leaves the pillar active, so the step collects from it again.
        IntegrityContributors integrityContributors = new IntegrityContributors(List.of(TEST_PILLAR_1), 2);

        settings.getReferenceSettings().getIntegrityServiceSettings().setAbortOnFailedContributor(true);
        UpdateFileIDsStep step = new FullUpdateFileIDsStep(collector, model, alerter, settings, TEST_COLLECTION,
                integrityContributors);

        step.performStep();

        Assertions.assertEquals(2, collector.fileIDsCalls.size());
        Assertions.assertEquals(Set.of(TEST_PILLAR_1), integrityContributors.getFinishedContributors());
        Assertions.assertEquals(Set.of(), integrityContributors.getFailedContributors());
        Assertions.assertEquals(List.of(), alerter.alerts);
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void testContinueWorkflowWhenNegativeReply() throws WorkflowAbortedException {
        addDescription("Test the step for updating the file ids will continue when getting an FAILED operation event"
                + " when AbortOnFailedContributor is set to false");
        collector.fileIDsResponder = (call, eventHandler) -> {
            eventHandler.handleEvent(new ContributorFailedEvent(TEST_PILLAR_1, TEST_COLLECTION, ResponseCode.FAILURE));
            eventHandler.handleEvent(new OperationFailedEvent(TEST_COLLECTION, "Operation failed", null));
        };
        // A single failure marks the pillar as failed.
        IntegrityContributors integrityContributors = new IntegrityContributors(List.of(TEST_PILLAR_1), 1);

        settings.getReferenceSettings().getIntegrityServiceSettings().setAbortOnFailedContributor(false);
        UpdateFileIDsStep step = new FullUpdateFileIDsStep(collector, model, alerter, settings, TEST_COLLECTION,
                integrityContributors);

        step.performStep();
        Assertions.assertEquals(1, collector.fileIDsCalls.size());
        Assertions.assertEquals(Set.of(TEST_PILLAR_1), integrityContributors.getFailedContributors());
        assertOneIntegrityFailedAlert();
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void testIngestOfResults() throws WorkflowAbortedException {
        addDescription("Test the step for updating the file ids can ingest the data correctly into the store.");
        final ResultingFileIDs resultingFileIDs = createResultingFileIDs(TEST_FILE_1);
        collector.fileIDsResponder = (call, eventHandler) -> {
            eventHandler.handleEvent(new IdentificationCompleteEvent(TEST_COLLECTION, List.of(TEST_PILLAR_1)));
            eventHandler.handleEvent(new FileIDsCompletePillarEvent(
                    TEST_PILLAR_1, TEST_COLLECTION, resultingFileIDs, false));
            eventHandler.handleEvent(new CompleteEvent(TEST_COLLECTION, null));
        };
        IntegrityContributors integrityContributors = new IntegrityContributors(List.of(TEST_PILLAR_1), 1);

        UpdateFileIDsStep step = new FullUpdateFileIDsStep(collector, model, alerter, settings, TEST_COLLECTION,
                integrityContributors);
        step.performStep();
        Assertions.assertEquals(
                List.of(new AddedFileIDs(resultingFileIDs.getFileIDsData(), TEST_PILLAR_1, TEST_COLLECTION)),
                model.addedFileIDs);
        Assertions.assertEquals(Set.of(TEST_PILLAR_1), integrityContributors.getFinishedContributors());
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void testPartialResults() throws WorkflowAbortedException {
        addDescription("Test that the number of partial is used for generating more than one request.");
        final ResultingFileIDs resultingFileIDs = createResultingFileIDs(TEST_FILE_1);

        addStep("Setup the collector to generate a isPartialResult=true event the first time and a " +
                "isPartialResult=false the second time",
                "The collectors getFileIDs should be called 2 time. The same goes for the 'models' addFileIDs");
        collector.fileIDsResponder = (call, eventHandler) -> {
            eventHandler.handleEvent(new IdentificationCompleteEvent(TEST_COLLECTION, List.of(TEST_PILLAR_1)));
            eventHandler.handleEvent(
                    new FileIDsCompletePillarEvent(TEST_PILLAR_1, TEST_COLLECTION, resultingFileIDs, call == 1));
            eventHandler.handleEvent(new CompleteEvent(TEST_COLLECTION, null));
        };
        IntegrityContributors integrityContributors = new IntegrityContributors(List.of(TEST_PILLAR_1), 1);

        UpdateFileIDsStep step = new FullUpdateFileIDsStep(collector, model, alerter, settings, TEST_COLLECTION,
                integrityContributors);

        step.performStep();
        AddedFileIDs page = new AddedFileIDs(resultingFileIDs.getFileIDsData(), TEST_PILLAR_1, TEST_COLLECTION);
        Assertions.assertEquals(List.of(page, page), model.addedFileIDs);
        Assertions.assertEquals(Set.of(TEST_PILLAR_1), integrityContributors.getFinishedContributors());
        Assertions.assertEquals(2, collector.fileIDsCalls.size());
    }

    private void assertOneIntegrityFailedAlert() {
        Assertions.assertEquals(List.of(RecordingIntegrityAlerter.Kind.INTEGRITY_FAILED),
                alerter.alerts.stream().map(RecordingIntegrityAlerter.Alert::kind).toList());
        Assertions.assertEquals(TEST_COLLECTION, alerter.alerts.getFirst().collectionID());
    }

    private ResultingFileIDs createResultingFileIDs(String ... fileIDs) {
        ResultingFileIDs res = new ResultingFileIDs();
        res.setFileIDsData(getFileIDsData(fileIDs));
        return res;
    }

    private FileIDsData getFileIDsData(String... fileIDs) {
        FileIDsData res = new FileIDsData();
        FileIDsDataItems items = new FileIDsDataItems();

        for(String fileID : fileIDs) {
            FileIDsDataItem dataItem = new FileIDsDataItem();
            dataItem.setFileID(fileID);
            dataItem.setFileSize(BigInteger.valueOf(items.getFileIDsDataItem().size() + 1));
            dataItem.setLastModificationTime(CalendarUtils.getNow());
            items.getFileIDsDataItem().add(dataItem);
        }

        res.setFileIDsDataItems(items);
        return res;
    }
}

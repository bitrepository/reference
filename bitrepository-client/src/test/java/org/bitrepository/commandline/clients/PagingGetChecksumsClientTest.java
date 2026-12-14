/*
 * #%L
 * Bitrepository Access
 * %%
 * Copyright (C) 2010 - 2026 Royal Danish Library and The State Archives, Denmark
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
package org.bitrepository.commandline.clients;

import org.bitrepository.TestGroups;
import org.bitrepository.access.ContributorQuery;
import org.bitrepository.access.getchecksums.GetChecksumsClient;
import org.bitrepository.access.getchecksums.conversation.ChecksumsCompletePillarEvent;
import org.bitrepository.bitrepositoryelements.ChecksumDataForChecksumSpecTYPE;
import org.bitrepository.bitrepositoryelements.ChecksumSpecTYPE;
import org.bitrepository.bitrepositoryelements.ChecksumType;
import org.bitrepository.bitrepositoryelements.ResultingChecksums;
import org.bitrepository.client.eventhandler.CompleteEvent;
import org.bitrepository.client.eventhandler.EventHandler;
import org.bitrepository.commandline.output.DefaultOutputHandler;
import org.bitrepository.commandline.outputformatter.GetChecksumsOutputFormatter;
import org.bitrepository.commandline.resultmodel.ChecksumResult;
import org.bitrepository.common.utils.CalendarUtils;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.net.URL;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PagingGetChecksumsClientTest {
    private static final String COLLECTION_ID = "collection";
    private static final int PAGE_SIZE = 5;

    private final ScriptedGetChecksumsClient client = new ScriptedGetChecksumsClient();
    private final PagingGetChecksumsClient pagingClient = new PagingGetChecksumsClient(client, Duration.ofSeconds(1),
            PAGE_SIZE, new NoOutputFormatter(), new DefaultOutputHandler(getClass()));
    private final ChecksumSpecTYPE checksumSpec = new ChecksumSpecTYPE();

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void followUpQueriesOnlyCoverPillarsWithPartialResultsAndStartAfterTheirLatestChecksum() {
        checksumSpec.setChecksumType(ChecksumType.MD5);
        Instant latestChecksum = Instant.parse("2024-01-02T03:04:05Z");
        client.responder = (call, eventHandler) -> {
            if (call == 1) {
                eventHandler.handleEvent(new ChecksumsCompletePillarEvent("pillar1", COLLECTION_ID,
                        checksums("file1", latestChecksum), checksumSpec, true));
                eventHandler.handleEvent(new ChecksumsCompletePillarEvent("pillar2", COLLECTION_ID,
                        checksums("file1", Instant.EPOCH.plusSeconds(10)), checksumSpec, false));
            }
            eventHandler.handleEvent(new CompleteEvent(COLLECTION_ID, null));
        };

        boolean result = pagingClient.getChecksums(COLLECTION_ID, "file1", List.of("pillar1", "pillar2"), checksumSpec);

        assertTrue(result);
        assertEquals(2, client.calls.size());
        for (ScriptedGetChecksumsClient.Call call : client.calls) {
            assertEquals(COLLECTION_ID, call.collectionID());
            assertEquals("file1", call.fileID());
            assertEquals(checksumSpec, call.checksumSpec());
            assertNull(call.addressForResult());
            assertNull(call.auditTrailInformation());
        }
        assertEquals(List.of(
                new ContributorQuery("pillar1", Instant.EPOCH, null, PAGE_SIZE),
                new ContributorQuery("pillar2", Instant.EPOCH, null, PAGE_SIZE)
        ), client.calls.get(0).contributorQueries());
        assertEquals(List.of(
                new ContributorQuery("pillar1", latestChecksum, null, PAGE_SIZE)
        ), client.calls.get(1).contributorQueries());
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void noPillarsMeansNoRequestsTest() {
        assertTrue(pagingClient.getChecksums(COLLECTION_ID, null, List.of(), checksumSpec));

        assertEquals(List.of(), client.calls);
    }

    private ResultingChecksums checksums(String fileID, Instant calculationTimestamp) {
        ChecksumDataForChecksumSpecTYPE item = new ChecksumDataForChecksumSpecTYPE();
        item.setFileID(fileID);
        item.setChecksumValue(new byte[]{0x0a, 0x0b});
        item.setCalculationTimestamp(CalendarUtils.getXmlGregorianCalendar(calculationTimestamp));
        ResultingChecksums result = new ResultingChecksums();
        result.getChecksumDataItems().add(item);
        return result;
    }

    /**
     * Records each call and lets the test's responder send the operation events.
     */
    private static final class ScriptedGetChecksumsClient implements GetChecksumsClient {
        @FunctionalInterface
        interface Responder {
            void respond(int callNumber, EventHandler eventHandler);
        }

        record Call(String collectionID, List<ContributorQuery> contributorQueries, String fileID,
                    ChecksumSpecTYPE checksumSpec, URL addressForResult, String auditTrailInformation) {
        }

        final List<Call> calls = new ArrayList<>();
        Responder responder = (callNumber, eventHandler) -> {
            throw new IllegalStateException("The test has not set a responder");
        };

        @Override
        public void getChecksums(String collectionID, List<ContributorQuery> contributorQueries, String fileID,
                                 ChecksumSpecTYPE checksumSpec, URL addressForResult, EventHandler eventHandler,
                                 String auditTrailInformation) {
            calls.add(new Call(collectionID, contributorQueries, fileID, checksumSpec, addressForResult,
                    auditTrailInformation));
            responder.respond(calls.size(), eventHandler);
        }
    }

    private static final class NoOutputFormatter implements GetChecksumsOutputFormatter {
        @Override
        public void formatHeader() {
        }

        @Override
        public void formatResult(Collection<ChecksumResult> results) {
        }
    }
}

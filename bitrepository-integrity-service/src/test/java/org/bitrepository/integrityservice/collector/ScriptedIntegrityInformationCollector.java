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

import org.bitrepository.access.ContributorQuery;
import org.bitrepository.bitrepositoryelements.ChecksumDataForFileTYPE;
import org.bitrepository.bitrepositoryelements.ChecksumSpecTYPE;
import org.bitrepository.client.eventhandler.EventHandler;

import java.net.URL;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Hand-written collector for testing the integrity workflow steps. Every call is recorded and answered synchronously
 * by the responder the test has set for that operation, which sends the operation events.
 */
public final class ScriptedIntegrityInformationCollector implements IntegrityInformationCollector {
    // A step keeps collecting while it has active contributors, so a responder that never finishes them would hang.
    private static final int MAX_CALLS = 10;

    /**
     * Sends the events of one operation to the step's event handler.
     */
    @FunctionalInterface
    public interface Responder {
        /**
         * @param callNumber   The number of this call of the operation, counting from 1.
         * @param eventHandler The event handler the step passed to the collector.
         */
        void respond(int callNumber, EventHandler eventHandler);
    }

    public record FileIDsCall(String collectionID, Collection<String> pillarIDs, String auditTrailInformation,
                              List<ContributorQuery> queries) {
    }

    public record ChecksumsCall(String collectionID, Collection<String> pillarIDs, ChecksumSpecTYPE checksumType,
                                String fileID, String auditTrailInformation, List<ContributorQuery> queries) {
    }

    public record GetFileCall(String collectionID, String fileID, URL uploadUrl, String auditTrailInformation) {
    }

    public record PutFileCall(String collectionID, String fileID, URL uploadUrl,
                              ChecksumDataForFileTYPE checksumValidationData, String auditTrailInformation) {
    }

    public final List<FileIDsCall> fileIDsCalls = new ArrayList<>();
    public final List<ChecksumsCall> checksumsCalls = new ArrayList<>();
    public final List<GetFileCall> getFileCalls = new ArrayList<>();
    public final List<PutFileCall> putFileCalls = new ArrayList<>();
    public Responder fileIDsResponder = (callNumber, eventHandler) -> {
        throw new IllegalStateException("The test has not set a responder for getFileIDs");
    };
    public Responder checksumsResponder = (callNumber, eventHandler) -> {
        throw new IllegalStateException("The test has not set a responder for getChecksums");
    };
    public Responder getFileResponder = (callNumber, eventHandler) -> {
        throw new IllegalStateException("The test has not set a responder for getFile");
    };
    public Responder putFileResponder = (callNumber, eventHandler) -> {
        throw new IllegalStateException("The test has not set a responder for putFile");
    };

    @Override
    public void getFileIDs(String collectionID, Collection<String> pillarIDs, String auditTrailInformation,
                           List<ContributorQuery> queries, EventHandler eventHandler) {
        fileIDsCalls.add(new FileIDsCall(collectionID, pillarIDs, auditTrailInformation, queries));
        respond(fileIDsResponder, fileIDsCalls.size(), eventHandler);
    }

    @Override
    public void getChecksums(String collectionID, Collection<String> pillarIDs, ChecksumSpecTYPE checksumType,
                             String fileID, String auditTrailInformation, List<ContributorQuery> queries,
                             EventHandler eventHandler) {
        checksumsCalls.add(new ChecksumsCall(collectionID, pillarIDs, checksumType, fileID, auditTrailInformation,
                queries));
        respond(checksumsResponder, checksumsCalls.size(), eventHandler);
    }

    @Override
    public void getFile(String collectionID, String fileId, URL uploadUrl, EventHandler eventHandler,
                        String auditTrailInformation) {
        getFileCalls.add(new GetFileCall(collectionID, fileId, uploadUrl, auditTrailInformation));
        respond(getFileResponder, getFileCalls.size(), eventHandler);
    }

    @Override
    public void putFile(String collectionID, String fileId, URL uploadUrl,
                        ChecksumDataForFileTYPE checksumValidationData, EventHandler eventHandler,
                        String auditTrailInformation) {
        putFileCalls.add(new PutFileCall(collectionID, fileId, uploadUrl, checksumValidationData,
                auditTrailInformation));
        respond(putFileResponder, putFileCalls.size(), eventHandler);
    }

    private static void respond(Responder responder, int callNumber, EventHandler eventHandler) {
        if (callNumber > MAX_CALLS) {
            throw new IllegalStateException("Called " + callNumber + " times; the responder never finishes the "
                    + "contributors");
        }
        responder.respond(callNumber, eventHandler);
    }
}

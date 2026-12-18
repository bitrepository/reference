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

import org.bitrepository.bitrepositoryelements.ChecksumDataForChecksumSpecTYPE;
import org.bitrepository.bitrepositoryelements.FileIDsData;
import org.bitrepository.integrityservice.cache.CollectionStat;
import org.bitrepository.integrityservice.cache.FileInfo;
import org.bitrepository.integrityservice.cache.IntegrityModel;
import org.bitrepository.integrityservice.cache.PillarCollectionMetric;
import org.bitrepository.integrityservice.cache.PillarCollectionStat;
import org.bitrepository.integrityservice.cache.database.IntegrityIssueIterator;
import org.bitrepository.integrityservice.statistics.StatisticsCollector;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Hand-written integrity model for unit testing the workflow steps. Records the results and progress resets the steps
 * deliver, and answers from the maps and lists the test filled in. The collection statistics are those of an empty
 * collection. The other methods are not used by the steps tested with it and fail.
 */
final class StubIntegrityModel implements IntegrityModel {
    record AddedFileIDs(FileIDsData data, String pillarID, String collectionID) {
    }

    record AddedChecksums(List<ChecksumDataForChecksumSpecTYPE> data, String pillarID, String collectionID) {
    }

    final Map<String, Instant> newestFileEntries = new HashMap<>();
    final Map<String, Instant> newestChecksumEntries = new HashMap<>();
    final List<AddedFileIDs> addedFileIDs = new ArrayList<>();
    final List<AddedChecksums> addedChecksums = new ArrayList<>();
    final List<String> fileCollectionResets = new ArrayList<>();
    final List<String> checksumCollectionResets = new ArrayList<>();
    final List<String> filesWithMissingCopies = new ArrayList<>();
    /** Keyed by file ID. */
    final Map<String, Instant> earliestFileInstants = new HashMap<>();
    /** Keyed by file ID. */
    final Map<String, List<FileInfo>> fileInfos = new HashMap<>();

    @Override
    public void addFileIDs(FileIDsData data, String pillarID, String collectionID) {
        addedFileIDs.add(new AddedFileIDs(data, pillarID, collectionID));
    }

    @Override
    public void addChecksums(List<ChecksumDataForChecksumSpecTYPE> data, String pillarID, String collectionID) {
        addedChecksums.add(new AddedChecksums(data, pillarID, collectionID));
    }

    @Override
    public void resetFileCollectionProgress(String collectionID) {
        fileCollectionResets.add(collectionID);
    }

    @Override
    public void resetChecksumCollectionProgress(String collectionID) {
        checksumCollectionResets.add(collectionID);
    }

    @Override
    public Instant getDateForNewestFileEntryForPillarInstant(String pillarID, String collectionID) {
        return newestFileEntries.get(pillarID);
    }

    @Override
    public Instant getDateForNewestChecksumEntryForPillarInstant(String pillarID, String collectionID) {
        return newestChecksumEntries.get(pillarID);
    }

    @Override
    public Collection<FileInfo> getFileInfos(String fileID, String collectionID) {
        return fileInfos.getOrDefault(fileID, List.of());
    }

    @Override
    public long getNumberOfFilesInCollection(String collectionID) {
        return 0;
    }

    @Override
    public IntegrityIssueIterator getFilesOnPillar(String pillarID, long firstIndex, long maxResults,
                                                   String collectionID) {
        throw notStubbed();
    }

    @Override
    public IntegrityIssueIterator findFilesWithMissingCopies(String collectionID, List<String> pillarIDs,
                                                             Long firstIndex, Long maxResults) {
        return new ListIntegrityIssueIterator(filesWithMissingCopies);
    }

    @Override
    public void deleteFileIdEntry(String collectionID, String pillarID, String fileID) {
        throw notStubbed();
    }

    @Override
    public IntegrityIssueIterator findFilesWithMissingChecksum(String collectionID, String pillarID,
                                                               Instant cutoffDate) {
        throw notStubbed();
    }

    @Override
    public IntegrityIssueIterator findChecksumsOlderThan(Instant checksumAgeThreshold, String pillarID,
                                                         String collectionID) {
        throw notStubbed();
    }

    @Override
    public IntegrityIssueIterator findOrphanFiles(String collectionID, String pillarID, Instant cutoffDate) {
        throw notStubbed();
    }

    @Override
    public IntegrityIssueIterator getFilesWithInconsistentChecksums(String collectionID) {
        throw notStubbed();
    }

    @Override
    public Instant getDateForNewestFileEntryForCollectionInstant(String collectionID) {
        return null;
    }

    @Override
    public Long getCollectionFileSize(String collectionID) {
        return 0L;
    }

    @Override
    public Map<String, PillarCollectionMetric> getPillarCollectionMetrics(String collectionID) {
        return Map.of();
    }

    @Override
    public List<CollectionStat> getLatestCollectionStat(String collectionID, int count) {
        throw notStubbed();
    }

    @Override
    public List<PillarCollectionStat> getLatestPillarStats(String collectionID) {
        throw notStubbed();
    }

    @Override
    public void close() {
        throw notStubbed();
    }

    @Override
    public void createStatistics(String collectionID, StatisticsCollector statisticsCollector) {
        throw notStubbed();
    }

    @Override
    public Instant getEarliestFileInstant(String collectionID, String fileID) {
        return earliestFileInstants.get(fileID);
    }

    @Override
    public String getFileIDAtPosition(String collectionID, Long position) {
        throw notStubbed();
    }

    private static UnsupportedOperationException notStubbed() {
        return new UnsupportedOperationException("Not stubbed for the workflow step tests");
    }

    /**
     * Returns the given issues instead of reading them from the database.
     */
    private static final class ListIntegrityIssueIterator extends IntegrityIssueIterator {
        private final Iterator<String> issues;

        ListIntegrityIssueIterator(List<String> issues) {
            super(null);
            this.issues = List.copyOf(issues).iterator();
        }

        @Override
        public String getNextIntegrityIssue() {
            return issues.hasNext() ? issues.next() : null;
        }
    }
}

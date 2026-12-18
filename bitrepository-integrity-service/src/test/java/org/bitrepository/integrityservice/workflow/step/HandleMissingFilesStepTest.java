/*
 * #%L
 * Bitrepository Integrity Service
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
package org.bitrepository.integrityservice.workflow.step;

import org.bitrepository.TestGroups;
import org.bitrepository.integrityservice.cache.FileInfo;
import org.bitrepository.integrityservice.reports.IntegrityReporter;
import org.bitrepository.integrityservice.statistics.StatisticsCollector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HandleMissingFilesStepTest extends WorkflowstepTest {
    private static final String TEST_PILLAR_2 = "test-pillar-2";
    private static final String TEST_FILE = "test-file-1";

    private final StubIntegrityModel model = new StubIntegrityModel();
    private RecordingReporter reporter;
    private StatisticsCollector statisticsCollector;
    private HandleMissingFilesStep step;

    @BeforeEach
    void setupStep() {
        settings.getRepositorySettings().getCollections().getCollection().getFirst().getPillarIDs().getPillarID()
                .add(TEST_PILLAR_2);
        reporter = new RecordingReporter(TEST_COLLECTION);
        statisticsCollector = new StatisticsCollector(TEST_COLLECTION);
        step = new HandleMissingFilesStep(model, reporter, statisticsCollector, Duration.ofHours(1));
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void reportsFileAsMissingOnPillarsWithoutIt() throws Exception {
        whenFileIsMissingSomewhere(Instant.EPOCH, new FileInfo(TEST_FILE, TEST_PILLAR_1));

        step.performStep();

        assertEquals(List.of(new MissingFile(TEST_FILE, TEST_PILLAR_2)), reporter.missingFiles);
        assertEquals(0L, statisticsCollector.getPillarCollectionStat(TEST_PILLAR_1).getMissingFiles());
        assertEquals(1L, statisticsCollector.getPillarCollectionStat(TEST_PILLAR_2).getMissingFiles());
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void reportsFileAsMissingOnAllPillarsWhenNoPillarHasIt() throws Exception {
        whenFileIsMissingSomewhere(Instant.EPOCH);

        step.performStep();

        assertEquals(List.of(new MissingFile(TEST_FILE, TEST_PILLAR_1), new MissingFile(TEST_FILE, TEST_PILLAR_2)),
                reporter.missingFiles);
        assertEquals(1L, statisticsCollector.getPillarCollectionStat(TEST_PILLAR_1).getMissingFiles());
        assertEquals(1L, statisticsCollector.getPillarCollectionStat(TEST_PILLAR_2).getMissingFiles());
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void doesNotReportFilesNewerThanTheGracePeriod() throws Exception {
        whenFileIsMissingSomewhere(Instant.now(), new FileInfo(TEST_FILE, TEST_PILLAR_1));

        step.performStep();

        assertEquals(List.of(), reporter.missingFiles);
        assertEquals(0L, statisticsCollector.getPillarCollectionStat(TEST_PILLAR_2).getMissingFiles());
    }

    private void whenFileIsMissingSomewhere(Instant earliestFileInstant, FileInfo... fileInfos) {
        model.filesWithMissingCopies.add(TEST_FILE);
        model.earliestFileInstants.put(TEST_FILE, earliestFileInstant);
        model.fileInfos.put(TEST_FILE, List.of(fileInfos));
    }

    private record MissingFile(String fileID, String pillarID) {
    }

    /**
     * Records the missing files the step reports. The other reports are not used by the step and fail.
     */
    private static final class RecordingReporter implements IntegrityReporter {
        private final String collectionID;
        final List<MissingFile> missingFiles = new ArrayList<>();

        RecordingReporter(String collectionID) {
            this.collectionID = collectionID;
        }

        @Override
        public String getCollectionID() {
            return collectionID;
        }

        @Override
        public void reportMissingFile(String fileID, String pillarID) {
            missingFiles.add(new MissingFile(fileID, pillarID));
        }

        @Override
        public boolean hasIntegrityIssues() {
            throw notUsed();
        }

        @Override
        public boolean hasReport() {
            throw notUsed();
        }

        @Override
        public File getReportDir() {
            throw notUsed();
        }

        @Override
        public File getReport() {
            throw notUsed();
        }

        @Override
        public void generateReport() {
            throw notUsed();
        }

        @Override
        public String generateSummaryOfReport() {
            throw notUsed();
        }

        @Override
        public void reportDeletedFile(String pillarID, String fileID) {
            throw notUsed();
        }

        @Override
        public void reportChecksumIssue(String fileID, String pillarID) {
            throw notUsed();
        }

        @Override
        public void reportMissingChecksum(String fileID, String pillarID) {
            throw notUsed();
        }

        @Override
        public void reportObsoleteChecksum(String fileID, String pillarID) {
            throw notUsed();
        }

        private static UnsupportedOperationException notUsed() {
            return new UnsupportedOperationException("Not used by HandleMissingFilesStep");
        }
    }
}

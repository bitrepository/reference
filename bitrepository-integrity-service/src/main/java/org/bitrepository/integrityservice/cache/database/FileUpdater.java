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
package org.bitrepository.integrityservice.cache.database;

import org.bitrepository.bitrepositoryelements.FileIDsData.FileIDsDataItems;
import org.bitrepository.bitrepositoryelements.FileIDsDataItem;
import org.bitrepository.common.utils.CalendarUtils;
import org.bitrepository.common.utils.TimeUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;

/**
 * Class to handle the update of fileIDs information in the integrity database.
 * Does this by batching of sql statements for performance.
 * <p>
 * Implementation detail: Postgres will first feature 'upsert' functionality in version 9.5.
 * This means that we currently can't use the functionality, and is forced
 * to use the two call way. I.e. the conditional update, the conditional insert
 */
public class FileUpdater {

    /**
     * SQL for conditional insert of the fileID in the files table.
     * The insert is only performed when the (file_id, collection_key)
     * tuple is not already found in the database
     */
    private final String insertFileInfoSql =
            "INSERT INTO fileinfo (collectionID, pillarID, fileID, filesize, file_timestamp, last_seen_getfileids)" +
                    " (SELECT collectionID, ?, ?, ?, ?, ? FROM collections" +
                    " WHERE collectionID = ? " +
                    " AND NOT EXISTS (" +
                    " SELECT * FROM fileinfo " +
                    " WHERE fileID = ?" +
                    " AND collectionID = ?" +
                    " AND pillarID = ?))";

    private final String updateFileInfoSql = "UPDATE fileinfo " +
                    " SET filesize = ?, file_timestamp = ?, last_seen_getfileids = ?" +
                    " WHERE fileID = ? AND collectionID = ? AND pillarID = ?";

    private final String insertLatestFileTime =
            "INSERT INTO collection_progress (collectionID, pillarID, latest_file_timestamp)" +
                    " (SELECT collectionID, ?, ? FROM collections" +
                    " WHERE collectionID = ? AND NOT EXISTS" +
                    " (SELECT * FROM collection_progress WHERE collectionID = ? AND pillarID = ?))";

    private final String updateLatestFileTime =
            "UPDATE collection_progress SET latest_file_timestamp = ? WHERE collectionID = ? AND pillarID = ?";

    private final Logger log = LoggerFactory.getLogger(getClass());

    private final String collectionID;
    private final String pillar;
    private final Connection conn;
    private PreparedStatement insertFileInfoPS;
    private PreparedStatement updateFileInfoPS;
    private PreparedStatement insertLatestFileTimePS;
    private PreparedStatement updateLatestFileTimePS;

    public FileUpdater(String pillar, Connection dbConnection, String collectionID) {
        this.collectionID = collectionID;
        this.pillar = pillar;
        conn = dbConnection;
    }

    private void init() throws SQLException {
        conn.setAutoCommit(false);
        insertFileInfoPS = conn.prepareStatement(insertFileInfoSql);
        updateFileInfoPS = conn.prepareStatement(updateFileInfoSql);
        insertLatestFileTimePS = conn.prepareStatement(insertLatestFileTime);
        updateLatestFileTimePS = conn.prepareStatement(updateLatestFileTime);
    }

    /**
     * Method to handle the actual update.
     *
     * @param dataItems the FileIDs to update
     */
    public void updateFiles(FileIDsDataItems dataItems) {
        try {
            init();
            log.debug("Initialized fileUpdater");
            try {
                // An empty page has no newest file to record, and Instant.MIN does not fit in epoch millis.
                if (dataItems.getFileIDsDataItem().isEmpty()) {
                    return;
                }
                Instant maxDate = Instant.MIN;
                for (FileIDsDataItem item : dataItems.getFileIDsDataItem()) {
                    updateFileInfo(item);
                    addFileInfo(item);
                    maxDate = TimeUtils.getMaxInstant(maxDate, CalendarUtils.convertFromXMLGregorianCalendarToInstant(item.getLastModificationTime()));
                }
                updateMaxTime(maxDate);
                log.debug("Done building file update batch");
                execute();
                log.debug("Done executing file update batch");
            } finally {
                close();
            }
        } catch (SQLException e) {
            log.error("Failed to update files", e);
        }
    }

    private void addFileInfo(FileIDsDataItem item) throws SQLException {
        Instant now = Instant.now();
        insertFileInfoPS.setString(1, pillar);
        insertFileInfoPS.setString(2, item.getFileID());
        if (item.getFileSize() == null) {
            insertFileInfoPS.setNull(3, Types.BIGINT);
        } else {
            insertFileInfoPS.setLong(3, item.getFileSize().longValue());
        }
        long time = CalendarUtils.convertFromXMLGregorianCalendarToInstant(item.getLastModificationTime()).toEpochMilli();
        insertFileInfoPS.setLong(4, time);
        insertFileInfoPS.setLong(5, now.toEpochMilli());
        insertFileInfoPS.setString(6, collectionID);
        insertFileInfoPS.setString(7, item.getFileID());
        insertFileInfoPS.setString(8, collectionID);
        insertFileInfoPS.setString(9, pillar);
        insertFileInfoPS.addBatch();
    }

    private void updateFileInfo(FileIDsDataItem item) throws SQLException {
        Instant now = Instant.now();
        if (item.getFileSize() == null) {
            updateFileInfoPS.setNull(1, Types.BIGINT);
        } else {
            updateFileInfoPS.setLong(1, item.getFileSize().longValue());
        }
        long time = CalendarUtils.convertFromXMLGregorianCalendarToInstant(item.getLastModificationTime()).toEpochMilli();
        updateFileInfoPS.setLong(2, time);
        updateFileInfoPS.setLong(3, now.toEpochMilli());
        updateFileInfoPS.setString(4, item.getFileID());
        updateFileInfoPS.setString(5, collectionID);
        updateFileInfoPS.setString(6, pillar);
        updateFileInfoPS.addBatch();
    }

    private void updateMaxTime(Instant maxDate) throws SQLException {
        updateLatestFileTimePS.setLong(1, maxDate.toEpochMilli());
        updateLatestFileTimePS.setString(2, collectionID);
        updateLatestFileTimePS.setString(3, pillar);

        insertLatestFileTimePS.setString(1, pillar);
        insertLatestFileTimePS.setLong(2, maxDate.toEpochMilli());
        insertLatestFileTimePS.setString(3, collectionID);
        insertLatestFileTimePS.setString(4, collectionID);
        insertLatestFileTimePS.setString(5, pillar);
    }

    private void execute() throws SQLException {
        updateFileInfoPS.executeBatch();
        insertFileInfoPS.executeBatch();
        updateLatestFileTimePS.execute();
        insertLatestFileTimePS.execute();
        conn.commit();
    }

    private void close() throws SQLException {
        if (updateFileInfoPS != null) {
            updateFileInfoPS.close();
        }
        if (insertFileInfoPS != null) {
            insertFileInfoPS.close();
        }
        if (conn != null) {
            conn.setAutoCommit(true);
            conn.close();
        }
    }

}

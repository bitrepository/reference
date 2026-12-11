package org.bitrepository.pillar.messagehandler;

import org.bitrepository.TestGroups;
import org.bitrepository.bitrepositoryelements.AuditTrailEvent;
import org.bitrepository.bitrepositoryelements.FileAction;
import org.bitrepository.bitrepositoryelements.FilePart;
import org.bitrepository.bitrepositoryelements.ResponseCode;
import org.bitrepository.bitrepositorymessages.GetFileFinalResponse;
import org.bitrepository.bitrepositorymessages.GetFileProgressResponse;
import org.bitrepository.bitrepositorymessages.GetFileRequest;
import org.bitrepository.bitrepositorymessages.MessageResponse;
import org.bitrepository.service.exception.InvalidMessageException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.bitrepository.pillar.messagehandler.MessageHandlerFixture.CLIENT_ID;
import static org.bitrepository.pillar.messagehandler.MessageHandlerFixture.CORRELATION_ID;
import static org.bitrepository.pillar.messagehandler.MessageHandlerFixture.FILE_ID;
import static org.bitrepository.pillar.messagehandler.MessageHandlerFixture.PILLAR_ID;
import static org.bitrepository.pillar.messagehandler.MessageHandlerFixture.assertResponseCode;

class GetFileRequestHandlerTest {
    private static final String FILE_CONTENT = "abcdefgh";

    @TempDir
    Path tempDir;

    private MessageHandlerFixture fixture;
    private StubStorageModel model;
    private String collectionID;
    private GetFileRequestHandler handler;

    @BeforeEach
    void setUp() {
        fixture = new MessageHandlerFixture(tempDir);
        model = fixture.model();
        collectionID = fixture.collectionID();
        handler = new GetFileRequestHandler(fixture.context(), model);
        model.knownFileIDs.add(FILE_ID);
        model.fileContent = FILE_CONTENT.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void uploadsFileAndSendsProgressAndFinalResponse() throws Exception {
        GetFileRequest request = createRequest(fixture.deliveryAddress("delivered"));

        handler.processRequest(request, fixture.messageContext());

        Assertions.assertEquals(FILE_CONTENT, Files.readString(tempDir.resolve("delivered")));
        List<MessageResponse> responses = fixture.dispatchedResponses();
        Assertions.assertEquals(2, responses.size());
        GetFileProgressResponse progress = (GetFileProgressResponse) responses.get(0);
        Assertions.assertEquals(ResponseCode.OPERATION_ACCEPTED_PROGRESS, progress.getResponseInfo().getResponseCode());
        Assertions.assertEquals(BigInteger.valueOf(FILE_CONTENT.length()), progress.getFileSize());
        Assertions.assertEquals(PILLAR_ID, progress.getPillarID());
        GetFileFinalResponse finalResponse = (GetFileFinalResponse) responses.get(1);
        Assertions.assertEquals(ResponseCode.OPERATION_COMPLETED, finalResponse.getResponseInfo().getResponseCode());
        Assertions.assertEquals(FILE_ID, finalResponse.getFileID());
        Assertions.assertEquals(request.getFileAddress(), finalResponse.getFileAddress());
        List<AuditTrailEvent> audits = fixture.auditEvents();
        Assertions.assertEquals(1, audits.size());
        AuditTrailEvent audit = audits.getFirst();
        Assertions.assertEquals(FILE_ID, audit.getFileID());
        Assertions.assertEquals(CLIENT_ID, audit.getActorOnFile());
        Assertions.assertEquals(FileAction.GET_FILE, audit.getActionOnFile());
        Assertions.assertEquals(CORRELATION_ID, audit.getOperationID());
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void uploadsOnlyTheRequestedFilePart() throws Exception {
        GetFileRequest request = createRequest(fixture.deliveryAddress("part"));
        FilePart filePart = new FilePart();
        filePart.setPartOffSet(BigInteger.valueOf(2));
        filePart.setPartLength(BigInteger.valueOf(3));
        request.setFilePart(filePart);

        handler.processRequest(request, fixture.messageContext());

        Assertions.assertEquals("cde", Files.readString(tempDir.resolve("part")));
        GetFileFinalResponse finalResponse = (GetFileFinalResponse) fixture.dispatchedResponses().get(1);
        Assertions.assertEquals(filePart, finalResponse.getFilePart());
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void unknownFileIsRejectedBeforeAnyResponse() {
        model.knownFileIDs.clear();

        InvalidMessageException e = Assertions.assertThrows(InvalidMessageException.class,
                () -> handler.processRequest(createRequest(fixture.deliveryAddress("unused")), fixture.messageContext()));

        assertResponseCode(ResponseCode.FILE_NOT_FOUND_FAILURE, e);
        Assertions.assertEquals(List.of(), fixture.dispatchedResponses());
        Assertions.assertEquals(List.of(), fixture.auditEvents());
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void failedUploadGivesFileTransferFailure() {
        InvalidMessageException e = Assertions.assertThrows(InvalidMessageException.class,
                () -> handler.processRequest(createRequest(fixture.undeliverableAddress()), fixture.messageContext()));

        assertResponseCode(ResponseCode.FILE_TRANSFER_FAILURE, e);
        List<MessageResponse> responses = fixture.dispatchedResponses();
        Assertions.assertEquals(1, responses.size(), "Only the progress response should have been sent");
        Assertions.assertInstanceOf(GetFileProgressResponse.class, responses.get(0));
        Assertions.assertEquals(List.of(), fixture.auditEvents());
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void requestForAnotherPillarIsRejected() {
        GetFileRequest request = createRequest(fixture.deliveryAddress("unused"));
        request.setPillarID("other-pillar");

        Assertions.assertThrows(IllegalArgumentException.class,
                () -> handler.processRequest(request, fixture.messageContext()));
        Assertions.assertEquals(List.of(), fixture.dispatchedResponses());
    }

    @Test
    @Tag(TestGroups.REGRESSIONTEST)
    void failedResponseDescribesTheRequest() {
        GetFileRequest request = createRequest(fixture.deliveryAddress("unused"));

        GetFileFinalResponse response = (GetFileFinalResponse) handler.generateFailedResponse(request);

        Assertions.assertEquals(FILE_ID, response.getFileID());
        Assertions.assertEquals(request.getFileAddress(), response.getFileAddress());
        Assertions.assertEquals(PILLAR_ID, response.getPillarID());
    }

    private GetFileRequest createRequest(String fileAddress) {
        GetFileRequest request = new GetFileRequest();
        request.setCollectionID(collectionID);
        request.setPillarID(PILLAR_ID);
        request.setFileID(FILE_ID);
        request.setFileAddress(fileAddress);
        request.setCorrelationID(CORRELATION_ID);
        request.setFrom(CLIENT_ID);
        return request;
    }
}

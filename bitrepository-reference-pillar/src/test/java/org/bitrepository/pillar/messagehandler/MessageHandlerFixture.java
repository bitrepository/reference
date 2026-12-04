package org.bitrepository.pillar.messagehandler;

import org.bitrepository.bitrepositoryelements.AuditTrailEvent;
import org.bitrepository.bitrepositoryelements.ResponseCode;
import org.bitrepository.bitrepositorymessages.Message;
import org.bitrepository.bitrepositorymessages.MessageResponse;
import org.bitrepository.common.settings.Settings;
import org.bitrepository.common.settings.TestSettingsProvider;
import org.bitrepository.pillar.common.MessageHandlerContext;
import org.bitrepository.pillar.common.PillarAlarmDispatcher;
import org.bitrepository.protocol.MessageContext;
import org.bitrepository.protocol.messagebus.MessageSender;
import org.bitrepository.service.audit.MockAuditManager;
import org.bitrepository.service.contributor.ResponseDispatcher;
import org.bitrepository.service.exception.RequestHandlerException;
import org.junit.jupiter.api.Assertions;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Shared fixture for unit testing the pillar request handlers without a message bus.
 * Responses are captured from the sender behind a real {@link ResponseDispatcher}, the storage model is a
 * {@link StubStorageModel}, and results are delivered to {@code file://} addresses in the given temporary directory.
 * Create a new instance per test.
 */
final class MessageHandlerFixture {
    static final String PILLAR_ID = "MessageHandlerTestPillar";
    static final String FILE_ID = "test-file";
    static final String CORRELATION_ID = "correlation-id";
    static final String CLIENT_ID = "test-client";

    private final Path tempDir;
    private final String collectionID;
    private final List<Message> sentMessages = new ArrayList<>();
    private final StubStorageModel model;
    private final MockAuditManager auditManager = new MockAuditManager();
    private final MessageHandlerContext context;
    private final MessageContext messageContext = new MessageContext(null);

    /**
     * @param tempDir The directory results are delivered to, typically a JUnit {@code @TempDir}.
     */
    MessageHandlerFixture(Path tempDir) {
        this.tempDir = tempDir;
        // Reload so changes made by one test do not leak into the next through the cached settings.
        Settings settings = TestSettingsProvider.reloadSettings(PILLAR_ID);
        settings.getReferenceSettings().getPillarSettings().setPillarID(PILLAR_ID);
        collectionID = settings.getCollections().get(0).getID();

        MessageSender sender = sentMessages::add;
        PillarAlarmDispatcher alarmDispatcher = new PillarAlarmDispatcher(settings, sender);
        model = new StubStorageModel(alarmDispatcher, settings);
        context = new MessageHandlerContext(settings, List.of(collectionID), new ResponseDispatcher(settings, sender),
                alarmDispatcher, auditManager);
    }

    String collectionID() {
        return collectionID;
    }

    StubStorageModel model() {
        return model;
    }

    MessageHandlerContext context() {
        return context;
    }

    MessageContext messageContext() {
        return messageContext;
    }

    /**
     * @param fileName The name of the file in the temporary directory.
     * @return A {@code file://} address for delivering data to the temporary directory.
     */
    String deliveryAddress(String fileName) {
        return tempDir.resolve(fileName).toUri().toString();
    }

    /**
     * @return A {@code file://} address in a non-existing directory, so delivery to it fails.
     */
    String undeliverableAddress() {
        return tempDir.resolve("missing-dir").resolve("result").toUri().toString();
    }

    /**
     * @return All responses dispatched by the handler, in the order they were sent.
     */
    List<MessageResponse> dispatchedResponses() {
        return sentMessages.stream()
                .filter(MessageResponse.class::isInstance)
                .map(MessageResponse.class::cast)
                .toList();
    }

    /**
     * @return All audit events added by the handler, in the order they were added.
     */
    List<AuditTrailEvent> auditEvents() {
        return auditManager.getAudits(collectionID, null, null, null, (Instant) null, null, null)
                .getAuditTrailEvents().getAuditTrailEvent();
    }

    static void assertResponseCode(ResponseCode expected, RequestHandlerException e) {
        Assertions.assertEquals(expected, e.getResponseInfo().getResponseCode());
    }

    /**
     * Fails if the system temp directory holds a file named after the correlation ID, as the handlers' temporary
     * result files were. The handlers do not let tests choose that directory, so give each request a unique ID.
     */
    static void assertNoTemporaryResultFile(String correlationID) throws IOException {
        try (Stream<Path> files = Files.list(Path.of(System.getProperty("java.io.tmpdir")))) {
            List<Path> leftovers = files.filter(f -> f.getFileName().toString().startsWith(correlationID)).toList();
            Assertions.assertTrue(leftovers.isEmpty(), "Temporary result files left behind: " + leftovers);
        }
    }
}

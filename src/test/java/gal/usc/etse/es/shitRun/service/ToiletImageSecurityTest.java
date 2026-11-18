package gal.usc.etse.es.shitRun.service;

import gal.usc.etse.es.shitRun.event.ToiletImageUploadedEvent;
import gal.usc.etse.es.shitRun.model.entity.*;
import gal.usc.etse.es.shitRun.repository.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ToiletImageSecurityTest {
    @TempDir Path directory;
    private final ToiletImageRepository images = mock(ToiletImageRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ToiletService toilets = mock(ToiletService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final ToiletImageService service = new ToiletImageService(images, toilets, users, events);
    private final UUID userId = UUID.randomUUID(), toiletId = UUID.randomUUID();
    private final UUID imageId = UUID.randomUUID();
    private Path uploads;
    @BeforeEach void setup() {
        uploads = directory.resolve("uploads");
        ReflectionTestUtils.setField(service, "uploadDir", uploads.toString());
        ReflectionTestUtils.setField(service, "baseUrl", "/images");
        when(users.findByUuidForUpdate(userId)).thenReturn(Optional.of(new User().setUuid(userId)));
        when(toilets.getEntity(toiletId)).thenReturn(new Toilet().setId(toiletId));
        when(images.save(any())).thenAnswer(call -> call.<ToiletImage>getArgument(0).setId(imageId));
    }
    private MockMultipartFile image() {
        return new MockMultipartFile("file", "../../untrusted.html", "text/html",
                new byte[]{(byte)137,80,78,71,13,10,26,10,0,0,0,0});
    }
    @Test void derivesExtensionFromContentAndPreservesExistingUploads() throws Exception {
        Files.createDirectories(uploads);
        Path existing = uploads.resolve("existing.jpeg");
        Files.writeString(existing, "existing test image");
        var dto = service.upload(toiletId, userId, image());
        assertTrue(dto.imageUrl().matches("/images/[0-9a-f-]+\\.png"));
        assertEquals("existing test image", Files.readString(existing));
        var order = inOrder(users, images, events);
        order.verify(users).findByUuidForUpdate(userId);
        order.verify(images).save(any());
        order.verify(events).publishEvent(new ToiletImageUploadedEvent(imageId, userId));
        verifyNoMoreInteractions(events);
    }
    @Test void rejectsEmptyAndActiveContentBeforeAnyDataAccess() {
        for (byte[] content : new byte[][]{new byte[0], "<svg onload='test()'/>".getBytes()}) {
            assertThrows(ResponseStatusException.class,
                    () -> service.upload(toiletId, userId, new MockMultipartFile("file", "image.svg", "image/png", content)));
        }
        verifyNoInteractions(users, toilets, images, events);
    }
    @Test void failedPersistenceRemovesOnlyTheNewUpload() throws Exception {
        doThrow(new IllegalStateException("test failure")).when(images).save(any());
        assertThrows(IllegalStateException.class, () -> service.upload(toiletId, userId, image()));
        try (var files = Files.list(uploads)) { assertEquals(0, files.count()); }
        verifyNoInteractions(events);
    }
    @Test void failedListenerRemovesTheNewUpload() throws Exception {
        var failure = new IllegalStateException("listener failure");
        doThrow(failure).when(events).publishEvent(new ToiletImageUploadedEvent(imageId, userId));
        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.upload(toiletId, userId, image())));
        try (var files = Files.list(uploads)) { assertEquals(0, files.count()); }
    }
    @Test void transactionRollbackRemovesFileEvenAfterSuccessfulSave() throws Exception {
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.upload(toiletId, userId, image());
            for (var callback : TransactionSynchronizationManager.getSynchronizations()) {
                callback.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            }
            try (var files = Files.list(uploads)) { assertEquals(0, files.count()); }
        } finally { TransactionSynchronizationManager.clearSynchronization(); }
    }
    @Test void rejectsTraversalSymlinksAndActiveFilesButServesExistingImages() throws Exception {
        Files.createDirectories(uploads);
        Files.writeString(uploads.resolve("existing.jpeg"), "test image");
        assertNotNull(service.loadImageAsResource("existing.jpeg"));
        assertNull(service.loadImageAsResource("missing.jpeg"));
        assertThrows(ResponseStatusException.class, () -> service.loadImageAsResource("../outside.jpeg"));
        assertThrows(ResponseStatusException.class, () -> service.loadImageAsResource("image.svg"));
        Path outside = directory.resolve("outside.jpeg");
        Files.writeString(outside, "external test image");
        Files.createSymbolicLink(uploads.resolve("link.jpeg"), outside);
        assertThrows(ResponseStatusException.class, () -> service.loadImageAsResource("link.jpeg"));
    }
}

package gal.usc.etse.es.shitRun.service;

import gal.usc.etse.es.shitRun.event.ToiletImageUploadedEvent;
import gal.usc.etse.es.shitRun.model.dto.ToiletImageDto;
import gal.usc.etse.es.shitRun.model.entity.Toilet;
import gal.usc.etse.es.shitRun.model.entity.ToiletImage;
import gal.usc.etse.es.shitRun.model.entity.User;
import gal.usc.etse.es.shitRun.repository.ToiletImageRepository;
import gal.usc.etse.es.shitRun.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.slf4j.LoggerFactory;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ToiletImageService {
    private final ToiletImageRepository imageRepository;
    private final ToiletService toiletService;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${app.images.upload-dir:./uploads/toilet-images}")
    private String uploadDir;

    @Value("${app.images.base-url:/images}")
    private String baseUrl;

    @Transactional(rollbackFor = IOException.class)
    public ToiletImageDto upload(UUID toiletId, UUID userId, MultipartFile file) throws IOException {
        String extension = imageExtension(file);
        User user = userRepository.findByUuidForUpdate(userId)
                .orElseThrow(() -> new UsernameNotFoundException(userId.toString()));
        Toilet toilet = toiletService.getEntity(toiletId);
        Path root = Paths.get(uploadDir).toAbsolutePath().normalize();
        Files.createDirectories(root);
        String filename = UUID.randomUUID() + extension;
        Path target = root.resolve(filename);
        // A UUID filename and no overwrite option protect existing uploads.
        try (InputStream input = file.getInputStream()) {
            Files.copy(input, target);
        } catch (java.nio.file.FileAlreadyExistsException collision) {
            throw collision;
        } catch (IOException failure) {
            removeFailedUpload(target);
            throw failure;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) removeFailedUpload(target);
                }
            });
        }
        try {
            ToiletImage image = new ToiletImage().setToilet(toilet).setUser(user)
                    .setImageUrl(baseUrl + "/" + filename).setCreatedAt(LocalDateTime.now());
            ToiletImage saved = imageRepository.save(image);
            eventPublisher.publishEvent(new ToiletImageUploadedEvent(saved.getId(), userId));
            return ToiletImageDto.from(saved);
        } catch (RuntimeException failure) {
            removeFailedUpload(target);
            throw failure;
        }
    }

    private String imageExtension(MultipartFile file) throws IOException {
        if (file.isEmpty() || file.getSize() > 10 * 1024 * 1024) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image must contain 1 byte to 10 MB");
        }
        byte[] head;
        try (InputStream input = file.getInputStream()) { head = input.readNBytes(12); }
        if (head.length >= 3 && head[0] == (byte) 0xff && head[1] == (byte) 0xd8 && head[2] == (byte) 0xff) return ".jpg";
        if (head.length >= 8 && Arrays.equals(Arrays.copyOf(head, 8), new byte[]{(byte)137,80,78,71,13,10,26,10})) return ".png";
        String signature = new String(head, StandardCharsets.ISO_8859_1);
        if (signature.startsWith("GIF87a") || signature.startsWith("GIF89a")) return ".gif";
        if (signature.startsWith("RIFF") && signature.endsWith("WEBP")) return ".webp";
        if (signature.startsWith("BM")) return ".bmp";
        if (signature.length() == 12 && signature.substring(4).equals("ftypavif")) return ".avif";
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported or invalid raster image");
    }

    private void removeFailedUpload(Path path) {
        try { Files.deleteIfExists(path); }
        catch (IOException failure) {
            LoggerFactory.getLogger(ToiletImageService.class).warn("Cannot remove a failed upload", failure);
        }
    }

    public List<ToiletImageDto> getByToilet(UUID toiletId) {
        return imageRepository.findByToiletId(toiletId).stream().map(this::withThumbnail).toList();
    }

    private ToiletImageDto withThumbnail(ToiletImage image) {
        String filename = localFilename(image.getImageUrl());
        if (filename != null) {
            String thumbnail = ThumbnailService.thumbnailFilename(filename);
            try {
                if (findReadableImage(thumbnail) != null) {
                    return ToiletImageDto.from(image, baseUrl + "/" + thumbnail);
                }
            } catch (IOException | ResponseStatusException failure) {
                LoggerFactory.getLogger(ToiletImageService.class).warn("Cannot read thumbnail for {}", image.getId(), failure);
            }
        }
        return ToiletImageDto.from(image);
    }

    String localFilename(String imageUrl) {
        String prefix = baseUrl + "/";
        if (imageUrl == null || !imageUrl.startsWith(prefix)) return null;
        String filename = imageUrl.substring(prefix.length());
        return filename.matches("[^/\\\\]+\\.(?i:jpg|jpeg|png|gif|webp|bmp|avif)") ? filename : null;
    }

    public Resource loadImageAsResource(String filename) throws IOException {
        Path file = findReadableImage(filename);
        return file == null ? null : new UrlResource(file.toUri());
    }

    Path findReadableImage(String filename) throws IOException {
        Path root = Paths.get(uploadDir).toAbsolutePath().normalize();
        Path file = root.resolve(filename).normalize();
        if (!root.equals(file.getParent())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid image path");
        }
        if (!filename.toLowerCase(java.util.Locale.ROOT).matches(".+\\.(jpg|jpeg|png|gif|webp|bmp|avif)")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported image type");
        }
        if (!Files.isRegularFile(file) || !Files.isReadable(file)) return null;
        if (!file.toRealPath().startsWith(root.toRealPath())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid image path");
        }
        return file;
    }
}

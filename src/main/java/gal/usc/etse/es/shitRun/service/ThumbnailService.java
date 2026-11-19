package gal.usc.etse.es.shitRun.service;

import gal.usc.etse.es.shitRun.repository.ToiletImageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import javax.imageio.stream.FileImageInputStream;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ThumbnailService {
    private static final int MAX_EDGE = 400;
    private static final int MAX_SOURCE_EDGE = 16_384;
    private static final long MAX_SOURCE_PIXELS = 32_000_000;

    private final ToiletImageRepository images;
    private final ToiletImageService storage;

    static String thumbnailFilename(String filename) {
        return filename + ".thumb.png";
    }

    public void generate(UUID imageId) throws IOException {
        var image = images.findById(imageId).orElse(null);
        if (image == null) return;
        String filename = storage.localFilename(image.getImageUrl());
        if (filename == null) return;
        Path source = storage.findReadableImage(filename);
        if (source == null) throw new IOException("Original image is missing");

        String thumbnail = thumbnailFilename(filename);
        if (storage.findReadableImage(thumbnail) != null) return;
        BufferedImage scaled = scale(source);
        if (scaled == null) return;

        Path temporary = Files.createTempFile(source.getParent(), ".thumbnail-", ".tmp");
        try {
            if (!ImageIO.write(scaled, "png", temporary.toFile())) {
                throw new IOException("No PNG writer is available");
            }
            Files.move(temporary, source.resolveSibling(thumbnail), StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private BufferedImage scale(Path source) throws IOException {
        try (var input = new FileImageInputStream(source.toFile())) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) return null;
            var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                int longestEdge = Math.max(width, height);
                if (width <= 0 || height <= 0 || longestEdge > MAX_SOURCE_EDGE
                        || (long) width * height > MAX_SOURCE_PIXELS) {
                    throw new IOException("Image dimensions exceed the thumbnail processing limit");
                }

                double ratio = Math.min(1.0, (double) MAX_EDGE / longestEdge);
                var params = reader.getDefaultReadParam();
                int subsampling = Math.max(1, longestEdge / MAX_EDGE);
                params.setSourceSubsampling(subsampling, subsampling, 0, 0);
                BufferedImage decoded = reader.read(0, params);

                int targetWidth = Math.max(1, (int) Math.round(width * ratio));
                int targetHeight = Math.max(1, (int) Math.round(height * ratio));
                var scaled = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_ARGB);
                var graphics = scaled.createGraphics();
                try {
                    graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    graphics.drawImage(decoded, 0, 0, targetWidth, targetHeight, null);
                } finally {
                    graphics.dispose();
                }
                return scaled;
            } finally {
                reader.dispose();
            }
        }
    }
}

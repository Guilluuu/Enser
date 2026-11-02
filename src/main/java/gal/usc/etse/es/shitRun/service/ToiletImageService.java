package gal.usc.etse.es.shitRun.service;

import gal.usc.etse.es.shitRun.model.dto.ToiletImageDto;
import gal.usc.etse.es.shitRun.model.entity.Toilet;
import gal.usc.etse.es.shitRun.model.entity.ToiletImage;
import gal.usc.etse.es.shitRun.model.entity.User;
import gal.usc.etse.es.shitRun.repository.ToiletImageRepository;
import gal.usc.etse.es.shitRun.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ToiletImageService {
    private final ToiletImageRepository imageRepository;
    private final ToiletService toiletService;
    private final UserRepository userRepository;
    private final GamificationService gamificationService;

    @Value("${app.images.upload-dir:./uploads/toilet-images}")
    private String uploadDir;

    @Value("${app.images.base-url:/images}")
    private String baseUrl;

    @Transactional
    public ToiletImageDto upload(UUID toiletId, UUID userId, MultipartFile file) throws IOException {
        Toilet toilet = toiletService.getEntity(toiletId);
        User user = userRepository.findById(userId).orElseThrow(() -> new UsernameNotFoundException(userId.toString()));

        Path uploadPath = Paths.get(uploadDir);
        if (!Files.exists(uploadPath)) {
            Files.createDirectories(uploadPath);
        }

        String originalFilename = file.getOriginalFilename();
        String extension = "";
        if (originalFilename != null && originalFilename.contains(".")) {
            extension = originalFilename.substring(originalFilename.lastIndexOf("."));
        } else {
            extension = ".jpg";
        }

        String filename = UUID.randomUUID() + extension;
        Path targetPath = uploadPath.resolve(filename);
        Files.copy(file.getInputStream(), targetPath, StandardCopyOption.REPLACE_EXISTING);

        String imageUrl = baseUrl + "/" + filename;

        ToiletImage image = new ToiletImage()
                .setToilet(toilet)
                .setUser(user)
                .setImageUrl(imageUrl)
                .setCreatedAt(LocalDateTime.now());

        ToiletImage saved = imageRepository.save(image);

        // Otorgar puntos y verificar logros
        gamificationService.awardPoints(userId, "IMAGE");
        gamificationService.checkAchievements(userId);

        return ToiletImageDto.from(saved);
    }

    public List<ToiletImageDto> getByToilet(UUID toiletId) {
        return imageRepository.findByToiletId(toiletId).stream().map(ToiletImageDto::from).toList();
    }

    public Resource loadImageAsResource(String filename) throws MalformedURLException {
        Path filePath = Paths.get(uploadDir).resolve(filename).normalize();
        Resource resource = new UrlResource(filePath.toUri());
        if (resource.exists() && resource.isReadable()) {
            return resource;
        }
        return null;
    }
}

package gal.usc.etse.es.shitRun.controller;

import gal.usc.etse.es.shitRun.model.dto.ToiletImageDto;
import gal.usc.etse.es.shitRun.model.entity.User;
import gal.usc.etse.es.shitRun.ratelimit.RateLimited;
import gal.usc.etse.es.shitRun.service.ToiletImageService;
import gal.usc.etse.es.shitRun.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

@NullMarked
@RestController
@Tag(name = "toilet-images-controller", description = "Toilet photo gallery and file upload")
@RequiredArgsConstructor
public class ToiletImageController {
    private final ToiletImageService imageService;
    private final UserService userService;

    @PostMapping(path = "toilets/{toiletId}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('toilet_image:create')")
    @RateLimited(perMinute = 5, perDay = 50)
    @Operation(summary = "Upload photo", description = "Upload a photo for a toilet, granting user gamification points")
    public ResponseEntity<ToiletImageDto> upload(
            @PathVariable UUID toiletId,
            @RequestParam("file") MultipartFile file,
            Authentication authentication
    ) throws IOException {
        User user = userService.loadUserByUsername(authentication.getName());
        ToiletImageDto dto = imageService.upload(toiletId, user.getUuid(), file);

        return ResponseEntity.status(HttpStatus.CREATED).body(dto);
    }

    @GetMapping(path = "images/{filename}")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Serve image", description = "Retrieve a photo from disk storage")
    public ResponseEntity<Resource> serveImage(@PathVariable String filename) {
        try {
            Resource resource = imageService.loadImageAsResource(filename);
            if (resource == null || !resource.exists()) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Image not found");
            }

            String contentType = Files.probeContentType(Paths.get(resource.getURI()));
            if (contentType == null) {
                contentType = MediaType.APPLICATION_OCTET_STREAM_VALUE;
            }

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_TYPE, contentType)
                    .header("X-Content-Type-Options", "nosniff")
                    .body(resource);
        } catch (MalformedURLException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid image path", e);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Error reading image", e);
        }
    }
}

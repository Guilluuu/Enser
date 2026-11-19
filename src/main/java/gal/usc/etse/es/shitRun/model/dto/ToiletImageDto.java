package gal.usc.etse.es.shitRun.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import gal.usc.etse.es.shitRun.model.entity.ToiletImage;

import java.time.LocalDateTime;
import java.util.UUID;

public record ToiletImageDto(
        UUID id,
        UUID toiletId,
        UUID userId,
        String imageUrl,
        LocalDateTime createdAt,
        @JsonInclude(JsonInclude.Include.NON_NULL) String thumbnailUrl
) {
    public static ToiletImageDto from(ToiletImage image) {
        return from(image, null);
    }

    public static ToiletImageDto from(ToiletImage image, String thumbnailUrl) {
        return new ToiletImageDto(
                image.getId(),
                image.getToilet() != null ? image.getToilet().getId() : null,
                image.getUser() != null ? image.getUser().getUuid() : null,
                image.getImageUrl(),
                image.getCreatedAt(),
                thumbnailUrl
        );
    }
}

package gal.usc.etse.es.shitRun.model.dto;

import gal.usc.etse.es.shitRun.model.entity.ToiletImage;

import java.time.LocalDateTime;
import java.util.UUID;

public record ToiletImageDto(
        UUID id,
        UUID toiletId,
        UUID userId,
        String imageUrl,
        LocalDateTime createdAt
) {
    public static ToiletImageDto from(ToiletImage image) {
        return new ToiletImageDto(
                image.getId(),
                image.getToilet() != null ? image.getToilet().getId() : null,
                image.getUser() != null ? image.getUser().getUuid() : null,
                image.getImageUrl(),
                image.getCreatedAt()
        );
    }
}

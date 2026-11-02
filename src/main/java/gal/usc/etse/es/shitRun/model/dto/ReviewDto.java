package gal.usc.etse.es.shitRun.model.dto;

import gal.usc.etse.es.shitRun.model.entity.Review;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.util.UUID;

public record ReviewDto(
        UUID id,
        UUID userId,
        String username,
        UUID toiletId,
        @NotNull @Min(1) @Max(5)
        Integer stars,
        String opinionText,
        boolean hasPaper,
        boolean isAccessible,
        @Min(1) @Max(5)
        int smellScore,
        @Min(1) @Max(5)
        int cleanScore,
        boolean hasMirror,
        boolean hasDryer,
        boolean hasShowers,
        boolean hasDiaperTable,
        boolean hasBenches,
        LocalDateTime createdAt
) {
    public static ReviewDto from(Review review) {
        return new ReviewDto(
                review.getId(),
                review.getUser() != null ? review.getUser().getUuid() : null,
                review.getUser() != null ? review.getUser().getUsername() : null,
                review.getToilet() != null ? review.getToilet().getId() : null,
                review.getStars(),
                review.getOpinionText(),
                review.isHasPaper(),
                review.isAccessible(),
                review.getSmellScore(),
                review.getCleanScore(),
                review.isHasMirror(),
                review.isHasDryer(),
                review.isHasShowers(),
                review.isHasDiaperTable(),
                review.isHasBenches(),
                review.getCreatedAt()
        );
    }
}

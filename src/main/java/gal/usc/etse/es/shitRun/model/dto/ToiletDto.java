package gal.usc.etse.es.shitRun.model.dto;

import com.fasterxml.jackson.annotation.JsonView;
import jakarta.validation.constraints.*;
import gal.usc.etse.es.shitRun.model.entity.Toilet;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record ToiletDto(
        @JsonView(Views.Summary.class)
        UUID id,
        @JsonView(Views.Summary.class)
        @NotNull @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
        @JsonView(Views.Summary.class)
        @NotNull @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
        @JsonView(Views.Summary.class)
        @NotBlank @Size(max = 255) String city,
        @JsonView(Views.Summary.class)
        String tier,
        @JsonView(Views.Summary.class)
        Float averageStars,
        @JsonView(Views.Summary.class)
        UUID creatorId,
        @JsonView(Views.Summary.class)
        boolean hasGoldenCrown,
        @JsonView(Views.Complete.class)
        LocalDateTime createdAt
) {
    public static ToiletDto from(Toilet toilet) {
        return new ToiletDto(
                toilet.getId(),
                toilet.getLatitude(),
                toilet.getLongitude(),
                toilet.getCity(),
                toilet.getTier(),
                toilet.getAverageStars(),
                toilet.getCreator() != null ? toilet.getCreator().getUuid() : null,
                toilet.isHasGoldenCrown(),
                toilet.getCreatedAt()
        );
    }

    public interface Views {
        interface Summary {}
        interface Complete extends Summary {}
    }
}

package gal.usc.etse.es.shitRun.service;

import gal.usc.etse.es.shitRun.exception.ToiletNotFoundException;
import gal.usc.etse.es.shitRun.model.dto.CreateToiletRequest;
import gal.usc.etse.es.shitRun.model.dto.NearestToiletDto;
import gal.usc.etse.es.shitRun.model.dto.ToiletDto;
import gal.usc.etse.es.shitRun.model.entity.Toilet;
import gal.usc.etse.es.shitRun.model.entity.User;
import gal.usc.etse.es.shitRun.repository.ReviewRepository;
import gal.usc.etse.es.shitRun.repository.ToiletRepository;
import gal.usc.etse.es.shitRun.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ToiletService {
    private static final double EARTH_RADIUS_METERS = 6_371_000;

    private final ToiletRepository toiletRepository;
    private final ReviewRepository reviewRepository;
    private final UserRepository userRepository;

    public Page<ToiletDto> getAll(String city, String tier, Pageable pageable) {
        if (city != null && !city.isBlank() && tier != null && !tier.isBlank()) {
            return toiletRepository.findByCityIgnoreCaseAndTierIgnoreCase(city, tier, pageable).map(ToiletDto::from);
        } else if (city != null && !city.isBlank()) {
            return toiletRepository.findByCityIgnoreCase(city, pageable).map(ToiletDto::from);
        } else if (tier != null && !tier.isBlank()) {
            return toiletRepository.findByTierIgnoreCase(tier, pageable).map(ToiletDto::from);
        }
        return toiletRepository.findAll(pageable).map(ToiletDto::from);
    }

    public ToiletDto getById(UUID id) {
        return ToiletDto.from(getEntity(id));
    }

    public Toilet getEntity(UUID id) {
        return toiletRepository.findById(id).orElseThrow(() -> new ToiletNotFoundException(id));
    }

    public Toilet lockEntity(UUID id) {
        return toiletRepository.findByIdForUpdate(id).orElseThrow(() -> new ToiletNotFoundException(id));
    }

    public List<ToiletDto> getInBoundingBox(BigDecimal minLat, BigDecimal maxLat, BigDecimal minLng, BigDecimal maxLng) {
        if (minLat.compareTo(maxLat) > 0 || minLng.compareTo(maxLng) > 0
                || minLat.compareTo(BigDecimal.valueOf(-90)) < 0 || maxLat.compareTo(BigDecimal.valueOf(90)) > 0
                || minLng.compareTo(BigDecimal.valueOf(-180)) < 0 || maxLng.compareTo(BigDecimal.valueOf(180)) > 0) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Invalid map bounds");
        }
        return toiletRepository.findInBoundingBox(minLat, maxLat, minLng, maxLng)
                .stream()
                .map(ToiletDto::from)
                .toList();
    }

    public ToiletDto create(CreateToiletRequest request, UUID creatorId) {
        User creator = creatorId != null ? userRepository.findById(creatorId).orElse(null) : null;

        Toilet toilet = new Toilet()
                .setLatitude(request.latitude())
                .setLongitude(request.longitude())
                .setCity(request.city())
                .setTier("BRONZE")
                .setAverageStars(0.0f)
                .setCreator(creator)
                .setHasGoldenCrown(false)
                .setCreatedAt(LocalDateTime.now());

        return ToiletDto.from(toiletRepository.save(toilet));
    }

    public Optional<NearestToiletDto> getNearest(BigDecimal latitude, BigDecimal longitude) {
        return toiletRepository.findNearest(latitude, longitude)
                .map(toilet -> new NearestToiletDto(ToiletDto.from(toilet), distanceMeters(latitude, longitude, toilet)));
    }

    private double distanceMeters(BigDecimal latitude, BigDecimal longitude, Toilet toilet) {
        double latitudeDelta = toilet.getLatitude().subtract(latitude).doubleValue();
        double longitudeDelta = toilet.getLongitude().subtract(longitude).abs().doubleValue();
        double shortestLongitudeDelta = Math.min(longitudeDelta, 360 - longitudeDelta);
        double latitudeTerm = Math.sin(Math.toRadians(latitudeDelta) / 2);
        double longitudeTerm = Math.sin(Math.toRadians(shortestLongitudeDelta) / 2);
        double originLatitudeFactor = Math.sin(Math.toRadians(90 - Math.abs(latitude.doubleValue())));
        double toiletLatitudeFactor = Math.sin(Math.toRadians(90 - Math.abs(toilet.getLatitude().doubleValue())));
        double haversine = latitudeTerm * latitudeTerm
                + originLatitudeFactor * toiletLatitudeFactor * longitudeTerm * longitudeTerm;
        return 2 * EARTH_RADIUS_METERS * Math.asin(Math.sqrt(Math.min(1, haversine)));
    }

    @Transactional
    public void recalculateStats(UUID toiletId) {
        Toilet toilet = lockEntity(toiletId);
        Double avg = reviewRepository.averageStarsByToiletId(toiletId).orElse(0.0);
        float avgStars = avg.floatValue();
        toilet.setAverageStars(avgStars);
        toilet.setTier(calculateTier(avgStars));
        toiletRepository.save(toilet);
    }

    public String calculateTier(double averageStars) {
        if (averageStars <= 2.0) {
            return "BRONZE";
        } else if (averageStars <= 3.5) {
            return "SILVER";
        } else if (averageStars <= 4.5) {
            return "GOLD";
        } else {
            return "DIAMOND";
        }
    }

    public Optional<ToiletDto> getToiletOfTheMonth(String city) {
        return toiletRepository.findTopByCityIgnoreCase(city).map(ToiletDto::from);
    }

    @Transactional
    public void recalculateGoldenCrown(String city) {
        toiletRepository.removeAllGoldenCrownsByCity(city);
        toiletRepository.findTopByCityIgnoreCase(city).ifPresent(toilet -> {
            toilet.setHasGoldenCrown(true);
            toiletRepository.save(toilet);
        });
    }

    @Scheduled(cron = "0 0 0 1 * *")
    @Transactional
    public void recalculateAllGoldenCrowns() {
        List<String> cities = toiletRepository.findDistinctCities();
        for (String city : cities) {
            recalculateGoldenCrown(city);
        }
    }
}

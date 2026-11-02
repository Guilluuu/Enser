package gal.usc.etse.es.shitRun.model.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "reviews", indexes = @Index(name = "idx_reviews_toilet_created_id", columnList = "toilet_id, created_at DESC, id DESC"))
@Getter
@Setter
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@SuppressWarnings("unused")
public class Review {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "toilet_id", nullable = false)
    private Toilet toilet;

    @Column(nullable = false)
    private int stars;

    @Column(name = "opinion_text", columnDefinition = "TEXT")
    private String opinionText;

    @Column(name = "has_paper", nullable = false)
    private boolean hasPaper;

    @Column(name = "is_accessible", nullable = false)
    private boolean isAccessible;

    @Column(name = "smell_score", nullable = false)
    private int smellScore;

    @Column(name = "clean_score", nullable = false)
    private int cleanScore;

    @Column(name = "has_mirror", nullable = false)
    private boolean hasMirror;

    @Column(name = "has_dryer", nullable = false)
    private boolean hasDryer;

    @Column(name = "has_showers", nullable = false)
    private boolean hasShowers;

    @Column(name = "has_diaper_table", nullable = false)
    private boolean hasDiaperTable;

    @Column(name = "has_benches", nullable = false)
    private boolean hasBenches;

    @Column(name = "created_at")
    private LocalDateTime createdAt = LocalDateTime.now();
}

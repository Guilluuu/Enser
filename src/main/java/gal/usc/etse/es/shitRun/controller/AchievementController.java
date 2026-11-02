package gal.usc.etse.es.shitRun.controller;

import gal.usc.etse.es.shitRun.model.dto.AchievementDto;
import gal.usc.etse.es.shitRun.service.AchievementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@NullMarked
@RestController
@RequestMapping("achievements")
@Tag(name = "achievements-controller", description = "System achievements catalogue")
@RequiredArgsConstructor
public class AchievementController {
    private final AchievementService achievementService;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('achievement:read')")
    @Operation(summary = "List all achievements", description = "Get full catalogue of achievements available to unlock")
    public ResponseEntity<List<AchievementDto>> getAll() {
        return ResponseEntity.ok(achievementService.getAll());
    }
}

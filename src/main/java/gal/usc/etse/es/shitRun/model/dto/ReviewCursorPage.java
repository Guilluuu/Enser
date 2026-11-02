package gal.usc.etse.es.shitRun.model.dto;

import org.jspecify.annotations.Nullable;

import java.util.List;

public record ReviewCursorPage(List<ReviewDto> content, @Nullable String nextCursor, boolean hasMore) {
}

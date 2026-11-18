package gal.usc.etse.es.shitRun.controller;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Set;

final class PageRequests {
    private PageRequests() {}
    static PageRequest of(int page, int size, List<String> sort, Set<String> fields) {
        if (page < 0 || size < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be nonnegative and size must be positive");
        }
        var orders = sort.stream().filter(key -> !key.isBlank()).map(key -> {
            String field = key.startsWith("-") ? key.substring(1) : key;
            if (!fields.contains(field)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid sort field");
            return key.startsWith("-") ? Sort.Order.desc(field) : Sort.Order.asc(field);
        }).toList();
        return PageRequest.of(page, size, Sort.by(orders));
    }
}

package gal.usc.etse.es.shitRun.controller;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class PageRequestsTest {
    @Test void keepsPageAndSortContractWhileIgnoringEmptyDefaultSort() {
        var page = PageRequests.of(2, 10, List.of("", "-createdAt", "username"), Set.of("createdAt", "username"));
        assertEquals(2, page.getPageNumber());
        assertEquals(1000, PageRequests.of(0, 1000, List.of(), Set.of()).getPageSize());
        assertTrue(page.getSort().getOrderFor("createdAt").isDescending());
        assertTrue(page.getSort().getOrderFor("username").isAscending());
    }
    @Test void rejectsInvalidSizesPagesAndPrivateOrUnknownSorts() {
        for (int size : new int[]{-1, 0})
            assertThrows(ResponseStatusException.class, () -> PageRequests.of(0, size, List.of(), Set.of()));
        assertThrows(ResponseStatusException.class, () -> PageRequests.of(-1, 10, List.of(), Set.of()));
        assertThrows(ResponseStatusException.class, () -> PageRequests.of(0, 10, List.of("password"), Set.of("username")));
    }
}

package gal.usc.etse.es.shitRun.configuration;

import gal.usc.etse.es.shitRun.ShitRunApplication;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.sql.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "ENSER_INIT_TEST_DB_URL", matches = ".+")
class DatabaseInitializationTest {
    private final String schema = "init_" + UUID.randomUUID().toString().replace("-", "");

    private String url() {
        String url = System.getenv("ENSER_INIT_TEST_DB_URL");
        assertEquals("jdbc:postgresql://localhost:55439/enser_init_test", url,
                "Only the isolated initialization verification database is allowed");
        return url + "?currentSchema=" + schema;
    }
    private ConfigurableApplicationContext start() {
        return new SpringApplicationBuilder(ShitRunApplication.class).run(
                "--spring.datasource.url=" + url(), "--spring.datasource.username=init_test",
                "--spring.datasource.password=init_test_only", "--spring.data.redis.port=56379",
                "--spring.docker.compose.enabled=false", "--server.port=0");
    }
    private Connection connect() throws SQLException {
        return DriverManager.getConnection(url(), "init_test", "init_test_only");
    }
    private Map<String, Long> counts(Connection connection) throws SQLException {
        Map<String, Long> result = new LinkedHashMap<>();
        for (String table : List.of("roles", "permissions", "role_hierarchy", "role_permissions", "users",
                "user_roles", "achievements", "toilets", "reviews", "toilet_images", "user_achievements")) {
            try (var statement = connection.createStatement(); var rows = statement.executeQuery("SELECT count(*) FROM " + table)) {
                rows.next(); result.put(table, rows.getLong(1));
            }
        }
        return result;
    }
    @Test void firstStartupCreatesAndSeedsThenRestartPreservesRowsAndExistingValues() throws Exception {
        // Each run starts empty without deleting data left by earlier verifications.
        try (var connection = connect(); var statement = connection.createStatement()) {
            statement.executeUpdate("CREATE SCHEMA " + schema);
        }
        Map<String, Long> first;
        Map<String, List<String>> existingRows;
        try (var app = start(); var connection = connect()) {
            assertTrue(app.getBean(RoleHierarchy.class).getReachableGrantedAuthorities(
                    List.of(new SimpleGrantedAuthority("ROLE_USER"))).contains(new SimpleGrantedAuthority("review:create")));
            first = counts(connection);
            assertEquals(2L, first.get("roles"));
            assertEquals(15L, first.get("permissions"));
            assertEquals(1L, first.get("role_hierarchy"));
            assertEquals(15L, first.get("role_permissions"));
            assertEquals(0L, first.get("users"));
            assertEquals(5L, first.get("achievements"));
            assertEquals(3L, first.get("toilets"));
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("UPDATE toilets SET city = 'Existing test value' WHERE id = '11111111-1111-1111-1111-111111111111'");
                statement.executeUpdate("INSERT INTO permissions(id, resource, action) VALUES ('test:custom', 'test', 'custom')");
            }
            first = counts(connection);
            existingRows = rows(connection, first.keySet());
        }
        try (var app = start(); var connection = connect(); var statement = connection.createStatement()) {
            assertTrue(app.isActive());
            assertEquals(first, counts(connection));
            assertEquals(existingRows, rows(connection, first.keySet()));
            try (var rows = statement.executeQuery("SELECT city FROM toilets WHERE id = '11111111-1111-1111-1111-111111111111'")) {
                assertTrue(rows.next()); assertEquals("Existing test value", rows.getString(1));
            }
            try (var rows = statement.executeQuery("SELECT id FROM permissions WHERE id = 'test:custom'")) {
                assertTrue(rows.next());
            }
        }
    }

    private Map<String, List<String>> rows(Connection connection, Set<String> tables) throws SQLException {
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (String table : tables) {
            List<String> values = new ArrayList<>();
            try (var statement = connection.createStatement();
                 var rows = statement.executeQuery("SELECT to_jsonb(t)::text FROM " + table + " t ORDER BY 1")) {
                while (rows.next()) values.add(rows.getString(1));
            }
            result.put(table, values);
        }
        return result;
    }
}

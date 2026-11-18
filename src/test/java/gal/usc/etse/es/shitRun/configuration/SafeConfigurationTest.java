package gal.usc.etse.es.shitRun.configuration;

import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.Locale;
import java.util.Map;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertiesPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.test.util.ReflectionTestUtils;
import io.jsonwebtoken.Jwts;
import static org.junit.jupiter.api.Assertions.*;

class SafeConfigurationTest {
    @Test void startupCreatesMissingSchemaBeforeAdditiveSeeds() throws Exception {
        Properties properties = new Properties();
        try (var input = getClass().getResourceAsStream("/application.properties")) { properties.load(input); }
        assertEquals("always", properties.getProperty("spring.sql.init.mode"));
        assertEquals("false", properties.getProperty("spring.jpa.generate-ddl"));
        assertEquals("true", properties.getProperty("spring.jpa.defer-datasource-initialization"));
        assertEquals("RECREATE_QUIETLY", properties.getProperty("spring.jpa.properties.hibernate.schema_update.unique_constraint_strategy"));
        assertEquals("update", properties.getProperty("spring.jpa.hibernate.ddl-auto"));
    }

    private StandardEnvironment environment(Map<String, Object> overrides) throws Exception {
        Properties properties = new Properties();
        try (var input = getClass().getResourceAsStream("/application.properties")) { properties.load(input); }
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().addLast(new PropertiesPropertySource("application", properties));
        environment.getPropertySources().addFirst(new MapPropertySource("environment-overrides", overrides));
        return environment;
    }

    @Test void localConfigurationResolvesWithoutEnvironmentVariables() throws Exception {
        var environment = environment(Map.of());
        assertEquals("jdbc:postgresql://localhost:15432/library", environment.getRequiredProperty("spring.datasource.url"));
        for (String key : new String[]{"spring.datasource.username", "spring.datasource.password", "keystore.password", "keystore.private.password"}) {
            assertFalse(environment.getRequiredProperty(key).isBlank(), key);
        }
        assertEquals("classpath:keys.p12", environment.getRequiredProperty("keystore.location"));
        assertEquals("jwt", environment.getRequiredProperty("keystore.private.name"));
        assertEquals("localhost", environment.getRequiredProperty("spring.data.redis.host"));
        assertEquals("6379", environment.getRequiredProperty("spring.data.redis.port"));
    }

    @Test void environmentVariablesCanOverrideDevelopmentValues() throws Exception {
        var names = Map.of(
                "spring.datasource.url", "ENSER_DB_URL",
                "spring.datasource.username", "ENSER_DB_USER",
                "spring.datasource.password", "ENSER_DB_PASSWORD",
                "keystore.location", "ENSER_KEYSTORE_LOCATION",
                "keystore.password", "ENSER_KEYSTORE_PASSWORD",
                "keystore.private.password", "ENSER_KEY_PASSWORD",
                "keystore.private.name", "ENSER_KEY_ALIAS",
                "spring.data.redis.host", "ENSER_REDIS_HOST",
                "spring.data.redis.port", "ENSER_REDIS_PORT",
                "spring.data.redis.password", "ENSER_REDIS_PASSWORD");
        Map<String, Object> overrides = new java.util.HashMap<>();
        names.values().forEach(name -> overrides.put(name, "override-" + name));
        var environment = environment(overrides);
        names.forEach((property, variable) -> assertEquals(overrides.get(variable), environment.getRequiredProperty(property), property));
    }

    @Test void bundledKeystoreLoadsAndSignsWithTheDefaultConfiguration() throws Exception {
        var environment = environment(Map.of());
        var configuration = new AuthenticationConfiguration();
        ReflectionTestUtils.setField(configuration, "ksLocation", new DefaultResourceLoader()
                .getResource(environment.getRequiredProperty("keystore.location")));
        ReflectionTestUtils.setField(configuration, "ksPassword", environment.getRequiredProperty("keystore.password"));
        ReflectionTestUtils.setField(configuration, "keyPassword", environment.getRequiredProperty("keystore.private.password"));
        ReflectionTestUtils.setField(configuration, "keyName", environment.getRequiredProperty("keystore.private.name"));
        var keys = configuration.jwtSignatureKeys();
        String token = Jwts.builder().subject("local-signing-test").signWith(keys.getPrivate()).compact();
        assertEquals("local-signing-test", Jwts.parser().verifyWith(keys.getPublic()).build()
                .parseSignedClaims(token).getPayload().getSubject());
    }
    @Test void optionalSeedScriptsCannotEraseDataOrOverwriteExistingRows() throws Exception {
        try (var files = Files.list(Path.of("src/main/resources/sql"))) {
            for (Path file : files.toList()) {
                String sql = Files.readString(file).replaceAll("(?m)--.*$", "").toUpperCase(Locale.ROOT);
                assertFalse(java.util.regex.Pattern.compile("(?m)^\\s*(TRUNCATE|DELETE|DROP|UPDATE)\\b").matcher(sql).find(), file.toString());
                assertFalse(sql.contains("{NOOP}"), file.toString());
                for (String statement : sql.split(";")) {
                    if (statement.contains("INSERT")) assertTrue(statement.contains("ON CONFLICT DO NOTHING"), file.toString());
                }
            }
        }
    }
}

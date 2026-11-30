package vn.edu.mushroom;

import org.h2.tools.RunScript;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import vn.edu.mushroom.repository.*;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=" + DatabaseSchemaTest.URL,
        "spring.jpa.hibernate.ddl-auto=validate"
})
@ActiveProfiles("test")
@ContextConfiguration(initializers = DatabaseSchemaTest.InitializeDatabase.class)
class DatabaseSchemaTest {
    static final String URL = "jdbc:h2:mem:docker_schema;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;NON_KEYWORDS=VALUE";

    static class InitializeDatabase implements ApplicationContextInitializer<ConfigurableApplicationContext> {
        @Override
        public void initialize(ConfigurableApplicationContext context) {
            Path database = Path.of(System.getProperty("basedir"), "..", "database");
            try (var connection = DriverManager.getConnection(URL, "sa", "")) {
                String schema = Files.readString(database.resolve("schema.sql"));
                // H2 does not implement PostgreSQL expression indexes.
                schema = schema.replace("CREATE UNIQUE INDEX IF NOT EXISTS users_email_lower_uidx ON users (lower(email));", "");
                RunScript.execute(connection, new StringReader(schema));
                String seed = Files.readString(database.resolve("seed.sql"));
                RunScript.execute(connection, new StringReader(seed));
                RunScript.execute(connection, new StringReader(seed));
            } catch (Exception e) {
                throw new IllegalStateException("Docker SQL initialization failed", e);
            }
        }
    }

    @Autowired RoomRepository rooms;
    @Autowired TrayRepository trays;
    @Autowired RentalPackageRepository packages;
    @Autowired DeviceRepository devices;
    @Autowired EnvThresholdRepository thresholds;

    @Test
    void dockerSchemaMatchesEntitiesAndSeedCanRunTwice() {
        // Hibernate validates every mapped table/column before this test runs.
        assertThat(rooms.count()).isEqualTo(1);
        assertThat(trays.count()).isEqualTo(2);
        assertThat(packages.count()).isEqualTo(2);
        assertThat(devices.count()).isEqualTo(4);
        assertThat(thresholds.count()).isEqualTo(2);
        assertThat(trays.findByCode("TRAY-A101")).isPresent();
    }
}

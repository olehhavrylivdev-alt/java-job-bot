package dev.jobbot.core;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManagerFactory;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.RestTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(TestcontainersConfiguration.class)
class CoreServiceApplicationTest {

    @Autowired
    RestTestClient client;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    Flyway flyway;

    @Autowired
    EntityManagerFactory entityManagerFactory;

    @Test
    void healthIsUpAndIncludesTheDatabase() {
        client.get().uri("/actuator/health").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("UP")
                .jsonPath("$.components.db.status").isEqualTo("UP");
    }

    @Test
    void flywayAppliesTheFirstMigration() {
        var schemas = jdbc.sql("select count(*) from information_schema.schemata where schema_name = 'jobbot'")
                .query(Long.class).single();
        assertThat(schemas).isEqualTo(1);

        var applied = jdbc.sql("select version from public.flyway_schema_history where success")
                .query(String.class).list();
        assertThat(applied).contains("1");
    }

    /** What happens on a restart: Flyway runs again against an already migrated database. */
    @Test
    void aSecondMigrationRunAppliesNothing() {
        assertThat(flyway.migrate().migrationsExecuted).isZero();
    }

    @Test
    void hibernateOnlyValidatesTheSchema() {
        assertThat(entityManagerFactory.getProperties())
                .containsEntry("hibernate.hbm2ddl.auto", "validate");
    }
}

/* (c) 2026 */
package net.ddns.adambravo79.tmill.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@JdbcTest
@Import(OscarBetRepository.class)
@Testcontainers
@SuppressWarnings("resource") // ciclo de vida gerenciado pelo Testcontainers
class OscarBetRepositoryTest {

    @Container static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:15-alpine");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.flyway.locations", () -> "classpath:db/migration");
    }

    @Autowired private OscarBetRepository repository;

    @Test
    void novoPalpiteSubstituiOAnteriorSemMisturarUsuarioOuAno() {
        repository.save(1L, "Ana", 2027, "filme", "Filme A");
        repository.save(1L, "Ana", 2027, "filme", "Filme B");
        repository.save(1L, "Ana", 2028, "filme", "Filme C");
        repository.save(2L, "Bia", 2027, "filme", "Filme D");

        assertThat(repository.findByUser(1L, 2027)).isEqualTo(Map.of("filme", "Filme B"));
    }
}

package net.ddns.adambravo79.tmill.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import net.ddns.adambravo79.tmill.model.MexilhaoEntry;

@JdbcTest
@Import(MexilhaoEntryRepository.class)
@Testcontainers
class MexilhaoEntryRepositoryTest {

    @Container
    static PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:15-alpine")
                    .withDatabaseName("testdb")
                    .withUsername("test")
                    .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        // E ADICIONE a configuração do Flyway:
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.flyway.locations", () -> "classpath:db/migration");
    }

    @Autowired private MexilhaoEntryRepository repository;

    @Autowired private JdbcTemplate jdbcTemplate;

    private final long CHAT_ID = -100123456789L;
    private final LocalDate HOJE = LocalDate.of(2026, 12, 7);

    @BeforeEach
    void setUp() {
        // Limpa a tabela antes de cada teste
        // O JdbcTemplate é injetado automaticamente pelo @JdbcTest
        jdbcTemplate.update("TRUNCATE TABLE mexlhao_entries");
    }

    private MexilhaoEntry createEntry(String name, int points, LocalDate date) {
        return new MexilhaoEntry(name, 1, points, 50, points * 10, "L", "E", "U", "C", date);
    }

    @Test
    void save_quandoPrimeiraJogadaDoDia_retornaTrueESalva() {
        MexilhaoEntry entry = createEntry("André", 100, HOJE);

        boolean saved = repository.save(CHAT_ID, entry);

        assertThat(saved).isTrue();
        List<MexilhaoEntry> ranking = repository.findRankingByDate(CHAT_ID, HOJE);
        assertThat(ranking).hasSize(1);
        assertThat(ranking.get(0).playerName()).isEqualTo("André");
    }

    @Test
    void save_quandoJaJogouNoMesmoDia_retornaFalseENaoDuplica() {
        MexilhaoEntry entry1 = createEntry("André", 100, HOJE);
        MexilhaoEntry entry2 = createEntry("André", 200, HOJE); // Mesma pessoa, mesmo dia

        boolean save1 = repository.save(CHAT_ID, entry1);
        boolean save2 = repository.save(CHAT_ID, entry2); // Deve ser barrado pela constraint

        assertThat(save1).isTrue();
        assertThat(save2).isFalse();

        List<MexilhaoEntry> ranking = repository.findRankingByDate(CHAT_ID, HOJE);
        assertThat(ranking).hasSize(1); // Só deve ter 1
        assertThat(ranking.get(0).points()).isEqualTo(100); // Manteve a primeira inserção
    }

    @Test
    void save_quandoMesmaPessoaOutroDia_permiteSalvar() {
        MexilhaoEntry entry1 = createEntry("André", 100, HOJE);
        MexilhaoEntry entry2 = createEntry("André", 200, HOJE.plusDays(1)); // Dia seguinte

        assertThat(repository.save(CHAT_ID, entry1)).isTrue();
        assertThat(repository.save(CHAT_ID, entry2)).isTrue();

        assertThat(repository.findRankingByDate(CHAT_ID, HOJE)).hasSize(1);
        assertThat(repository.findRankingByDate(CHAT_ID, HOJE.plusDays(1))).hasSize(1);
    }

    @Test
    void findRankingByDate_retornaOrdenadoPorPontosEDepth() {
        repository.save(CHAT_ID, createEntry("A", 100, HOJE));
        repository.save(CHAT_ID, createEntry("B", 300, HOJE));
        repository.save(CHAT_ID, createEntry("C", 200, HOJE));

        List<MexilhaoEntry> ranking = repository.findRankingByDate(CHAT_ID, HOJE);

        assertThat(ranking).hasSize(3);
        assertThat(ranking.get(0).playerName()).isEqualTo("B"); // 300 pts
        assertThat(ranking.get(1).playerName()).isEqualTo("C"); // 200 pts
        assertThat(ranking.get(2).playerName()).isEqualTo("A"); // 100 pts
    }

    @Test
    void findRankingByPeriod_retornaApenasDentroDoIntervalo() {
        LocalDate ontem = HOJE.minusDays(1);
        LocalDate amanha = HOJE.plusDays(1);

        repository.save(CHAT_ID, createEntry("Ontem", 100, ontem));
        repository.save(CHAT_ID, createEntry("Hoje", 200, HOJE));
        repository.save(CHAT_ID, createEntry("Amanha", 300, amanha));

        List<MexilhaoEntry> periodo = repository.findRankingByPeriod(CHAT_ID, ontem, HOJE);

        assertThat(periodo).hasSize(2);
        assertThat(periodo)
                .extracting(MexilhaoEntry::playerName)
                .containsExactlyInAnyOrder("Ontem", "Hoje");
    }

    @Test
    void distinctDates_retornaApenasDatasUnicas() {
        repository.save(CHAT_ID, createEntry("A", 100, HOJE));
        repository.save(CHAT_ID, createEntry("B", 200, HOJE)); // Mesmo dia
        repository.save(CHAT_ID, createEntry("C", 300, HOJE.minusDays(1))); // Dia anterior

        List<LocalDate> dates = repository.distinctDates(CHAT_ID, 10);

        assertThat(dates).hasSize(2).containsExactly(HOJE, HOJE.minusDays(1));
    }
}

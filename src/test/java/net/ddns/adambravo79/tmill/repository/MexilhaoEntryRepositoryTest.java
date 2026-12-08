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
@SuppressWarnings(
        "resource") // O Eclipse acha que o container vaza, mas o Testcontainers gerencia o ciclo de
// vida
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

        // Flyway ativo para aplicar as migrations reais (V6, V7, V8)
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.flyway.locations", () -> "classpath:db/migration");
    }

    @Autowired private MexilhaoEntryRepository repository;

    @Autowired private JdbcTemplate jdbcTemplate;

    // Nomes de variáveis ajustados para camelCase (exigência do Sonar)
    private final long chatId = -100123456789L;
    private final LocalDate hoje = LocalDate.of(2026, 12, 7);

    @BeforeEach
    void setUp() {
        // Limpa a tabela antes de cada teste
        jdbcTemplate.update("TRUNCATE TABLE mexlhao_entries");
    }

    private MexilhaoEntry createEntry(String name, int points, LocalDate date) {
        return new MexilhaoEntry(name, 1, points, 50, points * 10, "L", "E", "U", "C", date);
    }

    @Test
    void save_quandoPrimeiraJogadaDoDia_retornaTrueESalva() {
        MexilhaoEntry entry = createEntry("André", 100, hoje);

        boolean saved = repository.save(chatId, entry);

        assertThat(saved).isTrue();
        List<MexilhaoEntry> ranking = repository.findRankingByDate(chatId, hoje);
        assertThat(ranking).hasSize(1);
        assertThat(ranking.get(0).playerName()).isEqualTo("André");
    }

    @Test
    void save_quandoJaJogouNoMesmoDia_retornaFalseENaoDuplica() {
        MexilhaoEntry entry1 = createEntry("André", 100, hoje);
        MexilhaoEntry entry2 = createEntry("André", 200, hoje); // Mesma pessoa, mesmo dia

        boolean save1 = repository.save(chatId, entry1);
        boolean save2 = repository.save(chatId, entry2); // Deve ser barrado pela constraint

        assertThat(save1).isTrue();
        assertThat(save2).isFalse();

        List<MexilhaoEntry> ranking = repository.findRankingByDate(chatId, hoje);
        assertThat(ranking).hasSize(1); // Só deve ter 1
        assertThat(ranking.get(0).points()).isEqualTo(100); // Manteve a primeira inserção
    }

    @Test
    void save_quandoMesmaPessoaOutroDia_permiteSalvar() {
        MexilhaoEntry entry1 = createEntry("André", 100, hoje);
        MexilhaoEntry entry2 = createEntry("André", 200, hoje.plusDays(1)); // Dia seguinte

        assertThat(repository.save(chatId, entry1)).isTrue();
        assertThat(repository.save(chatId, entry2)).isTrue();

        assertThat(repository.findRankingByDate(chatId, hoje)).hasSize(1);
        assertThat(repository.findRankingByDate(chatId, hoje.plusDays(1))).hasSize(1);
    }

    @Test
    void findRankingByDate_retornaOrdenadoPorPontosEDepth() {
        repository.save(chatId, createEntry("A", 100, hoje));
        repository.save(chatId, createEntry("B", 300, hoje));
        repository.save(chatId, createEntry("C", 200, hoje));

        List<MexilhaoEntry> ranking = repository.findRankingByDate(chatId, hoje);

        assertThat(ranking).hasSize(3);
        assertThat(ranking.get(0).playerName()).isEqualTo("B"); // 300 pts
        assertThat(ranking.get(1).playerName()).isEqualTo("C"); // 200 pts
        assertThat(ranking.get(2).playerName()).isEqualTo("A"); // 100 pts
    }

    @SuppressWarnings("null")
    @Test
    void findRankingByPeriod_retornaApenasDentroDoIntervalo() {
        LocalDate ontem = hoje.minusDays(1);
        LocalDate amanha = hoje.plusDays(1);

        repository.save(chatId, createEntry("Ontem", 100, ontem));
        repository.save(chatId, createEntry("Hoje", 200, hoje));
        repository.save(chatId, createEntry("Amanha", 300, amanha));

        List<MexilhaoEntry> periodo = repository.findRankingByPeriod(chatId, ontem, hoje);

        assertThat(periodo).hasSize(2);
        assertThat(periodo)
                .extracting(MexilhaoEntry::playerName)
                .containsExactlyInAnyOrder("Ontem", "Hoje");
    }

    @Test
    void distinctDates_retornaApenasDatasUnicas() {
        repository.save(chatId, createEntry("A", 100, hoje));
        repository.save(chatId, createEntry("B", 200, hoje)); // Mesmo dia
        repository.save(chatId, createEntry("C", 300, hoje.minusDays(1))); // Dia anterior

        List<LocalDate> dates = repository.distinctDates(chatId, 10);

        assertThat(dates).hasSize(2).containsExactly(hoje, hoje.minusDays(1));
    }
}

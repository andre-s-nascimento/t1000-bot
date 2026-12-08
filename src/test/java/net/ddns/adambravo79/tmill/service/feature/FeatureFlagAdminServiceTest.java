/* (c) 2026 | 28/09/2026 */
package net.ddns.adambravo79.tmill.service.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.core.env.Environment;

import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FeatureFlagAdminServiceTest {

    private static final int TOTAL_FLAGS = 24;

    @Mock private Environment environment;
    @Mock private ObjectMapper objectMapper; // Mock do ObjectMapper para o FeatureFlagService

    private FeatureFlagService flagService;
    private FeatureFlagAdminService adminService;

    @BeforeEach
    void setUp() {
        // Instancia o serviço real com o ObjectMapper mockado
        flagService = new FeatureFlagService(objectMapper, false, "dummy-path");
        adminService = new FeatureFlagAdminService(flagService, environment);

        // Simula o retorno do Environment para não dar NPE nos getProperty
        when(environment.getProperty(anyString())).thenReturn(null);
    }

    // =========================================================================
    // REGISTRO DAS FLAGS CONHECIDAS
    // =========================================================================

    @Nested
    @DisplayName("registerKnownFlags")
    class Registro {

        @Test
        @DisplayName("registra exatamente as flags no boot")
        void registersFlags() {
            adminService.registerKnownFlags();
            assertThat(flagService.list()).hasSize(TOTAL_FLAGS);
        }

        @Test
        @DisplayName("registra todas as chaves esperadas")
        void registersExpectedKeys() {
            adminService.registerKnownFlags();
            List<String> keys = flagService.list().stream().map(state -> state.key()).toList();

            assertThat(keys)
                    .containsExactlyInAnyOrder(
                            "mexilhao.ranking.enabled",
                            "podcast.enabled",
                            "daily.releases.enabled",
                            "reminders.enabled",
                            "worldcup.reminders30min.enabled",
                            "easter.eggs.enabled",
                            "admin.features.toggle-enabled",
                            "weekly.digest.enabled",
                            "birthday.enabled",
                            "birthday.group-notification.enabled",
                            "podcast.fallback-text.enabled",
                            "ai.digest.custom-period.enabled",
                            "metrics.prometheus.enabled",
                            "admin.debug-cache.enabled",
                            "tmdb.cache.enabled",
                            "telegram.error-fallback.enabled",
                            "kafka.audit.enabled",
                            "worldcup.enabled",
                            "transcription.enabled",
                            "auto.response.enabled",
                            "digest.enabled",
                            "worldcup.update.enabled",
                            "prompts.external.enabled",
                            "migration.enabled");
        }

        @Test
        @DisplayName("migration.enabled é registrada como read-only")
        void migrationIsReadOnly() {
            adminService.registerKnownFlags();
            assertThat(flagService.get("migration.enabled")).isPresent();
            assertThat(flagService.get("migration.enabled").get().readOnly()).isTrue();
        }

        @Test
        @DisplayName("demais flags são editáveis (readOnly=false)")
        void othersAreEditable() {
            adminService.registerKnownFlags();
            // Verifica a nova flag e algumas outras
            assertThat(flagService.get("mexilhao.ranking.enabled").get().readOnly()).isFalse();
            assertThat(flagService.get("podcast.enabled").get().readOnly()).isFalse();
            assertThat(flagService.get("worldcup.enabled").get().readOnly()).isFalse();
        }

        @Test
        @DisplayName("todas as flags têm descrição não vazia")
        void allFlagsHaveDescriptions() {
            adminService.registerKnownFlags();
            flagService
                    .list()
                    .forEach(
                            flag ->
                                    assertThat(flag.description())
                                            .as("Descrição da flag " + flag.key())
                                            .isNotBlank());
        }

        @Test
        @DisplayName("registerKnownFlags é idempotente (chamar 2x não duplica)")
        void idempotent() {
            adminService.registerKnownFlags();
            adminService.registerKnownFlags();
            assertThat(flagService.list()).hasSize(TOTAL_FLAGS);
        }
    }

    // =========================================================================
    // LEITURA DOS DEFAULTS DO ENVIRONMENT
    // =========================================================================

    @Nested
    @DisplayName("Defaults do Environment")
    class Defaults {

        @Test
        @DisplayName("usa valores do Environment quando presentes")
        void usesEnvironmentValues() {
            when(environment.getProperty("worldcup.enabled")).thenReturn("true");
            when(environment.getProperty("transcription.enabled")).thenReturn("false");

            adminService.registerKnownFlags();

            assertThat(flagService.isEnabled("worldcup.enabled")).isTrue();
            assertThat(flagService.isEnabled("transcription.enabled")).isFalse();
        }

        @Test
        @DisplayName("usa default true quando Environment retorna null (transcription)")
        void usesDefaultTrueWhenAbsent() {
            adminService.registerKnownFlags();
            assertThat(flagService.isEnabled("transcription.enabled")).isTrue();
        }

        @Test
        @DisplayName("usa default false quando Environment retorna null (worldcup)")
        void usesDefaultFalseWhenAbsent() {
            adminService.registerKnownFlags();
            assertThat(flagService.isEnabled("worldcup.enabled")).isFalse();
        }

        @Test
        @DisplayName("alta prioridade: todas as flags usam default true")
        void altaPrioridade_defaultTrue() {
            adminService.registerKnownFlags();

            assertThat(flagService.isEnabled("mexilhao.ranking.enabled")).isTrue();
            assertThat(flagService.isEnabled("podcast.enabled")).isTrue();
            assertThat(flagService.isEnabled("daily.releases.enabled")).isTrue();
            assertThat(flagService.isEnabled("worldcup.reminders30min.enabled")).isTrue();
            assertThat(flagService.isEnabled("easter.eggs.enabled")).isTrue();
            assertThat(flagService.isEnabled("admin.features.toggle-enabled")).isTrue();
        }

        @Test
        @DisplayName("alta prioridade: Environment sobrescreve o default")
        void altaPrioridade_envOverride() {
            when(environment.getProperty("podcast.enabled")).thenReturn("false");
            adminService.registerKnownFlags();

            assertThat(flagService.isEnabled("podcast.enabled")).isFalse();
            assertThat(flagService.isEnabled("mexilhao.ranking.enabled")).isTrue();
            assertThat(flagService.isEnabled("daily.releases.enabled")).isTrue();
        }

        @Test
        @DisplayName("baixa prioridade: 4 flags default true + kafka.audit default false")
        void baixaPrioridade_defaults() {
            adminService.registerKnownFlags();

            assertThat(flagService.isEnabled("metrics.prometheus.enabled")).isTrue();
            assertThat(flagService.isEnabled("kafka.audit.enabled")).isFalse();
        }
    }

    // =========================================================================
    // DELEGAÇÃO PARA O FeatureFlagService
    // =========================================================================

    @Nested
    @DisplayName("Delegação")
    class Delegacao {

        @Test
        @DisplayName("list delega e retorna as flags")
        void listDelegates() {
            adminService.registerKnownFlags();
            List<FeatureFlagState> list = adminService.list();
            assertThat(list).hasSize(TOTAL_FLAGS);
        }

        @Test
        @DisplayName("isEnabled delega corretamente")
        void isEnabledDelegates() {
            when(environment.getProperty("worldcup.enabled")).thenReturn("true");
            adminService.registerKnownFlags();

            assertThat(adminService.isEnabled("worldcup.enabled")).isTrue();
            assertThat(adminService.isEnabled("nao.existe")).isFalse();
        }

        @Test
        @DisplayName("toggle delega e altera o valor")
        void toggleDelegates() {
            when(environment.getProperty("worldcup.enabled")).thenReturn("false");
            adminService.registerKnownFlags();

            adminService.toggle("worldcup.enabled", true);
            assertThat(adminService.isEnabled("worldcup.enabled")).isTrue();
        }

        @Test
        @DisplayName("toggle em flag read-only propaga IllegalStateException")
        void toggleReadOnlyThrows() {
            adminService.registerKnownFlags();
            assertThatThrownBy(() -> adminService.toggle("migration.enabled", true))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("read-only");
        }

        @Test
        @DisplayName("toggle em flag desconhecida propaga IllegalArgumentException")
        void toggleUnknownThrows() {
            adminService.registerKnownFlags();
            assertThatThrownBy(() -> adminService.toggle("nao.existe", true))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Flag desconhecida");
        }
    }

    // =========================================================================
    // toggleWithCheck — guarda-chuva admin.features.toggle-enabled
    // =========================================================================

    @Nested
    @DisplayName("toggleWithCheck (guarda-chuva)")
    class ToggleWithCheck {

        @Test
        @DisplayName("guarda-chuva habilitada: toggle funciona normalmente")
        void guardaChuvaHabilitada_toggleFunciona() {
            when(environment.getProperty("mexilhao.ranking.enabled")).thenReturn("false");
            adminService.registerKnownFlags();

            adminService.toggleWithCheck("mexilhao.ranking.enabled", true);
            assertThat(adminService.isEnabled("mexilhao.ranking.enabled")).isTrue();
        }

        @Test
        @DisplayName("guarda-chuva desabilitada: toggleWithCheck lança IllegalStateException")
        void guardaChuvaDesabilitada_lanca() {
            when(environment.getProperty("admin.features.toggle-enabled")).thenReturn("false");
            when(environment.getProperty("mexilhao.ranking.enabled")).thenReturn("false");
            adminService.registerKnownFlags();

            assertThatThrownBy(() -> adminService.toggleWithCheck("mexilhao.ranking.enabled", true))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Toggle de feature flags desabilitado");

            assertThat(adminService.isEnabled("mexilhao.ranking.enabled")).isFalse();
        }

        @Test
        @DisplayName("guarda-chuva desabilitada: toggle (sem check) ainda funciona")
        void guardaChuvaDesabilitada_toggleSemCheckFunciona() {
            when(environment.getProperty("admin.features.toggle-enabled")).thenReturn("false");
            when(environment.getProperty("mexilhao.ranking.enabled")).thenReturn("false");
            adminService.registerKnownFlags();

            adminService.toggle("mexilhao.ranking.enabled", true);
            assertThat(adminService.isEnabled("mexilhao.ranking.enabled")).isTrue();
        }

        @Test
        @DisplayName("guarda-chuva habilitada: toggle em flag read-only propaga o erro original")
        void guardaChuvaHabilitada_toggleReadOnly() {
            adminService.registerKnownFlags();
            assertThatThrownBy(() -> adminService.toggleWithCheck("migration.enabled", true))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("read-only");
        }
    }
}

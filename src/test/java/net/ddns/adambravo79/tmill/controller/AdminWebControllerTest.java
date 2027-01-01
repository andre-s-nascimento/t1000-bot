/* (c) 2026 | 30/09/2026 */
package net.ddns.adambravo79.tmill.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Month;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.env.Environment;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.ui.Model;
import org.springframework.util.ReflectionUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import lombok.SneakyThrows;
import net.ddns.adambravo79.tmill.client.AzureTtsClient;
import net.ddns.adambravo79.tmill.client.TmdbClient;
import net.ddns.adambravo79.tmill.dto.MigrationResult;
import net.ddns.adambravo79.tmill.model.AutoResponseOverride;
import net.ddns.adambravo79.tmill.model.Birthday;
import net.ddns.adambravo79.tmill.repository.BirthdayRepository;
import net.ddns.adambravo79.tmill.repository.ReleaseNotifiedRepository;
import net.ddns.adambravo79.tmill.service.AutoResponseService;
import net.ddns.adambravo79.tmill.service.BirthdayService;
import net.ddns.adambravo79.tmill.service.DailyDigestService;
import net.ddns.adambravo79.tmill.service.DailyReleasesService;
import net.ddns.adambravo79.tmill.service.EasterEggService;
import net.ddns.adambravo79.tmill.service.MexilhaoRankingScheduler;
import net.ddns.adambravo79.tmill.service.MigrationService;
import net.ddns.adambravo79.tmill.service.PodcastPublisherService;
import net.ddns.adambravo79.tmill.service.ReminderDispatcher;
import net.ddns.adambravo79.tmill.service.SalaVipService;
import net.ddns.adambravo79.tmill.service.StaticWorldCupService;
import net.ddns.adambravo79.tmill.service.TelegramModerationService;
import net.ddns.adambravo79.tmill.service.TempDirService;
import net.ddns.adambravo79.tmill.service.TorrentLaunchService;
import net.ddns.adambravo79.tmill.service.WorldCupSchedulerService;
import net.ddns.adambravo79.tmill.service.cache.FileTranscriptionCacheService;
import net.ddns.adambravo79.tmill.service.config.AdminConfigService;
import net.ddns.adambravo79.tmill.service.config.SalaVipConfigService;
import net.ddns.adambravo79.tmill.service.config.WorldCupTeamsService;
import net.ddns.adambravo79.tmill.service.feature.FeatureFlagAdminService;
import net.ddns.adambravo79.tmill.service.prompt.PromptRegistryService;
import net.ddns.adambravo79.tmill.telegram.core.TelegramFacade;
import net.ddns.adambravo79.tmill.telegram.exception.TelegramExceptionHandler;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class AdminWebControllerTest {

    @Mock private EasterEggService easterEggService;
    @Mock private DailyDigestService dailyDigestService;
    @Mock private AutoResponseService autoResponseService;
    @Mock private WorldCupSchedulerService worldCupSchedulerService;
    @Mock private StaticWorldCupService staticWorldCupService;
    @Mock private TelegramFacade telegramFacade;
    @Mock private DailyReleasesService dailyReleasesService;
    @Mock private ReleaseNotifiedRepository releaseNotifiedRepository;
    @Mock private AzureTtsClient azureTtsClient;
    @Mock private PodcastPublisherService podcastPublisherService;
    @Mock private FileTranscriptionCacheService cacheService;
    @Mock private Environment environment;
    @Mock private ResourceLoader resourceLoader;
    @Mock private ObjectMapper objectMapper;
    @Mock private TempDirService tempDirService;
    @Mock private BirthdayService birthdayService;
    @Mock private BirthdayRepository birthdayRepository;
    @Mock private MigrationService migrationService;
    @Mock private FeatureFlagAdminService featureFlagAdminService;
    @Mock private PromptRegistryService promptRegistryService;
    @Mock private WorldCupTeamsService teamsService;
    @Mock private TelegramExceptionHandler telegramExceptionHandler;
    @Mock private TmdbClient tmdbClient;
    @Mock private AdminConfigService adminConfigService;
    @Mock private TelegramModerationService telegramModerationService;
    @Mock private SalaVipService salaVipService;
    @Mock private SalaVipConfigService salaVipConfigService;
    @Mock private TorrentLaunchService torrentLaunchService;
    @Mock private ReminderDispatcher reminderDispatcher;
    @Mock private MexilhaoRankingScheduler mexilhaoRankingScheduler;
    @Mock private net.ddns.adambravo79.tmill.service.OscarService oscarService;

    private AdminWebController controller;
    private MockMvc mockMvc;

    private static final long SHOWCASE_CHAT_ID = -1003703557250L;

    @BeforeEach
    void setUp() {
        controller =
                new AdminWebController(
                        easterEggService,
                        dailyDigestService,
                        autoResponseService,
                        worldCupSchedulerService,
                        staticWorldCupService,
                        telegramFacade,
                        dailyReleasesService,
                        releaseNotifiedRepository,
                        azureTtsClient,
                        podcastPublisherService,
                        cacheService,
                        environment,
                        resourceLoader,
                        objectMapper,
                        tempDirService,
                        birthdayService,
                        birthdayRepository,
                        migrationService,
                        featureFlagAdminService,
                        promptRegistryService,
                        teamsService,
                        telegramExceptionHandler,
                        tmdbClient,
                        adminConfigService,
                        telegramModerationService,
                        salaVipService,
                        salaVipConfigService,
                        torrentLaunchService,
                        reminderDispatcher,
                        mexilhaoRankingScheduler,
                        oscarService);

        ReflectionTestUtils.setField(controller, "worldcupEnabled", true);
        ReflectionTestUtils.setField(controller, "ownerId", 999L);
        ReflectionTestUtils.setField(controller, "publishChatId", 555L);
        ReflectionTestUtils.setField(controller, "botAllowedChats", "111,222");
        ReflectionTestUtils.setField(controller, "digestChatIdsStr", "333,444");
        ReflectionTestUtils.setField(controller, "migrationSqlitePath", "./data/test.db");
        ReflectionTestUtils.setField(
                controller, "defaultSalavipPath", "file:/app/config/sala-vip.json");
        ReflectionTestUtils.setField(
                controller, "defaultSalavipConfigPath", "file:/app/config/salavip-config.json");

        lenient().when(adminConfigService.getShowcaseChatId()).thenReturn(SHOWCASE_CHAT_ID);
        lenient()
                .when(featureFlagAdminService.isEnabled("admin.debug-cache.enabled"))
                .thenReturn(true);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    private RedirectAttributes newRedirectAttributes() {
        return new RedirectAttributesModelMap();
    }

    // =========================================================================
    // PÁGINA PRINCIPAL
    // =========================================================================

    @Test
    @DisplayName("adminPage: adiciona atributos ao model")
    void adminPage_devePopularModel() {
        Model model = new ExtendedModelMap();

        String view = controller.adminPage(model);

        assertThat(view).isEqualTo("admin");
        assertThat(model.getAttribute("worldcupEnabled")).isEqualTo(true);
        assertThat(model.getAttribute("ownerId")).isEqualTo(999L);
        assertThat(model.getAttribute("publishChatId")).isEqualTo(555L);
        assertThat(model.getAttribute("now")).isNotNull();
        assertThat(model.getAttribute("availableChatIds")).isNotNull();
    }

    @Test
    @DisplayName("adminPage: unifica botAllowedChats + digestChatIds")
    @SuppressWarnings("unchecked")
    void adminPage_unificaChatIds() {
        Model model = new ExtendedModelMap();
        controller.adminPage(model);

        var chats = (java.util.Set<String>) model.getAttribute("availableChatIds");
        assertThat(chats).containsExactlyInAnyOrder("111", "222", "333", "444");
    }

    @Test
    @DisplayName("adminPage: lida com botAllowedChats e digestChatIds vazios")
    @SuppressWarnings("unchecked")
    void adminPage_chatsVazios() {
        ReflectionTestUtils.setField(controller, "botAllowedChats", "");
        ReflectionTestUtils.setField(controller, "digestChatIdsStr", "  ");

        Model model = new ExtendedModelMap();
        controller.adminPage(model);

        var chats = (java.util.Set<String>) model.getAttribute("availableChatIds");
        assertThat(chats).isEmpty();
    }

    // =========================================================================
    // FALA T1000 (TEXTO)
    // =========================================================================

    @Test
    @DisplayName("falaT1000: mensagem válida retorna OK")
    void falaT1000_mensagemValida() throws Exception {
        doNothing().when(telegramFacade).enviarMensagemHtml(eq(123L), anyString());

        mockMvc.perform(
                        post("/admin-web/fala-t1000")
                                .param("message", "Olá")
                                .param("chatId", "123"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Mensagem enviada para o chat 123")));

        verify(telegramFacade).enviarMensagemHtml(123L, "Olá");
    }

    @Test
    @DisplayName("falaT1000: mensagem vazia retorna 400")
    void falaT1000_mensagemVazia() throws Exception {
        mockMvc.perform(post("/admin-web/fala-t1000").param("message", "").param("chatId", "123"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("obrigatório")));
    }

    @Test
    @DisplayName("falaT1000: mensagem ausente retorna 400")
    void falaT1000_mensagemAusente() throws Exception {
        mockMvc.perform(post("/admin-web/fala-t1000").param("chatId", "123"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("falaT1000: parseMode não-HTML usa enviarMensagem")
    void falaT1000_parseModeNaoHtml() throws Exception {
        doNothing().when(telegramFacade).enviarMensagem(eq(123L), anyString());

        mockMvc.perform(
                        post("/admin-web/fala-t1000")
                                .param("message", "Olá")
                                .param("chatId", "123")
                                .param("parseMode", "MarkdownV2"))
                .andExpect(status().isOk());

        verify(telegramFacade).enviarMensagem(123L, "Olá");
        verify(telegramFacade, never()).enviarMensagemHtml(anyLong(), anyString());
    }

    @Test
    @DisplayName("falaT1000: falha no envio retorna 500 com MSG_ERRO_INTERNO")
    void falaT1000_falhaEnvio() throws Exception {
        doThrow(new RuntimeException("Falha"))
                .when(telegramFacade)
                .enviarMensagemHtml(anyLong(), anyString());

        mockMvc.perform(
                        post("/admin-web/fala-t1000")
                                .param("message", "Olá")
                                .param("chatId", "123"))
                .andExpect(status().is5xxServerError())
                .andExpect(content().string(containsString("Erro interno")));
    }

    @Test
    @DisplayName("falaT1000: sem chatId usa ownerId")
    void falaT1000_semChatIdUsaOwner() throws Exception {
        doNothing().when(telegramFacade).enviarMensagemHtml(anyLong(), anyString());

        mockMvc.perform(post("/admin-web/fala-t1000").param("message", "Olá"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("chat 999")));

        verify(telegramFacade).enviarMensagemHtml(eq(999L), anyString());
    }

    // =========================================================================
    // FALA T1000 TTS
    // =========================================================================

    @Test
    @SneakyThrows
    @DisplayName("falaT1000Tts: texto válido retorna OK")
    void falaT1000Tts_textoValido() {
        byte[] audio = {1, 2, 3};
        Path tempPath = Paths.get("/tmp/tts_audio.mp3");
        Path finalPath = Paths.get("/tmp/Cronicas-do-T1000-Audio-1.mp3");

        when(azureTtsClient.synthesizeFullText("Test")).thenReturn(audio);
        when(tempDirService.createTempFile(anyString(), anyString())).thenReturn(tempPath);
        when(telegramFacade.enviarMidia(anyLong(), anyString(), anyString())).thenReturn(true);

        try (var mockedFiles = mockStatic(Files.class)) {
            mockedFiles
                    .when(() -> Files.write(any(Path.class), any(byte[].class)))
                    .thenReturn(tempPath);
            mockedFiles
                    .when(() -> Files.move(any(Path.class), any(Path.class)))
                    .thenReturn(finalPath);
            mockedFiles.when(() -> Files.deleteIfExists(any(Path.class))).thenReturn(true);
            mockedFiles.when(() -> Files.exists(any(Path.class))).thenReturn(false);

            mockMvc.perform(
                            post("/admin-web/fala-t1000-tts")
                                    .param("message", "Test")
                                    .param("chatId", "123"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Áudio enviado com sucesso")));

            verify(telegramFacade).enviarMidia(eq(123L), anyString(), contains("Skynet"));
        }
    }

    @Test
    @DisplayName("falaT1000Tts: mensagem vazia retorna 400")
    void falaT1000Tts_mensagemVazia() throws Exception {
        mockMvc.perform(
                        post("/admin-web/fala-t1000-tts")
                                .param("message", "")
                                .param("chatId", "123"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("obrigatório")));
    }

    @Test
    @DisplayName("falaT1000Tts: TTS retorna áudio vazio → 500")
    void falaT1000Tts_audioVazio() throws Exception {
        when(azureTtsClient.synthesizeFullText("Test")).thenReturn(new byte[0]);

        mockMvc.perform(
                        post("/admin-web/fala-t1000-tts")
                                .param("message", "Test")
                                .param("chatId", "123"))
                .andExpect(status().is5xxServerError())
                .andExpect(content().string(containsString("Falha na síntese")));
    }

    @Test
    @DisplayName("falaT1000Tts: TTS lança exceção → 500 MSG_ERRO_INTERNO")
    void falaT1000Tts_ttsLancaExcecao() throws Exception {
        when(azureTtsClient.synthesizeFullText("Test")).thenThrow(new RuntimeException("TTS down"));

        mockMvc.perform(
                        post("/admin-web/fala-t1000-tts")
                                .param("message", "Test")
                                .param("chatId", "123"))
                .andExpect(status().is5xxServerError())
                .andExpect(content().string(containsString("Erro interno")));
    }

    @Test
    @SneakyThrows
    @DisplayName("falaT1000Tts: sem chatId usa ownerId")
    void falaT1000Tts_semChatIdUsaOwner() {
        byte[] audio = {1, 2, 3};
        Path tempPath = Paths.get("/tmp/tts_audio.mp3");
        when(azureTtsClient.synthesizeFullText("Test")).thenReturn(audio);
        when(tempDirService.createTempFile(anyString(), anyString())).thenReturn(tempPath);
        when(telegramFacade.enviarMidia(anyLong(), anyString(), anyString())).thenReturn(true);

        try (var mockedFiles = mockStatic(Files.class)) {
            mockedFiles
                    .when(() -> Files.write(any(Path.class), any(byte[].class)))
                    .thenReturn(tempPath);
            mockedFiles
                    .when(() -> Files.move(any(Path.class), any(Path.class)))
                    .thenReturn(tempPath);
            mockedFiles.when(() -> Files.deleteIfExists(any(Path.class))).thenReturn(true);
            mockedFiles.when(() -> Files.exists(any(Path.class))).thenReturn(false);

            mockMvc.perform(post("/admin-web/fala-t1000-tts").param("message", "Test"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("chat 999")));
        }
    }

    @Test
    @SneakyThrows
    @DisplayName("KI-001 residual: falaT1000Tts responde 500 se enviarMidia retornar false")
    void falaT1000Tts_midiaRetornaFalse_retorna500() {
        byte[] audio = {1, 2, 3};
        Path tempPath = Paths.get("/tmp/tts_audio.mp3");
        when(azureTtsClient.synthesizeFullText("Test")).thenReturn(audio);
        when(tempDirService.createTempFile(anyString(), anyString())).thenReturn(tempPath);
        // enviarMidia=false → o WebController NÃO tem fallback explícito → 500 direto
        when(telegramFacade.enviarMidia(anyLong(), anyString(), anyString())).thenReturn(false);

        try (var mockedFiles = mockStatic(Files.class)) {
            mockedFiles
                    .when(() -> Files.write(any(Path.class), any(byte[].class)))
                    .thenReturn(tempPath);
            mockedFiles
                    .when(() -> Files.move(any(Path.class), any(Path.class)))
                    .thenReturn(tempPath);
            mockedFiles.when(() -> Files.deleteIfExists(any(Path.class))).thenReturn(true);
            mockedFiles.when(() -> Files.exists(any(Path.class))).thenReturn(false);

            mockMvc.perform(
                            post("/admin-web/fala-t1000-tts")
                                    .param("message", "Test")
                                    .param("chatId", "123"))
                    .andExpect(status().is5xxServerError())
                    .andExpect(content().string(containsString("Falha ao enviar áudio")));

            verify(telegramFacade).enviarMidia(eq(123L), anyString(), anyString());
        }
    }

    // =========================================================================
    // TEST AZURE TTS
    // =========================================================================

    @Test
    @DisplayName("testAzureTts: publishChatId=0 → flash error")
    void testAzureTts_publishChatIdZero() {
        ReflectionTestUtils.setField(controller, "publishChatId", 0L);
        RedirectAttributes attrs = newRedirectAttributes();

        String view = controller.testAzureTts(attrs);
        @SuppressWarnings("unchecked")
        Map<String, Object> flashAttributes =
                (Map<String, Object>) (Map<?, ?>) attrs.getFlashAttributes();

        assertThat(view).isEqualTo("redirect:/admin-web");
        assertThat(flashAttributes).containsEntry("error", "publishChatId não configurado.");
    }

    @Test
    @DisplayName("testAzureTts: áudio vazio → flash error")
    void testAzureTts_audioVazio() {
        when(azureTtsClient.synthesizeFullText(anyString())).thenReturn(new byte[0]);
        RedirectAttributes attrs = newRedirectAttributes();

        String view = controller.testAzureTts(attrs);

        assertThat(view).isEqualTo("redirect:/admin-web");
        assertThat(attrs.getFlashAttributes().get("error").toString()).contains("Falha na síntese");
    }

    @Test
    @SneakyThrows
    @DisplayName("testAzureTts: sucesso → flash success")
    void testAzureTts_sucesso() {
        byte[] audio = {1, 2, 3};
        Path tempPath = Paths.get("/tmp/test_azure.mp3");
        when(azureTtsClient.synthesizeFullText(anyString())).thenReturn(audio);
        when(tempDirService.createTempFile(anyString(), anyString())).thenReturn(tempPath);
        when(telegramFacade.enviarMidia(anyLong(), anyString(), anyString())).thenReturn(true);

        try (var mockedFiles = mockStatic(Files.class)) {
            mockedFiles
                    .when(() -> Files.write(any(Path.class), any(byte[].class)))
                    .thenReturn(tempPath);
            mockedFiles.when(() -> Files.deleteIfExists(any(Path.class))).thenReturn(true);
            mockedFiles.when(() -> Files.exists(any(Path.class))).thenReturn(false);

            RedirectAttributes attrs = newRedirectAttributes();
            String view = controller.testAzureTts(attrs);

            assertThat(view).isEqualTo("redirect:/admin-web");
            assertThat(attrs.getFlashAttributes().get("success").toString())
                    .contains("Áudio de teste enviado");
        }
    }

    @Test
    @SneakyThrows
    @DisplayName("KI-001 residual: testAzureTts responde flash error se enviarMidia retornar false")
    void testAzureTts_midiaRetornaFalse_flashError() {
        byte[] audio = {1, 2, 3};
        Path tempPath = Paths.get("/tmp/test_azure.mp3");
        when(azureTtsClient.synthesizeFullText(anyString())).thenReturn(audio);
        when(tempDirService.createTempFile(anyString(), anyString())).thenReturn(tempPath);
        when(telegramFacade.enviarMidia(anyLong(), anyString(), anyString())).thenReturn(false);

        try (var mockedFiles = mockStatic(Files.class)) {
            mockedFiles
                    .when(() -> Files.write(any(Path.class), any(byte[].class)))
                    .thenReturn(tempPath);
            mockedFiles.when(() -> Files.deleteIfExists(any(Path.class))).thenReturn(true);
            mockedFiles.when(() -> Files.exists(any(Path.class))).thenReturn(false);

            RedirectAttributes attrs = newRedirectAttributes();
            String view = controller.testAzureTts(attrs);

            assertThat(view).isEqualTo("redirect:/admin-web");
            assertThat(attrs.getFlashAttributes().get("error").toString())
                    .contains("Falha ao enviar áudio");
        }
    }

    @Test
    @DisplayName("testAzureTts: exceção → flash error")
    void testAzureTts_excecao() {
        when(azureTtsClient.synthesizeFullText(anyString()))
                .thenThrow(new RuntimeException("TTS down"));
        RedirectAttributes attrs = newRedirectAttributes();

        String view = controller.testAzureTts(attrs);

        assertThat(view).isEqualTo("redirect:/admin-web");
        assertThat(attrs.getFlashAttributes().get("error").toString()).contains("Erro interno");
    }

    // =========================================================================
    // COPA — habilitado/desabilitado
    // =========================================================================

    @Test
    @DisplayName("testWorldCup: desabilitado → flash error")
    void testWorldCup_desabilitado() {
        ReflectionTestUtils.setField(controller, "worldcupEnabled", false);
        RedirectAttributes attrs = newRedirectAttributes();

        String view = controller.testWorldCup(attrs);
        @SuppressWarnings("unchecked")
        Map<String, Object> flashAttributes =
                (Map<String, Object>) (Map<?, ?>) attrs.getFlashAttributes();

        assertThat(view).isEqualTo("redirect:/admin-web");
        assertThat(flashAttributes).containsEntry("error", "Copa desabilitada.");

        verifyNoInteractions(worldCupSchedulerService);
    }

    @Test
    @DisplayName("testWorldCup: habilitado → flash success")
    void testWorldCup_habilitado() {
        RedirectAttributes attrs = newRedirectAttributes();

        String view = controller.testWorldCup(attrs);

        assertThat(view).isEqualTo("redirect:/admin-web");
        assertThat(attrs.getFlashAttributes().get("success").toString())
                .contains("Envio manual da Copa disparado");
        verify(worldCupSchedulerService).sendManualTest();
    }

    @Test
    @DisplayName("testWorldCupShowcase: desabilitado → flash error")
    void testWorldCupShowcase_desabilitado() {
        ReflectionTestUtils.setField(controller, "worldcupEnabled", false);
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testWorldCupShowcase(123L, attrs);

        @SuppressWarnings("unchecked")
        Map<String, Object> flashAttributes =
                (Map<String, Object>) (Map<?, ?>) attrs.getFlashAttributes();

        assertThat(flashAttributes).containsEntry("error", "Copa desabilitada.");

        verifyNoInteractions(worldCupSchedulerService);
    }

    @Test
    @DisplayName("testWorldCupShowcase: chatId explícito")
    void testWorldCupShowcase_chatId() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testWorldCupShowcase(777L, attrs);

        verify(worldCupSchedulerService).sendManualTestToChat(777L);
        assertThat(attrs.getFlashAttributes().get("success").toString()).contains("777");
    }

    @Test
    @DisplayName("testWorldCupShowcase: sem chatId usa ownerId")
    void testWorldCupShowcase_semChatId() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testWorldCupShowcase(null, attrs);

        verify(worldCupSchedulerService).sendManualTestToChat(999L);
    }

    @Test
    @DisplayName("testWorldCupNoon: habilitado → dispara")
    void testWorldCupNoon_habilitado() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testWorldCupNoon(attrs);

        verify(worldCupSchedulerService).sendNoonMatches();
        assertThat(attrs.getFlashAttributes().get("success").toString()).contains("meio-dia");
    }

    @Test
    @DisplayName("testWorldCupNoon: desabilitado → flash error")
    void testWorldCupNoon_desabilitado() {
        ReflectionTestUtils.setField(controller, "worldcupEnabled", false);
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testWorldCupNoon(attrs);

        @SuppressWarnings("unchecked")
        Map<String, Object> flashAttributes =
                (Map<String, Object>) (Map<?, ?>) attrs.getFlashAttributes();

        assertThat(flashAttributes).containsEntry("error", "Copa desabilitada.");
    }

    @Test
    @DisplayName("testWorldCupEvening: habilitado → dispara")
    void testWorldCupEvening_habilitado() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testWorldCupEvening(attrs);

        verify(worldCupSchedulerService).sendEveningMatches();
    }

    @Test
    @DisplayName("testWorldCupNoonShowcase: dispara para chat explícito")
    void testWorldCupNoonShowcase_chatId() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testWorldCupNoonShowcase(888L, attrs);

        verify(worldCupSchedulerService).sendNoonMatchesToChat(888L);
    }

    @Test
    @DisplayName("testWorldCupEveningShowcase: dispara para chat explícito")
    void testWorldCupEveningShowcase_chatId() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testWorldCupEveningShowcase(888L, attrs);

        verify(worldCupSchedulerService).sendEveningMatchesToChat(888L);
    }

    @Test
    @DisplayName("reloadWorldCup: recarrega e flash success")
    void reloadWorldCup_sucesso() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.reloadWorldCup(attrs);

        verify(staticWorldCupService).reload();
        assertThat(attrs.getFlashAttributes().get("success").toString()).contains("recarregados");
    }

    @Test
    @DisplayName("reloadWorldCupShowcase: envia notificação para chat")
    void reloadWorldCupShowcase_sucesso() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.reloadWorldCupShowcase(123L, attrs);

        verify(staticWorldCupService).reload();
        verify(telegramFacade).enviarMensagemHtml(eq(123L), anyString());
        assertThat(attrs.getFlashAttributes().get("success").toString()).contains("123");
    }

    @Test
    @DisplayName("reloadWorldCupShowcase: HttpClientErrorException é silenciada")
    void reloadWorldCupShowcase_erroHttp() {
        doThrow(new HttpClientErrorException(org.springframework.http.HttpStatus.FORBIDDEN))
                .when(telegramFacade)
                .enviarMensagemHtml(anyLong(), anyString());

        RedirectAttributes attrs = newRedirectAttributes();
        controller.reloadWorldCupShowcase(123L, attrs);

        assertThat(attrs.getFlashAttributes().get("success")).isNotNull();
    }

    @Test
    @DisplayName("testWorldCupResults: data inválida → flash error")
    void testWorldCupResults_dataInvalida() {
        RedirectAttributes attrs = newRedirectAttributes();
        @SuppressWarnings("unchecked")
        Map<String, Object> flashAttributes =
                (Map<String, Object>) (Map<?, ?>) attrs.getFlashAttributes();

        controller.testWorldCupResults("data-muito-invalida-xyz", 123L, attrs);

        assertThat(flashAttributes).containsEntry("error", "Data inválida.");
        verifyNoInteractions(worldCupSchedulerService);
    }

    @Test
    @DisplayName("testWorldCupResults: 'ontem' → envia")
    void testWorldCupResults_ontem() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testWorldCupResults("ontem", 123L, attrs);

        verify(worldCupSchedulerService).sendResultsToChat(eq(123L), any());
        assertThat(attrs.getFlashAttributes().get("success")).isNotNull();
    }

    // =========================================================================
    // DIGEST / RELEASES
    // =========================================================================

    @Test
    @DisplayName("testMorningDigest: dispara e flash success")
    void testMorningDigest_sucesso() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testMorningDigest(attrs);

        verify(dailyDigestService).generateMorningDigest();
        assertThat(attrs.getFlashAttributes().get("success").toString()).contains("manhã");
    }

    @Test
    @DisplayName("testEveningDigest: dispara e flash success")
    void testEveningDigest_sucesso() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testEveningDigest(attrs);

        verify(dailyDigestService).generateEveningDigest();
    }

    @Test
    @DisplayName("customDigest: datas válidas → flash success")
    void customDigest_datasValidas() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.customDigest("2026-01-01", "2026-01-31", 123L, attrs);

        verify(dailyDigestService).generateDigestCustom(any(), any(), eq(123L));
        assertThat(attrs.getFlashAttributes().get("success")).isNotNull();
    }

    @Test
    @DisplayName("customDigest: data inválida → flash error")
    void customDigest_dataInvalida() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.customDigest("data-invalida", "2026-01-31", 123L, attrs);

        assertThat(attrs.getFlashAttributes().get("error").toString()).contains("Formato de data");
        verifyNoInteractions(dailyDigestService);
    }

    @Test
    @DisplayName("customDigest: exceção do service → flash error")
    void customDigest_excecao() {
        doThrow(new RuntimeException("boom"))
                .when(dailyDigestService)
                .generateDigestCustom(any(), any(), any());

        RedirectAttributes attrs = newRedirectAttributes();
        controller.customDigest("2026-01-01", "2026-01-31", 123L, attrs);

        assertThat(attrs.getFlashAttributes().get("error").toString()).contains("Erro interno");
    }

    @Test
    @DisplayName("testDailyReleases: dispara e flash success")
    void testDailyReleases_sucesso() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testDailyReleases(attrs);

        verify(dailyReleasesService).sendHourlyReleases();
    }

    @Test
    @DisplayName("testWeeklyDigest: dispara e flash success")
    void testWeeklyDigest_sucesso() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testWeeklyDigest(attrs);

        verify(dailyReleasesService).sendWeeklyDigest();
    }

    // =========================================================================
    // AUTO-RESPONSE
    // =========================================================================

    @Test
    @DisplayName("testAutoResponse: encontrada, sem animation → enviarMensagemHtml")
    void testAutoResponse_semAnimation() throws Exception {
        AutoResponseOverride response = new AutoResponseOverride("Olá!", null);
        when(autoResponseService.getResponseRule(any(), eq("oi"), any()))
                .thenReturn(Optional.of(response));
        doNothing().when(telegramFacade).enviarMensagemHtml(anyLong(), anyString());

        mockMvc.perform(
                        post("/admin-web/test-auto-response")
                                .param("message", "oi")
                                .param("chatId", "123"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Resposta automática enviada")));

        verify(telegramFacade).enviarMensagemHtml(eq(123L), anyString());
    }

    @Test
    @DisplayName("testAutoResponse: encontrada, com animation válida → enviarMidia")
    void testAutoResponse_comAnimation() throws Exception {
        AutoResponseOverride response =
                new AutoResponseOverride("Olá!", "https://example.com/a.mp4");
        when(autoResponseService.getResponseRule(any(), eq("oi"), any()))
                .thenReturn(Optional.of(response));
        when(telegramFacade.enviarMidia(anyLong(), anyString(), anyString())).thenReturn(true);

        mockMvc.perform(
                        post("/admin-web/test-auto-response")
                                .param("message", "oi")
                                .param("chatId", "123"))
                .andExpect(status().isOk());

        verify(telegramFacade).enviarMidia(eq(123L), eq("https://example.com/a.mp4"), anyString());
    }

    @Test
    @DisplayName("testAutoResponse: não encontrada → mensagem informativa")
    void testAutoResponse_naoEncontrada() throws Exception {
        when(autoResponseService.getResponseRule(any(), anyString(), any()))
                .thenReturn(Optional.empty());

        mockMvc.perform(
                        post("/admin-web/test-auto-response")
                                .param("message", "xyz")
                                .param("chatId", "123"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nenhuma resposta")));
    }

    @Test
    @DisplayName("testAutoResponse: mensagem vazia → 400")
    void testAutoResponse_mensagemVazia() throws Exception {
        mockMvc.perform(post("/admin-web/test-auto-response").param("message", ""))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("testAutoResponse: exceção → 500 MSG_ERRO_INTERNO")
    void testAutoResponse_excecao() throws Exception {
        when(autoResponseService.getResponseRule(any(), anyString(), any()))
                .thenThrow(new RuntimeException("boom"));

        mockMvc.perform(
                        post("/admin-web/test-auto-response")
                                .param("message", "oi")
                                .param("chatId", "123"))
                .andExpect(status().is5xxServerError())
                .andExpect(content().string(containsString("Erro interno")));
    }

    @Test
    @DisplayName("KI-001 residual: testAutoResponse responde 500 se enviarMidia retornar false")
    void testAutoResponse_midiaRetornaFalse_retorna500() throws Exception {
        AutoResponseOverride response =
                new AutoResponseOverride("Olá!", "https://example.com/a.mp4");
        when(autoResponseService.getResponseRule(any(), eq("oi"), any()))
                .thenReturn(Optional.of(response));
        // enviarMidia=false → controller Web NÃO tem fallback explícito → 500 direto
        when(telegramFacade.enviarMidia(anyLong(), anyString(), anyString())).thenReturn(false);

        mockMvc.perform(
                        post("/admin-web/test-auto-response")
                                .param("message", "oi")
                                .param("chatId", "123"))
                .andExpect(status().is5xxServerError())
                .andExpect(content().string(containsString("Falha ao enviar")));

        verify(telegramFacade).enviarMidia(eq(123L), eq("https://example.com/a.mp4"), anyString());
    }

    @Test
    @DisplayName("debugAutoResponse: encontrada")
    void debugAutoResponse_encontrada() throws Exception {
        AutoResponseOverride response = new AutoResponseOverride("Olá!", null);
        when(autoResponseService.getResponseRule(any(), eq("oi"), any()))
                .thenReturn(Optional.of(response));

        mockMvc.perform(get("/admin-web/debug-auto-response").param("message", "oi"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.found").value(true))
                .andExpect(jsonPath("$.response").value("Olá!"));
    }

    @Test
    @DisplayName("debugAutoResponse: não encontrada")
    void debugAutoResponse_naoEncontrada() throws Exception {
        when(autoResponseService.getResponseRule(any(), anyString(), any()))
                .thenReturn(Optional.empty());

        mockMvc.perform(get("/admin-web/debug-auto-response").param("message", "xyz"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.found").value(false));
    }

    @Test
    @DisplayName("listAutoResponseRules: retorna contagem e summary")
    void listAutoResponseRules_sucesso() throws Exception {
        when(autoResponseService.getRulesCount()).thenReturn(5);
        when(autoResponseService.getRulesSummary()).thenReturn(Map.of("bom dia", "response=x"));

        mockMvc.perform(get("/admin-web/auto-response-rules"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRules").value(5));
    }

    // =========================================================================
    // RELOAD DE PROMPTS
    // =========================================================================

    @Test
    @DisplayName("reloadPrompts: sucesso → recarrega e flash success")
    void reloadPrompts_sucesso() {
        RedirectAttributes attrs = newRedirectAttributes();

        String view = controller.reloadPrompts(attrs);

        @SuppressWarnings("unchecked")
        Map<String, Object> flashAttributes =
                (Map<String, Object>) (Map<?, ?>) attrs.getFlashAttributes();

        assertThat(view).isEqualTo("redirect:/admin-web");
        verify(promptRegistryService).reload();
        assertThat(flashAttributes)
                .containsEntry("success", "Prompts e personas recarregados com sucesso.");
    }

    @Test
    @DisplayName("reloadPrompts: exceção → flash error")
    void reloadPrompts_excecao() {
        doThrow(new RuntimeException("Falha ao recarregar prompts"))
                .when(promptRegistryService)
                .reload();

        RedirectAttributes attrs = newRedirectAttributes();

        String view = controller.reloadPrompts(attrs);
        @SuppressWarnings("unchecked")
        Map<String, Object> flashAttributes =
                (Map<String, Object>) (Map<?, ?>) attrs.getFlashAttributes();

        assertThat(view).isEqualTo("redirect:/admin-web");
        verify(promptRegistryService).reload();
        assertThat(flashAttributes)
                .containsEntry("error", "Erro interno. Verifique os logs do servidor.");
    }

    // =========================================================================
    // ADMIN — limpeza/recarregamento
    // =========================================================================

    @Test
    @DisplayName("clearReleases: sucesso → flash success")
    void clearReleases_sucesso() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.clearReleases(attrs);

        verify(releaseNotifiedRepository).clearAll();
        assertThat(attrs.getFlashAttributes().get("success")).isNotNull();
    }

    @Test
    @DisplayName("clearReleases: exceção → flash error")
    void clearReleases_excecao() {
        doThrow(new RuntimeException("boom")).when(releaseNotifiedRepository).clearAll();
        RedirectAttributes attrs = newRedirectAttributes();

        controller.clearReleases(attrs);

        assertThat(attrs.getFlashAttributes().get("error").toString()).contains("Erro interno");
    }

    @Test
    @DisplayName("clearAllData: sucesso com contagem")
    void clearAllData_sucesso() {
        when(releaseNotifiedRepository.deleteAll()).thenReturn(7);
        RedirectAttributes attrs = newRedirectAttributes();

        controller.clearAllData(attrs);

        assertThat(attrs.getFlashAttributes().get("success").toString()).contains("7");
    }

    @Test
    @DisplayName("clearAllData: exceção → flash error")
    void clearAllData_excecao() {
        doThrow(new RuntimeException("boom")).when(releaseNotifiedRepository).deleteAll();
        RedirectAttributes attrs = newRedirectAttributes();

        controller.clearAllData(attrs);

        assertThat(attrs.getFlashAttributes().get("error")).isNotNull();
    }

    @Test
    @DisplayName("reloadAutoResponses: chama service e flash success")
    void reloadAutoResponses_sucesso() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.reloadAutoResponses(attrs);

        verify(autoResponseService).reload();
        assertThat(attrs.getFlashAttributes().get("success").toString()).contains("recarregadas");
    }

    @Test
    @DisplayName("reloadEasterEggs: chama service e flash success")
    void reloadEasterEggs_sucesso() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.reloadEasterEggs(attrs);

        verify(easterEggService).reload();
    }

    // =========================================================================
    // PODCAST
    // =========================================================================

    @Test
    @DisplayName("testPodcast: datas válidas → flash success e chama async")
    void testPodcast_datasValidas() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testPodcast("2026-01-01", "2026-01-31", 123L, attrs);

        assertThat(attrs.getFlashAttributes().get("success").toString())
                .contains("Podcast agendado");
    }

    @Test
    @DisplayName("testPodcast: data inválida → flash error")
    void testPodcast_dataInvalida() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testPodcast("nao-e-data", "2026-01-31", 123L, attrs);

        assertThat(attrs.getFlashAttributes().get("error").toString()).contains("Formato de data");
    }

    @Test
    @DisplayName("testPodcast: start > end → flash error")
    void testPodcast_startDepoisDeEnd() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testPodcast("2026-12-31", "2026-01-01", 123L, attrs);

        assertThat(attrs.getFlashAttributes().get("error").toString()).contains("posterior");
    }

    @Test
    @DisplayName("testPodcastLatest: usa últimos 7 dias")
    void testPodcastLatest_sucesso() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testPodcastLatest(123L, attrs);

        assertThat(attrs.getFlashAttributes().get("success")).isNotNull();
    }

    @Test
    @DisplayName("testPodcastDays: dias inválidos (0) → flash error")
    void testPodcastDays_zero() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testPodcastDays(0, 123L, attrs);

        assertThat(attrs.getFlashAttributes().get("error").toString()).contains("entre 1 e 30");
    }

    @Test
    @DisplayName("testPodcastDays: dias inválidos (31) → flash error")
    void testPodcastDays_maiorQue30() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testPodcastDays(31, 123L, attrs);

        assertThat(attrs.getFlashAttributes().get("error")).isNotNull();
    }

    @Test
    @DisplayName("testPodcastDays: 7 dias → flash success")
    void testPodcastDays_sete() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testPodcastDays(7, 123L, attrs);

        assertThat(attrs.getFlashAttributes().get("success")).isNotNull();
    }

    // =========================================================================
    // 🆕 PODCAST — REENVIO POR SEXTA-FEIRA
    // =========================================================================

    @Nested
    @DisplayName("POST /admin-web/podcast/resend")
    class ResendPodcast {

        @Test
        @DisplayName("sem friday: usa última sexta e flash success")
        void semFriday_usaUltimaSexta() {
            RedirectAttributes attrs = newRedirectAttributes();

            String view = controller.resendPodcast(null, 123L, attrs);

            assertThat(view).isEqualTo("redirect:/admin-web");
            assertThat(attrs.getFlashAttributes().get("success").toString())
                    .contains("Reenvio agendado")
                    .contains("Chat: 123");
        }

        @Test
        @DisplayName("sem friday e sem chatId: usa ownerId")
        void semFriday_semChatId_usaOwner() {
            RedirectAttributes attrs = newRedirectAttributes();

            String view = controller.resendPodcast(null, null, attrs);

            assertThat(view).isEqualTo("redirect:/admin-web");
            assertThat(attrs.getFlashAttributes().get("success").toString()).contains("999");
        }

        @Test
        @DisplayName("friday inválida: flash error")
        void fridayInvalida_flashError() {
            RedirectAttributes attrs = newRedirectAttributes();

            String view = controller.resendPodcast("nao-e-data", 123L, attrs);

            assertThat(view).isEqualTo("redirect:/admin-web");
            assertThat(attrs.getFlashAttributes().get("error").toString())
                    .contains("Data inválida");
        }

        @Test
        @DisplayName("dia que não é sexta: flash error")
        void diaNaoSexta_flashError() {
            // 2026-10-13 é uma terça
            RedirectAttributes attrs = newRedirectAttributes();

            String view = controller.resendPodcast("2026-10-13", 123L, attrs);

            assertThat(view).isEqualTo("redirect:/admin-web");
            assertThat(attrs.getFlashAttributes().get("error").toString())
                    .contains("não é uma sexta-feira");
        }

        @Test
        @DisplayName("sexta 09/10/2026: flash success com período correto")
        void sextaValida_flashSuccess() {
            RedirectAttributes attrs = newRedirectAttributes();

            String view = controller.resendPodcast("2026-10-09", 123L, attrs);

            assertThat(view).isEqualTo("redirect:/admin-web");
            String flash = attrs.getFlashAttributes().get("success").toString();
            assertThat(flash).contains("2026-10-09").contains("2026-10-02").contains("Chat: 123");
        }

        @Test
        @DisplayName("sexta válida: dispara async com from/to corretos")
        void sextaValida_disparaAsync() {
            RedirectAttributes attrs = newRedirectAttributes();

            controller.resendPodcast("2026-10-09", 123L, attrs);

            Awaitility.await()
                    .atMost(java.time.Duration.ofSeconds(2))
                    .untilAsserted(
                            () ->
                                    verify(podcastPublisherService, atLeastOnce())
                                            .generateAndSendPodcast(
                                                    java.time.LocalDate.of(2026, Month.OCTOBER, 2),
                                                    java.time.LocalDate.of(2026, Month.OCTOBER, 9),
                                                    123L,
                                                    java.time.LocalDateTime.of(
                                                            2026, Month.OCTOBER, 2, 12, 0, 0),
                                                    java.time.LocalDateTime.of(
                                                            2026, Month.OCTOBER, 9, 11, 59, 59)));
        }

        @Test
        @DisplayName("sexta válida sem chatId: usa ownerId no async")
        void sextaValida_semChatId_usaOwner() {
            RedirectAttributes attrs = newRedirectAttributes();

            controller.resendPodcast("2026-10-09", null, attrs);

            Awaitility.await()
                    .atMost(java.time.Duration.ofSeconds(2))
                    .untilAsserted(
                            () ->
                                    verify(podcastPublisherService, atLeastOnce())
                                            .generateAndSendPodcast(
                                                    any(), any(), eq(999L), any(), any()));
        }

        @Test
        @DisplayName("erro no async: envia mensagem de erro no chat")
        void erroAsync_enviaMensagem() {
            doThrow(new RuntimeException("boom"))
                    .when(podcastPublisherService)
                    .generateAndSendPodcast(any(), any(), anyLong(), any(), any());

            RedirectAttributes attrs = newRedirectAttributes();
            controller.resendPodcast("2026-10-09", 123L, attrs);

            Awaitility.await()
                    .atMost(java.time.Duration.ofSeconds(2))
                    .untilAsserted(
                            () ->
                                    verify(telegramFacade, atLeastOnce())
                                            .enviarMensagem(eq(123L), contains("Erro")));
        }

        @Test
        @DisplayName("erro no async + erro ao enviar mensagem: não propaga")
        void erroAsync_erroEnvioMensagem_naoLanca() {
            doThrow(new RuntimeException("boom"))
                    .when(podcastPublisherService)
                    .generateAndSendPodcast(any(), any(), anyLong(), any(), any());
            doThrow(new RuntimeException("falha"))
                    .when(telegramFacade)
                    .enviarMensagem(anyLong(), anyString());

            RedirectAttributes attrs = newRedirectAttributes();

            // Não deve lançar
            String view = controller.resendPodcast("2026-10-09", 123L, attrs);

            assertThat(view).isEqualTo("redirect:/admin-web");

            // Aguarda o async terminar antes de validar os stubs
            Awaitility.await()
                    .atMost(java.time.Duration.ofSeconds(2))
                    .untilAsserted(
                            () ->
                                    verify(telegramFacade, atLeastOnce())
                                            .enviarMensagem(eq(123L), anyString()));
        }
    }

    // =========================================================================
    // ANIVERSÁRIOS
    // =========================================================================

    @Test
    @DisplayName("testBirthday: dia/mês inválidos → flash error")
    void testBirthday_invalido() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testBirthday(0, 13, attrs);

        assertThat(attrs.getFlashAttributes().get("error").toString()).contains("Dia/mês");
    }

    @Test
    @DisplayName("testBirthday: sucesso → flash success")
    void testBirthday_sucesso() {
        when(birthdayService.enviarParabensPara(10, 5)).thenReturn(3);
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testBirthday(10, 5, attrs);

        assertThat(attrs.getFlashAttributes().get("success").toString()).contains("3");
    }

    @Test
    @DisplayName("testBirthday: exceção → flash error")
    void testBirthday_excecao() {
        when(birthdayService.enviarParabensPara(anyInt(), anyInt()))
                .thenThrow(new RuntimeException("boom"));
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testBirthday(10, 5, attrs);

        assertThat(attrs.getFlashAttributes().get("error")).isNotNull();
    }

    @Test
    @DisplayName("testBirthdayToday: sucesso → flash success")
    void testBirthdayToday_sucesso() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testBirthdayToday(attrs);

        verify(birthdayService).enviarParabensDoDia();
        assertThat(attrs.getFlashAttributes().get("success")).isNotNull();
    }

    @Test
    @DisplayName("deleteBirthday: nenhum deletado → flash error")
    void deleteBirthday_zero() {
        when(birthdayRepository.deleteByUserId(123L)).thenReturn(0);
        RedirectAttributes attrs = newRedirectAttributes();

        controller.deleteBirthday(123L, attrs);

        assertThat(attrs.getFlashAttributes().get("error").toString()).contains("123");
    }

    @Test
    @DisplayName("deleteBirthday: sucesso → flash success")
    void deleteBirthday_sucesso() {
        when(birthdayRepository.deleteByUserId(123L)).thenReturn(1);
        RedirectAttributes attrs = newRedirectAttributes();

        controller.deleteBirthday(123L, attrs);

        assertThat(attrs.getFlashAttributes().get("success")).isNotNull();
    }

    @Test
    @DisplayName("clearBirthdays: sucesso com contagem")
    void clearBirthdays_sucesso() {
        when(birthdayRepository.deleteAll()).thenReturn(5);
        RedirectAttributes attrs = newRedirectAttributes();

        controller.clearBirthdays(attrs);

        assertThat(attrs.getFlashAttributes().get("success").toString()).contains("5");
    }

    @Test
    @DisplayName("birthdaysJson: retorna total + lista")
    void birthdaysJson_sucesso() throws Exception {
        when(birthdayRepository.count()).thenReturn(3);
        when(birthdayRepository.findAll()).thenReturn(List.<Birthday>of());

        mockMvc.perform(get("/admin-web/birthdays-json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3));
    }

    // =========================================================================
    // MIGRAÇÃO
    // =========================================================================

    @Test
    @DisplayName("migrateFromSqlite: sucesso → flash success")
    void migrateFromSqlite_sucesso() {
        MigrationResult result =
                new MigrationResult("SUCCESS", null, null, 100L, Map.of("users", 5), null);
        when(migrationService.migrateAll(false)).thenReturn(result);

        RedirectAttributes attrs = newRedirectAttributes();
        controller.migrateFromSqlite(false, attrs);

        assertThat(attrs.getFlashAttributes().get("success").toString()).contains("SUCCESS");
    }

    @Test
    @DisplayName("migrateFromSqlite: IllegalStateException → flash error")
    void migrateFromSqlite_illegalState() {
        when(migrationService.migrateAll(anyBoolean()))
                .thenThrow(new IllegalStateException("migration.enabled=false"));

        RedirectAttributes attrs = newRedirectAttributes();
        controller.migrateFromSqlite(false, attrs);

        assertThat(attrs.getFlashAttributes().get("error").toString()).contains("migration");
    }

    @Test
    @DisplayName("previewMigration: retorna contadores")
    void previewMigration_sucesso() throws Exception {
        when(migrationService.previewCounts()).thenReturn(Map.of("users", 10, "posts", 20));

        mockMvc.perform(get("/admin-web/migrate-sqlite/preview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(30))
                .andExpect(jsonPath("$.contadores.users").value(10));
    }

    @Test
    @DisplayName("previewMigration: IllegalStateException → 412")
    void previewMigration_illegalState() throws Exception {
        when(migrationService.previewCounts())
                .thenThrow(new IllegalStateException("migration disabled"));

        mockMvc.perform(get("/admin-web/migrate-sqlite/preview"))
                .andExpect(status().isPreconditionFailed());
    }

    // =========================================================================
    // FEATURE FLAGS
    // =========================================================================

    @Test
    @DisplayName("listFeatures: retorna mapa")
    void listFeatures_sucesso() throws Exception {
        Map<String, Map<String, Object>> flags = new LinkedHashMap<>();
        flags.put("worldcup.enabled", Map.of("enabled", true, "readOnly", false));
        when(featureFlagAdminService.listAsMap()).thenReturn(flags);

        mockMvc.perform(get("/admin-web/features"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$['worldcup.enabled'].enabled").value(true));
    }

    @Test
    @DisplayName("toggleFeature: flag desconhecida → flash error")
    void toggleFeature_flagDesconhecida() {
        doThrow(new IllegalArgumentException("Flag desconhecida: xyz"))
                .when(featureFlagAdminService)
                .toggle(eq("xyz"), anyBoolean());

        RedirectAttributes attrs = newRedirectAttributes();
        controller.toggleFeature("xyz", true, attrs);

        assertThat(attrs.getFlashAttributes().get("error").toString())
                .contains("Flag desconhecida");
    }

    @Test
    @DisplayName("toggleFeature: flag read-only → flash error")
    void toggleFeature_readOnly() {
        when(featureFlagAdminService.isEnabled("migration.enabled")).thenReturn(false);
        doThrow(new IllegalStateException("Flag 'migration.enabled' é read-only"))
                .when(featureFlagAdminService)
                .toggle(eq("migration.enabled"), anyBoolean());

        RedirectAttributes attrs = newRedirectAttributes();
        controller.toggleFeature("migration.enabled", true, attrs);

        assertThat(attrs.getFlashAttributes().get("error").toString()).contains("read-only");
    }

    @Test
    @DisplayName("toggleFeature: sucesso → flash success")
    void toggleFeature_sucesso() {
        when(featureFlagAdminService.isEnabled("worldcup.enabled")).thenReturn(false, true);

        RedirectAttributes attrs = newRedirectAttributes();
        controller.toggleFeature("worldcup.enabled", true, attrs);

        assertThat(attrs.getFlashAttributes().get("success").toString()).contains("ativada");
    }

    @Test
    @DisplayName("toggleFeature: sem mudança → flash informativo")
    void toggleFeature_semMudanca() {
        when(featureFlagAdminService.isEnabled("worldcup.enabled")).thenReturn(true);

        RedirectAttributes attrs = newRedirectAttributes();
        controller.toggleFeature("worldcup.enabled", true, attrs);

        assertThat(attrs.getFlashAttributes().get("success").toString()).contains("já estava");
    }

    // =========================================================================
    // MONITORAMENTO
    // =========================================================================

    @Test
    @DisplayName("cacheStats: retorna stats")
    void cacheStats_sucesso() throws Exception {
        when(cacheService.getStats()).thenReturn(Map.of("hits", 10L, "misses", 2L));

        mockMvc.perform(get("/admin-web/cache-stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hits").value(10));
    }

    @Test
    @DisplayName("debugCache: fileId inexistente → 404")
    void debugCache_naoEncontrado() throws Exception {
        when(cacheService.get("abc")).thenReturn(null);

        mockMvc.perform(get("/admin-web/debug/cache/abc")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("properties: retorna mapa de propriedades")
    void properties_sucesso() throws Exception {
        when(environment.getProperty(anyString())).thenReturn("");

        mockMvc.perform(get("/admin-web/properties")).andExpect(status().isOk());
    }

    // =========================================================================
    // CONFIG FILES
    // =========================================================================

    @Test
    @DisplayName("configFiles: retorna mapa com 3 arquivos")
    void configFiles_sucesso() throws Exception {
        Resource resource = mock(Resource.class);
        when(resource.exists()).thenReturn(false);
        when(resourceLoader.getResource(anyString())).thenReturn(resource);
        when(environment.getProperty(anyString(), anyString())).thenReturn("classpath:foo.json");

        mockMvc.perform(get("/admin-web/config-files"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$['easter-eggs.json']").value(containsString("não encontrado")));
    }

    // =========================================================================
    // RESOLVE TARGET CHAT ID — testes indiretos via endpoints
    // =========================================================================

    @Test
    @DisplayName("resolveTargetChatId: chatId explícito tem prioridade (via worldcup)")
    void resolve_chatIdExplicito() {
        RedirectAttributes attrs = newRedirectAttributes();

        controller.testWorldCupShowcase(777L, attrs);

        verify(worldCupSchedulerService).sendManualTestToChat(777L);
    }

    @Test
    @DisplayName("resolveTargetChatId: sem chatId, sem owner, usa showcase (via worldcup)")
    void resolve_fallbackShowcase() {
        ReflectionTestUtils.setField(controller, "ownerId", 0L);
        ReflectionTestUtils.setField(controller, "digestChatIdsStr", "");

        RedirectAttributes attrs = newRedirectAttributes();
        controller.testWorldCupShowcase(null, attrs);

        verify(worldCupSchedulerService).sendManualTestToChat(SHOWCASE_CHAT_ID);
    }

    @Test
    @DisplayName(
            "resolveTargetChatId: sem chatId, sem owner, usa primeiro digestChatId (via worldcup)")
    void resolve_primeiroDigestChat() {
        ReflectionTestUtils.setField(controller, "ownerId", 0L);
        ReflectionTestUtils.setField(controller, "digestChatIdsStr", "123,456");

        RedirectAttributes attrs = newRedirectAttributes();
        controller.testWorldCupShowcase(null, attrs);

        verify(worldCupSchedulerService).sendManualTestToChat(123L);
    }

    @Test
    @DisplayName(
            "POST /admin-web/reload-prompts - Deve recarregar os prompts e redirecionar para"
                    + " /admin-web")
    void shouldReloadPromptsAndRedirectToAdminWeb() throws Exception {
        doNothing().when(promptRegistryService).reload();

        mockMvc.perform(post("/admin-web/reload-prompts"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin-web"))
                .andExpect(
                        flash().attribute(
                                        "success", "Prompts e personas recarregados com sucesso."));

        verify(promptRegistryService).reload();
    }

    @Test
    @DisplayName("debugCache: flag 'admin.debug-cache.enabled' off → 404 com mensagem")
    void debugCache_flagDesabilitada_retorna404() throws Exception {
        when(featureFlagAdminService.isEnabled("admin.debug-cache.enabled")).thenReturn(false);

        mockMvc.perform(get("/admin-web/debug/cache/file-id"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Debug cache desabilitado por feature flag"));

        verifyNoInteractions(cacheService);
    }

    @Test
    @DisplayName("POST /admin-web/mute - Deve redirecionar com sucesso")
    void muteUser_sucesso() {
        when(telegramModerationService.muteUser(anyLong(), anyLong(), anyInt())).thenReturn(true);
        RedirectAttributes attrs = newRedirectAttributes();

        String view = controller.muteUser(-100L, 123L, 60, attrs);

        assertThat(view).isEqualTo("redirect:/admin-web");
        assertThat(attrs.getFlashAttributes().get("success").toString()).contains("silenciado");
    }

    @Test
    @DisplayName("POST /admin-web/unmute - Deve redirecionar com erro se falhar")
    void unmuteUser_falha() {
        when(telegramModerationService.unmuteUser(anyLong(), anyLong())).thenReturn(false);
        RedirectAttributes attrs = newRedirectAttributes();

        String view = controller.unmuteUser(-100L, 123L, attrs);

        assertThat(view).isEqualTo("redirect:/admin-web");
        assertThat(attrs.getFlashAttributes().get("error").toString()).contains("Falha");
    }

    @Test
    @SneakyThrows
    @DisplayName("uploadJson: arquivo vazio → flash error")
    void uploadJson_arquivoVazio() {
        org.springframework.mock.web.MockMultipartFile file =
                new org.springframework.mock.web.MockMultipartFile("file", new byte[0]);
        RedirectAttributes attrs = newRedirectAttributes();

        controller.uploadJson(file, "salavip", attrs);

        assertThat(attrs.getFlashAttributes().get("error").toString()).contains("Nenhum arquivo");
    }

    @Test
    @SneakyThrows
    @DisplayName("uploadJson: arquivo > 2MB → flash error")
    void uploadJson_arquivoGrande() {
        byte[] bytes = new byte[2 * 1024 * 1024 + 1];
        org.springframework.mock.web.MockMultipartFile file =
                new org.springframework.mock.web.MockMultipartFile("file", bytes);
        RedirectAttributes attrs = newRedirectAttributes();

        controller.uploadJson(file, "salavip", attrs);

        assertThat(attrs.getFlashAttributes().get("error").toString()).contains("2 MB");
    }

    @Test
    @DisplayName("uploadJson: alvo inválido → flash error")
    void uploadJson_alvoInvalido() {
        org.springframework.mock.web.MockMultipartFile file =
                new org.springframework.mock.web.MockMultipartFile("file", "{}".getBytes());
        RedirectAttributes attrs = newRedirectAttributes();

        controller.uploadJson(file, "../../etc/passwd", attrs);

        assertThat(attrs.getFlashAttributes().get("error").toString()).contains("inválido");
    }

    @Test
    @DisplayName("uploadJson: JSON inválido → flash error")
    void uploadJson_jsonInvalido() throws Exception {
        when(objectMapper.readTree(any(byte[].class)))
                .thenThrow(new JacksonException("inválido") {}); // ← classe abstrata
        org.springframework.mock.web.MockMultipartFile file =
                new org.springframework.mock.web.MockMultipartFile("file", "{invalid".getBytes());
        RedirectAttributes attrs = newRedirectAttributes();

        controller.uploadJson(file, "salavip", attrs);

        assertThat(attrs.getFlashAttributes().get("error").toString()).contains("JSON inválido");
    }

    @Test
    @DisplayName("uploadJson: sucesso no salavip → grava e recarrega")
    void uploadJson_sucesso_salavip(@org.junit.jupiter.api.io.TempDir Path tmp) throws Exception {
        Path destino = tmp.resolve("sala-vip.json");
        when(environment.getProperty("salavip.data.file")).thenReturn("file:" + destino);
        when(objectMapper.readTree(any(byte[].class))).thenReturn(null);

        org.springframework.mock.web.MockMultipartFile file =
                new org.springframework.mock.web.MockMultipartFile(
                        "file", "{\"filmes\":[]}".getBytes());
        RedirectAttributes attrs = newRedirectAttributes();

        controller.uploadJson(file, "salavip", attrs);

        assertThat(Files.exists(destino)).isTrue();
        verify(salaVipService).sincronizarLista();
        assertThat(attrs.getFlashAttributes().get("success")).isNotNull();
    }

    @Test
    @DisplayName("uploadJson: salavip-config → recarrega config")
    void uploadJson_sucesso_salavipConfig(@org.junit.jupiter.api.io.TempDir Path tmp)
            throws Exception {
        Path destino = tmp.resolve("salavip-config.json");
        when(environment.getProperty("salavip.config.file")).thenReturn("file:" + destino);
        when(objectMapper.readTree(any(byte[].class))).thenReturn(null);

        org.springframework.mock.web.MockMultipartFile file =
                new org.springframework.mock.web.MockMultipartFile("file", "{}".getBytes());
        RedirectAttributes attrs = newRedirectAttributes();

        controller.uploadJson(file, "salavip-config", attrs);

        assertThat(Files.exists(destino)).isTrue();
        verify(salaVipConfigService).reload();
    }

    @Test
    @DisplayName("uploadJson: easter-eggs → recarrega")
    void uploadJson_sucesso_easterEggs(@org.junit.jupiter.api.io.TempDir Path tmp)
            throws Exception {
        Path destino = tmp.resolve("easter-eggs.json");
        when(environment.getProperty("easter-egg.file")).thenReturn("file:" + destino);
        when(objectMapper.readTree(any(byte[].class))).thenReturn(null);

        org.springframework.mock.web.MockMultipartFile file =
                new org.springframework.mock.web.MockMultipartFile("file", "{}".getBytes());
        RedirectAttributes attrs = newRedirectAttributes();

        controller.uploadJson(file, "easter-eggs", attrs);

        verify(easterEggService).reload();
    }

    @Test
    @DisplayName("uploadJson: auto-responses → recarrega")
    void uploadJson_sucesso_autoResponses(@org.junit.jupiter.api.io.TempDir Path tmp)
            throws Exception {
        Path destino = tmp.resolve("auto-responses.json");
        when(environment.getProperty("auto.response.file")).thenReturn("file:" + destino);
        when(objectMapper.readTree(any(byte[].class))).thenReturn(null);

        org.springframework.mock.web.MockMultipartFile file =
                new org.springframework.mock.web.MockMultipartFile("file", "{}".getBytes());
        RedirectAttributes attrs = newRedirectAttributes();

        controller.uploadJson(file, "auto-responses", attrs);

        verify(autoResponseService).reload();
    }

    @Test
    @DisplayName("uploadJson: worldcup → recarrega")
    void uploadJson_sucesso_worldcup(@org.junit.jupiter.api.io.TempDir Path tmp) throws Exception {
        Path destino = tmp.resolve("worldcup2026.json");
        when(environment.getProperty("worldcup.data.file")).thenReturn("file:" + destino);
        when(objectMapper.readTree(any(byte[].class))).thenReturn(null);

        org.springframework.mock.web.MockMultipartFile file =
                new org.springframework.mock.web.MockMultipartFile("file", "{}".getBytes());
        RedirectAttributes attrs = newRedirectAttributes();

        controller.uploadJson(file, "worldcup", attrs);

        verify(staticWorldCupService).reload();
    }

    // =========================================================================
    // TORRENT (v2.8.0)
    // =========================================================================

    @Test
    @DisplayName("POST /admin-web/reload-torrent - Deve recarregar e redirecionar")
    void shouldReloadTorrentAndRedirect() throws Exception {
        doNothing().when(torrentLaunchService).carregar();

        mockMvc.perform(post("/admin-web/reload-torrent"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin-web"))
                .andExpect(flash().attribute("success", "Lançamentos torrent recarregados"));

        verify(torrentLaunchService).carregar();
    }

    // =========================================================================
    // UPLOAD JSON (target=torrent)
    // =========================================================================

    @Test
    @DisplayName("uploadJson: alvo torrent → grava e recarrega")
    @SneakyThrows
    void uploadJson_sucesso_torrent(@org.junit.jupiter.api.io.TempDir Path tmp) {
        // Cria um arquivo JSON de mentira no temp dir
        Path destino = tmp.resolve("torrent-lancamentos.json");
        when(environment.getProperty("torrent.data.file")).thenReturn("file:" + destino);
        when(objectMapper.readTree(any(byte[].class))).thenReturn(null);

        org.springframework.mock.web.MockMultipartFile file =
                new org.springframework.mock.web.MockMultipartFile("file", "{}".getBytes());
        RedirectAttributes attrs = new RedirectAttributesModelMap();

        // Executa o controller
        String view = controller.uploadJson(file, "torrent", attrs);

        // Verifica o redirecionamento e o recarregamento
        assertThat(view).isEqualTo("redirect:/admin-web");
        assertThat(Files.exists(destino)).isTrue();
        verify(torrentLaunchService).carregar();
        assertThat(attrs.getFlashAttributes().get("success")).isNotNull();
    }

    // =========================================================================
    // 🧪 TESTE MANUAL DE ANÚNCIO (2.11.1 FIX)
    // =========================================================================

    @Nested
    @DisplayName("POST /admin-web/reminders/{id}/test")
    class TestReminderWeb {

        @Test
        @DisplayName("Sucesso: dispara o teste e retorna 200")
        void testReminder_sucesso() throws Exception {
            when(reminderDispatcher.dispatchToChat("quatro-horas-quarta", 123L)).thenReturn(true);

            mockMvc.perform(
                            post("/admin-web/reminders/quatro-horas-quarta/test")
                                    .param("chatId", "123"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Teste enviado para o chat 123")));

            verify(reminderDispatcher).dispatchToChat("quatro-horas-quarta", 123L);
        }

        @Test
        @DisplayName("Falha no envio: retorna 500")
        void testReminder_falhaNoEnvio() throws Exception {
            when(reminderDispatcher.dispatchToChat("quatro-horas-quarta", 123L)).thenReturn(false);

            mockMvc.perform(
                            post("/admin-web/reminders/quatro-horas-quarta/test")
                                    .param("chatId", "123"))
                    .andExpect(status().isInternalServerError())
                    .andExpect(content().string(containsString("Falha ao enviar")));

            verify(reminderDispatcher).dispatchToChat("quatro-horas-quarta", 123L);
        }

        @Test
        @DisplayName("Exceção no dispatcher: retorna 500 com a mensagem")
        void testReminder_excecao() throws Exception {
            when(reminderDispatcher.dispatchToChat("quatro-horas-quarta", 123L))
                    .thenThrow(new RuntimeException("Telegram offline"));

            mockMvc.perform(
                            post("/admin-web/reminders/quatro-horas-quarta/test")
                                    .param("chatId", "123"))
                    .andExpect(status().isInternalServerError())
                    .andExpect(content().string(containsString("Erro: Telegram offline")));

            verify(reminderDispatcher).dispatchToChat("quatro-horas-quarta", 123L);
        }
    }

    // =========================================================================
    // 🆕 COBERTURA ADICIONAL — resolveAssetVersion
    // =========================================================================

    @Nested
    @DisplayName("resolveAssetVersion (via adminPage)")
    class ResolveAssetVersionTest {

        @Test
        @DisplayName("build.timestamp válido → usa sanitizado")
        void buildTimestampValido() {
            when(environment.getProperty("build.timestamp")).thenReturn("2026-11-11T10:00:00");
            Model model = new ExtendedModelMap();
            controller.adminPage(model);
            assertThat(model.getAttribute("assetVersion"))
                    .isEqualTo("2026-11-11T10:00:00".replaceAll("[^A-Za-z0-9._-]", ""));
        }

        @Test
        @DisplayName("build.timestamp sanitiza para vazio → cai para build.time")
        void buildTimestampSanitizaVazio_caiParaBuildTime() {
            when(environment.getProperty("build.timestamp")).thenReturn("!!!");
            when(environment.getProperty("build.time")).thenReturn("2026-11-11");
            Model model = new ExtendedModelMap();
            controller.adminPage(model);
            assertThat(model.getAttribute("assetVersion")).isEqualTo("2026-11-11");
        }

        @Test
        @DisplayName("todos null/blank → retorna System.currentTimeMillis()")
        void todosVazios_usaCurrentTimeMillis() {
            when(environment.getProperty("build.timestamp")).thenReturn(null);
            when(environment.getProperty("build.time")).thenReturn("   ");
            when(environment.getProperty("app.version")).thenReturn(null);
            Model model = new ExtendedModelMap();
            controller.adminPage(model);
            String version = (String) model.getAttribute("assetVersion");
            assertThat(version).matches("\\d+");
        }

        @Test
        @DisplayName("app.version como fallback final")
        void appVersionFallback() {
            when(environment.getProperty("build.timestamp")).thenReturn(null);
            when(environment.getProperty("build.time")).thenReturn(null);
            when(environment.getProperty("app.version")).thenReturn("2.12.0");
            Model model = new ExtendedModelMap();
            controller.adminPage(model);
            assertThat(model.getAttribute("assetVersion")).isEqualTo("2.12.0");
        }
    }

    // =========================================================================
    // 🆕 COBERTURA ADICIONAL — uploadJson (MaxUploadSizeExceededException)
    // =========================================================================

    @Test
    @DisplayName("uploadJson: MaxUploadSizeExceededException → flash error específico")
    void uploadJson_maxUploadSizeExceeded() {
        MockMultipartFile file =
                new MockMultipartFile("file", "{}".getBytes()) {
                    @Override
                    public long getSize() {
                        return 10;
                    }

                    @Override
                    public byte[] getBytes() {
                        throw new MaxUploadSizeExceededException(1L);
                    }
                };
        RedirectAttributes attrs = newRedirectAttributes();

        controller.uploadJson(file, "salavip", attrs);

        assertThat(attrs.getFlashAttributes().get("error").toString())
                .contains("excede o limite do servidor");
        assertThat(file.getName()).isEqualTo("file");
    }

    // =========================================================================
    // 🆕 COBERTURA ADICIONAL — resolveTargetChatId (NumberFormatException)
    // =========================================================================

    @Test
    @DisplayName(
            "resolveTargetChatId: digestChatIdsStr com valor não numérico → ignora e usa próximo")
    void resolve_digestChatIdInvalido_ignora() {
        ReflectionTestUtils.setField(controller, "ownerId", 0L);
        ReflectionTestUtils.setField(controller, "digestChatIdsStr", "abc,456");

        RedirectAttributes attrs = newRedirectAttributes();
        controller.testWorldCupShowcase(null, attrs);

        verify(worldCupSchedulerService).sendManualTestToChat(456L);
    }

    @Test
    @DisplayName("resolveTargetChatId: digestChatIdsStr todo inválido → usa showcase")
    void resolve_digestChatIdTodoInvalido_usaShowcase() {
        ReflectionTestUtils.setField(controller, "ownerId", 0L);
        ReflectionTestUtils.setField(controller, "digestChatIdsStr", "abc,xyz");

        RedirectAttributes attrs = newRedirectAttributes();
        controller.testWorldCupShowcase(null, attrs);

        verify(worldCupSchedulerService).sendManualTestToChat(SHOWCASE_CHAT_ID);
    }

    // =========================================================================
    // 🆕 COBERTURA ADICIONAL — toPath (sem prefixo "file:")
    // =========================================================================

    @Test
    @DisplayName("uploadJson: salavip com path sem 'file:' → usa direto")
    void uploadJson_salavipSemPrefixo(@TempDir java.nio.file.Path tmp) throws Exception {
        java.nio.file.Path destino = tmp.resolve("sala-vip.json");
        // sem prefixo "file:"
        when(environment.getProperty("salavip.data.file")).thenReturn(destino.toString());
        when(objectMapper.readTree(any(byte[].class))).thenReturn(null);

        MockMultipartFile file = new MockMultipartFile("file", "{}".getBytes());
        RedirectAttributes attrs = newRedirectAttributes();

        controller.uploadJson(file, "salavip", attrs);

        assertThat(java.nio.file.Files.exists(destino)).isTrue();
        verify(salaVipService).sincronizarLista();
    }

    // =========================================================================
    // 🆕 COBERTURA ADICIONAL — switch defaults (defensive programming)
    // =========================================================================

    @Test
    @DisplayName("resolverDestinoUpload: alvo desconhecido → IllegalArgumentException")
    void resolverDestinoUpload_alvoDesconhecido() {
        var method =
                ReflectionUtils.findMethod(
                        AdminWebController.class, "resolverDestinoUpload", String.class);
        ReflectionUtils.makeAccessible(method);

        assertThatThrownBy(
                        () -> ReflectionUtils.invokeMethod(method, controller, "alvo-inexistente"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Alvo desconhecido");
    }

    @Test
    @DisplayName("recarregarServicoUpload: alvo desconhecido → IllegalArgumentException")
    void recarregarServicoUpload_alvoDesconhecido() {
        var method =
                ReflectionUtils.findMethod(
                        AdminWebController.class, "recarregarServicoUpload", String.class);
        ReflectionUtils.makeAccessible(method);

        assertThatThrownBy(
                        () -> ReflectionUtils.invokeMethod(method, controller, "alvo-inexistente"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Alvo desconhecido");
    }

    // =========================================================================
    // MEXILHÃO
    // =========================================================================

    @Nested
    @DisplayName("POST /admin-web/test-mexilhao-ranking")
    class TestMexilhaoRanking {

        @Test
        @DisplayName("Sucesso: dispara publishManual e flash success")
        void testMexilhaoRanking_sucesso() {
            RedirectAttributes attrs = newRedirectAttributes();

            // Executa o método do controller
            String view = controller.testMexilhaoRanking(-100111L, -100222L, "diario", attrs);

            assertThat(view).isEqualTo("redirect:/admin-web");

            // Verifica se o scheduler foi chamado com os IDs corretos
            verify(mexilhaoRankingScheduler).publishManual(-100111L, -100222L, "diario");

            // Verifica se a mensagem de sucesso foi adicionada
            String flash = attrs.getFlashAttributes().get("success").toString();
            assertThat(flash)
                    .contains("Ranking diario")
                    .contains("gerado a partir do chat -100111")
                    .contains("enviado para -100222");
        }

        @Test
        @DisplayName("Exceção no scheduler: flash error")
        void testMexilhaoRanking_excecao() {
            // Simula um erro no scheduler
            doThrow(new RuntimeException("Telegram offline"))
                    .when(mexilhaoRankingScheduler)
                    .publishManual(anyLong(), anyLong(), anyString());

            RedirectAttributes attrs = newRedirectAttributes();

            // Executa o método do controller
            String view = controller.testMexilhaoRanking(-100111L, -100222L, "semanal", attrs);

            assertThat(view).isEqualTo("redirect:/admin-web");

            // Verifica se a mensagem de erro foi adicionada
            String flash = attrs.getFlashAttributes().get("error").toString();
            assertThat(flash).contains("Erro ao disparar ranking: Telegram offline");
        }
    }
}

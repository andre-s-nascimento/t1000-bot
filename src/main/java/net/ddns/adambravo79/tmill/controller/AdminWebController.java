/* (c) 2026 | 26/09/2026 */
package net.ddns.adambravo79.tmill.controller;

import static net.ddns.adambravo79.tmill.constant.BotMessages.BRAZIL_ZONE;
import static net.ddns.adambravo79.tmill.constant.BotMessages.FMT_HH_MM_SS;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ResourceLoader;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.ddns.adambravo79.tmill.client.AzureTtsClient;
import net.ddns.adambravo79.tmill.client.TmdbClient;
import net.ddns.adambravo79.tmill.dto.MigrationResult;
import net.ddns.adambravo79.tmill.model.AutoResponseOverride;
import net.ddns.adambravo79.tmill.repository.BirthdayRepository;
import net.ddns.adambravo79.tmill.repository.ReleaseNotifiedRepository;
import net.ddns.adambravo79.tmill.service.AutoResponseService;
import net.ddns.adambravo79.tmill.service.BirthdayService;
import net.ddns.adambravo79.tmill.service.DailyDigestService;
import net.ddns.adambravo79.tmill.service.DailyReleasesService;
import net.ddns.adambravo79.tmill.service.EasterEggService;
import net.ddns.adambravo79.tmill.service.MexilhaoRankingScheduler;
import net.ddns.adambravo79.tmill.service.MigrationService;
import net.ddns.adambravo79.tmill.service.OscarService;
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
import net.ddns.adambravo79.tmill.util.LogSanitizer;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * Controller do painel administrativo (Thymeleaf).
 *
 * <p>Complementa o {@link AdminController} (API REST) expondo as mesmas funcionalidades para uso
 * via interface web.
 *
 * <p>Diferenças em relação ao REST:
 *
 * <ul>
 *   <li>Retorna strings de redirect + {@link RedirectAttributes} em vez de {@link ResponseEntity}.
 *   <li>Erros 5xx retornam mensagem genérica (nunca expõem stacktrace).
 *   <li>CSRF ignorado via {@code SecurityConfig} (não precisa de hidden nos forms).
 *   <li>Processamento assíncrono usa {@link CompletableFuture#runAsync} (virtual threads).
 * </ul>
 *
 * <p>Utilitários compartilhados com o {@link AdminController} ficam em {@link AdminUtils}.
 */
@Controller
@RequestMapping("/admin-web")
@RequiredArgsConstructor
@Slf4j
@SuppressWarnings(
        "java:S3516") // 🔧 FIX: Suprime alerta de múltiplos retornos iguais. É esperado em
// controllers Spring MVC (Post-Redirect-Get)
public class AdminWebController {

    // =========================================================================
    // CONSTANTES
    // =========================================================================

    private static final String PROP_TORRENT_DATA_FILE = "torrent.data.file";
    private static final String FILE = "file:";
    private static final String CLASSPATH = "classpath:";
    private static final String WORLDCUP = "worldcup";
    private static final String AUTO_RESPONSES = "auto-responses";
    private static final String EASTER_EGGS = "easter-eggs";
    private static final String SALAVIP = "salavip";
    private static final String SALAVIP_CONFIG = "salavip-config";

    private static final String PARAMETRO_MESSAGE_OBRIGATORIO =
            "❌ Parâmetro 'message' é obrigatório.";

    private static final String MSG_ERRO_INTERNO = "Erro interno. Verifique os logs do servidor.";

    private static final String COPA_DESABILITADA = "Copa desabilitada.";
    private static final String SUCCESS = "success";
    private static final String ERROR = "error";
    private static final String REDIRECT_ADMIN_WEB = "redirect:/admin-web";
    private static final String TORRENT = "torrent";
    private static final String OSCAR = "oscar";

    // 🔧 FIX: Extração de literais duplicados exigida pelo Sonar (java:S1192)
    private static final String PROP_WORLDCUP_FILE = "worldcup.data.file";
    private static final String PROP_AUTO_RESPONSE_FILE = "auto.response.file";
    private static final String PROP_EASTER_EGG_FILE = "easter-egg.file";
    private static final String PROP_SALAVIP_FILE = "salavip.data.file";
    private static final String PROP_SALAVIP_CONFIG_FILE = "salavip.config.file";

    // =========================================================================
    // DEPENDÊNCIAS
    // =========================================================================

    private final EasterEggService easterEggService;
    private final DailyDigestService dailyDigestService;
    private final AutoResponseService autoResponseService;
    private final WorldCupSchedulerService worldCupSchedulerService;
    private final StaticWorldCupService staticWorldCupService;
    private final TelegramFacade telegramFacade;
    private final DailyReleasesService dailyReleasesService;
    private final ReleaseNotifiedRepository releaseNotifiedRepository;
    private final AzureTtsClient azureTtsClient;
    private final PodcastPublisherService podcastPublisherService;
    private final FileTranscriptionCacheService cacheService;
    private final Environment environment;
    private final ResourceLoader resourceLoader;
    private final ObjectMapper objectMapper;
    private final TempDirService tempDirService;
    private final BirthdayService birthdayService;
    private final BirthdayRepository birthdayRepository;
    private final MigrationService migrationService;
    private final FeatureFlagAdminService featureFlagAdminService;
    private final PromptRegistryService promptRegistryService;
    private final WorldCupTeamsService teamsService;
    private final TelegramExceptionHandler telegramExceptionHandler;
    private final TmdbClient tmdbClient;
    private final AdminConfigService adminConfigService;
    private final TelegramModerationService moderationService;
    private final SalaVipService salaVipService;
    private final SalaVipConfigService salaVipConfigService;
    private final TorrentLaunchService torrentLaunchService;
    private final ReminderDispatcher reminderDispatcher;
    private final MexilhaoRankingScheduler mexilhaoRankingScheduler;
    private final OscarService oscarService;

    // =========================================================================
    // @Value
    // =========================================================================

    @Value("${worldcup.enabled:false}")
    private boolean worldcupEnabled;

    @Value("${telegram.owner.id:0}")
    private long ownerId;

    @Value("${podcast.publish.chat-id:0}")
    private long publishChatId;

    @Value("${bot.allowed-chats:}")
    private String botAllowedChats;

    @Value("${digest.chat-ids:}")
    private String digestChatIdsStr;

    @Value("${migration.sqlite.path:./data/t1000.db}")
    private String migrationSqlitePath;

    @Value("${salavip.data.file:file:./config/sala-vip.json}")
    private String defaultSalavipPath;

    @Value("${salavip.config.file:file:./config/salavip-config.json}")
    private String defaultSalavipConfigPath;

    @PostMapping("/mute")
    public String muteUser(
            @RequestParam("chatId") long chatId,
            @RequestParam("userId") long userId,
            @RequestParam(value = "durationMinutes", defaultValue = "0") int durationMinutes,
            RedirectAttributes redirectAttrs) {

        boolean sucesso = moderationService.muteUser(chatId, userId, durationMinutes);

        if (sucesso) {
            String tempoStr = durationMinutes > 0 ? durationMinutes + " minutos" : "permanente";
            redirectAttrs.addFlashAttribute(
                    SUCCESS, "🔇 Usuário " + userId + " silenciado por " + tempoStr + ".");
        } else {
            redirectAttrs.addFlashAttribute(
                    ERROR, "❌ Falha ao silenciar. Verifique se o bot é admin.");
        }
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/unmute")
    public String unmuteUser(
            @RequestParam("chatId") long chatId,
            @RequestParam("userId") long userId,
            RedirectAttributes redirectAttrs) {

        boolean sucesso = moderationService.unmuteUser(chatId, userId);

        if (sucesso) {
            redirectAttrs.addFlashAttribute(SUCCESS, "🔊 Usuário " + userId + " desmutado.");
        } else {
            redirectAttrs.addFlashAttribute(ERROR, "❌ Falha ao desmutar.");
        }
        return REDIRECT_ADMIN_WEB;
    }

    // =========================================================================
    // PÁGINA PRINCIPAL
    // =========================================================================

    @GetMapping
    @SuppressWarnings(
            "null") // 🔧 FIX: Silencia o JDT Null Type Safety para manter o Method Reference do
    // Sonar
    public String adminPage(Model model) {
        model.addAttribute("worldcupEnabled", worldcupEnabled);
        model.addAttribute("ownerId", ownerId);
        model.addAttribute("publishChatId", publishChatId);
        model.addAttribute(
                "now",
                LocalDateTime.now(ZoneId.of(BRAZIL_ZONE))
                        .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")));

        // Unifica botAllowedChats + digestChatIds em um Set para a UI
        Set<String> allChats = new LinkedHashSet<>();
        if (botAllowedChats != null && !botAllowedChats.isBlank()) {
            Arrays.stream(botAllowedChats.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .forEach(allChats::add);
        }
        if (digestChatIdsStr != null && !digestChatIdsStr.isBlank()) {
            Arrays.stream(digestChatIdsStr.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .forEach(allChats::add);
        }
        model.addAttribute("availableChatIds", allChats);

        // Fase 4: cache-busting de CSS/JS
        // Usa o build.timestamp do build-info.properties (gerado pelo
        // spring-boot-maven-plugin no `./gradlew build`). Fallback para
        // timestamp atual caso o arquivo não exista (dev, testes).
        model.addAttribute("assetVersion", resolveAssetVersion());

        return "admin";
    }

    /**
     * Resolve a versão usada como query string de cache-busting em {@code ?v=}.
     *
     * <p>Ordem de precedência:
     *
     * <ol>
     *   <li>{@code build.timestamp} — gerado pelo {@code spring-boot-maven-plugin} no build
     *   <li>{@code build.time} — idem, mas em formato ISO-8601 (fallback de compatibilidade)
     *   <li>{@code app.version} — versão semântica do {@code build.gradle}
     *   <li>{@code System.currentTimeMillis()} — último recurso (dev/testes)
     * </ol>
     *
     * <p>O valor é sanitizado para conter apenas {@code [A-Za-z0-9._-]} para não quebrar a URL.
     */
    private String resolveAssetVersion() {
        String[] candidates = {
            environment.getProperty("build.timestamp"),
            environment.getProperty("build.time"),
            environment.getProperty("app.version")
        };
        for (String candidate : candidates) {
            if (candidate != null && !candidate.isBlank()) {
                String sanitized = candidate.replaceAll("[^A-Za-z0-9._-]", "");
                if (!sanitized.isEmpty()) {
                    return sanitized;
                }
            }
        }
        return String.valueOf(System.currentTimeMillis());
    }

    // =========================================================================
    // ADMINISTRAÇÃO (LIMPEZA E RECARREGAMENTO)
    // =========================================================================

    @PostMapping("/reload-prompts")
    public String reloadPrompts(RedirectAttributes redirectAttrs) {
        try {
            promptRegistryService.reload();
            log.info("🌐 Prompts e personas recarregados via painel web admin.");
            redirectAttrs.addFlashAttribute(
                    SUCCESS, "Prompts e personas recarregados com sucesso.");
        } catch (Exception e) {
            log.error("Erro ao recarregar prompts e personas", e);
            redirectAttrs.addFlashAttribute(ERROR, MSG_ERRO_INTERNO);
        }
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/reload-tmdb-aliases")
    public String reloadTmdbAliases(RedirectAttributes redirectAttrs) {
        try {
            tmdbClient.reloadAliases();
            redirectAttrs.addFlashAttribute(SUCCESS, "Atalhos TMDB recarregados.");
        } catch (Exception e) {
            log.error("Erro ao recarregar atalhos TMDB", e);
            redirectAttrs.addFlashAttribute(ERROR, MSG_ERRO_INTERNO);
        }
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/reload-worldcup-teams")
    public ResponseEntity<String> reloadWorldCupTeams() {
        teamsService.reload();
        return ResponseEntity.ok("Times da Copa recarregados com sucesso");
    }

    @PostMapping("/reload-telegram-errors")
    public ResponseEntity<String> reloadTelegramErrors() {
        telegramExceptionHandler.reload();
        return ResponseEntity.ok("Regras de erro do Telegram recarregadas");
    }

    // =========================================================================
    // MENSAGENS E ÁUDIO
    // =========================================================================

    @PostMapping("/fala-t1000")
    @ResponseBody
    public ResponseEntity<String> falaT1000(
            @RequestParam("message") String message,
            @RequestParam(value = "chatId", required = false) Long chatId,
            @RequestParam(value = "parseMode", defaultValue = "HTML") String parseMode) {

        if (message == null || message.isBlank()) {
            return ResponseEntity.badRequest().body(PARAMETRO_MESSAGE_OBRIGATORIO);
        }

        long targetChatId = resolveTargetChatId(chatId);
        if (targetChatId == 0) {
            return ResponseEntity.badRequest()
                    .body("❌ Nenhum chatId informado e nenhum chat padrão configurado.");
        }

        log.info(
                "📤 [web] Enviando mensagem para chat {}: {}",
                targetChatId,
                LogSanitizer.sanitizeMessageText(message));

        try {
            if ("HTML".equalsIgnoreCase(parseMode)) {
                telegramFacade.enviarMensagemHtml(targetChatId, message);
            } else {
                telegramFacade.enviarMensagem(targetChatId, message);
            }
            return ResponseEntity.ok("✅ Mensagem enviada para o chat " + targetChatId);
        } catch (Exception e) {
            log.error("❌ Erro ao enviar mensagem para chat {}", targetChatId, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("❌ " + MSG_ERRO_INTERNO);
        }
    }

    /**
     * Sintetiza e envia áudio para um chat.
     *
     * <p><b>KI-001 fix:</b> agora retorna HTTP 500 se {@code enviarMidia} retornar {@code false}
     * (mídia e fallback falharam), em vez de reportar falso sucesso.
     */
    @PostMapping("/fala-t1000-tts")
    @ResponseBody
    public ResponseEntity<String> falaT1000Tts(
            @RequestParam(value = "message", required = false) String message,
            @RequestParam(value = "chatId", required = false) Long chatId) {

        if (message == null || message.isBlank()) {
            return ResponseEntity.badRequest().body(PARAMETRO_MESSAGE_OBRIGATORIO);
        }

        long targetChatId = resolveTargetChatId(chatId);
        if (targetChatId == 0) {
            return ResponseEntity.badRequest()
                    .body("❌ Nenhum chatId informado e nenhum chat padrão configurado.");
        }

        log.info(
                "🎤 [web] Sintetizando áudio para chat {}: {}",
                targetChatId,
                LogSanitizer.sanitizeMessageText(message));

        byte[] audio;
        try {
            audio = azureTtsClient.synthesizeFullText(message);
        } catch (Exception e) {
            log.error("❌ Erro na síntese TTS", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("❌ " + MSG_ERRO_INTERNO);
        }

        if (audio == null || audio.length == 0) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("❌ Falha na síntese (áudio vazio).");
        }

        Path tempFile = null;
        Path finalFile = null;
        try {
            String fileName =
                    String.format("Cronicas-do-T1000-Audio-%d.mp3", System.currentTimeMillis());
            tempFile = tempDirService.createTempFile("tts_audio_", ".mp3");
            finalFile = tempFile.resolveSibling(fileName);
            Files.write(tempFile, audio);
            Files.move(tempFile, finalFile);
            tempFile = null; // já foi movido; evita double-delete no finally

            boolean enviado =
                    telegramFacade.enviarMidia(
                            targetChatId,
                            finalFile.toAbsolutePath().toString(),
                            "🔊 Áudios para a futura Skynet");

            if (!enviado) {
                log.error(
                        "❌ KI-001: enviarMidia retornou false para chatId={} (falaT1000Tts web)",
                        targetChatId);
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                        .body("❌ Falha ao enviar áudio para o chat " + targetChatId);
            }

            return ResponseEntity.ok("✅ Áudio enviado com sucesso para o chat " + targetChatId);

        } catch (Exception e) {
            log.error("❌ Erro ao salvar ou enviar áudio", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("❌ " + MSG_ERRO_INTERNO);

        } finally {
            deleteSilently(tempFile);
            deleteSilently(finalFile);
        }
    }

    /**
     * Testa a síntese de voz com uma mensagem fixa, enviando para o chat de publicação do podcast.
     */
    @PostMapping("/test-azure-tts")
    public String testAzureTts(RedirectAttributes redirectAttrs) {
        if (publishChatId == 0) {
            redirectAttrs.addFlashAttribute(ERROR, "publishChatId não configurado.");
            return REDIRECT_ADMIN_WEB;
        }

        try {
            String text =
                    "Bem vindos ao espetacular... ah deixa de papo furado. Dadinho é o cara leo,"
                            + " meu nome agora é Zé Pequeno.";
            byte[] audio = azureTtsClient.synthesizeFullText(text);

            if (audio == null || audio.length == 0) {
                redirectAttrs.addFlashAttribute(ERROR, "Falha na síntese (áudio vazio).");
                return REDIRECT_ADMIN_WEB;
            }

            Path tempFile = tempDirService.createTempFile("test_azure_", ".mp3");
            try {
                Files.write(tempFile, audio);

                boolean enviado =
                        telegramFacade.enviarMidia(
                                publishChatId,
                                tempFile.toAbsolutePath().toString(),
                                "Teste Azure TTS");

                if (!enviado) {
                    log.error(
                            "❌ KI-001: enviarMidia retornou false para chatId={} (testAzureTts"
                                    + " web)",
                            publishChatId);
                    redirectAttrs.addFlashAttribute(
                            ERROR, "❌ Falha ao enviar áudio para o chat " + publishChatId);
                    return REDIRECT_ADMIN_WEB;
                }

                redirectAttrs.addFlashAttribute(
                        SUCCESS, "Áudio de teste enviado para " + publishChatId);
            } finally {
                deleteSilently(tempFile);
            }
        } catch (Exception e) {
            log.error("❌ Erro no teste Azure TTS", e);
            redirectAttrs.addFlashAttribute(ERROR, MSG_ERRO_INTERNO);
        }
        return REDIRECT_ADMIN_WEB;
    }

    // =========================================================================
    // COPA DO MUNDO
    // =========================================================================

    @PostMapping("/test-worldcup")
    public String testWorldCup(RedirectAttributes redirectAttrs) {
        if (!worldcupEnabled) {
            redirectAttrs.addFlashAttribute(ERROR, COPA_DESABILITADA);
            return REDIRECT_ADMIN_WEB;
        }
        worldCupSchedulerService.sendManualTest();
        redirectAttrs.addFlashAttribute(
                SUCCESS, "Envio manual da Copa disparado (todos os chats).");
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/test-worldcup-showcase")
    public String testWorldCupShowcase(
            @RequestParam(value = "chatId", required = false) Long chatId,
            RedirectAttributes redirectAttrs) {
        if (!worldcupEnabled) {
            redirectAttrs.addFlashAttribute(ERROR, COPA_DESABILITADA);
            return REDIRECT_ADMIN_WEB;
        }
        long targetChatId = resolveTargetChatId(chatId);
        worldCupSchedulerService.sendManualTestToChat(targetChatId);
        redirectAttrs.addFlashAttribute(
                SUCCESS, "Envio manual da Copa enviado para o chat " + targetChatId);
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/test-worldcup-noon")
    public String testWorldCupNoon(RedirectAttributes redirectAttrs) {
        if (!worldcupEnabled) {
            redirectAttrs.addFlashAttribute(ERROR, COPA_DESABILITADA);
            return REDIRECT_ADMIN_WEB;
        }
        worldCupSchedulerService.sendNoonMatches();
        redirectAttrs.addFlashAttribute(SUCCESS, "Envio de jogos do meio-dia executado.");
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/test-worldcup-noon-showcase")
    public String testWorldCupNoonShowcase(
            @RequestParam(value = "chatId", required = false) Long chatId,
            RedirectAttributes redirectAttrs) {
        if (!worldcupEnabled) {
            redirectAttrs.addFlashAttribute(ERROR, COPA_DESABILITADA);
            return REDIRECT_ADMIN_WEB;
        }
        long targetChatId = resolveTargetChatId(chatId);
        worldCupSchedulerService.sendNoonMatchesToChat(targetChatId);
        redirectAttrs.addFlashAttribute(
                SUCCESS, "Envio do meio-dia da Copa enviado para o chat " + targetChatId);
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/test-worldcup-evening")
    public String testWorldCupEvening(RedirectAttributes redirectAttrs) {
        if (!worldcupEnabled) {
            redirectAttrs.addFlashAttribute(ERROR, COPA_DESABILITADA);
            return REDIRECT_ADMIN_WEB;
        }
        worldCupSchedulerService.sendEveningMatches();
        redirectAttrs.addFlashAttribute(SUCCESS, "Envio de jogos da noite executado.");
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/test-worldcup-evening-showcase")
    public String testWorldCupEveningShowcase(
            @RequestParam(value = "chatId", required = false) Long chatId,
            RedirectAttributes redirectAttrs) {
        if (!worldcupEnabled) {
            redirectAttrs.addFlashAttribute(ERROR, COPA_DESABILITADA);
            return REDIRECT_ADMIN_WEB;
        }
        long targetChatId = resolveTargetChatId(chatId);
        worldCupSchedulerService.sendEveningMatchesToChat(targetChatId);
        redirectAttrs.addFlashAttribute(
                SUCCESS, "Envio da noite da Copa enviado para o chat " + targetChatId);
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/reload-worldcup")
    public String reloadWorldCup(RedirectAttributes redirectAttrs) {
        staticWorldCupService.reload();
        redirectAttrs.addFlashAttribute(SUCCESS, "Dados da Copa recarregados do arquivo JSON.");
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/reload-worldcup-showcase")
    public String reloadWorldCupShowcase(
            @RequestParam(value = "chatId", required = false) Long chatId,
            RedirectAttributes redirectAttrs) {
        long targetChatId = resolveTargetChatId(chatId);
        staticWorldCupService.reload();

        String msg =
                "✅ Dados da Copa recarregados do arquivo JSON às "
                        + LocalDateTime.now(ZoneId.of(BRAZIL_ZONE))
                                .format(DateTimeFormatter.ofPattern(FMT_HH_MM_SS));
        try {
            telegramFacade.enviarMensagemHtml(targetChatId, msg);
        } catch (HttpClientErrorException | ResourceAccessException e) {
            log.warn("Erro ao enviar notificação de reload para chat {}", targetChatId, e);
        }

        redirectAttrs.addFlashAttribute(
                SUCCESS, "Dados recarregados e notificação enviada para " + targetChatId);
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/test-worldcup-results")
    public String testWorldCupResults(
            @RequestParam(value = "dateParam", defaultValue = "ontem") String dateParam,
            @RequestParam(value = "chatId", required = false) Long chatId,
            RedirectAttributes redirectAttrs) {
        if (!worldcupEnabled) {
            redirectAttrs.addFlashAttribute(ERROR, COPA_DESABILITADA);
            return REDIRECT_ADMIN_WEB;
        }
        LocalDate date = AdminUtils.parseDateParam(dateParam);
        if (date == null) {
            redirectAttrs.addFlashAttribute(ERROR, "Data inválida.");
            return REDIRECT_ADMIN_WEB;
        }
        long targetChatId = resolveTargetChatId(chatId);
        worldCupSchedulerService.sendResultsToChat(targetChatId, date);
        redirectAttrs.addFlashAttribute(SUCCESS, "Resultados enviados para o chat " + targetChatId);
        return REDIRECT_ADMIN_WEB;
    }

    // =========================================================================
    // DIGEST E RELEASES
    // =========================================================================

    @PostMapping("/test-morning-digest")
    public String testMorningDigest(RedirectAttributes redirectAttrs) {
        dailyDigestService.generateMorningDigest();
        redirectAttrs.addFlashAttribute(SUCCESS, "Resumo da manhã disparado.");
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/test-evening-digest")
    public String testEveningDigest(RedirectAttributes redirectAttrs) {
        dailyDigestService.generateEveningDigest();
        redirectAttrs.addFlashAttribute(SUCCESS, "Resumo da noite disparado.");
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/custom-digest")
    public String customDigest(
            @RequestParam(value = "start") String start,
            @RequestParam(value = "end") String end,
            @RequestParam(value = "chatId", required = false) Long chatId,
            RedirectAttributes redirectAttrs) {
        try {
            LocalDate startDate = LocalDate.parse(start);
            LocalDate endDate = LocalDate.parse(end);
            ZoneId zone = ZoneId.of(BRAZIL_ZONE);
            LocalDateTime from = startDate.atStartOfDay(zone).toLocalDateTime();
            LocalDateTime to = endDate.atTime(23, 59, 59);
            dailyDigestService.generateDigestCustom(from, to, chatId);
            redirectAttrs.addFlashAttribute(
                    SUCCESS, "Digest personalizado gerado para " + start + " até " + end);
        } catch (DateTimeParseException e) {
            redirectAttrs.addFlashAttribute(ERROR, "Formato de data inválido. Use yyyy-MM-dd.");
        } catch (Exception e) {
            log.error("Erro ao gerar digest customizado", e);
            redirectAttrs.addFlashAttribute(ERROR, MSG_ERRO_INTERNO);
        }
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/test-daily-releases")
    public String testDailyReleases(RedirectAttributes redirectAttrs) {
        dailyReleasesService.sendHourlyReleases();
        redirectAttrs.addFlashAttribute(SUCCESS, "Verificação horária de lançamentos executada.");
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/test-weekly-digest")
    public String testWeeklyDigest(RedirectAttributes redirectAttrs) {
        dailyReleasesService.sendWeeklyDigest();
        redirectAttrs.addFlashAttribute(SUCCESS, "Giro semanal executado.");
        return REDIRECT_ADMIN_WEB;
    }

    // =========================================================================
    // AUTO-RESPONSE
    // =========================================================================

    /**
     * Testa uma resposta automática com horário simulado.
     *
     * <p><b>KI-001 fix:</b> agora retorna HTTP 500 se {@code enviarMidia} retornar {@code false} e
     * o fallback de texto também falhar.
     */
    @PostMapping("/test-auto-response")
    @ResponseBody
    public ResponseEntity<String> testAutoResponse(
            @RequestParam(value = "userId", required = false) Long userId,
            @RequestParam(value = "message") String message,
            @RequestParam(value = "chatId", required = false) Long chatId,
            @RequestParam(value = "time", required = false) String time) {

        if (message == null || message.isBlank()) {
            return ResponseEntity.badRequest().body(PARAMETRO_MESSAGE_OBRIGATORIO);
        }

        long targetChatId = resolveTargetChatId(chatId);
        LocalTime simulatedTime = AdminUtils.parseTime(time);

        try {
            Optional<AutoResponseOverride> responseOpt =
                    autoResponseService.getResponseRule(userId, message, simulatedTime);

            if (responseOpt.isEmpty()) {
                return ResponseEntity.ok(
                        "⚠️ Nenhuma resposta automática encontrada para essa mensagem.");
            }

            AutoResponseOverride response = responseOpt.get();
            String finalMsg =
                    "🧪 *Teste de Auto-Response*\n\n"
                            + "👤 Usuário: "
                            + (userId != null ? userId : "NÃO DEFINIDO")
                            + "\n"
                            + "📝 Mensagem: "
                            + message
                            + "\n"
                            + "🕒 Horário simulado: "
                            + (simulatedTime != null ? simulatedTime : "atual")
                            + "\n\n"
                            + "✅ Resposta: "
                            + response.response();

            boolean enviado;
            if (response.animation() != null
                    && !response.animation().isBlank()
                    && AdminUtils.isValidUrl(response.animation())) {
                enviado = telegramFacade.enviarMidia(targetChatId, response.animation(), finalMsg);
            } else {
                telegramFacade.enviarMensagemHtml(targetChatId, finalMsg);
                enviado = true;
            }

            if (!enviado) {
                log.error(
                        "❌ KI-001: envio de auto-response falhou para chatId={} (mídia e fallback)",
                        targetChatId);
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                        .body("❌ Falha ao enviar resposta para o chat " + targetChatId);
            }

            return ResponseEntity.ok("✅ Resposta automática enviada para o chat " + targetChatId);

        } catch (Exception e) {
            log.error("Erro no teste de auto-response", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("❌ " + MSG_ERRO_INTERNO);
        }
    }

    @GetMapping("/debug-auto-response")
    @ResponseBody
    public Map<String, Object> debugAutoResponse(
            @RequestParam(value = "userId", required = false) Long userId,
            @RequestParam(value = "message") String message,
            @RequestParam(value = "time", required = false) String time) {

        LocalTime simulatedTime = AdminUtils.parseTime(time);
        Optional<AutoResponseOverride> responseOpt =
                autoResponseService.getResponseRule(userId, message, simulatedTime);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("userId", userId);
        result.put("message", message);
        result.put("simulatedTime", simulatedTime != null ? simulatedTime.toString() : "atual");
        result.put("found", responseOpt.isPresent());
        if (responseOpt.isPresent()) {
            result.put("response", responseOpt.get().response());
            result.put("animation", responseOpt.get().animation());
        } else {
            result.put("response", "Nenhuma regra encontrada");
        }
        return result;
    }

    @GetMapping("/auto-response-rules")
    @ResponseBody
    public Map<String, Object> listAutoResponseRules() {
        return Map.of(
                "totalRules", autoResponseService.getRulesCount(),
                "rules", autoResponseService.getRulesSummary());
    }

    // =========================================================================
    // ADMINISTRAÇÃO (LIMPEZA E RECARREGAMENTO)
    // =========================================================================

    @PostMapping("/clear-releases")
    public String clearReleases(RedirectAttributes redirectAttrs) {
        try {
            releaseNotifiedRepository.clearAll();
            redirectAttrs.addFlashAttribute(SUCCESS, "Tabela de lançamentos limpa.");
        } catch (Exception e) {
            log.error("Erro ao limpar releases", e);
            redirectAttrs.addFlashAttribute(ERROR, MSG_ERRO_INTERNO);
        }
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/clear-all-data")
    public String clearAllData(RedirectAttributes redirectAttrs) {
        try {
            int deleted = releaseNotifiedRepository.deleteAll();
            redirectAttrs.addFlashAttribute(
                    SUCCESS, "Dados removidos: " + deleted + " lançamentos deletados.");
        } catch (Exception e) {
            log.error("Erro ao limpar todos os dados", e);
            redirectAttrs.addFlashAttribute(ERROR, MSG_ERRO_INTERNO);
        }
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/reload-auto-responses")
    public String reloadAutoResponses(RedirectAttributes redirectAttrs) {
        autoResponseService.reload();
        redirectAttrs.addFlashAttribute(SUCCESS, "Auto-respostas recarregadas.");
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/reload-easter-eggs")
    public String reloadEasterEggs(RedirectAttributes redirectAttrs) {
        easterEggService.reload();
        redirectAttrs.addFlashAttribute(SUCCESS, "Easter eggs recarregados.");
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/reload-admin-config")
    public ResponseEntity<String> reloadAdminConfig() {
        adminConfigService.reload();
        return ResponseEntity.ok("admin-config.json recarregado");
    }

    // =========================================================================
    // PODCAST
    // =========================================================================

    @PostMapping("/test-podcast")
    public String testPodcast(
            @RequestParam(value = "start", required = false) String start,
            @RequestParam(value = "end", required = false) String end,
            @RequestParam(value = "chatId", required = false) Long chatId,
            RedirectAttributes redirectAttrs) {

        LocalDate today = LocalDate.now(ZoneId.of(BRAZIL_ZONE));
        LocalDate endDate;
        LocalDate startDate;

        try {
            endDate = (end != null && !end.isBlank()) ? LocalDate.parse(end) : today;
            startDate =
                    (start != null && !start.isBlank())
                            ? LocalDate.parse(start)
                            : today.minusDays(7);
        } catch (DateTimeParseException e) {
            redirectAttrs.addFlashAttribute(ERROR, "Formato de data inválido. Use yyyy-MM-dd.");
            return REDIRECT_ADMIN_WEB;
        }

        if (startDate.isAfter(endDate)) {
            redirectAttrs.addFlashAttribute(
                    ERROR, "Data de início não pode ser posterior à data de fim.");
            return REDIRECT_ADMIN_WEB;
        }

        long targetChatId = resolveTargetChatId(chatId);
        final LocalDate finalStart = startDate;
        final LocalDate finalEnd = endDate;
        final long finalChatId = targetChatId;

        // Assíncrono via virtual threads (AsyncTaskExecutor configurado no AppConfig)
        CompletableFuture.runAsync(
                () -> {
                    try {
                        log.info(
                                "📥 [web] Iniciando geração assíncrona de podcast para chat {}",
                                finalChatId);
                        podcastPublisherService.generateAndSendPodcast(
                                finalStart, finalEnd, finalChatId);
                        log.info("✅ [web] Podcast finalizado para chat {}", finalChatId);
                    } catch (Exception e) {
                        log.error("❌ Erro ao gerar podcast para chat {}", finalChatId, e);
                        try {
                            telegramFacade.enviarMensagem(
                                    finalChatId, "❌ Erro ao gerar podcast. Verifique os logs.");
                        } catch (Exception ignored) {
                            log.debug("Não foi possível enviar mensagem de erro");
                        }
                    }
                });

        redirectAttrs.addFlashAttribute(
                SUCCESS,
                "Podcast agendado para "
                        + finalStart
                        + " a "
                        + finalEnd
                        + ". Será enviado para o chat "
                        + finalChatId
                        + " em alguns minutos.");
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/test-podcast-latest")
    public String testPodcastLatest(
            @RequestParam(value = "chatId", required = false) Long chatId,
            RedirectAttributes redirectAttrs) {
        LocalDate endDate = LocalDate.now(ZoneId.of(BRAZIL_ZONE));
        LocalDate startDate = endDate.minusDays(7);
        return testPodcast(startDate.toString(), endDate.toString(), chatId, redirectAttrs);
    }

    @PostMapping("/test-podcast-days")
    public String testPodcastDays(
            @RequestParam(value = "days", defaultValue = "7") int days,
            @RequestParam(value = "chatId", required = false) Long chatId,
            RedirectAttributes redirectAttrs) {

        if (days <= 0 || days > 30) {
            redirectAttrs.addFlashAttribute(ERROR, "O número de dias deve ser entre 1 e 30.");
            return REDIRECT_ADMIN_WEB;
        }

        LocalDate endDate = LocalDate.now(ZoneId.of(BRAZIL_ZONE));
        LocalDate startDate = endDate.minusDays(days);
        return testPodcast(startDate.toString(), endDate.toString(), chatId, redirectAttrs);
    }

    /**
     * Reenvia o podcast de uma semana completa (sexta 12:00 → sexta 11:59) escolhendo a
     * sexta-alvo.
     *
     * <p>Exemplos:
     *
     * <ul>
     *   <li>{@code POST /admin-web/podcast/resend} → usa a última sexta-feira a partir de hoje
     *   <li>{@code POST /admin-web/podcast/resend?friday=2026-10-09} → usa exatamente 09/10/2026
     *   <li>{@code POST /admin-web/podcast/resend?friday=2026-10-09&chatId=-100123} → envia só
     *       para esse chat
     * </ul>
     *
     * <p>O período gerado é: {@code friday - 7 dias @ 12:00} até {@code friday @ 11:59}.
     */
    @PostMapping("/podcast/resend")
    public String resendPodcast(
            @RequestParam(value = "friday", required = false) String fridayParam,
            @RequestParam(value = "chatId", required = false) Long chatId,
            RedirectAttributes redirectAttrs) {

        LocalDate friday;
        if (fridayParam == null || fridayParam.isBlank()) {
            friday = AdminUtils.ultimaSexta(LocalDate.now(ZoneId.of(BRAZIL_ZONE)));
        } else {
            try {
                friday = LocalDate.parse(fridayParam);
            } catch (DateTimeParseException e) {
                redirectAttrs.addFlashAttribute(
                        ERROR, "Data inválida. Use o formato yyyy-MM-dd (ex.: 2026-10-09).");
                return REDIRECT_ADMIN_WEB;
            }
        }

        if (!friday.getDayOfWeek().equals(DayOfWeek.FRIDAY)) {
            redirectAttrs.addFlashAttribute(
                    ERROR, "A data informada (" + friday + ") não é uma sexta-feira.");
            return REDIRECT_ADMIN_WEB;
        }

        long targetChatId = resolveTargetChatId(chatId);

        LocalDateTime[] periodo = AdminUtils.calcularPeriodoPodcast(friday);
        final LocalDate finalFriday = friday;
        final long finalChatId = targetChatId;
        final LocalDateTime finalFrom = periodo[0];
        final LocalDateTime finalTo = periodo[1];

        CompletableFuture.runAsync(
                () -> {
                    try {
                        log.info(
                                "📥 [web/async] Reenvio de podcast: sexta={} chat={}",
                                finalFriday,
                                finalChatId);
                        podcastPublisherService.generateAndSendPodcast(
                                finalFrom.toLocalDate(),
                                finalTo.toLocalDate(),
                                finalChatId,
                                finalFrom,
                                finalTo);
                        log.info(
                                "✅ [web/async] Reenvio de podcast finalizado para chat {}",
                                finalChatId);
                    } catch (Exception e) {
                        log.error(
                                "❌ [web/async] Erro ao reenviar podcast para chat {} (sexta={})",
                                finalChatId,
                                finalFriday,
                                e);
                        try {
                            telegramFacade.enviarMensagem(
                                    finalChatId, "❌ Erro ao reenviar podcast. Verifique os logs.");
                        } catch (Exception ignored) {
                            log.debug("Não foi possível enviar mensagem de erro");
                        }
                    }
                });

        redirectAttrs.addFlashAttribute(
                SUCCESS,
                String.format(
                        "✅ Reenvio agendado. Sexta: %s | Período: %s → %s | Chat: %d",
                        friday, finalFrom.toLocalDate(), finalTo.toLocalDate(), targetChatId));

        return REDIRECT_ADMIN_WEB;
    }

    // =========================================================================
    // ANIVERSÁRIOS
    // =========================================================================

    @PostMapping("/test-birthday")
    public String testBirthday(
            @RequestParam(value = "day") int day,
            @RequestParam(value = "month") int month,
            RedirectAttributes redirectAttrs) {
        if (day < 1 || day > 31 || month < 1 || month > 12) {
            redirectAttrs.addFlashAttribute(ERROR, "Dia/mês inválidos.");
            return REDIRECT_ADMIN_WEB;
        }
        try {
            int enviados = birthdayService.enviarParabensPara(day, month);
            redirectAttrs.addFlashAttribute(
                    SUCCESS,
                    "🎂 Parabéns disparados para "
                            + String.format("%02d/%02d", day, month)
                            + " ("
                            + enviados
                            + " enviados)");
        } catch (Exception e) {
            log.error("Erro ao disparar parabéns para {}/{}", day, month, e);
            redirectAttrs.addFlashAttribute(ERROR, MSG_ERRO_INTERNO);
        }
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/test-birthday-today")
    public String testBirthdayToday(RedirectAttributes redirectAttrs) {
        try {
            birthdayService.enviarParabensDoDia();
            redirectAttrs.addFlashAttribute(SUCCESS, "🎂 Parabéns disparados para hoje.");
        } catch (Exception e) {
            log.error("Erro ao disparar parabéns de hoje", e);
            redirectAttrs.addFlashAttribute(ERROR, MSG_ERRO_INTERNO);
        }
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/delete-birthday")
    public String deleteBirthday(
            @RequestParam(value = "userId") long userId, RedirectAttributes redirectAttrs) {
        try {
            int deleted = birthdayRepository.deleteByUserId(userId);
            if (deleted == 0) {
                redirectAttrs.addFlashAttribute(ERROR, "Nenhum aniversário para userId=" + userId);
            } else {
                redirectAttrs.addFlashAttribute(SUCCESS, "✅ Aniversário removido.");
            }
        } catch (Exception e) {
            log.error("Erro ao remover aniversário userId={}", userId, e);
            redirectAttrs.addFlashAttribute(ERROR, MSG_ERRO_INTERNO);
        }
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/clear-birthdays")
    public String clearBirthdays(RedirectAttributes redirectAttrs) {
        try {
            int deleted = birthdayRepository.deleteAll();
            redirectAttrs.addFlashAttribute(
                    SUCCESS, "✅ " + deleted + " aniversário(s) removido(s).");
        } catch (Exception e) {
            log.error("Erro ao limpar aniversários", e);
            redirectAttrs.addFlashAttribute(ERROR, MSG_ERRO_INTERNO);
        }
        return REDIRECT_ADMIN_WEB;
    }

    @GetMapping("/birthdays-json")
    @ResponseBody
    public Map<String, Object> birthdaysJson() {
        return Map.of(
                "total", birthdayRepository.count(),
                "birthdays", birthdayRepository.findAll());
    }

    @PostMapping("/test-mexilhao-ranking")
    public String testMexilhaoRanking(
            @RequestParam("chatIdOrigem") Long chatIdOrigem,
            @RequestParam("chatIdDestino") Long chatIdDestino,
            @RequestParam(value = "tipo", defaultValue = "diario") String tipo,
            RedirectAttributes redirectAttributes) {
        try {
            // O Scheduler busca os dados do Origem, mas envia para o Destino
            mexilhaoRankingScheduler.publishManual(chatIdOrigem, chatIdDestino, tipo);

            redirectAttributes.addFlashAttribute(
                    SUCCESS,
                    "Ranking "
                            + tipo
                            + " gerado a partir do chat "
                            + chatIdOrigem
                            + " e enviado para "
                            + chatIdDestino);
        } catch (Exception e) {
            log.error("Erro ao disparar ranking manual do Mexilhão", e);
            redirectAttributes.addFlashAttribute(
                    ERROR, "Erro ao disparar ranking: " + e.getMessage());
        }
        return REDIRECT_ADMIN_WEB;
    }

    // =========================================================================
    // MIGRAÇÃO SQLITE → POSTGRES/MONGO
    // =========================================================================

    @PostMapping("/migrate-sqlite")
    public String migrateFromSqlite(
            @RequestParam(value = "dryRun", defaultValue = "false") boolean dryRun,
            RedirectAttributes redirectAttrs) {
        try {
            MigrationResult result = migrationService.migrateAll(dryRun);
            log.info(
                    "🚚 [web] Migração{} concluída: status={}, duração={}ms",
                    dryRun ? " (DRY-RUN)" : "",
                    result.status(),
                    result.durationMs());

            String msg =
                    String.format(
                            "Migração%s: status=%s, duração=%dms, contadores=%s",
                            dryRun ? " (DRY-RUN)" : "",
                            result.status(),
                            result.durationMs(),
                            result.tablesMigrated());
            redirectAttrs.addFlashAttribute(SUCCESS, msg);

        } catch (IllegalStateException e) {
            log.warn("Migração rejeitada: {}", e.getMessage());
            redirectAttrs.addFlashAttribute(ERROR, e.getMessage());
        } catch (Exception e) {
            log.error("Erro inesperado na migração", e);
            redirectAttrs.addFlashAttribute(ERROR, MSG_ERRO_INTERNO);
        }
        return REDIRECT_ADMIN_WEB;
    }

    @GetMapping("/migrate-sqlite/preview")
    @ResponseBody
    @SuppressWarnings(
            "null") // 🔧 FIX: Silencia o JDT Null Type Safety para manter o Method Reference do
    // Sonar
    public ResponseEntity<Map<String, Object>> previewMigration() {
        try {
            Map<String, Integer> counts = migrationService.previewCounts();
            return ResponseEntity.ok(
                    Map.of(
                            "arquivo", migrationSqlitePath,
                            "contadores", counts,
                            "total", counts.values().stream().mapToInt(Integer::intValue).sum()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.PRECONDITION_FAILED)
                    .body(Map.of("erro", e.getMessage()));
        }
    }

    // =========================================================================
    // FEATURE FLAGS
    // =========================================================================

    /**
     * Lista todas as feature flags no formato mapa (casa com o JS do admin.html).
     *
     * <p>Formato:
     *
     * <pre>
     * {
     *   "worldcup.enabled": { "enabled": true, "description": "...", "readOnly": false },
     *   ...
     * }
     * </pre>
     */
    @GetMapping("/features")
    @ResponseBody
    public Map<String, Map<String, Object>> listFeatures() {
        return featureFlagAdminService.listAsMap();
    }

    /**
     * Altera uma feature flag em runtime, redirecionando de volta ao painel.
     *
     * <p>Erros:
     *
     * <ul>
     *   <li>Flag desconhecida → flash error
     *   <li>Flag read-only → flash error
     * </ul>
     */
    @PostMapping("/features/{key}")
    public String toggleFeature(
            @PathVariable(value = "key") String key,
            @RequestParam(value = "enabled") boolean enabled,
            RedirectAttributes redirectAttrs) {
        try {
            boolean antes = featureFlagAdminService.isEnabled(key);
            featureFlagAdminService.toggle(key, enabled);
            boolean depois = featureFlagAdminService.isEnabled(key);

            log.info("🎛️ [web] Flag '{}': {} → {}", key, antes, depois);

            if (antes == depois) {
                redirectAttrs.addFlashAttribute(
                        SUCCESS, "Flag '" + key + "' já estava em " + enabled + ".");
            } else {
                redirectAttrs.addFlashAttribute(
                        SUCCESS,
                        "Flag '" + key + "' → " + (enabled ? "ativada" : "desativada") + ".");
            }

        } catch (IllegalArgumentException e) {
            log.warn("Flag desconhecida: {}", key);
            redirectAttrs.addFlashAttribute(ERROR, e.getMessage());

        } catch (IllegalStateException e) {
            log.warn("Tentativa de alterar flag read-only: {}", key);
            redirectAttrs.addFlashAttribute(ERROR, e.getMessage());

        } catch (Exception e) {
            log.error("Erro ao alterar flag '{}'", key, e);
            redirectAttrs.addFlashAttribute(ERROR, MSG_ERRO_INTERNO);
        }
        return REDIRECT_ADMIN_WEB;
    }

    // =========================================================================
    // MONITORAMENTO
    // =========================================================================

    @GetMapping("/cache-stats")
    @ResponseBody
    public Map<String, Long> cacheStats() {
        return cacheService.getStats();
    }

    @GetMapping("/debug/cache/{fileId}")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> debugCache(@PathVariable("fileId") String fileId) {
        // 🆕 Onda 3.5.3 — respeita feature flag
        if (!featureFlagAdminService.isEnabled("admin.debug-cache.enabled")) {
            log.debug("📴 Debug cache desabilitado por feature flag — retornando 404.");
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("erro", "Debug cache desabilitado por feature flag"));
        }

        var entry = cacheService.get(fileId);
        if (entry == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("erro", "fileId não encontrado no cache", "fileId", fileId));
        }

        String bruto = entry.textoBruto();
        String refinado = entry.textoRefinado();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("fileId", fileId);
        result.put("brutoLength", bruto == null ? 0 : bruto.length());
        result.put("refinadoLength", refinado == null ? 0 : refinado.length());
        result.put("brutoVazio", bruto == null || bruto.isBlank());
        result.put("refinadoVazio", refinado == null || refinado.isBlank());
        result.put("timestamp", entry.timestamp());
        result.put(
                "primeiros200Bruto",
                bruto == null ? "" : bruto.substring(0, Math.min(200, bruto.length())));
        result.put(
                "primeiros200Refinado",
                refinado == null ? "" : refinado.substring(0, Math.min(200, refinado.length())));
        return ResponseEntity.ok(result);
    }

    @GetMapping("/properties")
    @ResponseBody
    public Map<String, Object> properties() {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("spring.application.name", environment.getProperty("spring.application.name"));
        props.put("server.port", environment.getProperty("server.port"));
        props.put(
                "spring.threads.virtual.enabled",
                environment.getProperty("spring.threads.virtual.enabled"));
        props.put("telegram.bot.username", environment.getProperty("telegram.bot.username"));
        props.put(
                "telegram.bot.polling.enabled",
                environment.getProperty("telegram.bot.polling.enabled"));
        props.put(
                "telegram.bot.polling.timeout",
                environment.getProperty("telegram.bot.polling.timeout"));
        props.put("telegram.message.limit", environment.getProperty("telegram.message.limit"));
        props.put("telegram.owner.id", environment.getProperty("telegram.owner.id"));
        props.put(
                "telegram.bot.token",
                AdminUtils.maskToken(environment.getProperty("telegram.bot.token")));
        props.put("groq.api.key", AdminUtils.maskToken(environment.getProperty("groq.api.key")));
        props.put("tmdb.token", AdminUtils.maskToken(environment.getProperty("tmdb.token")));
        props.put("groq.model.transcription", environment.getProperty("groq.model.transcription"));
        props.put("groq.model.refinement", environment.getProperty("groq.model.refinement"));
        props.put("groq.model.digest", environment.getProperty("groq.model.digest"));
        props.put(
                "cache.transcription.enabled",
                environment.getProperty("cache.transcription.enabled"));
        props.put(
                "cache.transcription.ttl-seconds",
                environment.getProperty("cache.transcription.ttl-seconds"));
        props.put("digest.enabled", environment.getProperty("digest.enabled"));
        props.put("digest.chat-ids", environment.getProperty("digest.chat-ids"));
        props.put("worldcup.enabled", environment.getProperty("worldcup.enabled"));
        props.put(PROP_WORLDCUP_FILE, environment.getProperty(PROP_WORLDCUP_FILE));
        props.put("worldcup.update.enabled", environment.getProperty("worldcup.update.enabled"));
        props.put("auto.response.enabled", environment.getProperty("auto.response.enabled"));
        props.put(PROP_AUTO_RESPONSE_FILE, environment.getProperty(PROP_AUTO_RESPONSE_FILE));
        props.put(PROP_EASTER_EGG_FILE, environment.getProperty(PROP_EASTER_EGG_FILE));
        props.put("transcription.enabled", environment.getProperty("transcription.enabled"));
        props.put("t1000.audio.max-size-mb", environment.getProperty("t1000.audio.max-size-mb"));
        props.put("bot.allowed-chats", environment.getProperty("bot.allowed-chats"));
        props.put("migration.sqlite.path", migrationSqlitePath);
        return props;
    }

    /**
     * Carrega os arquivos de configuração (easter-eggs, auto-responses, worldcup) usando o {@code
     * ResourceLoader} e respeitando as propriedades do {@code application.properties} (ex.: {@code
     * easter-egg.file}, {@code auto.response.file}, {@code worldcup.data.file}).
     */
    @GetMapping("/config-files")
    @ResponseBody
    public Map<String, Object> configFiles() {
        Map<String, Object> result = new LinkedHashMap<>();

        record ConfigFile(String name, String propertyKey, String defaultLocation) {}

        List<ConfigFile> files =
                List.of(
                        new ConfigFile(
                                "easter-eggs.json",
                                PROP_EASTER_EGG_FILE,
                                "classpath:easter-eggs.json"),
                        new ConfigFile(
                                "auto-responses.json",
                                PROP_AUTO_RESPONSE_FILE,
                                "classpath:auto-responses.json"),
                        new ConfigFile(
                                "worldcup2026.json",
                                PROP_WORLDCUP_FILE,
                                "classpath:worldcup2026.json"));

        for (ConfigFile file : files) {
            try {
                Object content =
                        AdminUtils.loadConfigFile(
                                resourceLoader,
                                environment,
                                objectMapper,
                                file.propertyKey(),
                                file.name(),
                                file.defaultLocation());
                result.put(file.name(), content);
            } catch (JacksonException e) {
                log.error("Erro ao parsear JSON do arquivo: {}", file.name(), e);
                result.put(file.name(), "❌ Erro ao parsear JSON");
            } catch (IOException e) {
                log.warn(
                        "Arquivo de configuração não encontrado: {} (propriedade='{}')",
                        file.name(),
                        file.propertyKey());
                result.put(file.name(), "❌ Arquivo não encontrado");
            }
        }
        return result;
    }

    @PostMapping("/salavip/sync")
    public String forcarSyncSalaVipWeb(RedirectAttributes redirectAttributes) {
        try {
            int totalFilmes = salaVipService.sincronizarLista();
            redirectAttributes.addFlashAttribute(
                    SUCCESS, "✅ Sincronização concluída. " + totalFilmes + " filmes salvos.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute(
                    ERROR, "❌ Falha na sincronização: " + e.getMessage());
        }
        return REDIRECT_ADMIN_WEB; // Volta para a página principal do admin
    }

    @PostMapping("/salavip/reload")
    public String reloadConfigSalaVipWeb(RedirectAttributes redirectAttributes) {
        try {
            salaVipConfigService.reload();
            redirectAttributes.addFlashAttribute(
                    "sucesso", "✅ Configuração da Sala VIP recarregada.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute(
                    "erro", "❌ Falha ao recarregar configuração: " + e.getMessage());
        }
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/reload-torrent")
    public String reloadTorrent(RedirectAttributes redirectAttrs) {
        try {
            torrentLaunchService.carregar();
            redirectAttrs.addFlashAttribute(SUCCESS, "Lançamentos torrent recarregados");
        } catch (Exception e) {
            log.error("Erro ao recarregar lançamentos torrent", e);
            redirectAttrs.addFlashAttribute(ERROR, MSG_ERRO_INTERNO);
        }
        return REDIRECT_ADMIN_WEB;
    }

    @PostMapping("/reminders/{id}/test")
    @ResponseBody
    public ResponseEntity<String> testReminderWeb(
            @PathVariable("id") String id, @RequestParam("chatId") long chatId) {
        try {
            boolean enviado = reminderDispatcher.dispatchToChat(id, chatId);
            if (enviado) {
                log.info(
                        "🧪 [web] Teste manual do anúncio '{}' para chat {} concluído", id, chatId);
                return ResponseEntity.ok("Teste enviado para o chat " + chatId);
            } else {
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                        .body("Falha ao enviar. Verifique os logs.");
            }
        } catch (Exception e) {
            log.error("Erro ao testar anúncio '{}'", id, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Erro: " + e.getMessage());
        }
    }

    // =========================================================================
    // UPLOAD DE CONFIGURAÇÃO (.json)
    // =========================================================================

    /**
     * Recebe um {@code .json} via multipart, valida que é JSON parseável,
     * grava em {@code ./data/config/} e recarrega o serviço correspondente.
     *
     * <p>Alvos suportados: {@code easter-eggs}, {@code auto-responses},
     * {@code worldcup}, {@code salavip}, {@code salavip-config}, {@code torrent},
     * {@code oscar} (gravado como {@code oscar-<ano>.json}).
     *
     * <p>Os serviços precisam ler de {@code ./data/config/} (não do classpath)
     * para que o upload tenha efeito. Veja a nota de arquitetura abaixo.
     */
    @PostMapping("/upload-json")
    public String uploadJson(
            @RequestParam("file") MultipartFile file,
            @RequestParam("target") String target,
            RedirectAttributes redirectAttrs) {

        if (file == null || file.isEmpty()) {
            redirectAttrs.addFlashAttribute(ERROR, "❌ Nenhum arquivo enviado.");
            return REDIRECT_ADMIN_WEB;
        }
        if (file.getSize() > 2L * 1024 * 1024) {
            redirectAttrs.addFlashAttribute(ERROR, "❌ Arquivo maior que 2 MB.");
            return REDIRECT_ADMIN_WEB;
        }

        // ✅ CORREÇÃO PATH TRAVERSAL: Valida o alvo contra uma whitelist
        Set<String> alvosPermitidos =
                Set.of(
                        EASTER_EGGS,
                        AUTO_RESPONSES,
                        WORLDCUP,
                        SALAVIP,
                        SALAVIP_CONFIG,
                        TORRENT,
                        OSCAR);
        if (!alvosPermitidos.contains(target)) {
            log.warn("⚠️ Tentativa de upload para alvo inválido: {}", target);
            redirectAttrs.addFlashAttribute(ERROR, "❌ Alvo de upload inválido.");
            return REDIRECT_ADMIN_WEB;
        }

        try {
            byte[] bytes = file.getBytes();
            objectMapper.readTree(bytes);

            // O nome do arquivo do Oscar depende do ano contido no próprio JSON
            if (OSCAR.equals(target)) {
                int ano = oscarService.salvar(bytes);
                redirectAttrs.addFlashAttribute(
                        SUCCESS, "✅ Indicados do Oscar " + ano + " carregados.");
                return REDIRECT_ADMIN_WEB;
            }

            Path destino = resolverDestinoUpload(target);
            Files.createDirectories(destino.getParent());
            Files.write(
                    destino,
                    bytes,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING);

            recarregarServicoUpload(target);

            log.info(
                    "📤 [web] JSON '{}' carregado ({} bytes) → {}",
                    target,
                    bytes.length,
                    destino.toAbsolutePath());
            redirectAttrs.addFlashAttribute(
                    SUCCESS,
                    "✅ '" + target + "' carregado e recarregado (" + bytes.length + " bytes).");

        } catch (JacksonException e) {
            log.warn("JSON inválido recebido para '{}': {}", target, e.getOriginalMessage());
            redirectAttrs.addFlashAttribute(ERROR, "❌ JSON inválido: " + e.getOriginalMessage());
        } catch (IllegalArgumentException e) {
            log.warn("Conteúdo inválido no upload de '{}': {}", target, e.getMessage());
            redirectAttrs.addFlashAttribute(ERROR, "❌ Arquivo inválido: " + e.getMessage());
        } catch (MaxUploadSizeExceededException e) {
            redirectAttrs.addFlashAttribute(
                    ERROR,
                    "❌ Arquivo excede o limite do servidor. Ajuste "
                            + "spring.servlet.multipart.max-file-size.");
        } catch (Exception e) {
            log.error("Erro no upload de JSON '{}'", target, e);
            redirectAttrs.addFlashAttribute(ERROR, MSG_ERRO_INTERNO);
        }
        return REDIRECT_ADMIN_WEB;
    }

    /** Diretório-base externo para configurações sobrescrevíveis em runtime. */
    private static final Path CONFIG_DIR = Paths.get("./data/config");

    private Path resolverDestinoUpload(String target) {
        String prop =
                switch (target) {
                    case EASTER_EGGS -> PROP_EASTER_EGG_FILE;
                    case AUTO_RESPONSES -> PROP_AUTO_RESPONSE_FILE;
                    case WORLDCUP -> PROP_WORLDCUP_FILE;
                    case SALAVIP -> PROP_SALAVIP_FILE;
                    case SALAVIP_CONFIG -> PROP_SALAVIP_CONFIG_FILE;
                    case TORRENT -> PROP_TORRENT_DATA_FILE;
                    default -> throw new IllegalArgumentException("Alvo desconhecido: " + target);
                };

        String configured = environment.getProperty(prop);
        if (configured != null && !configured.isBlank() && !configured.startsWith(CLASSPATH)) {
            return toPath(configured);
        }

        if (SALAVIP.equals(target)) {
            return toPath(defaultSalavipPath);
        }
        if (SALAVIP_CONFIG.equals(target)) {
            return toPath(defaultSalavipConfigPath);
        }

        return CONFIG_DIR.resolve(target + ".json");
    }

    private void recarregarServicoUpload(String target) {
        switch (target) {
            case EASTER_EGGS -> easterEggService.reload();
            case AUTO_RESPONSES -> autoResponseService.reload();
            case WORLDCUP -> staticWorldCupService.reload();
            case SALAVIP -> salaVipService.sincronizarLista();
            case SALAVIP_CONFIG -> salaVipConfigService.reload();
            case TORRENT -> torrentLaunchService.carregar();
            default -> throw new IllegalArgumentException("Alvo desconhecido: " + target);
        }
    }

    // =========================================================================
    // HELPERS PRIVADOS
    // =========================================================================

    /**
     * Resolve o chat alvo da ação seguindo a ordem: parâmetro explícito → ownerId → primeiro
     * digestChatId → showcase. Retorna {@code 0} se nada estiver disponível.
     *
     * <p>Nota: este método cai no showcase como último recurso. Para os endpoints que exigem
     * chatId explícito, o caller deve validar retorno {@code 0}.
     */
    private long resolveTargetChatId(Long chatIdParam) {
        if (chatIdParam != null) return chatIdParam;
        if (ownerId != 0) return ownerId;
        if (digestChatIdsStr != null && !digestChatIdsStr.isBlank()) {
            for (String s : digestChatIdsStr.split(",")) {
                try {
                    return Long.parseLong(s.trim());
                } catch (NumberFormatException ignored) {
                    /** ignorado */
                }
            }
        }
        return adminConfigService.getShowcaseChatId();
    }

    /** Deleta arquivo temporário silenciosamente. */
    private void deleteSilently(Path file) {
        if (file == null) {
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException ignored) {
            log.debug("Não foi possível deletar arquivo: {}", file);
        }
    }

    private static Path toPath(String uriOrPath) {
        return Paths.get(
                uriOrPath.startsWith(FILE) ? uriOrPath.substring(FILE.length()) : uriOrPath);
    }
}

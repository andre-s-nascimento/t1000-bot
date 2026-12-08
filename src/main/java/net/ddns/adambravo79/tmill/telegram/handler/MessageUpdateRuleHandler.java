package net.ddns.adambravo79.tmill.telegram.handler;

import org.springframework.stereotype.Component;

import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.model.Update;

import io.ksilisk.telegrambot.core.handler.update.UpdateHandler;
import io.ksilisk.telegrambot.core.matcher.Matcher;
import io.ksilisk.telegrambot.core.rule.MessageUpdateRule;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.ddns.adambravo79.tmill.controller.AudioHandler;
import net.ddns.adambravo79.tmill.controller.CommandHandler;
import net.ddns.adambravo79.tmill.service.MexilhaoRankingService;
import net.ddns.adambravo79.tmill.telegram.core.GroupAuthorizationService;
import net.ddns.adambravo79.tmill.telegram.core.TelegramFacade;
import net.ddns.adambravo79.tmill.util.LogSanitizer;

@Slf4j
@Component
@RequiredArgsConstructor
public class MessageUpdateRuleHandler implements UpdateHandler, MessageUpdateRule {

    private final GroupAuthorizationService authService;
    private final CommandHandler commandHandler;
    private final AudioHandler audioHandler;
    private final MexilhaoRankingService mexlhaoRankingService;
    private final TelegramFacade telegramFacade;

    @Override
    public Matcher<Message> matcher() {
        return message -> true;
    }

    @Override
    public UpdateHandler handler() {
        return this;
    }

    @Override
    public void handle(Update update) {
        if (!authService.isAuthorized(update)) {
            return;
        }

        if (update.message() != null) {
            long chatId = update.message().chat().id();

            if (update.message().audio() != null || update.message().voice() != null) {
                log.info(
                        "🎙️ Mídia de áudio detectada no chat {}. Enviando para AudioHandler.",
                        LogSanitizer.sanitizeId(chatId));
                audioHandler.handleAudioUpdate(update);
            } else if (update.message().text() != null) {
                String text = update.message().text();

                // 🔧 FIX: Se começa com "/", o ksilisk roteia para o CommandUpdateHandler.
                // Não envie para o CommandHandler (que processa apenas "t1000 ...").
                if (text.startsWith("/")) {
                    log.info(
                            "📝 Comando de barra detectado: '{}' (roteado pelo ksilisk)",
                            LogSanitizer.sanitizeMessageText(text));
                    return;
                }

                // Logs para comandos "t1000 ..." ou links
                if (text.toLowerCase().matches("t-?1000.*")) {
                    log.info(
                            "📝 Comando detectado no chat {}: '{}'",
                            LogSanitizer.sanitizeId(chatId),
                            LogSanitizer.sanitizeMessageText(text));
                } else if (text.contains("http://") || text.contains("https://")) {
                    log.info(
                            "🔗 Link detectado no chat {}: '{}'",
                            LogSanitizer.sanitizeId(chatId),
                            LogSanitizer.sanitizeMessageText(text));

                    // 🦪 INGESTÃO AUTOMÁTICA DO MEXILHÃO
                    if (text.contains("mexilhao.io/r/")) {
                        try {
                            String fallbackName =
                                    update.message().from() != null
                                            ? update.message().from().firstName()
                                                    + " "
                                                    + (update.message().from().lastName() != null
                                                            ? update.message().from().lastName()
                                                            : "")
                                            : "Desconhecido";
                            fallbackName = fallbackName.trim();

                            boolean saved =
                                    mexlhaoRankingService.ingest(chatId, text, fallbackName);

                            if (saved) {
                                log.info(
                                        "🦪 Mexilhão: nova jogada registrada para {}.",
                                        fallbackName);
                            } else {
                                log.info(
                                        "🦪 Mexilhão: jogada de {} ignorada (já registrada ou"
                                                + " inválida).",
                                        fallbackName);

                                // OPCIONAL: Avisar no grupo que a pessoa já jogou
                                telegramFacade.enviarMensagem(
                                        chatId,
                                        "⚠️ "
                                                + fallbackName
                                                + ", você já"
                                                + " registrou sua jogada do Mexilhão hoje!");
                            }
                        } catch (Exception e) {
                            log.error("❌ Erro ao processar link do Mexilhão", e);
                        }
                    }

                } else {
                    log.debug(
                            "📝 Texto ignorado no chat {}: '{}'",
                            LogSanitizer.sanitizeId(chatId),
                            LogSanitizer.sanitizeMessageText(text));
                }
                commandHandler.handleTextUpdate(update);
            }
        }
    }
}

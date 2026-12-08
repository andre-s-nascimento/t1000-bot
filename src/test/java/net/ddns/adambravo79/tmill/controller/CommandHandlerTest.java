package net.ddns.adambravo79.tmill.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.pengrad.telegrambot.model.Chat;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.model.Update;
import com.pengrad.telegrambot.model.User;

import net.ddns.adambravo79.tmill.service.AutoResponseService;
import net.ddns.adambravo79.tmill.service.BotAnalyticsService;
import net.ddns.adambravo79.tmill.service.MessageStoreService;
import net.ddns.adambravo79.tmill.telegram.core.TelegramFacade;
import net.ddns.adambravo79.tmill.telegram.handler.BirthdayHandler;
import net.ddns.adambravo79.tmill.telegram.handler.HelpCommandHandler;
import net.ddns.adambravo79.tmill.telegram.handler.IdeaHandler;
import net.ddns.adambravo79.tmill.telegram.handler.MexilhaoHandler;
import net.ddns.adambravo79.tmill.telegram.handler.MovieHandler;
import net.ddns.adambravo79.tmill.telegram.handler.SalaVipHandler;
import net.ddns.adambravo79.tmill.telegram.handler.TorrentHandler;
import net.ddns.adambravo79.tmill.telegram.handler.WorldCupHandler;
import net.ddns.adambravo79.tmill.telegram.util.MetricsService;
import net.ddns.adambravo79.tmill.telegram.util.TelegramUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CommandHandlerTest {

    @Mock private BotAnalyticsService botAnalyticsService;
    @Mock private MessageStoreService messageStoreService;
    @Mock private AutoResponseService autoResponseService;
    @Mock private TelegramFacade telegramFacade;
    @Mock private TelegramUtils utils;
    @Mock private MetricsService metricsService;

    @Mock private BirthdayHandler birthdayHandler;
    @Mock private HelpCommandHandler helpCommandHandler;
    @Mock private IdeaHandler ideaHandler;
    @Mock private MovieHandler movieHandler;
    @Mock private SalaVipHandler salaVipHandler;
    @Mock private WorldCupHandler worldCupHandler;
    @Mock private TorrentHandler torrentHandler;
    @Mock private MexilhaoHandler mexlhaoHandler;

    @InjectMocks private CommandHandler commandHandler;

    private Update mockUpdate;
    private Message mockMessage;
    private final long CHAT_ID = -100123L;

    @BeforeEach
    void setUp() {
        mockUpdate = mock(Update.class);
        mockMessage = mock(Message.class);
        Chat chat = mock(Chat.class);
        User user = mock(User.class);

        when(mockUpdate.message()).thenReturn(mockMessage);
        when(mockMessage.chat()).thenReturn(chat);
        when(chat.id()).thenReturn(CHAT_ID);
        when(mockMessage.from()).thenReturn(user);
        when(user.id()).thenReturn(1L);

        // Mock do utils para não dar NPE no registrarConversa
        when(utils.buildFullName(any())).thenReturn("Usuário Teste");
    }

    private void executeText(String text) {
        when(mockMessage.text()).thenReturn(text);
        commandHandler.handleTextUpdate(mockUpdate);
    }

    @Test
    void deveRotearParaMexilhao_QuandoComandoDiario() {
        executeText("t1000 ranking diario mexilhao");

        verify(mexlhaoHandler).processarComando(mockUpdate);
        verify(movieHandler, never()).processarComando(any());
    }

    @Test
    void deveRotearParaMexilhao_QuandoComandoSemanal() {
        executeText("t1000 ranking semanal mexilhao");

        verify(mexlhaoHandler).processarComando(mockUpdate);
    }

    @Test
    void deveRotearParaMexilhao_QuandoComandoMensal() {
        executeText("t1000 ranking mensal mexilhao");

        verify(mexlhaoHandler).processarComando(mockUpdate);
    }

    @Test
    void deveRotearParaMexilhao_ComParametrosDeData() {
        executeText("t1000 ranking semanal mexilhao ultimo domingo");

        verify(mexlhaoHandler).processarComando(mockUpdate);
    }

    @Test
    void deveNormalizarHifenParaRoteamento() {
        // O usuário pode digitar t-1000 em vez de t1000
        executeText("t-1000 ranking diario mexilhao");

        verify(mexlhaoHandler).processarComando(mockUpdate);
    }

    @Test
    void naoDeveRotearParaMexilhao_QuandoTextoNormal() {
        executeText("Olá, tudo bem?");

        verify(mexlhaoHandler, never()).processarComando(any());
        // Deve salvar a mensagem no banco para o digest
        verify(messageStoreService)
                .saveMessage(anyLong(), anyLong(), anyString(), anyString(), eq(false));
    }

    @Test
    void naoDeveRotearParaMexilhao_QuandoLinkDoMexilhaoForEnviado() {
        // Links não passam pelo CommandHandler, passam pelo MessageUpdateRuleHandler
        executeText("https://mexilhao.io/r/14/sllcssl?ref=c");

        verify(mexlhaoHandler, never()).processarComando(any());
    }

    @Test
    void deveEnviarComandoNaoReconhecido_QuandoComecaComT1000MasNaoExiste() {
        executeText("t1000 comando inventado");

        verify(telegramFacade).enviarMensagem(eq(CHAT_ID), anyString());
        verify(mexlhaoHandler, never()).processarComando(any());
    }
}

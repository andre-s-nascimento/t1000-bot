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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
    @Mock private MexilhaoHandler mexilhaoHandler;
    @Mock private net.ddns.adambravo79.tmill.telegram.handler.OscarHandler oscarHandler;

    @InjectMocks private CommandHandler commandHandler;

    private Update mockUpdate;
    private Message mockMessage;
    private final long longChatId = -100123L;

    @BeforeEach
    void setUp() {
        mockUpdate = mock(Update.class);
        mockMessage = mock(Message.class);
        Chat chat = mock(Chat.class);
        User user = mock(User.class);

        when(mockUpdate.message()).thenReturn(mockMessage);
        when(mockMessage.chat()).thenReturn(chat);
        when(chat.id()).thenReturn(longChatId);
        when(mockMessage.from()).thenReturn(user);
        when(user.id()).thenReturn(1L);

        // Mock do utils para não dar NPE no registrarConversa
        when(utils.buildFullName(any())).thenReturn("Usuário Teste");
    }

    private void executeText(String text) {
        when(mockMessage.text()).thenReturn(text);
        commandHandler.handleTextUpdate(mockUpdate);
    }

    @ParameterizedTest(name = "Deve rotear comando: {0}")
    @ValueSource(
            strings = {
                "t1000 ranking diario mexilhao",
                "t1000 ranking semanal mexilhao",
                "t1000 ranking mensal mexilhao",
                "t1000 ranking semanal mexilhao ultimo domingo"
            })
    void deveRotearParaMexilhao_ComVariacoesDeComando(String comando) {
        executeText(comando);

        verify(mexilhaoHandler).processarComando(mockUpdate);
        // Garante que outros handlers não foram chamados
        verify(movieHandler, never()).processarComando(any());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "t1000 registrar minhas apostas no oscar 2027",
                "T-1000 meus palpites do oscar"
            })
    void deveRotearParaOscar(String comando) {
        executeText(comando);

        verify(oscarHandler).processarComando(mockUpdate);
    }

    @Test
    void deveNormalizarHifenParaRoteamento() {
        // O usuário pode digitar t-1000 em vez de t1000
        executeText("t-1000 ranking diario mexilhao");

        verify(mexilhaoHandler).processarComando(mockUpdate);
    }

    @Test
    void naoDeveRotearParaMexilhao_QuandoTextoNormal() {
        executeText("Olá, tudo bem?");

        verify(mexilhaoHandler, never()).processarComando(any());
        // Deve salvar a mensagem no banco para o digest
        verify(messageStoreService)
                .saveMessage(anyLong(), anyLong(), anyString(), anyString(), eq(false));
    }

    @Test
    void naoDeveRotearParaMexilhao_QuandoLinkDoMexilhaoForEnviado() {
        // Links não passam pelo CommandHandler, passam pelo MessageUpdateRuleHandler
        executeText("https://mexilhao.io/r/14/sllcssl?ref=c");

        verify(mexilhaoHandler, never()).processarComando(any());
    }

    @Test
    void deveEnviarComandoNaoReconhecido_QuandoComecaComT1000MasNaoExiste() {
        executeText("t1000 comando inventado");

        verify(telegramFacade).enviarMensagem(eq(longChatId), anyString());
        verify(mexilhaoHandler, never()).processarComando(any());
    }
}

package net.ddns.adambravo79.tmill.telegram.handler;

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

import net.ddns.adambravo79.tmill.controller.AudioHandler;
import net.ddns.adambravo79.tmill.controller.CommandHandler;
import net.ddns.adambravo79.tmill.service.MexilhaoRankingService;
import net.ddns.adambravo79.tmill.telegram.core.GroupAuthorizationService;
import net.ddns.adambravo79.tmill.telegram.core.TelegramFacade;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MessageUpdateRuleHandlerTest {

    @Mock private GroupAuthorizationService authService;
    @Mock private CommandHandler commandHandler;
    @Mock private AudioHandler audioHandler;
    @Mock private MexilhaoRankingService mexlhaoRankingService;
    @Mock private TelegramFacade telegramFacade;

    @InjectMocks private MessageUpdateRuleHandler handler;

    private Update mockUpdate;
    private Message mockMessage;
    private User mockUser;
    private final long CHAT_ID = -100123456789L;

    @BeforeEach
    void setUp() {
        mockUpdate = mock(Update.class);
        mockMessage = mock(Message.class);
        mockUser = mock(User.class);
        Chat mockChat = mock(Chat.class);

        when(mockUpdate.message()).thenReturn(mockMessage);
        when(mockMessage.chat()).thenReturn(mockChat);
        when(mockChat.id()).thenReturn(CHAT_ID);
        when(mockMessage.from()).thenReturn(mockUser);
        when(mockUser.firstName()).thenReturn("André");
        when(mockUser.lastName()).thenReturn("Nascimento");

        when(authService.isAuthorized(any())).thenReturn(true);
    }

    @Test
    void handle_quandoNaoAutorizado_naoFazNada() {
        when(authService.isAuthorized(any())).thenReturn(false);
        handler.handle(mockUpdate);

        verify(commandHandler, never()).handleTextUpdate(any());
        verify(mexlhaoRankingService, never()).ingest(anyLong(), anyString(), anyString());
    }

    @Test
    void handle_quandoAudio_chamaAudioHandler() {
        when(mockMessage.audio()).thenReturn(mock(com.pengrad.telegrambot.model.Audio.class));

        handler.handle(mockUpdate);

        verify(audioHandler).handleAudioUpdate(mockUpdate);
        verify(commandHandler, never()).handleTextUpdate(any());
    }

    @Test
    void handle_quandoComandoDeBarra_ignoraERetorna() {
        when(mockMessage.text()).thenReturn("/start");

        handler.handle(mockUpdate);

        verify(commandHandler, never()).handleTextUpdate(any());
    }

    @Test
    void handle_quandoLinkMexilhao_ingestComSucesso_naoEnviaAviso() {
        when(mockMessage.text()).thenReturn("Confira: https://mexilhao.io/r/14/sllcssl?ref=c");
        when(mexlhaoRankingService.ingest(eq(CHAT_ID), anyString(), anyString())).thenReturn(true);

        handler.handle(mockUpdate);

        // Verifica se chamou a ingestão com o nome montado (First + Last)
        verify(mexlhaoRankingService).ingest(eq(CHAT_ID), anyString(), eq("André Nascimento"));

        // Não deve enviar aviso
        verify(telegramFacade, never()).enviarMensagem(anyLong(), anyString());

        // Deve repassar para o CommandHandler no final
        verify(commandHandler).handleTextUpdate(mockUpdate);
    }

    @Test
    void handle_quandoLinkMexilhao_ingestFalha_enviaAviso() {
        when(mockMessage.text()).thenReturn("https://mexilhao.io/r/14/sllcssl?ref=c");
        // Simula que o usuário já jogou hoje (retorna false)
        when(mexlhaoRankingService.ingest(eq(CHAT_ID), anyString(), anyString())).thenReturn(false);

        handler.handle(mockUpdate);

        // Deve enviar a mensagem de aviso
        verify(telegramFacade)
                .enviarMensagem(
                        eq(CHAT_ID),
                        eq("⚠️ André Nascimento, você já registrou sua jogada do Mexilhão hoje!"));
    }

    @Test
    void handle_quandoLinkNormal_naoChamaIngestDoMexilhao() {
        when(mockMessage.text()).thenReturn("Olha esse link: https://google.com");

        handler.handle(mockUpdate);

        // Não deve tentar ingerir no Mexilhão
        verify(mexlhaoRankingService, never()).ingest(anyLong(), anyString(), anyString());

        // Mas deve repassar para o CommandHandler
        verify(commandHandler).handleTextUpdate(mockUpdate);
    }

    @Test
    void handle_quandoMensagemNormal_passaParaCommandHandler() {
        when(mockMessage.text()).thenReturn("Bom dia a todos!");

        handler.handle(mockUpdate);

        verify(commandHandler).handleTextUpdate(mockUpdate);
    }
}

/* (c) 2026 */
package net.ddns.adambravo79.tmill.telegram.handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import com.pengrad.telegrambot.model.CallbackQuery;
import com.pengrad.telegrambot.model.Chat;
import com.pengrad.telegrambot.model.ChatMember;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.model.Update;
import com.pengrad.telegrambot.model.User;
import com.pengrad.telegrambot.model.request.InlineKeyboardButton;
import com.pengrad.telegrambot.model.request.InlineKeyboardMarkup;
import com.pengrad.telegrambot.request.GetChatMember;
import com.pengrad.telegrambot.response.GetChatMemberResponse;

import net.ddns.adambravo79.tmill.repository.OscarBetRepository;
import net.ddns.adambravo79.tmill.service.OscarService;
import net.ddns.adambravo79.tmill.service.config.JsonConfigLoader;
import net.ddns.adambravo79.tmill.telegram.core.GroupAuthorizationService;
import net.ddns.adambravo79.tmill.telegram.core.TelegramFacade;
import net.ddns.adambravo79.tmill.telegram.util.TelegramUtils;
import tools.jackson.databind.ObjectMapper;

class OscarHandlerTest {

    private static final long USER_ID = 42L;

    private static final String JSON =
            """
            {"ano": 2027, "encerraEm": "2027-03-14T20:00:00-03:00", "categorias": [
              {"id": "filme", "nome": "Melhor Filme", "indicados": ["Filme A", "Filme B"]},
              {"id": "direcao", "nome": "Melhor Direção", "indicados": ["Dir A", "Dir B"]}
            ]}
            """;

    @TempDir Path dir;

    private final TelegramFacade facade = mock(TelegramFacade.class);
    private final OscarBetRepository repository = mock(OscarBetRepository.class);
    private final Map<String, String> banco = new HashMap<>();
    private final User user = mock(User.class);
    private final GroupAuthorizationService auth = mock(GroupAuthorizationService.class);

    private OscarService service;
    private OscarHandler handler;

    @BeforeEach
    void setUp() throws Exception {
        montar("2027-02-01T12:00:00Z");
        service.salvar(JSON.getBytes(StandardCharsets.UTF_8));

        when(user.id()).thenReturn(USER_ID);
        when(repository.findByUser(USER_ID, 2027)).thenAnswer(i -> new HashMap<>(banco));
        doAnswer(i -> banco.put(i.getArgument(3), i.getArgument(4)))
                .when(repository)
                .save(anyLong(), any(), anyInt(), anyString(), anyString());
    }

    private void montar(String agora) {
        ObjectMapper mapper = new ObjectMapper();
        service =
                new OscarService(
                        new JsonConfigLoader(mapper),
                        mapper,
                        Clock.fixed(Instant.parse(agora), ZoneOffset.UTC),
                        dir.toString());
        when(auth.isAuthorized(any())).thenReturn(true);
        handler = new OscarHandler(facade, auth, new TelegramUtils(), service, repository, 2027);
    }

    @Test
    void conversaPerguntaTodasAsCategoriasEGravaAsEscolhas() {
        conversar(Chat.Type.Private);
        clicar(botao("B"));
        clicar(botao("A"));

        assertThat(banco)
                .containsOnly(Map.entry("filme", "Filme B"), Map.entry("direcao", "Dir A"));
        assertThat(ultimoTeclado())
                .extracting(InlineKeyboardButton::text)
                .containsExactly("📋 Ver resumo", "✏️ Melhor Filme", "✏️ Melhor Direção");
    }

    @Test
    void alterarPerguntaSomenteACategoriaEscolhida() {
        banco.putAll(Map.of("filme", "Filme A", "direcao", "Dir A"));
        conversar(Chat.Type.Private);
        clicar(botao("✏️ Melhor Direção"));
        clicar(botao("B"));

        assertThat(banco).containsEntry("direcao", "Dir B").containsEntry("filme", "Filme A");
        verify(repository, times(1)).save(anyLong(), any(), anyInt(), anyString(), anyString());
        assertThat(ultimoTeclado())
                .extracting(InlineKeyboardButton::text)
                .startsWith("📋 Ver resumo");
    }

    @Test
    void continuarRetomaAPrimeiraCategoriaPendente() {
        banco.put("filme", "Filme A");
        conversar(Chat.Type.Private);

        clicar(botao("▶️ Continuar preenchendo"));

        verify(facade)
                .enviarComBotoesHtml(eq(USER_ID), contains("<b>Melhor Direção</b> (2/2)"), any());
        clicar(botao("B"));
        assertThat(banco).containsEntry("filme", "Filme A").containsEntry("direcao", "Dir B");
    }

    @Test
    void resumoPermiteVoltarAoMenuParaAlterar() {
        banco.put("filme", "Filme A");
        conversar(Chat.Type.Private);
        clicar(botao("📋 Ver resumo"));

        clicar(botao("✏️ Alterar palpite"));

        assertThat(ultimoTeclado())
                .extracting(InlineKeyboardButton::text)
                .contains("✏️ Melhor Filme", "▫️ Melhor Direção", "▶️ Continuar preenchendo");
        verify(repository, never()).save(anyLong(), any(), anyInt(), anyString(), anyString());
    }

    @Test
    void botaoDeCategoriaRemovidaPedeParaReiniciarSemGravar() throws Exception {
        banco.put("filme", "Filme A");
        conversar(Chat.Type.Private);
        InlineKeyboardButton antigo = botao("✏️ Melhor Filme");
        service.salvar(
                JSON.replace("\"id\": \"filme\"", "\"id\": \"outro\"")
                        .getBytes(StandardCharsets.UTF_8));

        clicar(antigo);

        verify(repository, never()).save(anyLong(), any(), anyInt(), anyString(), anyString());
        verify(facade).enviarMensagem(eq(USER_ID), contains("A lista de indicados mudou"));
        verify(facade).answerCallbackQuery("cb", "Lista atualizada", false);
    }

    @Test
    void botaoDeIndicadoRemovidoPedeParaReiniciarSemGravar() throws Exception {
        conversar(Chat.Type.Private);
        InlineKeyboardButton antigo = botao("A");
        service.salvar(JSON.replace("Filme A", "Filme Novo").getBytes(StandardCharsets.UTF_8));

        clicar(antigo);

        verify(repository, never()).save(anyLong(), any(), anyInt(), anyString(), anyString());
        verify(facade).enviarMensagem(eq(USER_ID), contains("A lista de indicados mudou"));
        verify(facade).answerCallbackQuery("cb", "Lista atualizada", false);
    }

    @Test
    void depoisDoPrazoNaoGravaMaisNemPorBotaoAntigo() {
        conversar(Chat.Type.Private);
        InlineKeyboardButton antigo = botao("A");

        montar("2027-03-14T23:00:00Z");
        clicar(antigo);

        verify(repository, never()).save(anyLong(), any(), anyInt(), anyString(), anyString());
        verify(facade).answerCallbackQuery("cb", "Palpites encerrados", false);
    }

    @Test
    void emGrupoNaoExpoeAsCategorias() {
        conversar(Chat.Type.supergroup);

        verify(facade, never()).enviarComBotoesHtml(anyLong(), anyString(), any());
        verifyNoInteractions(repository);
    }

    @Test
    void emGrupoOComandoDeConsultaMostraOsPalpitesDeQuemPediu() {
        banco.put("filme", "Filme A");

        conversar(Chat.Type.supergroup, "t1000 meus palpites do oscar");

        verify(facade).enviarMensagemHtml(eq(USER_ID), contains("Filme A"));
        verify(facade, never()).enviarComBotoesHtml(anyLong(), anyString(), any());
    }

    @Test
    void compartilharPublicaSomenteNosGruposDosQuaisAPessoaEMembro() {
        banco.put("filme", "Filme A");
        when(auth.getAllowedGroups()).thenReturn(Set.of(-1L, -2L));
        doReturn(membro(ChatMember.Status.member), membro(ChatMember.Status.left))
                .when(facade)
                .executar(any(GetChatMember.class));
        conversar(Chat.Type.Private);
        clicar(botao("📋 Ver resumo"));

        clicar(botao("📣 Compartilhar no grupo"));

        ArgumentCaptor<Long> chats = ArgumentCaptor.forClass(Long.class);
        verify(facade, atLeastOnce()).enviarMensagemHtml(chats.capture(), contains("Palpites de"));
        assertThat(chats.getAllValues()).hasSize(1).isSubsetOf(-1L, -2L);
    }

    private GetChatMemberResponse membro(ChatMember.Status status) {
        ChatMember chatMember = mock(ChatMember.class);
        when(chatMember.status()).thenReturn(status);
        GetChatMemberResponse response = mock(GetChatMemberResponse.class);
        when(response.isOk()).thenReturn(true);
        when(response.chatMember()).thenReturn(chatMember);
        return response;
    }

    @Test
    void uploadRecusaCategoriaComUmSoIndicado() {
        byte[] invalido =
                JSON.replace("\"Dir A\", \"Dir B\"", "\"Dir A\"").getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> service.salvar(invalido))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Melhor Direção");
    }

    private void conversar(Chat.Type tipo) {
        conversar(tipo, "t1000 registrar minhas apostas no oscar 2027");
    }

    private void conversar(Chat.Type tipo, String texto) {
        Chat chat = mock(Chat.class);
        when(chat.id()).thenReturn(USER_ID);
        when(chat.type()).thenReturn(tipo);
        Message message = mock(Message.class);
        when(message.chat()).thenReturn(chat);
        when(message.from()).thenReturn(user);
        when(message.text()).thenReturn(texto);
        Update update = mock(Update.class);
        when(update.message()).thenReturn(message);
        handler.processarComando(update);
    }

    private void clicar(InlineKeyboardButton botao) {
        CallbackQuery callback = mock(CallbackQuery.class);
        when(callback.id()).thenReturn("cb");
        when(callback.from()).thenReturn(user);
        when(callback.data()).thenReturn(botao.callbackData());
        handler.handleCallback(callback, USER_ID, 1);
    }

    private InlineKeyboardButton botao(String rotulo) {
        return ultimoTeclado().stream()
                .filter(b -> b.text().equals(rotulo))
                .findFirst()
                .orElseThrow();
    }

    private List<InlineKeyboardButton> ultimoTeclado() {
        ArgumentCaptor<InlineKeyboardMarkup> captor =
                ArgumentCaptor.forClass(InlineKeyboardMarkup.class);
        verify(facade, atLeastOnce())
                .enviarComBotoesHtml(eq(USER_ID), anyString(), captor.capture());
        List<InlineKeyboardButton> botoes = new ArrayList<>();
        for (InlineKeyboardButton[] linha : captor.getValue().inlineKeyboard()) {
            botoes.addAll(Arrays.asList(linha));
        }
        return botoes;
    }
}

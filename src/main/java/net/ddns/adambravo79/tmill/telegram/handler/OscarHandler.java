/* (c) 2026 */
package net.ddns.adambravo79.tmill.telegram.handler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.pengrad.telegrambot.model.CallbackQuery;
import com.pengrad.telegrambot.model.ChatMember;
import com.pengrad.telegrambot.model.Update;
import com.pengrad.telegrambot.model.User;
import com.pengrad.telegrambot.model.request.InlineKeyboardButton;
import com.pengrad.telegrambot.model.request.InlineKeyboardMarkup;
import com.pengrad.telegrambot.request.GetChatMember;
import com.pengrad.telegrambot.response.GetChatMemberResponse;

import lombok.extern.slf4j.Slf4j;
import net.ddns.adambravo79.tmill.model.OscarEdition;
import net.ddns.adambravo79.tmill.model.OscarEdition.Categoria;
import net.ddns.adambravo79.tmill.repository.OscarBetRepository;
import net.ddns.adambravo79.tmill.service.OscarService;
import net.ddns.adambravo79.tmill.telegram.core.GroupAuthorizationService;
import net.ddns.adambravo79.tmill.telegram.core.TelegramFacade;
import net.ddns.adambravo79.tmill.telegram.util.TelegramUtils;

/**
 * Conversa de palpites do Oscar. Registro e alteração são só no privado; o resumo também pode ser
 * publicado no grupo.
 *
 * <p>Não guarda estado em memória: o progresso vem do banco e cada botão carrega a própria ação no
 * formato {@code osc:<ano>:<ação>[:<hash>]}, então a conversa sobrevive a reinícios do bot.
 */
@Slf4j
@Component
public class OscarHandler extends AbstractCommandHandler {

    public static final String PREFIXO = "t1000 registrar minhas apostas no oscar";
    public static final String CALLBACK_PREFIX = "osc:";

    private static final Pattern COMANDO =
            Pattern.compile(
                    "t1000 (?:(?:registrar|ver|alterar) )?(?:(?:minhas|meus) )?"
                            + "(?:apostas|palpites) (?:(?:no|do) )?oscar(?: (\\d{4}))?");

    private static final String RESUMO = "r";
    private static final String COMPARTILHAR = "g";
    private static final String MENU = "m";
    private static final String CONTINUAR = "c";
    private static final String ABRIR_CATEGORIA = "a";
    private static final String VOTAR_NA_SEQUENCIA = "v";
    private static final String ALTERAR_VOTO = "u";

    private static final int LETRAS_POR_LINHA = 5;

    private final OscarService oscarService;
    private final OscarBetRepository repository;
    private final int anoPadrao;

    public OscarHandler(
            TelegramFacade telegramFacade,
            GroupAuthorizationService authService,
            TelegramUtils utils,
            OscarService oscarService,
            OscarBetRepository repository,
            @Value("${oscar.year:2027}") int anoPadrao) {
        super(telegramFacade, authService, utils);
        this.oscarService = oscarService;
        this.repository = repository;
        this.anoPadrao = anoPadrao;
    }

    public static boolean isComando(String textoNormalizado) {
        return COMANDO.matcher(textoNormalizado).matches();
    }

    @Override
    public String getPrefixo() {
        return PREFIXO;
    }

    @Override
    protected void handleCommand(Update update, String textoNormalizado) {
        long chatId = chatId(update);
        Matcher matcher = COMANDO.matcher(textoNormalizado);
        int ano =
                matcher.matches() && matcher.group(1) != null
                        ? Integer.parseInt(matcher.group(1))
                        : anoPadrao;

        if (isGroupChat(update)) {
            mostrarNoGrupo(update, textoNormalizado, ano);
            return;
        }

        Optional<OscarEdition> edicao = oscarService.buscarEdicao(ano);
        if (edicao.isEmpty()) {
            sendPlain(chatId, "🎬 Os indicados do Oscar " + ano + " ainda não foram cadastrados.");
            return;
        }

        Map<String, String> palpites = palpitesValidos(userId(update), edicao.get());
        if (!palpites.isEmpty()) {
            enviarMenu(chatId, edicao.get(), palpites);
        } else if (oscarService.palpitesEncerrados(edicao.get())) {
            sendPlain(chatId, "🔒 Os palpites do Oscar " + ano + " já foram encerrados.");
        } else {
            perguntar(
                    chatId,
                    edicao.get(),
                    edicao.get().categorias().getFirst(),
                    palpites,
                    VOTAR_NA_SEQUENCIA);
        }
    }

    /** No grupo só exibe os palpites de quem pediu; registrar e alterar é no privado. */
    private void mostrarNoGrupo(Update update, String textoNormalizado, int ano) {
        long chatId = chatId(update);
        boolean querEditar =
                textoNormalizado.startsWith("t1000 registrar ")
                        || textoNormalizado.startsWith("t1000 alterar ");
        if (!querEditar) {
            Optional<OscarEdition> edicao = oscarService.buscarEdicao(ano);
            if (edicao.isPresent()) {
                Map<String, String> palpites = palpitesValidos(userId(update), edicao.get());
                if (!palpites.isEmpty()) {
                    sendHtml(
                            chatId, resumo(tituloPublico(usuario(update)), edicao.get(), palpites));
                    return;
                }
            }
        }
        sendPlain(chatId, "🎬 Para registrar ou alterar palpites, me chame no privado: " + PREFIXO);
    }

    public void handleCallback(CallbackQuery callback, long chatId, int messageId) {
        try {
            String aviso = processarCallback(callback, chatId, messageId);
            telegramFacade.answerCallbackQuery(callback.id(), aviso, false);
        } catch (RuntimeException e) {
            log.error("❌ Erro no callback do Oscar: {}", callback.data(), e);
            telegramFacade.answerCallbackQuery(callback.id(), "Erro interno", true);
        }
    }

    /** Executa a ação do botão e devolve o aviso exibido ao usuário. */
    private String processarCallback(CallbackQuery callback, long chatId, int messageId) {
        String[] partes = callback.data().split(":");
        if (chatId != callback.from().id() || partes.length < 3) {
            return "Ação não reconhecida";
        }

        Optional<OscarEdition> encontrada = oscarService.buscarEdicao(Integer.parseInt(partes[1]));
        if (encontrada.isEmpty()) {
            return "Edição não disponível";
        }
        OscarEdition edicao = encontrada.get();
        String acao = partes[2];
        String hash = partes.length > 3 ? partes[3] : "";
        long userId = callback.from().id();
        Map<String, String> palpites = palpitesValidos(userId, edicao);

        if (RESUMO.equals(acao)) {
            enviarResumo(chatId, edicao, palpites);
            return "";
        }
        if (MENU.equals(acao)) {
            enviarMenu(chatId, edicao, palpites);
            return "";
        }
        if (COMPARTILHAR.equals(acao)) {
            return compartilhar(callback.from(), chatId, messageId, edicao, palpites);
        }
        if (oscarService.palpitesEncerrados(edicao)) {
            sendPlain(chatId, "🔒 Os palpites do Oscar " + edicao.ano() + " já foram encerrados.");
            return "Palpites encerrados";
        }

        return switch (acao) {
            case CONTINUAR -> {
                perguntarProximaOuFinalizar(chatId, edicao, palpites);
                yield "";
            }
            case ABRIR_CATEGORIA -> abrirCategoria(chatId, edicao, palpites, hash);
            case VOTAR_NA_SEQUENCIA, ALTERAR_VOTO ->
                    registrarVoto(callback, chatId, messageId, edicao, palpites, acao, hash);
            default -> "Ação não reconhecida";
        };
    }

    private String abrirCategoria(
            long chatId, OscarEdition edicao, Map<String, String> palpites, String hash) {
        for (Categoria categoria : edicao.categorias()) {
            if (hash(categoria.id()).equals(hash)) {
                perguntar(chatId, edicao, categoria, palpites, ALTERAR_VOTO);
                return "";
            }
        }
        return avisarListaAtualizada(chatId);
    }

    private String registrarVoto(
            CallbackQuery callback,
            long chatId,
            int messageId,
            OscarEdition edicao,
            Map<String, String> palpites,
            String acao,
            String hash) {
        for (Categoria categoria : edicao.categorias()) {
            for (String indicado : categoria.indicados()) {
                if (hash(categoria.id(), indicado).equals(hash)) {
                    registrar(callback, edicao, categoria, indicado);
                    palpites.put(categoria.id(), indicado);
                    telegramFacade.editarMensagemHtml(
                            chatId, messageId, linha(categoria, "✅ " + indicado));
                    if (VOTAR_NA_SEQUENCIA.equals(acao)) {
                        perguntarProximaOuFinalizar(chatId, edicao, palpites);
                    } else {
                        enviarMenu(chatId, edicao, palpites);
                    }
                    return "Palpite registrado!";
                }
            }
        }
        return avisarListaAtualizada(chatId);
    }

    private String avisarListaAtualizada(long chatId) {
        sendPlain(chatId, "🔄 A lista de indicados mudou. Mande de novo: " + PREFIXO);
        return "Lista atualizada";
    }

    private void registrar(
            CallbackQuery callback, OscarEdition edicao, Categoria categoria, String indicado) {
        repository.save(
                callback.from().id(),
                utils.buildFullName(callback.from()),
                edicao.ano(),
                categoria.id(),
                indicado);
    }

    /** Ignora palpites em categorias ou indicados que saíram da lista. */
    private Map<String, String> palpitesValidos(long userId, OscarEdition edicao) {
        Map<String, String> palpites = repository.findByUser(userId, edicao.ano());
        palpites.entrySet()
                .removeIf(
                        palpite ->
                                edicao.categorias().stream()
                                        .noneMatch(
                                                c ->
                                                        c.id().equals(palpite.getKey())
                                                                && c.indicados()
                                                                        .contains(
                                                                                palpite
                                                                                        .getValue())));
        return palpites;
    }

    private void perguntarProximaOuFinalizar(
            long chatId, OscarEdition edicao, Map<String, String> palpites) {
        Optional<Categoria> pendente =
                edicao.categorias().stream().filter(c -> !palpites.containsKey(c.id())).findFirst();
        if (pendente.isPresent()) {
            perguntar(chatId, edicao, pendente.get(), palpites, VOTAR_NA_SEQUENCIA);
            return;
        }
        sendPlain(chatId, "🏆 Pronto! Todos os seus palpites foram registrados.");
        enviarMenu(chatId, edicao, palpites);
    }

    private void perguntar(
            long chatId,
            OscarEdition edicao,
            Categoria categoria,
            Map<String, String> palpites,
            String acaoDoVoto) {
        StringBuilder texto =
                new StringBuilder(
                        "🏆 Oscar %d — <b>%s</b> (%d/%d)%n%n"
                                .formatted(
                                        edicao.ano(),
                                        utils.escapeHtml(categoria.nome()),
                                        edicao.categorias().indexOf(categoria) + 1,
                                        edicao.categorias().size()));
        List<InlineKeyboardButton> letras = new ArrayList<>();
        for (int i = 0; i < categoria.indicados().size(); i++) {
            String indicado = categoria.indicados().get(i);
            String letra = String.valueOf((char) ('A' + i));
            texto.append(letra).append(" - ").append(utils.escapeHtml(indicado)).append('\n');
            letras.add(botao(letra, edicao, acaoDoVoto, hash(categoria.id(), indicado)));
        }
        String atual = palpites.get(categoria.id());
        if (atual != null) {
            texto.append("\nPalpite atual: <b>").append(utils.escapeHtml(atual)).append("</b>");
        }
        texto.append("\nQual o seu palpite?");

        sendWithButtons(chatId, texto.toString(), teclado(letras, LETRAS_POR_LINHA));
    }

    private void enviarMenu(long chatId, OscarEdition edicao, Map<String, String> palpites) {
        int total = edicao.categorias().size();
        boolean encerrado = oscarService.palpitesEncerrados(edicao);
        String texto =
                "🎬 Oscar %d: você tem %d de %d palpites.%n"
                        .formatted(edicao.ano(), palpites.size(), total);

        List<InlineKeyboardButton[]> linhas = new ArrayList<>();
        linhas.add(new InlineKeyboardButton[] {botao("📋 Ver resumo", edicao, RESUMO, null)});
        if (encerrado) {
            texto += "🔒 Os palpites já foram encerrados.";
        } else {
            texto += "Quer ver o resumo ou alterar algum palpite? Toque na categoria.";
            if (palpites.size() < total) {
                linhas.add(
                        new InlineKeyboardButton[] {
                            botao("▶️ Continuar preenchendo", edicao, CONTINUAR, null)
                        });
            }
            for (Categoria categoria : edicao.categorias()) {
                String marca = palpites.containsKey(categoria.id()) ? "✏️ " : "▫️ ";
                linhas.add(
                        new InlineKeyboardButton[] {
                            botao(
                                    marca + categoria.nome(),
                                    edicao,
                                    ABRIR_CATEGORIA,
                                    hash(categoria.id()))
                        });
            }
        }

        sendWithButtons(
                chatId,
                texto,
                new InlineKeyboardMarkup(linhas.toArray(new InlineKeyboardButton[0][])));
    }

    private void enviarResumo(long chatId, OscarEdition edicao, Map<String, String> palpites) {
        sendHtml(chatId, resumo("Seus palpites", edicao, palpites));

        List<InlineKeyboardButton[]> linhas = new ArrayList<>();
        if (!palpites.isEmpty() && !authService.getAllowedGroups().isEmpty()) {
            linhas.add(
                    new InlineKeyboardButton[] {
                        botao("📣 Compartilhar no grupo", edicao, COMPARTILHAR, null)
                    });
        }
        if (!oscarService.palpitesEncerrados(edicao)) {
            linhas.add(
                    new InlineKeyboardButton[] {botao("✏️ Alterar palpite", edicao, MENU, null)});
        }
        if (!linhas.isEmpty()) {
            sendWithButtons(
                    chatId,
                    "O que mais?",
                    new InlineKeyboardMarkup(linhas.toArray(new InlineKeyboardButton[0][])));
        }
    }

    private String resumo(String titulo, OscarEdition edicao, Map<String, String> palpites) {
        StringBuilder texto =
                new StringBuilder("📋 <b>" + titulo + " — Oscar " + edicao.ano() + "</b>\n\n");
        for (Categoria categoria : edicao.categorias()) {
            texto.append(linha(categoria, palpites.getOrDefault(categoria.id(), "sem palpite")))
                    .append('\n');
        }
        return texto.toString();
    }

    private String tituloPublico(User user) {
        return "Palpites de " + utils.escapeHtml(utils.buildFullName(user));
    }

    /**
     * Publica o resumo nos grupos de {@code bot.allowed-chats} dos quais o usuário é membro, já que
     * qualquer pessoa consegue falar com o bot no privado.
     */
    private String compartilhar(
            User user,
            long chatId,
            int messageId,
            OscarEdition edicao,
            Map<String, String> palpites) {
        if (palpites.isEmpty()) {
            return "Você ainda não tem palpites";
        }
        List<Long> grupos =
                authService.getAllowedGroups().stream()
                        .filter(grupo -> isMembro(grupo, user.id()))
                        .toList();
        if (grupos.isEmpty()) {
            return "Não encontrei você em nenhum grupo autorizado";
        }
        String texto = resumo(tituloPublico(user), edicao, palpites);
        grupos.forEach(grupo -> sendHtml(grupo, texto));
        telegramFacade.editarMensagemHtml(chatId, messageId, "📣 Resumo compartilhado no grupo.");
        return "Compartilhado!";
    }

    private boolean isMembro(long grupo, long userId) {
        GetChatMemberResponse response = telegramFacade.executar(new GetChatMember(grupo, userId));
        if (response == null || !response.isOk()) {
            return false;
        }
        ChatMember membro = response.chatMember();
        return switch (membro.status()) {
            case creator, administrator, member -> true;
            case restricted -> Boolean.TRUE.equals(membro.isMember());
            default -> false;
        };
    }

    private String linha(Categoria categoria, String valor) {
        return "<b>" + utils.escapeHtml(categoria.nome()) + "</b>: " + utils.escapeHtml(valor);
    }

    private static InlineKeyboardButton botao(
            String rotulo, OscarEdition edicao, String acao, String hash) {
        String data = CALLBACK_PREFIX + edicao.ano() + ":" + acao;
        return new InlineKeyboardButton(rotulo)
                .callbackData(hash == null ? data : data + ":" + hash);
    }

    private static InlineKeyboardMarkup teclado(List<InlineKeyboardButton> botoes, int porLinha) {
        List<InlineKeyboardButton[]> linhas = new ArrayList<>();
        for (int i = 0; i < botoes.size(); i += porLinha) {
            linhas.add(
                    botoes.subList(i, Math.min(i + porLinha, botoes.size()))
                            .toArray(new InlineKeyboardButton[0]));
        }
        return new InlineKeyboardMarkup(linhas.toArray(new InlineKeyboardButton[0][]));
    }

    /** Identifica categoria/indicado dentro do limite de 64 bytes do callback do Telegram. */
    static String hash(String... partes) {
        return Integer.toHexString(String.join("|", partes).hashCode());
    }
}

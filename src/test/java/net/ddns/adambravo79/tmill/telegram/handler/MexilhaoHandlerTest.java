package net.ddns.adambravo79.tmill.telegram.handler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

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

import net.ddns.adambravo79.tmill.dto.MexilhaoRanking;
import net.ddns.adambravo79.tmill.service.MexilhaoRankingService;
import net.ddns.adambravo79.tmill.telegram.core.GroupAuthorizationService;
import net.ddns.adambravo79.tmill.telegram.core.TelegramFacade;
import net.ddns.adambravo79.tmill.telegram.util.TelegramUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MexilhaoHandlerTest {

    @Mock private TelegramFacade telegramFacade;
    @Mock private GroupAuthorizationService authService;
    @Mock private TelegramUtils utils;
    @Mock private MexilhaoRankingService rankingService;
    @Mock private MexilhaoRankingFormatter formatter;

    @InjectMocks private MexilhaoHandler handler;

    private Update mockUpdate;
    private final long CHAT_ID = -100123456789L;
    private final LocalDate HOJE = LocalDate.now(); // Usa a data real do sistema para o teste

    @BeforeEach
    void setUp() {
        mockUpdate = mock(Update.class);
        Message message = mock(Message.class);
        Chat chat = mock(Chat.class);

        when(mockUpdate.message()).thenReturn(message);
        when(message.chat()).thenReturn(chat);
        when(chat.id()).thenReturn(CHAT_ID);

        // Mockando as dependências da superclasse (AbstractCommandHandler)
        when(authService.isAuthorized(any())).thenReturn(true);
    }

    // Helper para simular o comando
    private void executeCommand(String texto) {
        Message message = mockUpdate.message();
        when(message.text()).thenReturn(texto);

        // Mock do retorno do ranking (não precisa ser vazio para testar a data)
        MexilhaoRanking rankingMock = new MexilhaoRanking(HOJE, List.of());
        when(rankingService.buildDailyRanking(anyLong(), any())).thenReturn(rankingMock);
        when(rankingService.buildWeeklyRanking(anyLong(), any())).thenReturn(rankingMock);
        when(rankingService.buildMonthlyRanking(anyLong(), any())).thenReturn(rankingMock);
        when(formatter.format(any(), anyString())).thenReturn("Texto Formatado");

        handler.processarComando(mockUpdate);
    }

    @Test
    void deveProcessarDiarioSemData_UsaHoje() {
        executeCommand("t1000 ranking diario mexilhao");
        verify(rankingService).buildDailyRanking(CHAT_ID, HOJE);
    }

    @Test
    void deveProcessarDiarioHoje() {
        executeCommand("t1000 ranking diario mexilhao hoje");
        verify(rankingService).buildDailyRanking(CHAT_ID, HOJE);
    }

    @Test
    void deveProcessarDiarioOntem() {
        executeCommand("t1000 ranking diario mexilhao ontem");
        verify(rankingService).buildDailyRanking(CHAT_ID, HOJE.minusDays(1));
    }

    @Test
    void deveProcessarDiarioDataDiaMesComBarra() {
        executeCommand("t1000 ranking diario mexilhao 07/12");
        LocalDate esperado = LocalDate.of(HOJE.getYear(), 12, 7);
        verify(rankingService).buildDailyRanking(CHAT_ID, esperado);
    }

    @Test
    void deveProcessarDiarioDataDiaMesComHifen() {
        executeCommand("t1000 ranking diario mexilhao 25-12");
        LocalDate esperado = LocalDate.of(HOJE.getYear(), 12, 25);
        verify(rankingService).buildDailyRanking(CHAT_ID, esperado);
    }

    @Test
    void deveProcessarSemanalUltimoDomingo() {
        executeCommand("t1000 ranking semanal mexilhao ultimo domingo");
        LocalDate esperado = HOJE.with(TemporalAdjusters.previous(DayOfWeek.SUNDAY));
        verify(rankingService).buildWeeklyRanking(CHAT_ID, esperado);
    }

    @Test
    void deveProcessarSemanalProximoDomingo() {
        executeCommand("t1000 ranking semanal mexilhao proximo domingo");
        LocalDate esperado = HOJE.with(TemporalAdjusters.next(DayOfWeek.SUNDAY));
        verify(rankingService).buildWeeklyRanking(CHAT_ID, esperado);
    }

    @Test
    void deveProcessarMensalAtual() {
        executeCommand("t1000 ranking mensal mexilhao atual");
        verify(rankingService).buildMonthlyRanking(CHAT_ID, HOJE);
    }

    @Test
    void deveProcessarMensalPorNomeDoMes() {
        executeCommand("t1000 ranking mensal mexilhao janeiro");
        LocalDate esperado =
                LocalDate.of(HOJE.getYear(), Month.JANUARY, 1)
                        .with(TemporalAdjusters.lastDayOfMonth());
        verify(rankingService).buildMonthlyRanking(CHAT_ID, esperado);
    }
}

package net.ddns.adambravo79.tmill.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import net.ddns.adambravo79.tmill.dto.MexilhaoRanking;
import net.ddns.adambravo79.tmill.model.MexilhaoEntry;
import net.ddns.adambravo79.tmill.telegram.core.TelegramFacade;
import net.ddns.adambravo79.tmill.telegram.handler.MexilhaoRankingFormatter;

@ExtendWith(MockitoExtension.class)
class MexilhaoRankingSchedulerTest {

    @Mock private MexilhaoRankingService rankingService;
    @Mock private MexilhaoRankingFormatter formatter;
    @Mock private TelegramFacade telegramFacade;

    @InjectMocks private MexilhaoRankingScheduler scheduler;

    private final LocalDate hoje = LocalDate.now();

    @BeforeEach
    void setUp() {
        // Como o @Value é processado pelo Spring, usamos ReflectionTestUtils
        // para injetar os valores manualmente no teste.
        ReflectionTestUtils.setField(scheduler, "enabled", true);
        ReflectionTestUtils.setField(scheduler, "publishChatIdsRaw", "-100123,-100456");

        // Executa o PostConstruct para popular a lista de IDs
        scheduler.init();
    }

    @Test
    void init_deveParsearChatIdsCorretamente() {
        // Verifica se a string "-100123,-100456" virou uma lista de Longs
        @SuppressWarnings("unchecked")
        List<Long> ids = (List<Long>) ReflectionTestUtils.getField(scheduler, "publishChatIds");

        // 🔧 FIX: Substituído o 'assert' nativo pelo AssertJ
        assertThat(ids).isNotNull().hasSize(2);
        assertThat(ids.get(0)).isEqualTo(-100123L);
        assertThat(ids.get(1)).isEqualTo(-100456L);
    }

    @Test
    void publishDailyEvening_quandoDesabilitado_naoEnvia() {
        ReflectionTestUtils.setField(scheduler, "enabled", false);

        scheduler.publishDailyEvening();

        verify(telegramFacade, never()).enviarMensagemHtml(anyLong(), anyString());
    }

    @Test
    void publishDailyEvening_quandoRankingVazio_naoEnvia() {
        when(rankingService.buildDailyRanking(anyLong(), any()))
                .thenReturn(new MexilhaoRanking(hoje, List.of()));

        scheduler.publishDailyEvening();

        verify(telegramFacade, never()).enviarMensagemHtml(anyLong(), anyString());
    }

    @Test
    void publishDailyEvening_quandoRankingTemDados_enviaParaTodosOsChats() {
        MexilhaoEntry entry = new MexilhaoEntry("A", 1, 100, 50, 1000, "L", "E", "U", "C", hoje);
        MexilhaoRanking ranking = new MexilhaoRanking(hoje, List.of(entry));

        when(rankingService.buildDailyRanking(anyLong(), any())).thenReturn(ranking);
        when(formatter.format(any(), anyString())).thenReturn("Texto Formatado");

        scheduler.publishDailyEvening();

        // Deve chamar 2 vezes (uma para cada chat da lista)
        verify(telegramFacade, times(2)).enviarMensagemHtml(anyLong(), eq("Texto Formatado"));
    }

    @Test
    void publishWeekly_deveChamarBuildWeeklyENviar() {
        MexilhaoEntry entry = new MexilhaoEntry("A", 1, 100, 50, 1000, "L", "E", "U", "C", hoje);
        MexilhaoRanking ranking = new MexilhaoRanking(hoje, List.of(entry));

        when(rankingService.buildWeeklyRanking(anyLong(), any())).thenReturn(ranking);
        when(formatter.format(any(), anyString())).thenReturn("Texto Formatado");

        scheduler.publishWeekly();

        verify(rankingService, times(2)).buildWeeklyRanking(anyLong(), any());
        verify(telegramFacade, times(2)).enviarMensagemHtml(anyLong(), anyString());
    }

    @Test
    void publishMonthly_deveChamarBuildMonthlyENviar() {
        MexilhaoEntry entry = new MexilhaoEntry("A", 1, 100, 50, 1000, "L", "E", "U", "C", hoje);
        MexilhaoRanking ranking = new MexilhaoRanking(hoje, List.of(entry));

        when(rankingService.buildMonthlyRanking(anyLong(), any())).thenReturn(ranking);
        when(formatter.format(any(), anyString())).thenReturn("Texto Formatado");

        scheduler.publishMonthly();

        verify(rankingService, times(2)).buildMonthlyRanking(anyLong(), any());
        verify(telegramFacade, times(2)).enviarMensagemHtml(anyLong(), anyString());
    }

    @Test
    void publishManual_deveLerDaOrigemEEnviarParaDestino() {
        long origem = -100111L;
        long destino = -100222L;

        MexilhaoEntry entry = new MexilhaoEntry("A", 1, 100, 50, 1000, "L", "E", "U", "C", hoje);
        MexilhaoRanking ranking = new MexilhaoRanking(hoje, List.of(entry));

        when(rankingService.buildDailyRanking(origem, hoje)).thenReturn(ranking);
        when(formatter.format(any(), anyString())).thenReturn("Texto Formatado");

        scheduler.publishManual(origem, destino, "diario");

        // Garante que buscou na origem correta
        verify(rankingService).buildDailyRanking(origem, hoje);

        // 🔧 FIX: Removido o eq() desnecessário do destino
        verify(telegramFacade).enviarMensagemHtml(destino, "Texto Formatado");

        // Garante que não mandou pros chats do publishChatIds
        verify(telegramFacade, never()).enviarMensagemHtml(eq(-100123L), anyString());
    }
}

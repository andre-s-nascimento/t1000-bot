package net.ddns.adambravo79.tmill.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

class BuildInfoServiceTest {

    private final BuildInfoService service = new BuildInfoService();
    private final Logger logger = (Logger) LoggerFactory.getLogger(BuildInfoService.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    @BeforeEach
    void capturarLogs() {
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void liberarLogs() {
        logger.detachAppender(appender);
        appender.stop();
    }

    @Test
    void logBuildInfo_quandoArquivoExiste_deveLogarPropriedades() {
        String properties =
                """
                build.branch=hotfix/teste
                build.commit=abc1234
                build.time=2027-01-01T12:00:00Z
                """;
        try (MockedConstruction<ClassPathResource> mocked =
                mockConstruction(
                        ClassPathResource.class,
                        (resource, context) -> {
                            when(resource.exists()).thenReturn(true);
                            when(resource.getInputStream())
                                    .thenReturn(
                                            new ByteArrayInputStream(
                                                    properties.getBytes(StandardCharsets.UTF_8)));
                        })) {
            service.logBuildInfo();

            assertThat(mocked.constructed()).hasSize(1);
            assertThat(appender.list)
                    .singleElement()
                    .satisfies(
                            event -> {
                                assertThat(event.getLevel()).isEqualTo(Level.INFO);
                                assertThat(event.getFormattedMessage())
                                        .contains(
                                                "branch: hotfix/teste",
                                                "commit: abc1234",
                                                "data: 2027-01-01T12:00:00Z");
                            });
        }
    }

    @Test
    void logBuildInfo_quandoArquivoNaoExiste_deveInformarAusencia() throws IOException {
        try (MockedConstruction<ClassPathResource> mocked =
                mockConstruction(
                        ClassPathResource.class,
                        (resource, context) -> when(resource.exists()).thenReturn(false))) {
            service.logBuildInfo();

            verify(mocked.constructed().getFirst(), never()).getInputStream();
            assertThat(appender.list)
                    .singleElement()
                    .satisfies(
                            event -> {
                                assertThat(event.getLevel()).isEqualTo(Level.INFO);
                                assertThat(event.getFormattedMessage())
                                        .contains("build-info.properties não encontrado");
                            });
        }
    }

    @Test
    void logBuildInfo_quandoFalhaAoCarregarArquivo_deveLogarWarn() {
        try (MockedConstruction<ClassPathResource> mocked =
                mockConstruction(
                        ClassPathResource.class,
                        (resource, context) -> {
                            when(resource.exists()).thenReturn(true);
                            when(resource.getInputStream())
                                    .thenThrow(new IOException("Simulated IO error"));
                        })) {
            service.logBuildInfo();

            assertThat(mocked.constructed()).hasSize(1);
            assertThat(appender.list)
                    .singleElement()
                    .satisfies(
                            event -> {
                                assertThat(event.getLevel()).isEqualTo(Level.WARN);
                                assertThat(event.getFormattedMessage())
                                        .contains("Não foi possível ler informações de build");
                                assertThat(event.getThrowableProxy().getClassName())
                                        .isEqualTo(IOException.class.getName());
                                assertThat(event.getThrowableProxy().getMessage())
                                        .isEqualTo("Simulated IO error");
                            });
        }
    }
}

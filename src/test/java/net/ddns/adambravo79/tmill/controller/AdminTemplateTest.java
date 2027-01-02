package net.ddns.adambravo79.tmill.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class AdminTemplateTest {

    @Test
    void tabPanelsStayInTheirOwnTabContent() throws IOException {
        var resource = new ClassPathResource("templates/admin.html");
        Document document;
        try (var input = resource.getInputStream()) {
            document = Jsoup.parse(input, StandardCharsets.UTF_8.name(), "");
        }

        Element mainContent = document.selectFirst("main > .tab-content");
        assertThat(mainContent).isNotNull();
        assertThat(mainContent.select("> .tab-pane").eachAttr("id"))
                .containsExactly(
                        "mensagens", "digest", "reminders", "admin", "monitor", "moderacao");
        assertThat(document.select("#subContentConteudo > .tab-pane").eachAttr("id"))
                .containsExactly("sub-digest", "sub-copa", "sub-auto");
        assertThat(document.select("#subContentConfig > .tab-pane").eachAttr("id"))
                .containsExactly("sub-admin", "sub-features", "sub-aniversarios");
        assertThat(document.selectFirst("#mexilhaoOrigem").closest("form").attr("th:action"))
                .isEqualTo("@{/admin-web/test-mexilhao-ranking}");
        assertThat(document.selectFirst("#monitor fieldset")).isNotNull();
        assertThat(document.selectFirst("#moderacao #muteChatId")).isNotNull();
    }
}

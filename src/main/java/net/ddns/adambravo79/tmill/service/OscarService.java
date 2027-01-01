/* (c) 2026 */
package net.ddns.adambravo79.tmill.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;
import net.ddns.adambravo79.tmill.model.OscarEdition;
import net.ddns.adambravo79.tmill.service.config.JsonConfigLoader;
import tools.jackson.databind.ObjectMapper;

/** Carrega e grava os indicados de cada edição do Oscar. */
@Slf4j
@Service
public class OscarService {

    /** Limite imposto pelas letras A–Z dos botões. */
    private static final int MAX_INDICADOS = 26;

    private final JsonConfigLoader configLoader;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final Path configDir;

    public OscarService(
            JsonConfigLoader configLoader,
            ObjectMapper objectMapper,
            Clock clock,
            @Value("${oscar.config.dir:./data/config}") String configDir) {
        this.configLoader = configLoader;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.configDir = Path.of(configDir);
    }

    /** Edição cadastrada para o ano; vazio se não houver arquivo válido. */
    public Optional<OscarEdition> buscarEdicao(int ano) {
        String fileName = fileName(ano);
        Optional<OscarEdition> edicao =
                configLoader.loadConfig(
                        fileName, OscarEdition.class, configDir.resolve(fileName).toString());
        try {
            edicao.ifPresent(e -> validar(e, ano));
        } catch (IllegalArgumentException e) {
            log.error("❌ {} inválido: {}", fileName, e.getMessage());
            return Optional.empty();
        }
        return edicao;
    }

    public boolean palpitesEncerrados(OscarEdition edicao) {
        return edicao.encerraEm() != null
                && !clock.instant().isBefore(edicao.encerraEm().toInstant());
    }

    /**
     * Valida e grava o JSON enviado pelo painel admin.
     *
     * @return o ano da edição gravada
     * @throws IllegalArgumentException se o conteúdo não descrever uma edição válida
     */
    public int salvar(byte[] json) throws IOException {
        OscarEdition edicao = objectMapper.readValue(json, OscarEdition.class);
        validar(edicao, edicao.ano());
        Files.createDirectories(configDir);
        Files.write(configDir.resolve(fileName(edicao.ano())), json);
        return edicao.ano();
    }

    private static String fileName(int ano) {
        return "oscar-" + ano + ".json";
    }

    private static void validar(OscarEdition edicao, int anoEsperado) {
        exigir(edicao.ano() == anoEsperado, "campo 'ano' diferente de " + anoEsperado);
        exigir(edicao.ano() >= 2000 && edicao.ano() <= 2999, "campo 'ano' inválido");
        exigir(
                edicao.categorias() != null && !edicao.categorias().isEmpty(),
                "nenhuma categoria informada");

        Set<String> ids = new HashSet<>();
        for (OscarEdition.Categoria categoria : edicao.categorias()) {
            exigir(categoria != null, "categoria nula");
            exigir(preenchido(categoria.id()), "categoria sem 'id'");
            exigir(ids.add(categoria.id()), "'id' repetido: " + categoria.id());
            exigir(preenchido(categoria.nome()), "categoria sem 'nome': " + categoria.id());

            List<String> indicados = categoria.indicados();
            exigir(
                    indicados != null && indicados.size() >= 2 && indicados.size() <= MAX_INDICADOS,
                    categoria.nome() + " precisa ter de 2 a " + MAX_INDICADOS + " indicados");
            exigir(
                    indicados.stream().allMatch(OscarService::preenchido)
                            && new HashSet<>(indicados).size() == indicados.size(),
                    categoria.nome() + " tem indicado vazio ou repetido");
        }
    }

    private static boolean preenchido(String valor) {
        return valor != null && !valor.isBlank();
    }

    private static void exigir(boolean condicao, String mensagem) {
        if (!condicao) {
            throw new IllegalArgumentException(mensagem);
        }
    }
}

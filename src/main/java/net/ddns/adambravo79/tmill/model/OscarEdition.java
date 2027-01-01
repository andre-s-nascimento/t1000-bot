/* (c) 2026 */
package net.ddns.adambravo79.tmill.model;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Indicados de uma edição do Oscar, lidos de {@code oscar-<ano>.json}.
 *
 * @param ano ano da cerimônia
 * @param encerraEm a partir deste instante os palpites ficam travados (opcional)
 * @param categorias categorias na ordem em que serão perguntadas
 */
public record OscarEdition(int ano, OffsetDateTime encerraEm, List<Categoria> categorias) {

    public record Categoria(String id, String nome, List<String> indicados) {}
}

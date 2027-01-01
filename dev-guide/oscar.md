# Palpites do Oscar

## Uso (registro e alteração somente no chat privado)

```
t1000 registrar minhas apostas no oscar 2027
```

Também funcionam `t1000 minhas apostas no oscar` e `t1000 meus palpites do oscar`. Sem o ano,
vale a propriedade `oscar.year` (padrão `2027`).

- Sem palpites: o bot pergunta uma categoria por vez, com botões A, B, C...
- São até cinco botões por linha: dez indicados aparecem como A–E na primeira e F–J na segunda.
- Com palpites: o bot mostra a lista de categorias para alterar, o resumo e, se faltar algo,
  a opção de continuar.
- Após `encerraEm`, só é possível ver e compartilhar o resumo.

## Mostrar no grupo (a qualquer momento)

- No grupo, `t1000 meus palpites do oscar` publica o resumo de quem pediu.
- No privado, **Ver resumo → Compartilhar no grupo** publica nos grupos de `bot.allowed-chats`
  (`BOT_ALLOWED_CHATS`) dos quais a pessoa é membro. Sem grupos configurados, o botão não aparece.

## Cadastro anual dos indicados

No painel admin, em **Carregar Arquivo de Configuração**, escolha o alvo **Oscar** e envie um JSON.
Ele é validado e gravado em `./data/config/oscar-<ano>.json`, sem reiniciar o bot.
Também é possível colocar o arquivo diretamente nesse diretório. Os arquivos locais de teste
em `data/config` não devem ser incluídos no commit nem tratados como indicados oficiais.

O exemplo abaixo é fictício:

```json
{
  "ano": 2027,
  "encerraEm": "2027-03-14T20:00:00-03:00",
  "categorias": [
    {
      "id": "melhor-filme",
      "nome": "Melhor Filme",
      "indicados": ["Filme A", "Filme B", "Filme C"]
    },
    {
      "id": "melhor-direcao",
      "nome": "Melhor Direção",
      "indicados": ["Pessoa A — Filme A", "Pessoa B — Filme B"]
    }
  ]
}
```

| Campo                    | Regra                                                                                 |
| ------------------------ | ------------------------------------------------------------------------------------- |
| `ano`                    | ano da cerimônia                                                                      |
| `encerraEm`              | opcional; data e hora com fuso em que os palpites travam (confirme o horário oficial) |
| `categorias[].id`        | único e estável: os palpites são ligados a ele                                        |
| `categorias[].nome`      | nome exibido da categoria                                                             |
| `categorias[].indicados` | de 2 a 26, sem repetição                                                              |

Ao reenviar o arquivo, um palpite cujo nome de indicado mudou (mesmo que só a grafia) volta a
ficar pendente. A ordem pode mudar livremente.

## Configuração e implantação

| Propriedade                               | Padrão              | Uso                                                                       |
| ----------------------------------------- | ------------------- | ------------------------------------------------------------------------- |
| `oscar.year`                              | `2027`              | edição usada nos comandos sem ano; atualizar a cada nova edição           |
| `oscar.config.dir`                        | `./data/config`     | diretório de leitura e upload dos indicados; manter em volume persistente |
| `bot.allowed-chats` (`BOT_ALLOWED_CHATS`) | configuração do bot | grupos autorizados a receber o compartilhamento                           |

O bot deve conseguir consultar a participação do usuário nos grupos para compartilhar pelo
privado; no Telegram, essa consulta só é garantida para outros usuários quando o bot é
administrador do grupo.

A migration Flyway `V10__create_oscar_bets.sql` cria a tabela `oscar_bets` no PostgreSQL.
Os palpites são separados por usuário, ano e ID da categoria, e permanecem no banco entre
reinícios. O JSON contém somente a edição e os indicados, não os palpites dos usuários.

Para a próxima edição, envie `oscar-2028.json` com `"ano": 2028` e ajuste `oscar.year` para
os comandos sem ano. As edições anteriores continuam acessíveis informando o ano,
desde que seus arquivos de configuração sejam mantidos.

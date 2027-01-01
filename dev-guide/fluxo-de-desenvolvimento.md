# Fluxo de desenvolvimento e publicação

`develop` é a integração e `main` é produção. Ambas recebem alterações por PR, com revisão
e CI. As Actions não aprovam nem fazem merge automaticamente.

## Uma fonte para os textos

Antes de enviar uma release ou hotfix:

1. Atualize `version = 'X.Y.Z'` em `build.gradle`.
2. Escreva as mudanças em `CHANGELOG.md`, sob `## [X.Y.Z] — AAAA-MM-DD`.
3. Use subtítulos como `### Added`, `### Changed`, `### Fixed` e `### Tests`, com listas.
4. Atualize a versão e os exemplos da documentação afetada.

As Actions usam **essa seção**, não a seção `Unreleased` nem o histórico inteiro, para os
textos dos PRs e da Release. Versão ausente, seção vazia ou branch de release incompatível
fazem o processo falhar com uma mensagem explícita.

Nos PRs, somente o conteúdo entre os marcadores abaixo é atualizado a cada push:

```markdown
<!-- t1000:changelog:start -->

Notas geradas do changelog.
<!-- t1000:changelog:end -->
```

Edite o título, a descrição, os passos de teste e o checklist **fora desse bloco**.
Esses textos e as marcações do checklist são preservados. Para alterar o texto automático,
edite o changelog e faça outro push. PRs anteriores à automação recebem o bloco sem perder
o conteúdo existente.

## Feature

```bash
git switch develop
git pull --ff-only origin develop
git switch -c feature/minha-feature
# implemente, teste e faça commit
git push -u origin feature/minha-feature
```

Abra um PR para `develop`. Após a integração das features, prepare a versão e o changelog
na `develop` e envie a branch de release:

```bash
git switch develop
git pull --ff-only origin develop
git switch -c release/vX.Y.Z
git push -u origin release/vX.Y.Z
```

A Action abre ou atualiza o PR `release/vX.Y.Z` → `main`, com label `release` e as notas
do changelog. A versão da branch deve ser igual à do build. Referências locais como
`Closes #123` são coletadas dos PRs mergeados nos commits da release, inclusive das
features integradas pela `develop`; referências a outros repositórios não são convertidas.

## Hotfix

```bash
git switch main
git pull --ff-only origin main
git switch -c hotfix/descricao
# corrija, incremente a versão patch e atualize o changelog
# teste e faça commit
git push -u origin hotfix/descricao
```

A Action abre ou atualiza o PR `hotfix/descricao` → `main`, com label `hotfix`.
O nome da branch **não precisa conter a versão**. Para publicar uma nova imagem e Release,
é necessário incrementar a versão do build, por exemplo `2.15.0` → `2.15.1`.

## Depois do merge na main

1. **Tag:** um push em `main` compara a versão do build com a do commit anterior.
   Se mudou, valida o changelog e cria `vX.Y.Z` no commit integrado. Funciona com merge
   tradicional, squash ou rebase; não depende do título do PR. Tags existentes nunca
   são movidas.
2. **Release:** o push da tag publica as notas da seção correspondente do changelog
   **daquela tag**. Uma reexecução atualiza o bloco automático da Release existente,
   preservando textos manuais fora dele.
3. **Docker:** o mesmo push da tag publica a imagem de produção. O merge do PR não
   dispara uma segunda publicação. A versão da tag deve coincidir com a do build.
4. **Sincronização:** o push em `main` abre ou atualiza um PR `main` → `develop`
   somente se houver commits a integrar. Revise e faça o merge manualmente.

Um merge sem mudança de versão não cria tag, Release ou imagem automaticamente.
O PR de sincronização continua funcionando.

## CI e cobertura

- O CI testa a automação com `node:test`, verifica a formatação Java e executa
  `./gradlew clean build`, incluindo testes, empacotamento e cobertura mínima local.
- Os testes da automação exportam LCOV após o build Java, para que o `clean` não apague
  o relatório. Arquivos `*.test.cjs` são classificados como testes pelo SonarCloud.
- A análise SonarCloud recebe **as classes compiladas, o XML JaCoCo e o LCOV da mesma
  execução**, sem repetir os testes Java, e aguarda o Quality Gate. Seus limites não
  são relaxados.
- As permissões do CI são definidas por job: o build lê o conteúdo; a análise também
  pode consultar os PRs.
- As dependências Gradle são fixadas em `gradle.lockfile`. Ao alterar dependências,
  execute `./gradlew dependencies --write-locks`, valide o build e inclua o lockfile
  atualizado no mesmo commit. O CI usa as versões travadas, sem regravar o arquivo.
- Imagens JPG, fontes WOFF/WOFF2 e JARs não entram como código-fonte no SonarCloud.
  Java, JavaScript, workflows e demais fontes de texto continuam no escopo.
- Em PRs de forks e do Dependabot, o build continua rodando, mas a análise com
  `SONAR_TOKEN` é ignorada, pois esses eventos não recebem esse segredo.
- Execuções antigas do CI da mesma branch/PR são canceladas. Publicações e atualizações
  de PR são serializadas para evitar disputas.

Validação local:

```bash
node --test .github/scripts/release-automation.test.cjs
./gradlew build
# se actionlint estiver instalado:
actionlint
```

Os testes da automação simulam a API do GitHub: não criam PRs, tags, Releases nem imagens.

## Configuração e reexecução

| Workflow                | Automático                           | Reexecução manual                                   |
| ----------------------- | ------------------------------------ | --------------------------------------------------- |
| `release-pr.yml`        | push em `release/**`                 | selecione a branch de release em **Run workflow**   |
| `hotfix-pr.yml`         | push em `hotfix/**`                  | selecione a branch de hotfix                        |
| `tag-on-merge.yml`      | push em `main` com mudança de versão | selecione `main` para recuperar uma tag ausente     |
| `release.yml`           | push de tag `v*`                     | informe uma tag existente; lê os arquivos dela      |
| `docker-build-push.yml` | push de tag `v*`                     | informe `main` ou uma tag existente para republicar |
| `sync-develop.yml`      | push em `main`                       | selecione `main`; não precisa de PR de origem       |

O botão **Run workflow** só aparece quando o workflow com `workflow_dispatch` já estiver
na branch padrão do repositório.

Configure em **Settings → Secrets and variables → Actions**:

- `GH_PAT`: token de uma conta autorizada com acesso ao repositório, permissão para
  conteúdo, PRs e issues/labels. Tokens clássicos privados usam o escopo `repo`;
  `workflow` é necessário se o token também for usado para alterar workflows.
- `SONAR_TOKEN`: token do projeto SonarCloud.
- `DOCKER_USERNAME` e `DOCKER_TOKEN`: credenciais de publicação no Docker Hub.

As Actions que criam PRs e tags exigem `GH_PAT`, em vez de usar silenciosamente
`GITHUB_TOKEN`: eventos gerados pelo `GITHUB_TOKEN` normalmente **não acionam novos
workflows**, o que impediria o CI dos PRs e as publicações da tag. A Action de Release
pode usar `GITHUB_TOKEN`, pois não precisa encadear outros workflows.

Em caso de falha, confira o log e use **Re-run failed jobs** após corrigir a causa.
Falhas de permissão não são tratadas como “já existe”. Para textos incorretos, ajuste
o changelog na branch; para recuperar uma Release antiga, execute manualmente com sua tag.

#!/bin/bash

if [[ -z "$1" ]]; then
    echo "Erro: Forneça um nome. Uso: ./dump_files.sh <nome>"
    exit 1
fi

NOME=$1
DATA=$(date +%d-%m-%Y)
SAIDA="../dump-${NOME}-${DATA}.txt"

# 1. Diretórios ignorados (adicionados target, dist, .idea, packs, .github/workflows se não quiser, etc.)
IGNORE_DIRS=(
    "build" ".gradle" ".git" ".vscode" ".idea"
    "gradle" "bin" "node_modules" "target" "dist" "out" "temp*"
)

# 2. Arquivos específicos importantes (sem depender da extensão)
INCLUDE_FILES=(
    "Dockerfile" "docker-compose*.yml" "build.gradle*" "settings.gradle*"
    "pom.xml" "README.md" "*.java" "*.js" "*.ts" "*.html" "*.css"
    "*.yml" "*.yaml" "*.properties" "*.json" "*.sh" "*.sql"
)

# 3. Arquivos de ruído a ignorar mesmo que batam com as extensões acima
IGNORE_FILES=(
    "package-lock.json" "yarn.lock" "pnpm-lock.yaml"
    "*.min.js" "*.min.css" "*.map"
)

# Monta a expressão de prune dinamicamente
PRUNE_EXPR=()
for d in "${IGNORE_DIRS[@]}"; do
    PRUNE_EXPR+=( -name "$d" -o )
done
unset 'PRUNE_EXPR[${#PRUNE_EXPR[@]}-1]' # remove o último -o

# Monta a expressão de inclusão
INCLUDE_EXPR=()
for f in "${INCLUDE_FILES[@]}"; do
    INCLUDE_EXPR+=( -name "$f" -o )
done
unset 'INCLUDE_EXPR[${#INCLUDE_EXPR[@]}-1]'

# Monta a expressão de exclusão de arquivos
EXCLUDE_EXPR=()
for ex in "${IGNORE_FILES[@]}"; do
    EXCLUDE_EXPR+=( ! -name "$ex" )
done

{
    echo "# PROJETO: $NOME ($DATA)"
    echo ""
    echo "## ESTRUTURA DE DIRETÓRIOS"
    echo '```text'
    if command -v tree &> /dev/null; then
        tree -I "build|.gradle|.git|.vscode|.idea|gradle|bin|node_modules|target|dist|out|temp*" --noreport
    else
        find . \( "${PRUNE_EXPR[@]}" \) -prune -o -type f \( "${INCLUDE_EXPR[@]}" \) "${EXCLUDE_EXPR[@]}" -print | sort
    fi
    echo '```'
    echo ""
    echo "## CONTEÚDO DOS ARQUIVOS"

    COUNT=0
    while IFS= read -r -d '' f; do
        # Pula arquivos vazios ou maiores que 100KB (evita dumps gigantes acidentais)
        if [[ ! -s "$f" ]]; then continue; fi
        SIZE=$(wc -c < "$f")
        if [[ "$SIZE" -gt 102400 ]]; then
            echo ""
            echo "<file path=\"$f\" status=\"omitido_por_tamanho_${SIZE}_bytes\" />"
            continue
        fi

        echo ""
        echo "<file path=\"$f\">"
        # Remove linhas em branco duplicadas consecutivas para economizar tokens
        cat -s "$f"
        echo ""
        echo "</file>"
        ((COUNT++))
    done < <(find . \( "${PRUNE_EXPR[@]}" \) -prune -o -type f \( "${INCLUDE_EXPR[@]}" \) "${EXCLUDE_EXPR[@]}" -print0 | sort -z)

} > "$SAIDA"

TOTAL_BYTES=$(wc -c < "$SAIDA")
EST_TOKENS=$((TOTAL_BYTES / 4))

echo "✅ Dump gerado com sucesso!"
echo "📄 Arquivo: $SAIDA"
echo "📦 Tamanho: $(du -h "$SAIDA" | cut -f1) (~${EST_TOKENS} tokens estimados)"
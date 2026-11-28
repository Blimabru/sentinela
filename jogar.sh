#!/usr/bin/env bash
# ==============================================================================
# Launcher Linux/macOS (jogar.sh) - Project Fade to Black
# ==============================================================================
# Resolve o caminho do Fat JAR executável ('fade-to-black.jar'), compila o
# projeto automaticamente pelo Maven Wrapper caso o binário não exista e lança
# o cliente gráfico desktop na JRE do sistema.
# ==============================================================================

# Aborta imediatamente a execução caso o build ou o lançamento retornem erro.
set -e

echo "========================================================"
echo "        PROJECT FADE TO BLACK - ARPG 2D & IA"
echo "========================================================"
echo ""

# ── 1. Resolução do Artefato Executável e Build Sob Demanda ───────────────────
# Busca primeiramente na raiz para distribuição portátil, depois no diretório de
# saída do Maven e, por último, dispara o empacotamento automatizado.
# Quando o código-fonte está presente (src/), o jogo é SEMPRE recompilado antes de abrir. Sem isso, um
# 'fade-to-black.jar' antigo (gerado antes das últimas mudanças) seria executado e o jogo abriria na versão
# velha, sem os sprites e comportamentos novos. Em distribuições só com o JAR (sem src/) usa-se o JAR existente.
if [ -d "src" ]; then
    echo "[*] Compilando a versão mais recente do jogo..."
    # Pula testes unitários para reduzir o tempo de abertura ao jogador final
    ./mvnw package -DskipTests -q
    JAR_FILE="target/fade-to-black.jar"
else
    JAR_FILE="fade-to-black.jar"
    if [ ! -f "$JAR_FILE" ]; then
        echo "[ERRO] fade-to-black.jar não encontrado e não há código-fonte para compilar."
        exit 1
    fi
fi

# ── 2. Execução na JVM ────────────────────────────────────────────────────────
# Executa o pacote standalone invocando a classe Launcher definida no Manifesto.
echo "[*] Executando $JAR_FILE diretamente com Java JRE..."
java -jar "$JAR_FILE"

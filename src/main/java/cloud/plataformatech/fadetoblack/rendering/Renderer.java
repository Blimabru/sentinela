package cloud.plataformatech.fadetoblack.rendering;

import cloud.plataformatech.fadetoblack.ai.Node;
import cloud.plataformatech.fadetoblack.app.GameApplication;
import cloud.plataformatech.fadetoblack.entity.Direction;
import cloud.plataformatech.fadetoblack.entity.Enemy;
import cloud.plataformatech.fadetoblack.entity.Player;
import cloud.plataformatech.fadetoblack.world.DynamicObstacle;
import cloud.plataformatech.fadetoblack.world.GameWorld;
import cloud.plataformatech.fadetoblack.world.Portal;
import cloud.plataformatech.fadetoblack.world.TerrainType;
import cloud.plataformatech.fadetoblack.world.Tile;
import cloud.plataformatech.fadetoblack.world.TileMap;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

import java.util.List;

/**
 * Motor gráfico vetorial e camada de apresentação da aventura medieval.
 *
 * <p>Implementa um pipeline de desenho baseado no <b>Algoritmo do Pintor (Z-Order em 7 camadas)</b>
 * sobre {@link GraphicsContext} vetorial do JavaFX:
 * <ol>
 *   <li>Grade de terrenos com texturização procedural (dispensa assets bitmap externos e mantém nitidez em qualquer escala HiDPI);</li>
 *   <li>Portais interdimensionais com vórtices pulsantes;</li>
 *   <li>Obstáculos mecânicos dinâmicos (portões, portas deslizantes e pontes levadiças);</li>
 *   <li>Trajetórias e waypoints numerados calculados pelo algoritmo A*;</li>
 *   <li>Personagens vetoriais orientados: guerreiro medieval e quatro perseguidores;</li>
 *   <li>Painéis flutuantes (HUDs overhead) com restrição espacial anti-sobreposição;</li>
 *   <li>Barra superior fixa de telemetria global e notificações temporárias.</li>
 * </ol>
 * </p>
 */
public class Renderer {

    // Contexto gráfico imediato 2D extraído do Canvas JavaFX
    private final GraphicsContext gc;

    // Estado da densidade informacional dos painéis overhead alternado pela tecla [H]:
    // 0 = Completo (todas as métricas de A*, nós, score F=G+H e física de terreno)
    // 1 = Compacto (apenas nome e latência A* em ms)
    // 2 = Oculto (desativa HUDs individuais para visualização limpa do cenário)
    private int hudDetailLevel = 0;

    /**
     * Vincula o renderizador ao contexto gráfico do Canvas principal da cena.
     *
     * @param gc Contexto gráfico 2D obtido via {@code canvas.getGraphicsContext2D()}.
     */
    public Renderer(GraphicsContext gc) {
        this.gc = gc;
    }

    /**
     * Avança ciclicamente o nível de detalhe da HUD sobre a cabeça ({@code 0 -> 1 -> 2 -> 0}).
     */
    public void cycleHudDetailLevel() {
        this.hudDetailLevel = (this.hudDetailLevel + 1) % 3;
    }

    /**
     * Define explicitamente o modo de detalhamento da HUD utilizando módulo 3 para garantir intervalo válido.
     *
     * @param level Nível desejado ({@code 0}=Completo, {@code 1}=Compacto, {@code 2}=Oculto).
     */
    public void setHudDetailLevel(int level) {
        this.hudDetailLevel = level % 3;
    }

    /**
     * Executa o pipeline completo de renderização de um quadro em ordem estrita de profundidade (fundo -> topo).
     *
     * @param world     Estado consolidado do domínio de simulação a ser desenhado.
     * @param deltaTime Intervalo do quadro em segundos utilizado no cálculo instantâneo de FPS da barra superior.
     */
    public void render(GameWorld world, double deltaTime) {
        // Injeta matriz afim de escala HiDPI proporcional ao tamanho físico real do Canvas
        // (ex.: Canvas 1600x1200 sobre espaço lógico 800x600 aplica escala 2.0x em X e Y).
        // Por que aqui no topo: resetar com setTransform impede acúmulo cumulativo de escala entre frames e permite
        // que toda a geometria vetorial e tipografia rasterizem diretamente na resolução nativa sem borramento bitmap.
        double scaleX = gc.getCanvas().getWidth() / GameApplication.WIDTH;
        double scaleY = gc.getCanvas().getHeight() / GameApplication.HEIGHT;
        gc.setTransform(scaleX, 0, 0, scaleY, 0, 0);

        // Limpa integralmente o framebuffer com a cor atmosférica do bioma antes de repintar as camadas
        gc.setFill(world.getTileMap().getCurrentMapType().getAmbientColor());
        gc.fillRect(0, 0, GameApplication.WIDTH, GameApplication.HEIGHT);

        // 1. Camada base: matriz bidimensional de solos e paredes
        drawTileMap(world.getTileMap());

        // 2. Camada de transporte: vórtices arcanos sobre os portais
        drawPortals(world.getTileMap().getPortals());

        // 3. Camada estrutural móvel: portões, portas e pontes levadiças + badges de contagem regressiva
        drawDynamicObstacles(world.getTileMap().getDynamicObstacles());

        // 4. Camada analítica de IA: caminhos A* desenhados abaixo das entidades para não ocultar sprites
        drawAStarPaths(world.getEnemies());

        // 5. Camada de agentes físicos: guerreiro seguido pelos quatro perseguidores
        drawPlayer(world.getPlayer());
        for (Enemy enemy : world.getEnemies()) {
            drawEnemy(enemy);
        }

        // 6. Camada diagnóstica local: painéis overhead desenhados acima dos personagens para leitura legível
        drawPlayerOverheadHUD(world.getPlayer());
        for (Enemy enemy : world.getEnemies()) {
            drawEnemyOverheadHUD(enemy);
        }

        // 7. Camada de interface global (primeiro plano absoluto): cabeçalho de sistema e notificações
        drawGlobalTelemetryHeader(world, deltaTime);
    }

    // ==========================================================================
    // 1. RENDERIZAÇÃO DO TILEMAP E TEXTURIZAÇÃO PROCEDURAL
    // ==========================================================================
    /**
     * Percorre a matriz do mapa rasterizando preenchimento base, padrões texturais geométricos
     * exclusivos de cada {@link TerrainType} e uma grade sutil para evidenciar a discretização A*.
     *
     * @param map Matriz bidimensional de células do cenário ativo.
     */
    private void drawTileMap(TileMap map) {
        int tileSize = TileMap.TILE_SIZE;

        for (int c = 0; c < map.getCols(); c++) {
            for (int r = 0; r < map.getRows(); r++) {
                Tile tile = map.getTile(c, r);
                TerrainType type = tile.getEffectiveType();
                double px = c * tileSize;
                double py = r * tileSize;

                // Preenchimento sólido primário do material do tile
                gc.setFill(type.getPrimaryColor());
                gc.fillRect(px, py, tileSize, tileSize);

                // Detalhamento procedural determinístico em coordenadas locais ao tile (px, py)
                gc.setFill(type.getAccentColor());
                switch (type) {
                    case STONE_FLOOR -> {
                        // Bordas sutis simulando rejunte de lajotas de pedra na masmorra
                        gc.setStroke(Color.web("#1e1e24", 0.4));
                        gc.strokeRect(px + 1, py + 1, tileSize - 2, tileSize - 2);
                    }
                    case GRASS -> {
                        // Pequenos feixes retangulares representando tufos de vegetação
                        gc.fillRect(px + 8, py + 12, 3, 6);
                        gc.fillRect(px + 24, py + 20, 3, 5);
                    }
                    case MUD -> {
                        // Elipses concêntricas sugerindo viscosidade e poças de lama no pântano
                        gc.fillOval(px + 6, py + 8, 10, 6);
                        gc.fillOval(px + 20, py + 22, 12, 8);
                        gc.setStroke(Color.web("#3d220a", 0.5));
                        gc.strokeOval(px + 10, py + 14, 18, 12);
                    }
                    case TAR -> {
                        // Manchas oleosas escuras com ponto especular arroxeado caracterizando piche pesado
                        gc.setFill(Color.web("#383042"));
                        gc.fillOval(px + 4, py + 6, 14, 8);
                        gc.fillOval(px + 18, py + 16, 16, 10);
                        gc.setFill(Color.web("#5a4d6b", 0.6));
                        gc.fillOval(px + 8, py + 9, 4, 3);
                    }
                    case SNOW_FLOOR -> {
                        // Sombra inferior discreta dando sensação de profundidade ao solo nevado
                        gc.setFill(Color.web("#cbd5e1", 0.4));
                        gc.fillRect(px + 2, py + tileSize - 4, tileSize - 4, 2);
                    }
                    case DEEP_SNOW -> {
                        // Bancos elevados de neve fofa acumulada que justificam a penalidade de marcha
                        gc.fillOval(px + 4, py + 8, 16, 10);
                        gc.fillOval(px + 18, py + 18, 16, 12);
                    }
                    case ICE -> {
                        // Fissuras diagonais translúcidas simulando placa de gelo cristalino
                        gc.setStroke(Color.web("#ffffff", 0.7));
                        gc.strokeLine(px + 6, py + 8, px + 22, py + 24);
                        gc.strokeLine(px + 22, py + 24, px + 32, py + 20);
                    }
                    case WATER -> {
                        // Traços horizontais representando correnteza do rio vertical
                        gc.setStroke(Color.web("#a8dadc", 0.5));
                        gc.strokeLine(px + 4, py + 12, px + 20, py + 12);
                        gc.strokeLine(px + 18, py + 26, px + 34, py + 26);
                    }
                    case WALL -> {
                        // Chanfro superior claro e base escura criando relevo pseudo-3D nas muralhas
                        gc.setFill(Color.web("#3f3f46"));
                        gc.fillRect(px + 2, py + 2, tileSize - 4, 4);
                        gc.setFill(Color.web("#18181b"));
                        gc.fillRect(px + 2, py + tileSize - 6, tileSize - 4, 4);
                    }
                    default -> {}
                }

                // Grade sutil a 5% de opacidade para tornar visível a discretização em células do A*
                gc.setStroke(Color.web("#ffffff", 0.05));
                gc.strokeRect(px, py, tileSize, tileSize);
            }
        }
    }

    // ==========================================================================
    // 2. RENDERIZAÇÃO DOS PORTAIS DIMENSIONAIS
    // ==========================================================================
    /**
     * Desenha os portais interdimensionais com halo pulsante modulado por {@link Portal#getPulse()}
     * e legenda identificadora acima do vórtice.
     *
     * @param portals Lista de portais presentes no mapa atual.
     */
    private void drawPortals(List<Portal> portals) {
        int tileSize = TileMap.TILE_SIZE;

        for (Portal p : portals) {
            double px = p.getCol() * tileSize;
            double py = p.getRow() * tileSize;
            double pulse = p.getPulse();

            // Fundo escuro circular para destacar o anel luminoso em biomas claros como o Pico Nevado
            gc.setFill(Color.web("#000000", 0.6));
            gc.fillOval(px + 4, py + 4, tileSize - 8, tileSize - 8);

            // Anel externo expansivo colorido de acordo com o bioma de destino
            Color c = p.getPortalColor();
            gc.setStroke(c);
            gc.setLineWidth(3.0 + pulse * 2.0);
            gc.strokeOval(px + 6 - pulse * 3, py + 6 - pulse * 3, tileSize - 12 + pulse * 6, tileSize - 12 + pulse * 6);

            // Núcleo branco incandescente centralizado na célula
            gc.setFill(Color.WHITE);
            gc.fillOval(px + tileSize / 2.0 - 4, py + tileSize / 2.0 - 4, 8, 8);

            // Etiqueta fixa identificando o ponto de transição
            gc.setFill(Color.WHITE);
            gc.setFont(Font.font("Consolas", FontWeight.BOLD, 10));
            gc.setTextAlign(TextAlignment.CENTER);
            gc.fillText("PORTAL", px + tileSize / 2.0, py - 4);
        }
    }

    // ==========================================================================
    // 3. RENDERIZAÇÃO DOS OBSTÁCULOS DINÂMICOS
    // ==========================================================================
    /**
     * Renderiza pontes levadiças, portões de aço e portas deslizantes interpolados continuamente
     * via {@link DynamicObstacle#getTransitionProgress()}, além de um badge central com o tempo
     * restante até a próxima mudança automática de estado.
     *
     * @param obstacles Lista de obstáculos mecânicos do mapa ativo.
     */
    private void drawDynamicObstacles(List<DynamicObstacle> obstacles) {
        int tileSize = TileMap.TILE_SIZE;

        for (DynamicObstacle obs : obstacles) {
            double px = obs.getCol() * tileSize;
            double py = obs.getRow() * tileSize;
            double w = obs.getWidthTiles() * tileSize;
            double h = obs.getHeightTiles() * tileSize;
            double progress = obs.getTransitionProgress(); // 0.0 = totalmente fechado, 1.0 = totalmente aberto

            if (obs.getType() == DynamicObstacle.ObstacleType.DRAWBRIDGE) {
                // Ponte levadiça: exibe o tabuleiro de madeira com opacidade proporcional ao abaixamento
                if (progress > 0.05) {
                    gc.setFill(Color.web("#7f4f24", progress));
                    gc.fillRect(px + 2, py + 2, w - 4, h - 4);

                    // Tábuas transversais desenhadas sobre o leito da ponte
                    gc.setStroke(Color.web("#3d220a", progress));
                    gc.setLineWidth(2.0);
                    for (int step = 8; step < h - 4; step += 10) {
                        gc.strokeLine(px + 4, py + step, px + w - 4, py + step);
                    }
                }

                // Trilhos e correntes laterais permanentes que demarcam visualmente a posição mesmo quando erguida
                gc.setStroke(Color.web("#adb5bd"));
                gc.setLineWidth(1.5);
                gc.strokeLine(px, py, px, py + h);
                gc.strokeLine(px + w, py, px + w, py + h);

            } else {
                // Portões de aço e portas deslizantes: moldura fixa delimitadora da passagem
                gc.setStroke(Color.web("#ced4da"));
                gc.setLineWidth(2.0);
                gc.strokeRect(px + 1, py + 1, w - 2, h - 2);

                if (progress < 0.95) {
                    // Desloca lateralmente a folha metálica proporcionalmente ao progresso de abertura
                    double slideOffset = progress * (w - 4);
                    gc.setFill(Color.web("#343a40", 1.0 - progress * 0.7));
                    gc.fillRect(px + 2 + slideOffset, py + 2, w - 4 - slideOffset, h - 4);

                    // Gradeado vertical metálico que acompanha o movimento de recolhimento
                    gc.setStroke(Color.web("#ced4da", 1.0 - progress));
                    gc.setLineWidth(2.5);
                    for (double bx = px + 8 + slideOffset; bx < px + w - 4; bx += 8) {
                        gc.strokeLine(bx, py + 4, bx, py + h - 4);
                    }
                }
            }

            // Badge central informando estado lógico atual (ABERTO/FECHADO) e temporizador regressivo
            gc.setFont(Font.font("Consolas", FontWeight.BOLD, 9));
            gc.setTextAlign(TextAlignment.CENTER);
            String statusText = String.format("%s (%.1fs)", obs.isOpen() ? "ABERTO" : "FECHADO", obs.getStateTimer());
            Color badgeColor = obs.isOpen() ? Color.web("#38b000") : Color.web("#d90429");

            double badgeW = 68;
            double badgeH = 14;
            double bx = px + w / 2.0 - badgeW / 2.0;
            double by = py + h / 2.0 - badgeH / 2.0;

            gc.setFill(Color.web("#000000", 0.75));
            gc.fillRoundRect(bx, by, badgeW, badgeH, 4, 4);
            gc.setStroke(badgeColor);
            gc.setLineWidth(1.0);
            gc.strokeRoundRect(bx, by, badgeW, badgeH, 4, 4);

            gc.setFill(badgeColor);
            gc.fillText(statusText, px + w / 2.0, by + 10);
        }
    }

    // ==========================================================================
    // 4. RENDERIZAÇÃO DAS ROTAS HEURÍSTICAS CALCULADAS PELO A*
    // ==========================================================================
    /**
     * Desenha sobre o terreno as polilinhas contínuas ligando cada agente à sua sequência atual
     * de nós A*, destacando waypoints com a cor característica do arquétipo e numeração de passos.
     *
     * @param enemies Lista dos agentes de IA ativos cujas rotas serão exibidas.
     */
    private void drawAStarPaths(List<Enemy> enemies) {
        int tileSize = TileMap.TILE_SIZE;

        for (Enemy enemy : enemies) {
            List<Node> path = enemy.getCurrentPath();
            if (path == null || path.isEmpty()) continue;

            Color pathColor = enemy.getArchetype().getPrimaryColor();
            Color glowColor = enemy.getArchetype().getAccentColor();

            // Subcamada 1: Traço vetorial contínuo partindo do centro da entidade até o último waypoint
            gc.setStroke(glowColor);
            gc.setLineWidth(2.5);
            gc.setLineCap(StrokeLineCap.ROUND);

            double prevX = enemy.getX() + enemy.getWidth() / 2.0;
            double prevY = enemy.getY() + enemy.getHeight() / 2.0;

            for (Node node : path) {
                double nodeCenterX = (node.getCol() * tileSize) + (tileSize / 2.0);
                double nodeCenterY = (node.getRow() * tileSize) + (tileSize / 2.0);

                gc.strokeLine(prevX, prevY, nodeCenterX, nodeCenterY);
                prevX = nodeCenterX;
                prevY = nodeCenterY;
            }

            // Subcamada 2: Marcadores circulares em cada célula da rota para inspecionar desvios por custo
            for (Node node : path) {
                double nodeCenterX = (node.getCol() * tileSize) + (tileSize / 2.0);
                double nodeCenterY = (node.getRow() * tileSize) + (tileSize / 2.0);

                // Contorno escuro para garantir contraste sobre pisos claros (como Neve Compacta)
                gc.setFill(Color.web("#000000", 0.7));
                gc.fillOval(nodeCenterX - 6, nodeCenterY - 6, 12, 12);

                gc.setFill(pathColor);
                gc.fillOval(nodeCenterX - 4, nodeCenterY - 4, 8, 8);

                // Exibe índice ordinal dos primeiros 9 passos no modo completo para legibilidade sem poluição
                if (hudDetailLevel == 0 && node.getStepIndex() > 0 && node.getStepIndex() <= 9) {
                    gc.setFill(Color.WHITE);
                    gc.setFont(Font.font("Consolas", FontWeight.BOLD, 8));
                    gc.setTextAlign(TextAlignment.CENTER);
                    gc.fillText(String.valueOf(node.getStepIndex()), nodeCenterX, nodeCenterY + 3);
                }
            }
        }
    }

    // ==========================================================================
    // 5. RENDERIZAÇÃO VETORIAL DOS PERSONAGENS (PROTAGONISTA E ARQUÉTIPOS)
    // ==========================================================================
    /**
     * Desenha a vista frontal, traseira ou lateral do guerreiro sem alterar sua hitbox.
     */
    private void drawPlayer(Player player) {
        double x = player.getX();
        double y = player.getY();
        double w = player.getWidth();
        double h = player.getHeight();

        switch (player.getFacingDirection()) {
            case DOWN -> drawWarriorFront(x, y, w, h);
            case UP -> drawWarriorBack(x, y, w, h);
            case LEFT -> drawWarriorSide(x, y, w, true);
            case RIGHT -> drawWarriorSide(x, y, w, false);
        }
    }

    private void drawWarriorFront(double x, double y, double w, double h) {
        gc.setFill(Color.web("#263238"));
        gc.fillPolygon(new double[]{x + 4, x + w - 4, x + w - 2, x + w / 2, x + 2},
                new double[]{y + 13, y + 13, y + h - 1, y + h - 4, y + h - 1}, 5);
        gc.setFill(Color.web("#77828a"));
        gc.fillRoundRect(x + 8, y + 11, w - 16, h - 12, 6, 6);
        gc.setFill(Color.web("#b0bec5"));
        gc.fillRoundRect(x + 10, y + 13, w - 20, 9, 4, 4);

        gc.setFill(Color.web("#263238"));
        gc.fillOval(x + 9, y + 2, w - 18, 15);
        gc.setFill(Color.web("#cfd8dc"));
        gc.fillOval(x + 11, y + 4, w - 22, 10);
        gc.setFill(Color.web("#263238"));
        gc.fillRect(x + 11, y + 10, w - 22, 3);
        gc.setStroke(Color.web("#eceff1"));
        gc.setLineWidth(1.0);
        gc.strokeLine(x + 13, y + 11, x + w - 13, y + 11);

        // Escudo e espada aparecem à frente do guerreiro nesta vista.
        gc.setFill(Color.web("#8d6e63"));
        gc.fillPolygon(new double[]{x + 2, x + 9, x + 8, x + 5.5},
                new double[]{y + 15, y + 16, y + 26, y + 30}, 4);
        drawSword(x + w - 6, y + 18, x + w - 6, y + 30);
    }

    private void drawWarriorBack(double x, double y, double w, double h) {
        gc.setFill(Color.web("#263238"));
        gc.fillPolygon(new double[]{x + 3, x + w - 3, x + w - 1, x + w / 2, x + 1},
                new double[]{y + 11, y + 11, y + h - 1, y + h - 3, y + h - 1}, 5);
        gc.setFill(Color.web("#5d2528"));
        gc.fillPolygon(new double[]{x + 7, x + w - 7, x + w - 4, x + w / 2, x + 4},
                new double[]{y + 14, y + 14, y + h - 3, y + h - 5, y + h - 3}, 5);
        gc.setFill(Color.web("#77828a"));
        gc.fillRoundRect(x + 9, y + 10, w - 18, h - 13, 5, 5);
        gc.setFill(Color.web("#b0bec5"));
        gc.fillOval(x + 10, y + 1, w - 20, 16);
        gc.setFill(Color.web("#54636b"));
        gc.fillRoundRect(x + 12, y + 4, w - 24, 9, 3, 3);
        gc.setStroke(Color.web("#cfd8dc"));
        gc.setLineWidth(1.0);
        gc.strokeLine(x + 12, y + 8, x + w - 12, y + 8);

        // Placa central e correias no dorso distinguem a vista traseira.
        gc.setFill(Color.web("#37474f"));
        gc.fillOval(x + w / 2 - 4, y + 16, 8, 8);
        gc.setStroke(Color.web("#cfd8dc"));
        gc.setLineWidth(1.2);
        gc.strokeLine(x + 8, y + 16, x + w - 8, y + 26);
        gc.strokeLine(x + w - 8, y + 16, x + 8, y + 26);
        drawSword(x + w - 6, y + 13, x + w - 6, y + 26);
    }

    private void drawWarriorSide(double x, double y, double w, boolean facesLeft) {
        gc.save();
        gc.translate(facesLeft ? x + w : x, y);
        if (facesLeft) {
            gc.scale(-1, 1);
        }

        // O perfil-base aponta à direita; LEFT o espelha na borda da hitbox.
        gc.setFill(Color.web("#263238"));
        gc.fillPolygon(new double[]{3, 10, 17, 15, 11, 5},
                new double[]{15, 11, 14, 23, 29, 26}, 6);
        gc.setFill(Color.web("#8d6e63"));
        gc.fillPolygon(new double[]{3, 11, 12, 9, 4},
                new double[]{16, 16, 26, 30, 27}, 5);
        gc.setStroke(Color.web("#cfd8dc"));
        gc.setLineWidth(1.0);
        gc.strokeLine(5, 18, 9, 18);

        gc.setFill(Color.web("#263238"));
        gc.fillRoundRect(10, 13, 16, 16, 5, 5);
        gc.setFill(Color.web("#77828a"));
        gc.fillRoundRect(12, 14, 12, 13, 4, 4);
        gc.setFill(Color.web("#b0bec5"));
        gc.fillRoundRect(16, 14, 9, 6, 3, 3);
        gc.setFill(Color.web("#37474f"));
        gc.fillRect(12, 23, 12, 3);
        gc.setFill(Color.web("#eceff1"));
        gc.fillOval(17, 15, 3, 3);

        gc.setFill(Color.web("#263238"));
        gc.fillOval(14, 3, 16, 16);
        gc.setFill(Color.web("#cfd8dc"));
        gc.fillOval(16, 5, 12, 12);
        gc.setFill(Color.web("#37474f"));
        gc.fillPolygon(new double[]{13, 21, 28, 29, 20, 15},
                new double[]{8, 3, 5, 9, 11, 10}, 6);
        gc.setFill(Color.web("#263238"));
        gc.fillPolygon(new double[]{24, 31, 29, 24},
                new double[]{9, 11, 14, 14}, 4);
        gc.setFill(Color.web("#eceff1"));
        gc.fillRect(25, 10, 5, 2);
        gc.setFill(Color.web("#263238"));
        gc.fillRect(27, 10, 2, 2);

        gc.setFill(Color.web("#263238"));
        gc.fillRoundRect(11, 26, 9, 5, 2, 2);
        gc.fillRoundRect(19, 26, 8, 5, 2, 2);
        gc.setFill(Color.web("#b0bec5"));
        gc.fillRect(13, 26, 5, 2);
        gc.fillRect(21, 26, 4, 2);

        gc.setFill(Color.web("#8d6e63"));
        gc.fillOval(22, 18, 5, 5);
        gc.setStroke(Color.web("#5d4037"));
        gc.setLineWidth(2.0);
        gc.strokeLine(24, 20, 27, 23);
        gc.setStroke(Color.web("#eceff1"));
        gc.setLineWidth(2.4);
        gc.strokeLine(27, 23, 30, 30);
        gc.setStroke(Color.web("#8d6e63"));
        gc.setLineWidth(1.8);
        gc.strokeLine(25, 23, 29, 21);
        gc.restore();
    }

    private void drawSword(double x1, double y1, double x2, double y2) {
        gc.setStroke(Color.web("#8d6e63"));
        gc.setLineWidth(2.2);
        gc.strokeLine(x1, y1, x2, y2);
        gc.setStroke(Color.web("#eceff1"));
        gc.setLineWidth(1.2);
        gc.strokeLine(x1, y1 - 4, x2, y2 - 4);
    }

    /**
     * Seleciona uma vista frontal, traseira ou lateral desenhada especificamente para a direção atual.
     */
    private void drawEnemy(Enemy enemy) {
        switch (enemy.getFacingDirection()) {
            case DOWN -> drawEnemyFront(enemy);
            case UP -> drawEnemyBack(enemy);
            case LEFT -> drawEnemySide(enemy, true);
            case RIGHT -> drawEnemySide(enemy, false);
        }
    }

    private void drawEnemyFront(Enemy enemy) {
        double x = enemy.getX();
        double y = enemy.getY();
        double w = enemy.getWidth();
        double h = enemy.getHeight();
        Color primary = enemy.getArchetype().getPrimaryColor();
        Color accent = enemy.getArchetype().getAccentColor();

        switch (enemy.getArchetype()) {
            case WOLF -> {
                gc.setFill(Color.web("#3f3028"));
                gc.fillOval(x + 9, y + 11, 14, 17);
                gc.fillOval(x + 10, y + 4, 12, 11);
                gc.fillPolygon(new double[]{x + 10, x + 10, x + 14},
                        new double[]{y + 8, y + 1, y + 6}, 3);
                gc.fillPolygon(new double[]{x + 22, x + 22, x + 18},
                        new double[]{y + 8, y + 1, y + 6}, 3);
                gc.setFill(primary);
                gc.fillOval(x + 12, y + 8, 8, 6);
                gc.setFill(accent);
                gc.fillOval(x + 12, y + 12, 3, 3);
                gc.setFill(Color.web("#201a16"));
                gc.fillOval(x + 12, y + 9, 2, 2);
                gc.fillOval(x + 18, y + 9, 2, 2);
            }
            case ZOMBIE -> {
                gc.setFill(Color.web("#514e38"));
                gc.fillRoundRect(x + 7, y + 12, w - 14, 17, 4, 4);
                gc.setFill(primary);
                gc.fillOval(x + 10, y + 3, w - 20, 13);
                gc.setFill(Color.web("#394833"));
                gc.fillPolygon(new double[]{x + 8, x + 2, x + 5, x + 11},
                        new double[]{y + 14, y + 21, y + 24, y + 19}, 4);
                gc.fillPolygon(new double[]{x + w - 8, x + w - 2, x + w - 5, x + w - 11},
                        new double[]{y + 14, y + 21, y + 24, y + 19}, 4);
                gc.setFill(Color.web("#d7c9a8"));
                gc.fillOval(x + 12, y + 8, 2.5, 2.5);
                gc.fillOval(x + w - 14.5, y + 8, 2.5, 2.5);
                gc.setStroke(Color.web("#302c24"));
                gc.setLineWidth(1.0);
                gc.strokeLine(x + 13, y + 13, x + w - 13, y + 13);
            }
            case SORCERER -> {
                gc.setFill(primary);
                gc.fillPolygon(new double[]{x + 7, x + w - 7, x + w - 2, x + w / 2, x + 2},
                        new double[]{y + 13, y + 13, y + h - 1, y + h - 3, y + h - 1}, 5);
                gc.setFill(Color.web("#e4c9a8"));
                gc.fillOval(x + 11, y + 6, w - 22, 11);
                gc.setFill(Color.web("#29223f"));
                gc.fillPolygon(new double[]{x + 7, x + w - 7, x + w / 2, x + w / 2},
                        new double[]{y + 7, y + 7, y + 1, y + 5}, 4);
                gc.setStroke(Color.web("#8b6846"));
                gc.setLineWidth(2.0);
                gc.strokeLine(x + 5, y + 14, x + 5, y + 29);
                gc.setFill(accent);
                gc.fillOval(x + 3, y + 11, 4, 4);
            }
            case DRAGON -> drawDragonFront(x, y, w, h, primary, accent, enemy.getAnimationTimer());
        }
    }

    private void drawEnemyBack(Enemy enemy) {
        double x = enemy.getX();
        double y = enemy.getY();
        double w = enemy.getWidth();
        double h = enemy.getHeight();
        Color primary = enemy.getArchetype().getPrimaryColor();
        Color accent = enemy.getArchetype().getAccentColor();

        switch (enemy.getArchetype()) {
            case WOLF -> {
                gc.setFill(Color.web("#3f3028"));
                gc.fillOval(x + 9, y + 11, 14, 18);
                gc.fillOval(x + 10, y + 3, 12, 12);
                gc.setFill(primary);
                gc.fillOval(x + 11, y + 5, 10, 8);
                gc.setStroke(accent);
                gc.setLineWidth(1.2);
                gc.strokeLine(x + 13, y + 7, x + 19, y + 7);
                gc.strokeLine(x + 12, y + 11, x + 20, y + 11);
                gc.setStroke(Color.web("#3f3028"));
                gc.setLineWidth(2.5);
                gc.strokeLine(x + 10, y + 16, x + 5, y + 12);
            }
            case ZOMBIE -> {
                gc.setFill(Color.web("#394833"));
                gc.fillRoundRect(x + 7, y + 12, w - 14, 17, 4, 4);
                gc.setFill(primary);
                gc.fillOval(x + 10, y + 3, w - 20, 13);
                gc.setFill(Color.web("#26352c"));
                gc.fillOval(x + 13, y + 6, 6, 7);
                gc.setStroke(Color.web("#a3b18a"));
                gc.setLineWidth(1.0);
                gc.strokeLine(x + 10, y + 18, x + 14, y + 22);
                gc.strokeLine(x + 21, y + 16, x + 18, y + 20);
            }
            case SORCERER -> {
                gc.setFill(primary);
                gc.fillPolygon(new double[]{x + 7, x + w - 7, x + w - 1, x + w / 2, x + 1},
                        new double[]{y + 12, y + 12, y + h - 1, y + h - 2, y + h - 1}, 5);
                gc.setFill(Color.web("#29223f"));
                gc.fillOval(x + 8, y + 1, w - 16, 16);
                gc.setFill(accent);
                gc.fillOval(x + w / 2 - 3, y + 17, 6, 6);
                gc.setStroke(Color.web("#d5c6e8"));
                gc.setLineWidth(1.0);
                gc.strokeLine(x + w / 2, y + 18, x + w / 2, y + 25);
                gc.strokeLine(x + w / 2 - 3, y + 21, x + w / 2 + 3, y + 21);
                gc.setStroke(Color.web("#8b6846"));
                gc.setLineWidth(2.0);
                gc.strokeLine(x + w - 5, y + 14, x + w - 5, y + 29);
            }
            case DRAGON -> drawDragonBack(x, y, w, h, primary, accent, enemy.getAnimationTimer());
        }
    }

    private void drawEnemySide(Enemy enemy, boolean facesLeft) {
        double w = enemy.getWidth();
        double x = enemy.getX();
        double y = enemy.getY();
        Color primary = enemy.getArchetype().getPrimaryColor();
        Color accent = enemy.getArchetype().getAccentColor();

        gc.save();
        gc.translate(facesLeft ? x + w : x, y);
        if (facesLeft) {
            gc.scale(-1, 1);
        }
        switch (enemy.getArchetype()) {
            case WOLF -> {
                gc.setFill(Color.web("#3f3028"));
                gc.fillOval(5, 12, 18, 12);
                gc.fillOval(17, 7, 12, 12);
                gc.fillPolygon(new double[]{18, 20, 24}, new double[]{10, 2, 8}, 3);
                gc.fillPolygon(new double[]{24, 27, 30}, new double[]{10, 4, 9}, 3);
                gc.setFill(primary);
                gc.fillPolygon(new double[]{22, 30, 32, 24}, new double[]{12, 12, 17, 19}, 4);
                gc.setFill(accent);
                gc.fillOval(25, 10, 2.5, 2.5);
                gc.setFill(Color.web("#201a16"));
                gc.fillOval(26, 10.5, 1.5, 1.5);
                gc.setFill(Color.web("#3f3028"));
                gc.fillPolygon(new double[]{27, 32, 29}, new double[]{16, 17, 19}, 3);
                gc.setStroke(Color.web("#3f3028"));
                gc.setLineWidth(2.0);
                gc.strokeLine(7, 16, 1, 12);
                gc.strokeLine(9, 22, 8, 28);
                gc.strokeLine(20, 22, 22, 28);
            }
            case ZOMBIE -> {
                gc.setFill(Color.web("#394833"));
                gc.fillPolygon(new double[]{8, 22, 26, 25, 12, 5}, new double[]{13, 12, 20, 29, 30, 25}, 6);
                gc.setFill(Color.web("#514e38"));
                gc.fillRoundRect(10, 13, 14, 14, 4, 4);
                gc.setFill(primary);
                gc.fillOval(15, 4, 14, 15);
                gc.setFill(Color.web("#d7c9a8"));
                gc.fillOval(25, 10, 2.5, 2.5);
                gc.setFill(Color.web("#302c24"));
                gc.fillRect(27, 10, 2, 2);
                gc.setStroke(Color.web("#394833"));
                gc.setLineWidth(3.0);
                gc.strokeLine(20, 17, 29, 22);
                gc.strokeLine(11, 17, 5, 22);
                gc.setStroke(Color.web("#a3b18a"));
                gc.setLineWidth(1.0);
                gc.strokeLine(17, 20, 22, 21);
                gc.strokeLine(13, 25, 17, 24);
            }
            case SORCERER -> {
                gc.setFill(primary);
                gc.fillPolygon(new double[]{7, 23, 29, 26, 24, 5}, new double[]{12, 12, 25, 29, 30, 27}, 6);
                gc.setFill(Color.web("#29223f"));
                gc.fillOval(14, 4, 15, 17);
                gc.setFill(Color.web("#e4c9a8"));
                gc.fillOval(21, 8, 8, 10);
                gc.setFill(Color.web("#29223f"));
                gc.fillPolygon(new double[]{12, 25, 30, 21, 14}, new double[]{9, 2, 7, 8, 12}, 5);
                gc.setFill(accent);
                gc.fillOval(27, 11, 2.5, 2.5);
                gc.setStroke(Color.web("#8b6846"));
                gc.setLineWidth(2.0);
                gc.strokeLine(5, 13, 5, 30);
                gc.setFill(accent);
                gc.fillOval(3, 10, 4, 4);
            }
            case DRAGON -> drawDragonSide(primary, accent, enemy.getAnimationTimer());
        }
        gc.restore();
    }

    private void drawDragonFront(double x, double y, double w, double h, Color primary, Color accent, double anim) {
        double flap = Math.sin(anim) * 4.0;
        gc.setFill(Color.web("#57231f"));
        gc.fillPolygon(new double[]{x + 12, x - 2, x + 2, x + 15},
                new double[]{y + 15, y + 7 - flap, y + 24, y + 22}, 4);
        gc.fillPolygon(new double[]{x + w - 12, x + w + 2, x + w - 2, x + w - 15},
                new double[]{y + 15, y + 7 - flap, y + 24, y + 22}, 4);
        gc.setFill(primary);
        gc.fillOval(x + 10, y + 10, w - 20, 17);
        gc.fillOval(x + 11, y + 3, w - 22, 12);
        gc.fillPolygon(new double[]{x + 12, x + 5, x + 12},
                new double[]{y + 7, y + 2, y + 11}, 3);
        gc.fillPolygon(new double[]{x + w - 12, x + w - 5, x + w - 12},
                new double[]{y + 7, y + 2, y + 11}, 3);
        gc.setFill(accent);
        gc.fillOval(x + 13, y + 7, 2.5, 2.5);
        gc.fillOval(x + w - 15.5, y + 7, 2.5, 2.5);
        gc.setStroke(Color.web("#57231f"));
        gc.setLineWidth(2.0);
        gc.strokeLine(x + w / 2.0, y + 23, x + w / 2.0, y + 31);
    }

    private void drawDragonBack(double x, double y, double w, double h, Color primary, Color accent, double anim) {
        double flap = Math.sin(anim) * 4.0;
        gc.setFill(Color.web("#57231f"));
        gc.fillPolygon(new double[]{x + 12, x - 3, x + 2, x + 15},
                new double[]{y + 14, y + 5 - flap, y + 23, y + 21}, 4);
        gc.fillPolygon(new double[]{x + w - 12, x + w + 3, x + w - 2, x + w - 15},
                new double[]{y + 14, y + 5 - flap, y + 23, y + 21}, 4);
        gc.setFill(primary);
        gc.fillOval(x + 10, y + 8, w - 20, 19);
        gc.fillOval(x + 11, y + 3, w - 22, 11);
        gc.setFill(accent);
        gc.fillPolygon(new double[]{x + 13, x + 16, x + 19, x + 16},
                new double[]{y + 10, y + 14, y + 10, y + 7}, 4);
        gc.fillPolygon(new double[]{x + w - 13, x + w - 16, x + w - 19, x + w - 16},
                new double[]{y + 10, y + 14, y + 10, y + 7}, 4);
        gc.setStroke(Color.web("#57231f"));
        gc.setLineWidth(2.0);
        gc.strokeLine(x + w / 2.0, y + 22, x + w / 2.0, y + 31);
    }

    private void drawDragonSide(Color primary, Color accent, double anim) {
        double flap = Math.sin(anim) * 3.0;
        gc.setFill(Color.web("#57231f"));
        gc.fillPolygon(new double[]{7, 14, 20, 16, 9}, new double[]{15, 3 - flap, 11, 18, 23}, 5);
        gc.setFill(primary);
        gc.fillOval(7, 13, 17, 11);
        gc.fillOval(20, 8, 11, 11);
        gc.fillPolygon(new double[]{26, 32, 30, 26}, new double[]{13, 14, 18, 18}, 4);
        gc.setFill(accent);
        gc.fillOval(28, 11, 2.5, 2.5);
        gc.setStroke(Color.web("#57231f"));
        gc.setLineWidth(2.0);
        gc.strokeLine(8, 18, 1, 26);
        gc.strokeLine(11, 22, 10, 28);
        gc.strokeLine(20, 22, 22, 28);
        gc.strokeLine(23, 18, 28, 23);
    }

    // 6. PAINÉIS OVERHEAD DE TELEMETRIA INDIVIDUAL
    // ==========================================================================
    /**
     * Desenha o cartão de telemetria flutuante vinculado ao inimigo conforme o modo {@link #hudDetailLevel}.
     * No modo completo, inclui detecção de colisão com a barra superior de 34 px e grampeamento de
     * margens (viewport clamping) para manter todas as métricas 100% legíveis mesmo nos cantos do mapa.
     *
     * @param enemy Entidade de IA cuja telemetria será exibida.
     */
    private void drawEnemyOverheadHUD(Enemy enemy) {
        if (hudDetailLevel == 2) return; // Modo oculto suprime completamente os painéis locais

        double ex = enemy.getX();
        double ey = enemy.getY();
        double centerX = ex + enemy.getWidth() / 2.0;

        if (hudDetailLevel == 0) {
            // MODO COMPLETO: Caixa analítica com 4 linhas (Estado, Desempenho A*, F=G+H e Física de Terreno)
            double boxW = 200.0;
            double boxH = 58.0;
            double boxX = centerX - boxW / 2.0;

            // Posicionamento inteligente: prefere acima da cabeça; porém, se invadir a zona do cabeçalho
            // global (y < 38 px), inverte automaticamente o cartão para baixo do sprite
            double boxY = ey - boxH - 8.0;
            if (boxY < 38.0) {
                boxY = ey + enemy.getHeight() + 8.0;
            }

            // Clamping rígido dentro da área lógica útil (800x600) com margem de segurança de 6 px
            boxX = Math.max(6, Math.min(GameApplication.WIDTH - boxW - 6, boxX));
            boxY = Math.min(GameApplication.HEIGHT - boxH - 6, boxY);

            // Cartão translúcido escuro com borda colorida na identidade do arquétipo
            gc.setFill(Color.web("#0b090a", 0.90));
            gc.fillRoundRect(boxX, boxY, boxW, boxH, 6, 6);
            gc.setStroke(enemy.getArchetype().getPrimaryColor());
            gc.setLineWidth(1.2);
            gc.strokeRoundRect(boxX, boxY, boxW, boxH, 6, 6);

            gc.setFont(Font.font("Consolas", FontWeight.BOLD, 10));
            gc.setTextAlign(TextAlignment.LEFT);

            // Linha 1: Identificação do Arquétipo e Estado Tático
            gc.setFill(enemy.getArchetype().getAccentColor());
            gc.fillText(String.format("[%s] %s", enemy.getArchetype().getDisplayName(), enemy.getAiState()), boxX + 6, boxY + 13);

            // Linha 2: Latência computacional do A*, contagem de nós avaliados e waypoints restantes
            gc.setFont(Font.font("Consolas", FontWeight.NORMAL, 9));
            gc.setFill(Color.web("#e0e1dd"));
            gc.fillText(String.format("A* Lat: %.2f ms | Nós: %d | Passos: %d",
                    enemy.getAstarLatencyMs(), enemy.getNodesExplored(), enemy.getStepsRemaining()), boxX + 6, boxY + 26);

            // Linha 3: Decomposição matemática da função de avaliação F = G + H
            gc.fillText(String.format("Score Rota F: %d (G:%d + H:%d)",
                    enemy.getPathCost() + enemy.getHeuristicDistance(),
                    enemy.getPathCost(), enemy.getHeuristicDistance()), boxX + 6, boxY + 39);

            // Linha 4: Velocidade instantânea e custo efetivo do solo (destaca em âmbar quando desacelerado)
            Color statusColor = enemy.getCurrentSlowPercent() > 0 ? Color.web("#ffb703") : Color.web("#52b788");
            gc.setFill(statusColor);
            gc.fillText(String.format("Vel: %.0f px/s | %s (Custo:%d)",
                    enemy.getCurrentSpeed(), enemy.getCurrentTerrainName(), enemy.getCurrentTerrainCost()), boxX + 6, boxY + 52);

        } else if (hudDetailLevel == 1) {
            // MODO COMPACTO: Etiqueta resumida exibindo apenas o nome do agente e a latência do último A*
            double badgeW = 120.0;
            double badgeH = 20.0;
            double badgeX = centerX - badgeW / 2.0;
            double badgeY = ey - badgeH - 6.0;

            gc.setFill(Color.web("#0b090a", 0.85));
            gc.fillRoundRect(badgeX, badgeY, badgeW, badgeH, 4, 4);
            gc.setStroke(enemy.getArchetype().getPrimaryColor());
            gc.setLineWidth(1.0);
            gc.strokeRoundRect(badgeX, badgeY, badgeW, badgeH, 4, 4);

            gc.setFont(Font.font("Consolas", FontWeight.BOLD, 9));
            gc.setTextAlign(TextAlignment.CENTER);
            gc.setFill(Color.WHITE);
            gc.fillText(String.format("%s | A*:%.2fms", enemy.getArchetype().getDisplayName(), enemy.getAstarLatencyMs()),
                    centerX, badgeY + 14);
        }
    }

    /**
     * Renderiza o painel de telemetria física acima (ou abaixo, próximo ao topo) do protagonista,
     * evidenciando em tempo real o terreno pisado, seu peso e o efeito resultante na velocidade.
     *
     * @param player Entidade do jogador.
     */
    private void drawPlayerOverheadHUD(Player player) {
        if (hudDetailLevel == 2) return;

        double px = player.getX();
        double py = player.getY();
        double centerX = px + player.getWidth() / 2.0;

        double boxW = 190.0;
        double boxH = 46.0;
        double boxX = centerX - boxW / 2.0;
        // Evita sobreposição com o cabeçalho superior global invertendo para baixo da hitbox
        double boxY = py - boxH - 8.0;
        if (boxY < 38.0) {
            boxY = py + player.getHeight() + 8.0;
        }

        // Restringe horizontal e verticalmente dentro das margens visíveis da tela
        boxX = Math.max(6, Math.min(GameApplication.WIDTH - boxW - 6, boxX));
        boxY = Math.min(GameApplication.HEIGHT - boxH - 6, boxY);

        gc.setFill(Color.web("#0b090a", 0.88));
        gc.fillRoundRect(boxX, boxY, boxW, boxH, 6, 6);
        gc.setStroke(Color.web("#ffd166"));
        gc.setLineWidth(1.2);
        gc.strokeRoundRect(boxX, boxY, boxW, boxH, 6, 6);

        gc.setFont(Font.font("Consolas", FontWeight.BOLD, 10));
        gc.setTextAlign(TextAlignment.LEFT);

        // Linha 1: Rótulo identificador do protagonista em dourado
        gc.setFill(Color.web("#ffd166"));
        gc.fillText("[GUERREIRO] - JOGADOR", boxX + 6, boxY + 13);

        // Linha 2: Material e peso nominal A* da célula sob o centro do jogador
        gc.setFont(Font.font("Consolas", FontWeight.NORMAL, 9));
        gc.setFill(Color.web("#e0e1dd"));
        gc.fillText(String.format("Terreno: %s (Custo:%d)",
                player.getCurrentTerrainName(), player.getCurrentTerrainCost()), boxX + 6, boxY + 26);

        // Linha 3: Comparação entre velocidade instantânea vs. nominal e etiqueta de efeito físico
        Color speedColor = player.getCurrentSlowPercent() > 0 ? Color.web("#e63946") : Color.web("#52b788");
        gc.setFill(speedColor);
        gc.fillText(String.format("Vel: %.0f/%.0f px/s | %s",
                player.getCurrentSpeed(), player.getBaseSpeed(), player.getStatusEffect()), boxX + 6, boxY + 39);
    }

    // ==========================================================================
    // 7. BARRA SUPERIOR DE TELEMETRIA GLOBAL E NOTIFICAÇÕES
    // ==========================================================================
    /**
     * Renderiza o painel fixo no topo ({@code 800 x 34 px}) com identificação do projeto e bioma,
     * taxa instantânea de quadros por segundo (FPS), passo temporal ({@code deltaTime}), atalhos de teclado
     * e o toast de notificação temporário centralizado logo abaixo do cabeçalho.
     *
     * @param world     Mundo ativo fornecendo mapa, lista de inimigos e notificação pendente.
     * @param deltaTime Intervalo do quadro em segundos (protegido contra divisão por zero).
     */
    private void drawGlobalTelemetryHeader(GameWorld world, double deltaTime) {
        // Fundo escuro semitransparente de 34 px ao longo de toda a largura superior
        gc.setFill(Color.web("#050505", 0.90));
        gc.fillRect(0, 0, GameApplication.WIDTH, 34);

        // Filete separador inferior delimitando a área de instrumentação
        gc.setStroke(Color.web("#2b2d42"));
        gc.setLineWidth(1.0);
        gc.strokeLine(0, 34, GameApplication.WIDTH, 34);

        gc.setFont(Font.font("Consolas", FontWeight.BOLD, 11));
        gc.setTextAlign(TextAlignment.LEFT);

        // Coluna esquerda: título do sistema e bioma em execução
        gc.setFill(Color.web("#d8b4c8"));
        gc.fillText("SENTINELA MEDIEVAL", 12, 16);

        gc.setFont(Font.font("Consolas", FontWeight.NORMAL, 10));
        gc.setFill(Color.web("#a8dadc"));
        gc.fillText(String.format("MAPA: %s", world.getTileMap().getCurrentMapType().getTitle().toUpperCase()), 12, 28);

        // Coluna central: FPS protegido contra divisão por zero caso deltaTime tenda a zero
        int fps = (int) (1.0 / Math.max(0.0001, deltaTime));
        gc.setFill(Color.web("#e0e1dd"));
        gc.fillText(String.format("FPS: %d | Delta: %.3fs | Perseguidores: %d/4",
                fps, deltaTime, world.getEnemies().size()), 260, 20);

        // Coluna direita: referência rápida de comandos interativos
        gc.setFill(Color.web("#ced4da"));
        gc.fillText("[E] Acionar Portão | [H] HUD IA | [T] Trocar Mapa", 520, 20);

        // Faixa flutuante de notificação temporária exibida em transições e acionamentos manuais
        String notification = world.getLastNotification();
        if (notification != null) {
            double notifW = 320;
            double notifH = 22;
            double nx = (GameApplication.WIDTH - notifW) / 2.0;
            double ny = 40;

            gc.setFill(Color.web("#000000", 0.85));
            gc.fillRoundRect(nx, ny, notifW, notifH, 6, 6);
            gc.setStroke(Color.web("#48cae4"));
            gc.setLineWidth(1.0);
            gc.strokeRoundRect(nx, ny, notifW, notifH, 6, 6);

            gc.setFill(Color.web("#48cae4"));
            gc.setFont(Font.font("Consolas", FontWeight.BOLD, 10));
            gc.setTextAlign(TextAlignment.CENTER);
            gc.fillText(notification, GameApplication.WIDTH / 2.0, ny + 15);
        }
    }
}

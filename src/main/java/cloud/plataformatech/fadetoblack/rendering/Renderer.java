package cloud.plataformatech.fadetoblack.rendering;

import cloud.plataformatech.fadetoblack.ai.Node;
import cloud.plataformatech.fadetoblack.app.GameApplication;
import cloud.plataformatech.fadetoblack.entity.Direction;
import cloud.plataformatech.fadetoblack.entity.Enemy;
import cloud.plataformatech.fadetoblack.entity.Fireball;
import cloud.plataformatech.fadetoblack.entity.Player;
import cloud.plataformatech.fadetoblack.input.InputManager;
import cloud.plataformatech.fadetoblack.input.InputManager.Action;
import cloud.plataformatech.fadetoblack.world.DynamicObstacle;
import cloud.plataformatech.fadetoblack.world.GameWorld;
import cloud.plataformatech.fadetoblack.world.MapType;
import cloud.plataformatech.fadetoblack.world.Portal;
import cloud.plataformatech.fadetoblack.world.TerrainType;
import cloud.plataformatech.fadetoblack.world.Tile;
import cloud.plataformatech.fadetoblack.world.TileMap;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;

import java.util.List;

/**
 * Motor gráfico e camada de apresentação visual do {@code Project Fade to Black}.
 *
 * <p>Implementa um pipeline de desenho baseado no <b>Algoritmo do Pintor (Z-Order em 7 camadas)</b>
 * sobre {@link GraphicsContext} vetorial do JavaFX:
 * <ol>
 *   <li>Grade de terrenos com texturização procedural (dispensa assets bitmap externos e mantém nitidez em qualquer escala HiDPI);</li>
 *   <li>Portais interdimensionais com vórtices pulsantes;</li>
 *   <li>Obstáculos mecânicos dinâmicos (portões, portas deslizantes e pontes levadiças);</li>
 *   <li>Trajetórias e waypoints numerados calculados pelo algoritmo A*;</li>
 *   <li>Sprites vetoriais estilizados do protagonista e dos três arquétipos de inimigos;</li>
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
    private final GameHud gameHud = new GameHud();
    private final CombatEffects combatEffects = new CombatEffects();
    // Sprites pixel art 4 direções (com fallback para o desenho vetorial se os PNGs não carregarem)
    private final SpriteAtlas sprites = new SpriteAtlas();
    // Janela visível sobre o mundo (vem da câmera do GameWorld); usada para desenhar só o que aparece na tela
    private double viewX = 0.0;
    private double viewY = 0.0;
    // Ciclos de animação: caminhada (idle=0, passo esq.=1, passo dir.=2) e batida de asas / flutuação
    private static final int[] WALK_CYCLE = {1, 0, 2, 0};
    private static final int[] FLAP_CYCLE = {0, 1, 2, 1};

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
        applyLogicalTransform();

        // Limpa integralmente o framebuffer com a cor atmosférica do bioma antes de repintar as camadas
        gc.setFill(world.getTileMap().getCurrentMapType().getAmbientColor());
        gc.fillRect(0, 0, GameApplication.WIDTH, GameApplication.HEIGHT);

        // Câmera: tudo que pertence ao mundo é desenhado deslocado; a HUD global (camada 7) volta ao zero
        viewX = world.getCameraX();
        viewY = world.getCameraY();
        gc.translate(-viewX, -viewY);

        // 1. Camada base: matriz bidimensional de solos e paredes
        drawTileMap(world.getTileMap());

        // 2. Camada de transporte: vórtices arcanos sobre os portais
        drawPortals(world.getTileMap().getPortals());

        // 3. Camada estrutural móvel: portões, portas e pontes levadiças + badges de contagem regressiva
        drawDynamicObstacles(world.getTileMap().getDynamicObstacles());

        // 4. Camada analítica de IA: caminhos A* desenhados abaixo das entidades para não ocultar sprites
        drawAStarPaths(world.getEnemies());

        // 5. Camada de agentes físicos: protagonista seguido pelos três arquétipos inimigos
        drawPlayer(world.getPlayer());
        for (Enemy enemy : world.getEnemies()) {
            drawEnemy(enemy);
        }
        drawFireballs(world.getFireballs());

        combatEffects.render(gc, world, deltaTime);

        // 6. Camada diagnóstica local: painéis overhead desenhados acima dos personagens para leitura legível
        drawPlayerOverheadHUD(world.getPlayer());
        for (Enemy enemy : world.getEnemies()) {
            drawEnemyOverheadHUD(enemy);
        }

        // Volta ao espaço de tela (sem câmera) para a interface fixa
        gc.translate(viewX, viewY);

        // 7. Camada de interface global: vida, fé, bioma, telemetria e notificações
        gameHud.render(gc, world, deltaTime, hudDetailLevel == 0);
    }

    /**
     * Desenha o menu de pausa sobre o estado congelado do jogo.
     */
    public void drawPauseMenu(int selectedIndex) {
        applyLogicalTransform();
        gc.setFill(Color.rgb(0, 0, 0, 0.72));
        gc.fillRect(0, 0, GameApplication.WIDTH, GameApplication.HEIGHT);

        double panelWidth = 360;
        double panelHeight = 330;
        double panelX = (GameApplication.WIDTH - panelWidth) / 2.0;
        double panelY = (GameApplication.HEIGHT - panelHeight) / 2.0;

        gc.setFill(Color.rgb(18, 18, 24, 0.98));
        gc.fillRoundRect(panelX, panelY, panelWidth, panelHeight, 18, 18);
        gc.setStroke(Color.web("#6b7280"));
        gc.setLineWidth(2);
        gc.strokeRoundRect(panelX, panelY, panelWidth, panelHeight, 18, 18);

        gc.setFill(Color.web("#f4f4f5"));
        gc.setFont(Font.font("SansSerif", FontWeight.EXTRA_BOLD, 30));
        gc.setTextAlign(TextAlignment.CENTER);
        gc.fillText("JOGO PAUSADO", GameApplication.WIDTH / 2.0, panelY + 55);

        gc.setStroke(Color.web("#a78bfa", 0.7));
        gc.setLineWidth(2);
        gc.strokeLine(panelX + 45, panelY + 75, panelX + panelWidth - 45, panelY + 75);

        String[] options = {"Continuar", "Novo jogo", "Configurações", "Sair"};
        double firstY = panelY + 125;
        for (int i = 0; i < options.length; i++) {
            double y = firstY + i * 46;
            boolean selected = i == selectedIndex;

            gc.setFill(selected ? Color.web("#7c3aed") : Color.rgb(39, 39, 45));
            gc.fillRoundRect(panelX + 45, y - 28, panelWidth - 90, 38, 8, 8);

            gc.setFill(selected ? Color.WHITE : Color.web("#d4d4d8"));
            gc.setFont(Font.font("SansSerif", FontWeight.BOLD, 17));
            gc.fillText(options[i], GameApplication.WIDTH / 2.0, y);
        }

        gc.setFill(Color.web("#a1a1aa"));
        gc.setFont(Font.font("SansSerif", FontWeight.NORMAL, 12));
        gc.fillText("[↑/↓] Navegar   [Enter] Selecionar   [Esc] Voltar", GameApplication.WIDTH / 2.0, panelY + panelHeight - 22);
    }

    /**
     * Desenha o menu inicial ou a tela de controles sobre o cenário.
     */
    public void drawMainMenu(int selectedIndex, boolean showingControls) {
        applyLogicalTransform();
        gc.setFill(Color.rgb(0, 0, 0, 0.78));
        gc.fillRect(0, 0, GameApplication.WIDTH, GameApplication.HEIGHT);

        double panelWidth = 480;
        double panelHeight = 450;
        double panelX = (GameApplication.WIDTH - panelWidth) / 2.0;
        double panelY = (GameApplication.HEIGHT - panelHeight) / 2.0;

        gc.setFill(Color.rgb(18, 18, 24, 0.98));
        gc.fillRoundRect(panelX, panelY, panelWidth, panelHeight, 20, 20);
        gc.setStroke(Color.web("#6b7280"));
        gc.setLineWidth(2);
        gc.strokeRoundRect(panelX, panelY, panelWidth, panelHeight, 20, 20);

        gc.setTextAlign(TextAlignment.CENTER);
        gc.setFill(Color.web("#a78bfa"));
        gc.setFont(Font.font("SansSerif", FontWeight.EXTRA_BOLD, 16));
        gc.fillText("PROJECT", GameApplication.WIDTH / 2.0, panelY + 53);

        gc.setFill(Color.web("#f4f4f5"));
        gc.setFont(Font.font("SansSerif", FontWeight.EXTRA_BOLD, 42));
        gc.fillText("SENTINELA", GameApplication.WIDTH / 2.0, panelY + 101);

        gc.setFill(Color.web("#a1a1aa"));
        gc.setFont(Font.font("SansSerif", FontWeight.NORMAL, 13));
        gc.fillText("EXPLORE. SOBREVIVA. ENCONTRE A SAÍDA.", GameApplication.WIDTH / 2.0, panelY + 129);

        gc.setStroke(Color.web("#a78bfa", 0.7));
        gc.setLineWidth(2);
        gc.strokeLine(panelX + 55, panelY + 151, panelX + panelWidth - 55, panelY + 151);

        if (showingControls) {
            gc.setFill(Color.web("#f4f4f5"));
            gc.setFont(Font.font("SansSerif", FontWeight.BOLD, 22));
            gc.fillText("CONTROLES", GameApplication.WIDTH / 2.0, panelY + 195);

            String[] controls = {
                "W, A, S, D ou Setas  -  Movimentar",
                "Espaço  -  Acionar mecanismos",
                "Mouse esquerdo  -  Ataque corpo a corpo",
                "Q  -  Cura  |  E  -  Raio de Luz",
                "H  -  Alternar telemetria",
                "T  -  Trocar de bioma",
                "Esc  -  Pausar o jogo"
            };
            gc.setFill(Color.web("#d4d4d8"));
            gc.setFont(Font.font("SansSerif", FontWeight.NORMAL, 16));
            for (int i = 0; i < controls.length; i++) {
                gc.fillText(controls[i], GameApplication.WIDTH / 2.0, panelY + 239 + i * 36);
            }

            gc.setFill(Color.web("#a1a1aa"));
            gc.setFont(Font.font("SansSerif", FontWeight.NORMAL, 12));
            gc.fillText("[Enter] ou [Esc] Voltar", GameApplication.WIDTH / 2.0, panelY + panelHeight - 22);
            return;
        }

        String[] options = {"Iniciar jogo", "Controles", "Sair"};
        double firstY = panelY + 218;
        for (int i = 0; i < options.length; i++) {
            double y = firstY + i * 54;
            boolean selected = i == selectedIndex;

            gc.setFill(selected ? Color.web("#7c3aed") : Color.rgb(39, 39, 45));
            gc.fillRoundRect(panelX + 90, y - 28, panelWidth - 180, 40, 8, 8);

            gc.setFill(selected ? Color.WHITE : Color.web("#d4d4d8"));
            gc.setFont(Font.font("SansSerif", FontWeight.BOLD, 18));
            gc.fillText(options[i], GameApplication.WIDTH / 2.0, y);
        }

        gc.setFill(Color.web("#a1a1aa"));
        gc.setFont(Font.font("SansSerif", FontWeight.NORMAL, 12));
        gc.fillText("[↑/↓] Navegar   [Enter] Selecionar", GameApplication.WIDTH / 2.0, panelY + panelHeight - 22);
    }

    public void drawThemedMainMenu(int selectedIndex, InputManager input) {
        applyLogicalTransform();
        drawMenuBackdrop();
        drawArcaneGate();
        drawMenuPanel(40, 54, 390, 492);

        gc.setTextAlign(TextAlignment.LEFT);
        gc.setFill(Color.web("#d1a85b"));
        gc.setFont(Font.font("Serif", FontWeight.BOLD, 12));
        gc.fillText("AS CRÔNICAS DA ÚLTIMA VIGÍLIA", 72, 94);
        gc.setFill(Color.web("#f4f4f5"));
        gc.setFont(Font.font("Serif", FontWeight.EXTRA_BOLD, 43));
        gc.fillText("SENTINELA", 68, 151);
        gc.setFill(Color.web("#d1a85b"));
        gc.setFont(Font.font("Serif", FontWeight.BOLD, 14));
        gc.fillText("PALADINO  •  BÁRBARO", 72, 180);

        drawMenuDivider(72, 201, 397);
        gc.setFill(Color.web("#d4d4d8"));
        gc.setFont(Font.font("SansSerif", FontWeight.NORMAL, 13));
        gc.fillText("Quando a noite cobrir os velhos reinos,", 72, 226);
        gc.fillText("a coragem será a última muralha.", 72, 246);

        String[] options = {"Iniciar jornada", "Configurações", "Sair"};
        for (int i = 0; i < options.length; i++) {
            drawMenuButton(MenuLayout.MAIN.x(), MenuLayout.MAIN.firstBaseline() + i * MenuLayout.MAIN.step(),
                    MenuLayout.MAIN.width(), MenuLayout.MAIN.height(), options[i], i == selectedIndex);
        }

        gc.setFill(Color.web("#a1a1aa"));
        gc.setFont(Font.font("SansSerif", FontWeight.NORMAL, 11));
        gc.fillText("Mover: " + input.getBinding(Action.MOVE_UP).getName() + "/"
                + input.getBinding(Action.MOVE_LEFT).getName() + "/"
                + input.getBinding(Action.MOVE_DOWN).getName() + "/"
                + input.getBinding(Action.MOVE_RIGHT).getName(), 72, 488);
        gc.fillText("Interagir: " + input.getBinding(Action.INTERACT).getName()
                + "   •   Pausar: " + input.getBinding(Action.PAUSE).getName(), 72, 505);
        gc.setFill(Color.web("#d1a85b"));
        gc.fillPolygon(new double[]{72, 76, 80, 76}, new double[]{518, 514, 518, 522}, 4);
        gc.setFill(Color.web("#a1a1aa"));
        gc.fillText("MASMORRA  /  FLORESTA  /  PICO NEVADO", 88, 522);

        gc.setTextAlign(TextAlignment.CENTER);
        gc.setFill(Color.web("#f0d7a0"));
        gc.setFont(Font.font("SansSerif", FontWeight.BOLD, 12));
        gc.fillText("A VIGÍLIA DOS TRÊS REINOS", 611, 476);
        gc.setFill(Color.web("#a1a1aa"));
        gc.setFont(Font.font("SansSerif", FontWeight.NORMAL, 11));
        gc.fillText("Uma rota. Três destinos. Nenhum seguro.", 611, 496);
        gc.fillText("Mouse: ataque  •  Q: cura  •  E: Raio de Luz", 611, 518);
        gc.fillText("↑  ↓  NAVEGAR         ENTER  CONFIRMAR   •   OU USE O MOUSE", 611, 548);
    }

    /**
     * Tela de game over desenhada sobre o último quadro do jogo: o cenário escurece em vermelho e, depois de
     * um instante, surge o painel com "Tentar novamente" e "Sair".
     *
     * @param selectedIndex Opção destacada (0 = Tentar novamente, 1 = Sair).
     * @param elapsed       Segundos desde a morte (controla o fade-in).
     */
    public void drawGameOver(int selectedIndex, double elapsed) {
        applyLogicalTransform();

        // Escurece o cenário congelado com um véu vermelho-sangue que vai ficando mais denso
        double veil = Math.min(0.88, elapsed * 1.1);
        gc.setFill(Color.rgb(26, 0, 6, veil));
        gc.fillRect(0, 0, GameApplication.WIDTH, GameApplication.HEIGHT);

        // O painel aparece com fade-in depois de meio segundo
        double fade = Math.max(0.0, Math.min(1.0, (elapsed - 0.5) * 2.5));
        if (fade <= 0.0) {
            return;
        }
        gc.setGlobalAlpha(fade);

        double panelX = 190;
        double panelWidth = 420;
        drawMenuPanel(panelX, 130, panelWidth, 340);

        gc.setTextAlign(TextAlignment.CENTER);
        gc.setFill(Color.web("#d1a85b"));
        gc.setFont(Font.font("Serif", FontWeight.BOLD, 12));
        gc.fillText("SENTINELA  /  FIM DA JORNADA", 400, 170);
        drawFittedCenteredText("VOCÊ MORREU", 400, 222, "Serif", FontWeight.EXTRA_BOLD, 44, 24,
                panelWidth - 48, Color.web("#c1121f"));
        gc.setTextAlign(TextAlignment.CENTER);
        gc.setFill(Color.web("#a1a1aa"));
        gc.setFont(Font.font("SansSerif", FontWeight.NORMAL, 13));
        gc.fillText("O Paladino tombou e a Luz se apagou nas trevas.", 400, 250);
        drawMenuDivider(panelX + 38, 268, panelX + panelWidth - 38);

        String[] options = {"Tentar novamente", "Sair"};
        for (int i = 0; i < options.length; i++) {
            drawMenuButton(MenuLayout.GAME_OVER.x(),
                    MenuLayout.GAME_OVER.firstBaseline() + i * MenuLayout.GAME_OVER.step(),
                    MenuLayout.GAME_OVER.width(), MenuLayout.GAME_OVER.height(),
                    options[i], i == selectedIndex);
        }

        gc.setTextAlign(TextAlignment.CENTER);
        gc.setFill(Color.web("#a1a1aa"));
        gc.setFont(Font.font("SansSerif", FontWeight.NORMAL, 12));
        gc.fillText("[↑/↓] Navegar   •   [Enter] Selecionar   •   ou use o mouse", 400, 440);

        gc.setGlobalAlpha(1.0);
    }

    public void drawThemedPauseMenu(int selectedIndex) {
        applyLogicalTransform();
        gc.setFill(Color.rgb(4, 5, 10, 0.78));
        gc.fillRect(0, 0, GameApplication.WIDTH, GameApplication.HEIGHT);
        double panelX = 190;
        double panelWidth = 420;
        drawMenuPanel(panelX, 92, panelWidth, 416);
        gc.setTextAlign(TextAlignment.CENTER);
        gc.setFill(Color.web("#d1a85b"));
        gc.setFont(Font.font("Serif", FontWeight.BOLD, 12));
        gc.fillText("SENTINELA  /  JOGO EM PAUSA", 400, 137);
        drawFittedCenteredText("JORNADA EM PAUSA", 400, 178, "Serif",
                FontWeight.EXTRA_BOLD, 30, 20, panelWidth - 48, Color.web("#f4f4f5"));
        drawMenuDivider(panelX + 38, 199, panelX + panelWidth - 38);

        String[] options = {"Continuar", "Novo jogo", "Configurações", "Menu inicial", "Sair"};
        for (int i = 0; i < options.length; i++) {
            drawMenuButton(MenuLayout.PAUSE.x(), MenuLayout.PAUSE.firstBaseline() + i * MenuLayout.PAUSE.step(),
                    MenuLayout.PAUSE.width(), MenuLayout.PAUSE.height(), options[i], i == selectedIndex);
        }
        gc.setFill(Color.web("#a1a1aa"));
        gc.setFont(Font.font("SansSerif", FontWeight.NORMAL, 12));
        gc.fillText("[↑/↓] Navegar   •   [Enter] Selecionar   •   ou use o mouse", 400, 476);
        gc.fillText("[Esc] Continuar", 400, 493);
    }

    public void drawSettingsMenu(InputManager input, int selectedIndex, boolean awaitingBinding,
                                 String message, boolean fromPause, int hudDetailLevel) {
        applyLogicalTransform();
        if (fromPause) {
            gc.setFill(Color.rgb(4, 5, 10, 0.86));
            gc.fillRect(0, 0, GameApplication.WIDTH, GameApplication.HEIGHT);
        } else {
            drawMenuBackdrop();
        }
        drawMenuPanel(42, 30, 716, 540);
        gc.setTextAlign(TextAlignment.CENTER);
        gc.setFill(Color.web("#d1a85b"));
        gc.setFont(Font.font("Serif", FontWeight.BOLD, 12));
        gc.fillText(fromPause ? "SENTINELA  /  AJUSTES DA JORNADA" : "SENTINELA  /  AJUSTES", 400, 70);
        gc.setFill(Color.web("#f4f4f5"));
        gc.setFont(Font.font("SansSerif", FontWeight.EXTRA_BOLD, 28));
        gc.fillText("CONFIGURAÇÕES", 400, 105);
        gc.setFill(Color.web("#a1a1aa"));
        gc.setFont(Font.font("SansSerif", FontWeight.NORMAL, 12));
        gc.fillText("Selecione uma ação e pressione Enter para escolher outra tecla.", 400, 128);

        Action[] actions = Action.values();
        for (int i = 0; i < actions.length; i++) {
            boolean selected = selectedIndex == i;
            drawSettingsRow(MenuLayout.SETTINGS.x(), MenuLayout.SETTINGS.firstBaseline() + i * MenuLayout.SETTINGS.step(),
                    MenuLayout.SETTINGS.width(), MenuLayout.SETTINGS.height(), actions[i].getLabel(),
                    awaitingBinding && selected ? "PRESSIONE UMA TECLA..." : input.getBinding(actions[i]).getName(),
                    selected);
        }

        String[] hudModes = {"Completa", "Compacta", "Oculta"};
        drawSettingsRow(MenuLayout.SETTINGS.x(), MenuLayout.SETTINGS.firstBaseline() + actions.length * MenuLayout.SETTINGS.step(),
                MenuLayout.SETTINGS.width(), MenuLayout.SETTINGS.height(),
                "Detalhe da telemetria", hudModes[hudDetailLevel], selectedIndex == actions.length);
        drawSettingsRow(MenuLayout.SETTINGS.x(), MenuLayout.SETTINGS.firstBaseline() + (actions.length + 1) * MenuLayout.SETTINGS.step(),
                MenuLayout.SETTINGS.width(), MenuLayout.SETTINGS.height(),
                "Voltar", fromPause ? "Retornar à pausa" : "Voltar ao menu", selectedIndex == actions.length + 1);

        gc.setFill(message.isEmpty() ? Color.web("#71717a") : Color.web("#fbbf24"));
        gc.setFont(Font.font("SansSerif", FontWeight.BOLD, 11));
        gc.fillText(message.isEmpty() ? "Esc cancela a captura de tecla ou retorna." : message, 400, 526);
        gc.setFill(Color.web("#a1a1aa"));
        gc.setFont(Font.font("SansSerif", FontWeight.NORMAL, 11));
        gc.fillText("[↑/↓] Navegar     [Enter] Alterar / Selecionar     [Esc] Voltar", 400, 550);
    }

    public int getHudDetailLevel() {
        return hudDetailLevel;
    }

    private void applyLogicalTransform() {
        double scaleX = gc.getCanvas().getWidth() / GameApplication.WIDTH;
        double scaleY = gc.getCanvas().getHeight() / GameApplication.HEIGHT;
        gc.setTransform(scaleX, 0, 0, scaleY, 0, 0);
    }

    private void drawMenuBackdrop() {
        gc.setFill(new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#100e0b")), new Stop(0.55, Color.web("#201811")),
                new Stop(1, Color.web("#090807"))));
        gc.fillRect(0, 0, GameApplication.WIDTH, GameApplication.HEIGHT);
        gc.setFill(new RadialGradient(0, 0, 0.76, 0.44, 0.38, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#9b4b1f", 0.2)), new Stop(0.52, Color.web("#38251a", 0.15)),
                new Stop(1, Color.TRANSPARENT)));
        gc.fillRect(365, 0, 435, 560);

        gc.setStroke(Color.web("#d8c49a", 0.08));
        gc.setLineWidth(1);
        for (int row = 0; row < 15; row++) {
            double y = row * 42;
            gc.strokeLine(0, y, GameApplication.WIDTH, y);
            int offset = row % 2 == 0 ? 0 : 44;
            for (int x = offset; x <= GameApplication.WIDTH; x += 88) {
                gc.strokeLine(x, y, x, y + 42);
            }
        }
        for (int i = 0; i < 24; i++) {
            double x = (i * 149 + 37) % GameApplication.WIDTH;
            double y = (i * 97 + 23) % GameApplication.HEIGHT;
            gc.setFill(Color.web(i % 3 == 0 ? "#e4b45c" : "#e4e4e7", i % 3 == 0 ? 0.32 : 0.12));
            gc.fillOval(x, y, i % 3 == 0 ? 2 : 1.3, i % 3 == 0 ? 2 : 1.3);
        }

        gc.setFill(Color.web("#070910", 0.82));
        gc.fillPolygon(new double[]{0, 0, 197, 264, 325, 424, 0},
                new double[]{404, 600, 600, 500, 600, 600, 600}, 7);
        gc.fillPolygon(new double[]{800, 800, 689, 631, 574, 518, 800},
                new double[]{352, 600, 600, 518, 600, 600, 600}, 7);
        gc.setStroke(Color.web("#c29b55", 0.22));
        gc.strokeLine(0, 404, 197, 600);
        gc.strokeLine(800, 352, 689, 600);

        drawTorch(28, 230);
        drawTorch(772, 230);

        gc.setStroke(Color.web("#d1a85b", 0.42));
        gc.setLineWidth(1.2);
        gc.strokeRect(12, 12, 776, 576);
        gc.setFill(Color.web("#d1a85b"));
        for (double[] corner : new double[][]{{12, 12}, {780, 12}, {12, 580}, {780, 580}}) {
            gc.fillOval(corner[0] - 2, corner[1] - 2, 4, 4);
        }
    }

    private void drawTorch(double x, double y) {
        gc.setStroke(Color.web("#79603d", 0.78));
        gc.setLineWidth(4);
        gc.strokeLine(x, y, x, y + 28);
        gc.setFill(new RadialGradient(0, 0, x / GameApplication.WIDTH, y / GameApplication.HEIGHT,
                0.13, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#ffd27a", 0.42)), new Stop(1, Color.TRANSPARENT)));
        gc.fillOval(x - 45, y - 45, 90, 90);
        gc.setFill(Color.web("#f5b64c", 0.9));
        gc.fillPolygon(new double[]{x - 5, x - 7, x - 2, x + 1, x + 6, x + 4},
                new double[]{y + 3, y - 4, y - 12, y - 5, y - 10, y + 3}, 6);
        gc.setFill(Color.web("#fff0b5", 0.85));
        gc.fillOval(x - 2, y - 4, 4, 8);
    }

    private void drawArcaneGate() {
        gc.setFill(new RadialGradient(0, 0, 0.76, 0.47, 0.4, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#b65d28", 0.24)), new Stop(0.58, Color.web("#60341f", 0.2)),
                new Stop(1, Color.TRANSPARENT)));
        gc.fillOval(430, 98, 370, 390);

        gc.setFill(Color.web("#100e0b"));
        gc.fillPolygon(new double[]{476, 490, 490, 512, 530, 548, 548, 698, 698, 718, 738, 738, 752, 752},
                new double[]{441, 441, 190, 166, 192, 192, 150, 150, 192, 192, 166, 190, 190, 441}, 14);
        gc.setFill(Color.web("#28231c"));
        gc.fillRect(488, 172, 44, 272);
        gc.fillRect(696, 172, 44, 272);
        gc.fillPolygon(new double[]{520, 541, 541, 560, 588, 636, 665, 687, 687, 708, 708, 500},
                new double[]{256, 221, 193, 176, 162, 162, 176, 193, 221, 256, 441, 441}, 12);

        gc.setStroke(Color.web("#a77d42", 0.72));
        gc.setLineWidth(2);
        gc.strokePolygon(new double[]{476, 490, 490, 512, 530, 548, 548, 698, 698, 718, 738, 738, 752, 752},
                new double[]{441, 441, 190, 166, 192, 192, 150, 150, 192, 192, 166, 190, 190, 441}, 14);
        for (int y = 205; y < 420; y += 48) {
            gc.strokeLine(493, y, 526, y);
            gc.strokeLine(703, y, 735, y);
        }

        gc.setFill(new RadialGradient(0, 0, 0.52, 0.56, 0.62, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#e2a04b", 0.42)), new Stop(0.42, Color.web("#a94920", 0.3)),
                new Stop(1, Color.web("#120d0b", 0.96))));
        gc.fillOval(550, 196, 140, 245);
        gc.setStroke(Color.web("#d1a85b", 0.64));
        gc.setLineWidth(2);
        gc.strokeArc(541, 178, 158, 280, 0, 180, javafx.scene.shape.ArcType.OPEN);

        drawAdventurer(584, 290, false);
        drawAdventurer(640, 308, true);

        gc.setFill(Color.web("#0b0908"));
        gc.fillPolygon(new double[]{474, 474, 528, 548, 566, 675, 695, 752, 752, 474},
                new double[]{444, 414, 406, 430, 420, 420, 406, 414, 444, 444}, 10);
        gc.setStroke(Color.web("#a77d42", 0.5));
        gc.setLineWidth(1);
        gc.strokeLine(474, 414, 528, 406);
        gc.strokeLine(695, 406, 752, 414);
    }

    private void drawAdventurer(double centerX, double baseY, boolean barbarian) {
        Color armor = barbarian ? Color.web("#49352b") : Color.web("#555b5a");
        Color trim = barbarian ? Color.web("#9b5836") : Color.web("#c3a15c");
        double scale = barbarian ? 1.08 : 1.0;
        double headY = baseY - 112 * scale;
        gc.setFill(Color.web("#090908", 0.78));
        gc.fillOval(centerX - 20 * scale, baseY - 19, 40 * scale, 12);

        if (barbarian) {
            gc.setFill(Color.web("#17100c"));
            gc.fillPolygon(new double[]{centerX - 13, centerX - 28, centerX - 22, centerX - 9,
                    centerX, centerX + 10, centerX + 24, centerX + 29, centerX + 13},
                    new double[]{headY + 9, headY - 8, headY - 27, headY - 18, headY - 31,
                            headY - 18, headY - 25, headY - 4, headY + 11}, 9);
        }
        gc.setFill(armor);
        gc.fillPolygon(new double[]{centerX - 9 * scale, centerX + 9 * scale,
                centerX + 21 * scale, centerX + 16 * scale, centerX + 14 * scale,
                centerX - 14 * scale, centerX - 16 * scale, centerX - 21 * scale},
                new double[]{headY + 14 * scale, headY + 14 * scale, baseY - 54 * scale,
                        baseY - 20, baseY - 14, baseY - 14, baseY - 20, baseY - 54 * scale}, 8);
        gc.setFill(Color.web("#171513"));
        gc.fillOval(centerX - 7 * scale, headY - 1 * scale, 14 * scale, 18 * scale);
        gc.setFill(trim);
        gc.fillOval(centerX - 2 * scale, headY + 7 * scale, 4 * scale, 4 * scale);

        gc.setFill(armor);
        gc.fillPolygon(new double[]{centerX - 16 * scale, centerX - 27 * scale,
                centerX - 32 * scale, centerX - 24 * scale, centerX - 17 * scale},
                new double[]{headY + 24 * scale, headY + 31 * scale, baseY - 38 * scale,
                        baseY - 34 * scale, baseY - 49 * scale}, 5);
        gc.fillPolygon(new double[]{centerX + 16 * scale, centerX + 27 * scale,
                centerX + 32 * scale, centerX + 24 * scale, centerX + 17 * scale},
                new double[]{headY + 24 * scale, headY + 31 * scale, baseY - 38 * scale,
                        baseY - 34 * scale, baseY - 49 * scale}, 5);

        if (barbarian) {
            gc.setStroke(Color.web("#9b8d78"));
            gc.setLineWidth(3);
            gc.strokeLine(centerX + 28, headY + 30, centerX + 37, baseY - 1);
            gc.setFill(Color.web("#756752"));
            gc.fillPolygon(new double[]{centerX + 31, centerX + 43, centerX + 40,
                    centerX + 34, centerX + 27},
                    new double[]{headY + 31, headY + 35, headY + 50, headY + 55, headY + 45}, 5);
        } else {
            gc.setStroke(Color.web("#9b9b8b"));
            gc.setLineWidth(2.5);
            gc.strokeLine(centerX + 27, headY + 30, centerX + 30, baseY + 5);
            gc.setFill(Color.web("#9b9b8b"));
            gc.fillPolygon(new double[]{centerX + 23, centerX + 37, centerX + 30},
                    new double[]{headY + 36, headY + 36, headY + 12}, 3);
            gc.setFill(Color.web("#6d3025"));
            gc.fillPolygon(new double[]{centerX - 32, centerX - 46, centerX - 47,
                    centerX - 36, centerX - 27},
                    new double[]{baseY - 51, baseY - 46, baseY - 20, baseY - 14, baseY - 30}, 5);
            gc.setStroke(trim);
            gc.setLineWidth(1.5);
            gc.strokeLine(centerX - 38, baseY - 43, centerX - 36, baseY - 24);
        }
    }

    private void drawMenuPanel(double x, double y, double width, double height) {
        gc.setFill(Color.web("#100e0b", 0.96));
        gc.fillRect(x, y, width, height);
        gc.setStroke(Color.web("#b08a4e", 0.68));
        gc.setLineWidth(1.2);
        gc.strokeRect(x, y, width, height);
        gc.setStroke(Color.web("#d6bd85", 0.24));
        gc.strokeRect(x + 6, y + 6, width - 12, height - 12);
        gc.setFill(Color.web("#d1a85b"));
        double[][] corners = {{x + 12, y + 12}, {x + width - 16, y + 12},
                {x + 12, y + height - 16}, {x + width - 16, y + height - 16}};
        for (double[] corner : corners) {
            gc.fillPolygon(new double[]{corner[0], corner[0] + 8, corner[0]},
                    new double[]{corner[1], corner[1], corner[1] + 8}, 3);
        }
    }

    private void drawMenuDivider(double x1, double y, double x2) {
        gc.setStroke(Color.web("#b08a4e", 0.62));
        gc.setLineWidth(1);
        gc.strokeLine(x1, y, x2, y);
        gc.setFill(Color.web("#d1a85b"));
        gc.fillOval(x1 - 2, y - 2, 4, 4);
        gc.fillOval(x2 - 2, y - 2, 4, 4);
    }

    private void drawFittedCenteredText(String value, double centerX, double baseline,
                                        String family, FontWeight weight, double maxSize,
                                        double minSize, double maxWidth, Color color) {
        double size = maxSize;
        Font font = Font.font(family, weight, size);
        Text measure = new Text(value);
        measure.setFont(font);
        while (measure.getLayoutBounds().getWidth() > maxWidth && size > minSize) {
            size -= 1;
            font = Font.font(family, weight, size);
            measure.setFont(font);
        }
        gc.setTextAlign(TextAlignment.CENTER);
        gc.setFill(color);
        gc.setFont(font);
        gc.fillText(value, centerX, baseline);
    }

    private void drawMenuButton(double x, double baseline, double width, double height,
                                String label, boolean selected) {
        double y = baseline - height / 2.0;
        gc.setFill(selected ? Color.web("#59391b", 0.94) : Color.web("#1a1713", 0.92));
        gc.fillRect(x, y, width, height);
        gc.setStroke(selected ? Color.web("#e0bd72", 0.88) : Color.web("#817254", 0.34));
        gc.setLineWidth(1);
        gc.strokeRect(x, y, width, height);
        gc.setTextAlign(TextAlignment.LEFT);
        gc.setFill(selected ? Color.web("#f4dfb1") : Color.web("#d4d0c8"));
        gc.setFont(Font.font("Serif", selected ? FontWeight.BOLD : FontWeight.NORMAL, 16));
        gc.fillText(selected ? "›   " + label : label, x + 18, baseline + 5);
    }

    private void drawSettingsRow(double x, double baseline, double width, double height,
                                 String label, String value, boolean selected) {
        double y = baseline - height / 2.0;
        gc.setFill(selected ? Color.web("#59391b", 0.94) : Color.web("#1a1713", 0.92));
        gc.fillRect(x, y, width, height);
        gc.setStroke(selected ? Color.web("#e0bd72", 0.88) : Color.web("#817254", 0.34));
        gc.setLineWidth(1);
        gc.strokeRect(x, y, width, height);
        gc.setTextAlign(TextAlignment.LEFT);
        gc.setFill(selected ? Color.WHITE : Color.web("#d4d4d8"));
        gc.setFont(Font.font("SansSerif", selected ? FontWeight.BOLD : FontWeight.NORMAL, 13));
        gc.fillText(label, x + 14, baseline + 4);
        gc.setTextAlign(TextAlignment.RIGHT);
        gc.setFill(selected ? Color.web("#e8cb89") : Color.web("#a1a1aa"));
        gc.setFont(Font.font("SansSerif", FontWeight.BOLD, 12));
        gc.fillText(value, x + width - 14, baseline + 4);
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

        // Só rasteriza os tiles dentro da janela visível (essencial nos mapas grandes)
        int firstCol = Math.max(0, (int) Math.floor(viewX / tileSize));
        int lastCol = Math.min(map.getCols() - 1, (int) Math.floor((viewX + GameApplication.WIDTH) / tileSize));
        int firstRow = Math.max(0, (int) Math.floor(viewY / tileSize));
        int lastRow = Math.min(map.getRows() - 1, (int) Math.floor((viewY + GameApplication.HEIGHT) / tileSize));

        for (int c = firstCol; c <= lastCol; c++) {
            for (int r = firstRow; r <= lastRow; r++) {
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

                drawBiomeTileDetails(map.getCurrentMapType(), type, c, r, px, py, tileSize);

                // Grade discreta, tingida pela luz ambiente de cada bioma.
                gc.setStroke(map.getCurrentMapType() == MapType.SNOW
                        ? Color.web("#eaf8ff", 0.12)
                        : map.getCurrentMapType() == MapType.FOREST
                        ? Color.web("#b8d5a5", 0.09)
                        : Color.web("#d6c6a5", 0.09));
                gc.strokeRect(px, py, tileSize, tileSize);
            }
        }
    }

    private void drawBiomeTileDetails(MapType biome, TerrainType terrain, int col, int row,
                                      double x, double y, int size) {
        switch (biome) {
            case DUNGEON -> drawDungeonTile(terrain, col, row, x, y, size);
            case FOREST -> drawForestTile(terrain, col, row, x, y, size);
            case SNOW -> drawSnowTile(terrain, col, row, x, y, size);
        }
    }

    private void drawDungeonTile(TerrainType terrain, int col, int row, double x, double y, int size) {
        if (terrain == TerrainType.STONE_FLOOR) {
            gc.setStroke(Color.web("#b7a58b", 0.17));
            gc.setLineWidth(1);
            gc.strokeLine(x + 5, y + 7, x + 17, y + 7);
            gc.strokeLine(x + 17, y + 7, x + 20, y + 12);
            gc.strokeLine(x + 25, y + 29, x + 34, y + 29);
            gc.strokeLine(x + 8, y + 32, x + 13, y + 28);
            if ((col * 7 + row * 11) % 17 == 0) {
                gc.setStroke(Color.web("#a8433d", 0.34));
                gc.strokeOval(x + 13, y + 13, 14, 14);
                gc.strokeLine(x + 20, y + 15, x + 20, y + 25);
                gc.strokeLine(x + 16, y + 20, x + 24, y + 20);
            }
        } else if (terrain == TerrainType.WALL || terrain == TerrainType.GATE_BARRIER) {
            gc.setFill(Color.web("#08090b", 0.35));
            gc.fillRect(x + 2, y + 7, size - 4, size - 10);
            gc.setStroke(Color.web("#7e7569", 0.35));
            gc.setLineWidth(1);
            gc.strokeLine(x + 2, y + 19, x + size - 2, y + 19);
            gc.strokeLine(x + 19, y + 3, x + 19, y + 18);
            gc.strokeLine(x + 9, y + 20, x + 9, y + 36);
            gc.strokeLine(x + 30, y + 20, x + 30, y + 36);
            gc.setFill(Color.web("#c29b55", 0.28));
            if ((col + row) % 4 == 0) {
                gc.fillRect(x + 5, y + 4, 3, 3);
                gc.fillRect(x + 32, y + 4, 3, 3);
            }
        } else if (terrain == TerrainType.TAR) {
            gc.setStroke(Color.web("#765a73", 0.32));
            gc.setLineWidth(1);
            gc.strokeOval(x + 5, y + 7, 30, 24);
            gc.strokeLine(x + 10, y + 25, x + 16, y + 17);
        }
    }

    private void drawForestTile(TerrainType terrain, int col, int row, double x, double y, int size) {
        int detail = Math.floorMod(col * 31 + row * 17, 7);
        if (terrain == TerrainType.GRASS) {
            gc.setStroke(Color.web("#b3c879", 0.34));
            gc.setLineWidth(1.2);
            gc.strokeLine(x + 7 + detail, y + 30, x + 10 + detail, y + 23);
            gc.strokeLine(x + 10 + detail, y + 30, x + 14 + detail, y + 25);
            if ((col * 5 + row * 3) % 4 == 0) {
                gc.setFill(Color.web("#b5a15b", 0.42));
                gc.fillOval(x + 27 - detail, y + 9 + detail, 3, 3);
            }
            if ((col + row) % 6 == 0) {
                gc.setStroke(Color.web("#344b31", 0.42));
                gc.strokeLine(x + 2, y + size - 2, x + 12, y + size - 8);
            }
        } else if (terrain == TerrainType.WATER) {
            gc.setFill(Color.web("#55a7aa", 0.16));
            gc.fillRect(x + 2, y + 2, size - 4, size - 4);
            gc.setStroke(Color.web("#b4dfcf", 0.48));
            gc.setLineWidth(1.3);
            double wave = (row % 2 == 0) ? 0 : 7;
            gc.strokeLine(x + 4 + wave, y + 10, x + 16 + wave, y + 10);
            gc.strokeLine(x + 19 - wave, y + 22, x + 34 - wave, y + 22);
            gc.strokeLine(x + 8 + wave, y + 32, x + 18 + wave, y + 32);
            gc.setFill(Color.web("#d1e5c4", 0.24));
            gc.fillOval(x + 12 + wave, y + 14, 3, 2);
        } else if (terrain == TerrainType.WALL || terrain == TerrainType.GATE_BARRIER) {
            gc.setFill(Color.web("#13271d", 0.55));
            gc.fillOval(x + 3, y + 3, 34, 30);
            gc.setStroke(Color.web("#82975b", 0.38));
            gc.setLineWidth(1.4);
            gc.strokeLine(x + 7, y + 35, x + 16, y + 23);
            gc.strokeLine(x + 16, y + 23, x + 22, y + 30);
            gc.strokeLine(x + 29, y + 35, x + 25, y + 26);
            gc.setFill(Color.web("#92a267", 0.42));
            gc.fillOval(x + 9 + detail, y + 9, 4, 3);
            gc.fillOval(x + 24, y + 17 + detail / 2.0, 3, 3);
        } else if (terrain == TerrainType.MUD) {
            gc.setStroke(Color.web("#a79766", 0.3));
            gc.setLineWidth(1);
            gc.strokeOval(x + 4, y + 6, 32, 24);
            gc.strokeLine(x + 6, y + 33, x + 13, y + 29);
        }
    }

    private void drawSnowTile(TerrainType terrain, int col, int row, double x, double y, int size) {
        int glint = Math.floorMod(col * 13 + row * 19, 9);
        if (terrain == TerrainType.SNOW_FLOOR) {
            gc.setFill(Color.web("#ffffff", 0.26));
            gc.fillOval(x + 6 + glint, y + 8, 2, 2);
            gc.fillOval(x + 29 - glint / 2.0, y + 26, 1.8, 1.8);
            gc.setStroke(Color.web("#9ec5d5", 0.22));
            gc.setLineWidth(1);
            gc.strokeLine(x + 3, y + 35, x + 15, y + 33);
            if ((col + row * 2) % 5 == 0) {
                gc.strokeLine(x + 24, y + 7, x + 36, y + 9);
            }
        } else if (terrain == TerrainType.DEEP_SNOW) {
            gc.setFill(Color.web("#f5fbff", 0.42));
            gc.fillOval(x + 4, y + 9, 19, 10);
            gc.fillOval(x + 17, y + 17, 19, 12);
            gc.setStroke(Color.web("#718fa3", 0.36));
            gc.setLineWidth(1);
            gc.strokeArc(x + 5, y + 12, 27, 16, 195, 145, javafx.scene.shape.ArcType.OPEN);
        } else if (terrain == TerrainType.ICE) {
            gc.setStroke(Color.web("#f3ffff", 0.76));
            gc.setLineWidth(1.5);
            gc.strokeLine(x + 5, y + 7, x + 17, y + 18);
            gc.strokeLine(x + 17, y + 18, x + 13, y + 26);
            gc.strokeLine(x + 17, y + 18, x + 30, y + 15);
            gc.setStroke(Color.web("#63a7c2", 0.42));
            gc.setLineWidth(1);
            gc.strokeLine(x + 7, y + 9, x + 18, y + 19);
        } else if (terrain == TerrainType.ABYSS) {
            gc.setFill(Color.web("#14334b", 0.72));
            gc.fillRect(x + 2, y + 2, size - 4, size - 4);
            gc.setStroke(Color.web("#5ab5d2", 0.52));
            gc.setLineWidth(1.3);
            gc.strokeLine(x + 5, y + 8 + glint, x + 15, y + 13 + glint);
            gc.strokeLine(x + 24, y + 27 - glint / 2.0, x + 34, y + 32 - glint / 2.0);
            gc.setFill(Color.web("#8be0f2", 0.32));
            gc.fillOval(x + 18, y + 18, 3, 3);
        } else if (terrain == TerrainType.WALL || terrain == TerrainType.GATE_BARRIER) {
            gc.setFill(Color.web("#edf7fa", 0.78));
            gc.fillPolygon(new double[]{x + 2, x + 10, x + 18, x + 25, x + 38, x + 38, x + 2},
                    new double[]{y + 3, y + 7, y + 2, y + 8, y + 4, y + 13, y + 13}, 7);
            gc.setStroke(Color.web("#a5c1cc", 0.34));
            gc.setLineWidth(1);
            gc.strokeLine(x + 4, y + 16, x + 15, y + 21);
            gc.strokeLine(x + 26, y + 17, x + 36, y + 23);
            gc.setFill(Color.web("#17232c", 0.55));
            gc.fillRect(x + 2, y + 28, size - 4, 8);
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
    /** Frame do ciclo de caminhada: 0 (parado) ou 1/2 (passos alternados). */
    private static int walkFrame(boolean moving, double walkTimer) {
        return moving ? WALK_CYCLE[((int) walkTimer) & 3] : 0;
    }

    /** Sombra elíptica no chão sob um personagem. */
    private void drawGroundShadow(double x, double y, double w, double alpha) {
        gc.setFill(Color.web("#000000", alpha));
        gc.fillOval(x + (32.0 - w) / 2.0, y + 26, w, 9);
    }

    /**
     * Desenha o Paladino em pixel art: o sprite acompanha a direção da mira (4 lados) e anda com
     * ciclo de 2 passos. Mantém a aura dourada que facilita localizá-lo durante perseguições.
     *
     * @param player Entidade controlada pelo jogador.
     */
    private void drawPlayer(Player player) {
        if (!sprites.isReady()) {
            drawPlayerVector(player);
            return;
        }
        double px = player.getX();
        double py = player.getY();

        gc.setFill(Color.web("#ffd166", 0.25));
        gc.fillOval(px - 4, py - 4, player.getWidth() + 8, player.getHeight() + 8);
        drawGroundShadow(px, py, 22, 0.30);
        sprites.draw(gc, SpriteAtlas.Sheet.PALADIN, player.getFacing(),
                walkFrame(player.isMoving(), player.getWalkTimer()), px, py);
    }

    /**
     * Desenha cada arquétipo em pixel art, virado para onde está se movendo (4 lados):
     * Demônio (caminhada + brilho ao conjurar fogo), Morcego (batida de asas rápida + rastro no bote)
     * e Espírito (flutuação, translúcido e ainda mais fantasmagórico dentro de paredes).
     *
     * @param enemy Agente autônomo a ser renderizado.
     */
    private void drawEnemy(Enemy enemy) {
        if (!sprites.isReady()) {
            drawEnemyVector(enemy);
            return;
        }
        double ex = enemy.getX();
        double ey = enemy.getY();
        double anim = enemy.getAnimationTimer();
        Direction dir = enemy.getFacing();

        switch (enemy.getArchetype()) {
            case DEMON -> {
                drawGroundShadow(ex, ey, 26, 0.32);
                sprites.draw(gc, SpriteAtlas.Sheet.DEMON, dir, walkFrame(enemy.isMoving(), enemy.getWalkTimer()), ex, ey);
                double cast = enemy.getCastProgress();
                if (cast >= 0.0) {
                    drawCastGlow(enemy, cast);
                }
            }
            case BAT -> {
                double bob = Math.sin(anim * 0.8) * 2.0;
                drawGroundShadow(ex, ey + 4, 16, 0.20);
                double flapSpeed = enemy.isLunging() ? 5.6 : 2.8;
                int frame = FLAP_CYCLE[((int) (anim * flapSpeed)) & 3];
                if (enemy.isLunging()) {
                    // Rastro do bote: imagem residual translúcida atrás do morcego
                    gc.setGlobalAlpha(0.35);
                    sprites.draw(gc, SpriteAtlas.Sheet.BAT, dir, frame,
                            ex - dir.getDx() * 12, ey - dir.getDy() * 12 + bob - 4);
                    gc.setGlobalAlpha(1.0);
                }
                sprites.draw(gc, SpriteAtlas.Sheet.BAT, dir, frame, ex, ey + bob - 4);
            }
            case GHOST -> {
                double hover = Math.sin(anim) * 3.0;
                drawGroundShadow(ex, ey + 4, 18, 0.18);

                // Aura translúcida ciano (identidade do espectro)
                gc.setFill(Color.web("#90e0ef", 0.3));
                gc.fillOval(ex - 4, ey - 4 + hover, enemy.getWidth() + 8, enemy.getHeight() + 8);

                // Dentro de uma parede ele fica bem mais transparente: "atravessando"
                double alpha = enemy.isPhasing() ? 0.45 + 0.10 * Math.sin(anim * 2.0) : 0.88;
                gc.setGlobalAlpha(alpha);
                sprites.draw(gc, SpriteAtlas.Sheet.GHOST, dir, FLAP_CYCLE[((int) (anim * 0.5)) & 3], ex, ey - 2 + hover);
                gc.setGlobalAlpha(1.0);
            }
        }
    }

    /** Orbe de fogo que cresce na frente do Demônio enquanto ele conjura (aviso para o jogador desviar). */
    private void drawCastGlow(Enemy enemy, double progress) {
        Direction d = enemy.getFacing();
        double cx = enemy.getX() + enemy.getWidth() / 2.0 + d.getDx() * 20;
        double cy = enemy.getY() + enemy.getHeight() / 2.0 + d.getDy() * 20 - 2;
        double r = 3.0 + 9.0 * progress + Math.sin(progress * 40.0) * 1.2;
        gc.setFill(Color.web("#ff6b00", 0.28));
        gc.fillOval(cx - r * 1.8, cy - r * 1.8, r * 3.6, r * 3.6);
        gc.setFill(Color.web("#ff9e00", 0.9));
        gc.fillOval(cx - r, cy - r, r * 2, r * 2);
        gc.setFill(Color.web("#fff3b0"));
        gc.fillOval(cx - r * 0.45, cy - r * 0.45, r * 0.9, r * 0.9);
    }

    /** Bolas de Fogo do Demônio: sprite tremulante com rastro de brasas. */
    private void drawFireballs(List<Fireball> fireballs) {
        for (Fireball f : fireballs) {
            for (int i = 1; i <= 4; i++) {
                double back = i * 7.0;
                double size = 7.0 - i;
                gc.setFill(Color.web(i % 2 == 0 ? "#ff6b00" : "#ffd60a", 0.45 * (1.0 - i / 5.0)));
                gc.fillRect(Math.round(f.getX() - f.getDirX() * back - size / 2.0),
                        Math.round(f.getY() - f.getDirY() * back - size / 2.0), size, size);
            }
            gc.setFill(Color.web("#ff6b00", 0.25));
            gc.fillOval(f.getX() - 18, f.getY() - 18, 36, 36);
            if (sprites.isReady()) {
                sprites.drawFireball(gc, (int) (f.getTraveled() / 9.0), f.getX(), f.getY());
            } else {
                gc.setFill(Color.web("#ff6b00"));
                gc.fillOval(f.getX() - 8, f.getY() - 8, 16, 16);
                gc.setFill(Color.web("#fff3b0"));
                gc.fillOval(f.getX() - 4, f.getY() - 4, 8, 8);
            }
        }
    }

    /**
     * Desenha o sprite estilizado do protagonista (Paladino) com aura dourada e emblema templário.
     *
     * @param player Entidade controlada pelo jogador.
     */
    private void drawPlayerVector(Player player) {
        double px = player.getX();
        double py = player.getY();
        double w = player.getWidth();
        double h = player.getHeight();

        // Aura circular translúcida facilitando localização instantânea durante perseguições intensas
        gc.setFill(Color.web("#ffd166", 0.25));
        gc.fillOval(px - 4, py - 4, w + 8, h + 8);

        // Corpo base azul-marinho com cantos arredondados
        gc.setFill(Color.web("#1d3557"));
        gc.fillRoundRect(px, py, w, h, 6, 6);

        // Ombreiras prateadas e destaque de armadura frontal
        gc.setFill(Color.web("#f1faee"));
        gc.fillRect(px + 4, py + 4, w - 8, 8);

        // Emblema cruciforme dourado sobre o peitoral
        gc.setFill(Color.web("#ffd166"));
        gc.fillRect(px + w / 2.0 - 2, py + 6, 4, 16);
        gc.fillRect(px + 6, py + 10, w - 12, 4);

        // Borda nítida delimitando a silhueta da hitbox física 32x32
        gc.setStroke(Color.web("#457b9d"));
        gc.setLineWidth(1.5);
        gc.strokeRoundRect(px, py, w, h, 6, 6);
    }

    /**
     * Desenha o sprite vetorial específico para cada arquétipo de inimigo, utilizando
     * {@link Enemy#getAnimationTimer()} para animações contínuas de batimento de asas e levitação.
     *
     * @param enemy Agente autônomo a ser renderizado.
     */
    private void drawEnemyVector(Enemy enemy) {
        double ex = enemy.getX();
        double ey = enemy.getY();
        double w = enemy.getWidth();
        double h = enemy.getHeight();
        Color pColor = enemy.getArchetype().getPrimaryColor();
        Color aColor = enemy.getArchetype().getAccentColor();
        double anim = enemy.getAnimationTimer();

        switch (enemy.getArchetype()) {
            case DEMON -> {
                // Silhueta robusta vermelha com chifres triangulares e olhos âmbar
                gc.setFill(pColor);
                gc.fillRoundRect(ex, ey + 4, w, h - 4, 4, 4);

                // Par de chifres poligonais projetados acima da hitbox superior
                gc.setFill(Color.web("#141115"));
                gc.fillPolygon(
                        new double[]{ex + 2, ex + 8, ex + 4},
                        new double[]{ey + 6, ey + 6, ey - 4},
                        3
                );
                gc.fillPolygon(
                        new double[]{ex + w - 2, ex + w - 8, ex + w - 4},
                        new double[]{ey + 6, ey + 6, ey - 4},
                        3
                );

                // Olhos incandescentes
                gc.setFill(Color.web("#ffba08"));
                gc.fillOval(ex + 8, ey + 10, 4, 4);
                gc.fillOval(ex + w - 12, ey + 10, 4, 4);
            }
            case BAT -> {
                // Oscilação senoidal aplicada às pontas das asas para simular voo constante
                double wingFlap = Math.sin(anim) * 5.0;

                // Asas triangulares simétricas
                gc.setFill(pColor);
                gc.fillPolygon(
                        new double[]{ex - 6, ex + 6, ex + 6},
                        new double[]{ey + 12 - wingFlap, ey + 6, ey + 22},
                        3
                );
                gc.fillPolygon(
                        new double[]{ex + w + 6, ex + w - 6, ex + w - 6},
                        new double[]{ey + 12 - wingFlap, ey + 6, ey + 22},
                        3
                );

                // Núcleo circular violeta e olhos rubros
                gc.setFill(aColor);
                gc.fillOval(ex + 4, ey + 4, w - 8, h - 8);

                gc.setFill(Color.RED);
                gc.fillOval(ex + 10, ey + 10, 3, 3);
                gc.fillOval(ex + w - 13, ey + 10, 3, 3);
            }
            case GHOST -> {
                // Deslocamento vertical senoidal simulando flutuação etérea sem contato com o solo
                double hover = Math.sin(anim) * 3.0;

                // Aura translúcida ciano
                gc.setFill(Color.web("#90e0ef", 0.3));
                gc.fillOval(ex - 4, ey - 4 + hover, w + 8, h + 8);

                // Corpo semitransparente e cauda triangular espectral
                gc.setFill(Color.web("#00b4d8", 0.85));
                gc.fillOval(ex, ey + hover, w, h - 6);

                gc.fillPolygon(
                        new double[]{ex + 4, ex + w - 4, ex + w / 2.0},
                        new double[]{ey + h - 8 + hover, ey + h - 8 + hover, ey + h + 6 + hover},
                        3
                );

                // Olhos espectrais brancos
                gc.setFill(Color.WHITE);
                gc.fillOval(ex + 8, ey + 8 + hover, 4, 5);
                gc.fillOval(ex + w - 12, ey + 8 + hover, 4, 5);
            }
        }
    }

    // ==========================================================================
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
            if (boxY < viewY + 38.0) {
                boxY = ey + enemy.getHeight() + 8.0;
            }

            // Clamping rígido dentro da área lógica útil (800x600) com margem de segurança de 6 px
            boxX = Math.max(viewX + 6, Math.min(viewX + GameApplication.WIDTH - boxW - 6, boxX));
            boxY = Math.min(viewY + GameApplication.HEIGHT - boxH - 6, boxY);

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
            if (enemy.getArchetype().canPhaseThroughWalls()) {
                // O Espírito voa em linha reta por cima do cenário: não há busca A* para mostrar
                gc.fillText("Rota: LINHA RETA (sem A*, ignora o mapa)", boxX + 6, boxY + 26);
                gc.fillText(String.format("Em parede: %s", enemy.isPhasing() ? "SIM (atravessando)" : "NÃO"),
                        boxX + 6, boxY + 39);
            } else {
                gc.fillText(String.format("A* Lat: %.2f ms | Nós: %d | Passos: %d",
                        enemy.getAstarLatencyMs(), enemy.getNodesExplored(), enemy.getStepsRemaining()), boxX + 6, boxY + 26);

                // Linha 3: Decomposição matemática da função de avaliação F = G + H
                gc.fillText(String.format("Score Rota F: %d (G:%d + H:%d)",
                        enemy.getPathCost() + enemy.getHeuristicDistance(),
                        enemy.getPathCost(), enemy.getHeuristicDistance()), boxX + 6, boxY + 39);
            }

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
            gc.fillText(enemy.getArchetype().canPhaseThroughWalls()
                            ? String.format("%s | sem A*", enemy.getArchetype().getDisplayName())
                            : String.format("%s | A*:%.2fms", enemy.getArchetype().getDisplayName(), enemy.getAstarLatencyMs()),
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
        if (boxY < viewY + 38.0) {
            boxY = py + player.getHeight() + 8.0;
        }

        // Restringe horizontal e verticalmente dentro das margens visíveis da tela
        boxX = Math.max(viewX + 6, Math.min(viewX + GameApplication.WIDTH - boxW - 6, boxX));
        boxY = Math.min(viewY + GameApplication.HEIGHT - boxH - 6, boxY);

        gc.setFill(Color.web("#0b090a", 0.88));
        gc.fillRoundRect(boxX, boxY, boxW, boxH, 6, 6);
        gc.setStroke(Color.web("#ffd166"));
        gc.setLineWidth(1.2);
        gc.strokeRoundRect(boxX, boxY, boxW, boxH, 6, 6);

        gc.setFont(Font.font("Consolas", FontWeight.BOLD, 10));
        gc.setTextAlign(TextAlignment.LEFT);

        // Linha 1: Rótulo identificador do protagonista em dourado
        gc.setFill(Color.web("#ffd166"));
        gc.fillText("[PALADINO] - JOGADOR", boxX + 6, boxY + 13);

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
        gc.setFill(Color.web("#ffd166"));
        gc.fillText("PROJECT FADE TO BLACK", 12, 16);

        gc.setFont(Font.font("Consolas", FontWeight.NORMAL, 10));
        gc.setFill(Color.web("#a8dadc"));
        gc.fillText(String.format("MAPA: %s", world.getTileMap().getCurrentMapType().getTitle().toUpperCase()), 12, 28);

        // Coluna central: FPS protegido contra divisão por zero caso deltaTime tenda a zero
        int fps = (int) (1.0 / Math.max(0.0001, deltaTime));
        gc.setFill(Color.web("#e0e1dd"));
        gc.fillText(String.format("FPS: %d | Delta: %.3fs | Agentes IA: %d/%d Ativos",
                fps, deltaTime, world.getEnemies().size(), world.getEnemiesSpawned()), 260, 20);

        // Coluna direita: referência rápida de comandos interativos
        gc.setFill(Color.web("#ced4da"));
        gc.fillText("[ESPAÇO] Mecanismos | [H] HUD IA | [T] Trocar Mapa", 520, 20);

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

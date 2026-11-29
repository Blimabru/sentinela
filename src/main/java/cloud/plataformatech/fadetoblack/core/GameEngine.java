package cloud.plataformatech.fadetoblack.core;

import cloud.plataformatech.fadetoblack.input.InputManager;
import cloud.plataformatech.fadetoblack.input.InputManager.Action;
import cloud.plataformatech.fadetoblack.rendering.MenuLayout;
import cloud.plataformatech.fadetoblack.rendering.Renderer;
import cloud.plataformatech.fadetoblack.util.ScreenshotUtil;
import cloud.plataformatech.fadetoblack.world.GameWorld;
import cloud.plataformatech.fadetoblack.world.MapType;
import javafx.animation.AnimationTimer;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.input.KeyCode;
import javafx.application.Platform;

/**
 * Núcleo de execução temporal (Game Loop) da aplicação, estruturado sobre {@link AnimationTimer}.
 *
 * <p>O JavaFX invoca {@link #handle(long)} sincronizado ao VSync na Thread de Aplicação JavaFX
 * (~60 quadros por segundo). A cada ciclo, o motor mede o tempo decorrido ({@code deltaTime})
 * para tornar física e IA independentes da taxa de quadros, processa atalhos de depuração e
 * coordena sequencialmente simulação ({@code update}) e desenho ({@code render}).</p>
 */
public class GameEngine extends AnimationTimer {

    // Sensor de entrada por estado contínuo de teclas pressionadas
    private final InputManager inputManager;
    // Domínio de simulação contendo jogador, inimigos A*, obstáculos e mapas
    private final GameWorld gameWorld;
    // Camada de renderização responsável por traduzir o estado lógico em desenho 2D no Canvas
    private final Renderer renderer;
    // Superfície de renderização referenciada também para captura de screenshots
    private final Canvas canvas;

    // Registro temporal (em nanossegundos) do quadro anterior para cálculo de deltaTime
    private long lastTime = 0;

    // Travas de detecção de borda (edge-trigger) que impedem disparo contínuo por quadro
    // enquanto as teclas de atalho [H], [T] ou [F12] permanecem pressionadas
    private boolean hKeyWasPressed = false;
    private boolean tKeyWasPressed = false;
    private boolean f12KeyWasPressed = false;
    private boolean pauseKeyWasPressed = false;
    private boolean escapeKeyWasPressed = false;
    private boolean upKeyWasPressed = false;
    private boolean downKeyWasPressed = false;
    private boolean enterKeyWasPressed = false;

    // Mouse nos menus: clique do quadro atual e se o cursor se moveu (só então o hover muda a seleção,
    // para não brigar com a navegação pelo teclado)
    private boolean menuClickThisFrame = false;
    private boolean mouseMovedThisFrame = false;
    private double lastMouseX = -1;
    private double lastMouseY = -1;

    // Tela de game over: opção selecionada, tempo desde a morte e se a tela já foi inicializada.
    // O atraso evita que um clique/tecla do combate escolha uma opção sem querer no instante da morte.
    private static final double GAME_OVER_INPUT_DELAY = 0.8;
    private int gameOverSelectedIndex = 0;
    private double gameOverElapsed = 0.0;
    private boolean gameOverActive = false;

    private boolean gameStarted = false;
    private boolean settingsOpen = false;
    private boolean settingsFromPause = false;
    private boolean awaitingBinding = false;
    private String settingsMessage = "";
    private int settingsSelectedIndex = 0;
    private int mainMenuSelectedIndex = 0;
    private boolean paused = false;
    private int pauseMenuSelectedIndex = 0;
    private Runnable exitAction = () -> Platform.exit();
    private Runnable focusCanvasAction = () -> { };

    /**
     * Instancia o motor acoplando entrada, domínio de simulação e renderizador gráfico.
     *
     * @param scene  Cena ativa que fornece eventos brutos de teclado ao {@link InputManager}.
     * @param canvas Superfície 2D onde todos os quadros serão desenhados pelo {@link Renderer}.
     */
    public GameEngine(Scene scene, Canvas canvas) {
        this(scene, canvas, () -> Platform.exit());
    }

    public GameEngine(Scene scene, Canvas canvas, Runnable exitAction) {
        this(scene, canvas, exitAction, () -> { });
    }

    public GameEngine(Scene scene, Canvas canvas, Runnable exitAction, Runnable focusCanvasAction) {
        this.canvas = canvas;
        this.inputManager = new InputManager(scene);
        this.inputManager.attachMouse(canvas);
        this.gameWorld = new GameWorld();
        this.renderer = new Renderer(canvas.getGraphicsContext2D());
        this.exitAction = exitAction;
        this.focusCanvasAction = focusCanvasAction;
    }

    /**
     * Pulso principal do Game Loop invocado automaticamente a cada quadro pelo {@link AnimationTimer}.
     *
     * @param now Timestamp monotônico em nanossegundos fornecido pelo runtime JavaFX.
     */
    @Override
    public void handle(long now) {
        // Primeiro quadro após start(): inicializa a referência temporal sem simular movimento,
        // evitando um deltaTime absurdo calculado contra zero
        if (lastTime == 0) {
            lastTime = now;
            return;
        }

        // Converte intervalo em nanossegundos para segundos reais (1s = 10^9 ns)
        double deltaTime = (now - lastTime) / 1_000_000_000.0;
        lastTime = now;

        // Proteção contra picos de latência (clamp): limita o passo máximo a 100 ms para impedir
        // que congelamentos de janela/SO causem saltos excessivos e travessia indevida de paredes (tunneling)
        if (deltaTime > 0.1) {
            deltaTime = 0.1;
        }

        // Lê o mouse uma vez por quadro (o clique é descartado se nenhum menu o usar)
        menuClickThisFrame = inputManager.consumeMenuClick();
        mouseMovedThisFrame = inputManager.getMouseX() != lastMouseX || inputManager.getMouseY() != lastMouseY;
        lastMouseX = inputManager.getMouseX();
        lastMouseY = inputManager.getMouseY();

        if (settingsOpen) {
            handleSettingsMenu();
        } else if (!gameStarted) {
            handleMainMenu();
        } else if (isEndScreen()) {
            handleGameOver(deltaTime);
        } else {
            // Processa o menu de pausa antes das demais entradas.
            handlePauseMenu();
        }

        if (gameStarted && !paused && !isEndScreen()) {
            // Processa comandos de inspeção antes de atualizar o mundo
            handleDebugShortcuts();

            // 1. Etapa Lógica: movimentação física, colisões, ciclo de obstáculos e buscas A*
            update(deltaTime);
        }

        // 2. Etapa Visual: rasterização do quadro atualizado e dos painéis de telemetria
        render(deltaTime);
    }

    private void handleMainMenu() {
        navigateMenu(3);

        // Mouse: passar o cursor seleciona; clicar confirma
        int hover = MenuLayout.MAIN.hit(inputManager.getMouseX(), inputManager.getMouseY(), 3);
        boolean clicked = menuClickThisFrame && hover >= 0;
        if (hover >= 0 && (mouseMovedThisFrame || clicked)) {
            mainMenuSelectedIndex = hover;
        }

        boolean enterPressed = isConfirmPressed();
        if ((enterPressed && !enterKeyWasPressed) || clicked) {
            if (clicked) {
                inputManager.swallowCurrentClick();
            }
            switch (mainMenuSelectedIndex) {
                case 0 -> {
                    focusCanvasAction.run();
                    gameStarted = true;
                }
                case 1 -> openSettings(false);
                case 2 -> exitAction.run();
                default -> throw new IllegalStateException("Opção de menu inicial inválida.");
            }
        }
        enterKeyWasPressed = enterPressed;
    }

    /**
     * Tela de game over ou de vitória: a primeira opção ("Tentar novamente" / "Jogar novamente") reinicia a partida
     * do começo; "Sair" volta ao menu inicial.
     * Aceita teclado e mouse, mas só depois de um curto atraso após a morte.
     */
    private void handleGameOver(double deltaTime) {
        if (!gameOverActive) {
            // Primeiro quadro da tela: descarta cliques e teclas ainda pressionados da luta
            gameOverActive = true;
            gameOverElapsed = 0.0;
            gameOverSelectedIndex = 0;
            paused = false;
            inputManager.swallowCurrentClick();
            enterKeyWasPressed = true;
            upKeyWasPressed = isMenuUpPressed();
            downKeyWasPressed = isMenuDownPressed();
            pauseKeyWasPressed = true;
        }
        gameOverElapsed += deltaTime;

        navigateMenu(2);

        int hover = MenuLayout.GAME_OVER.hit(inputManager.getMouseX(), inputManager.getMouseY(), 2);
        boolean ready = gameOverElapsed >= GAME_OVER_INPUT_DELAY;
        boolean clicked = ready && menuClickThisFrame && hover >= 0;
        if (ready && hover >= 0 && (mouseMovedThisFrame || clicked)) {
            gameOverSelectedIndex = hover;
        }

        boolean enterPressed = isConfirmPressed();
        if (ready && ((enterPressed && !enterKeyWasPressed) || clicked)) {
            if (clicked) {
                inputManager.swallowCurrentClick();
            }
            gameWorld.restart();
            gameOverActive = false;
            if (gameOverSelectedIndex == 1) {
                // Sair: volta ao menu inicial (a próxima partida já começa do zero)
                gameStarted = false;
                mainMenuSelectedIndex = 0;
                focusCanvasAction.run();
            }
        }
        enterKeyWasPressed = enterPressed;
    }

    /** Tela final ativa: o Paladino morreu (game over) ou derrotou o chefe (vitória). */
    private boolean isEndScreen() {
        return gameWorld.isGameOver() || gameWorld.isVictory();
    }

    private void handlePauseMenu() {
        boolean pausePressed = inputManager.isActionPressed(Action.PAUSE)
                || (paused && inputManager.isKeyPressed(KeyCode.ESCAPE));
        if (pausePressed && !pauseKeyWasPressed) {
            paused = !paused;
            pauseMenuSelectedIndex = 0;
        }
        pauseKeyWasPressed = pausePressed;

        if (!paused) {
            upKeyWasPressed = false;
            downKeyWasPressed = false;
            enterKeyWasPressed = false;
            return;
        }

        navigateMenu(5);

        // Mouse: passar o cursor seleciona; clicar confirma
        int hover = MenuLayout.PAUSE.hit(inputManager.getMouseX(), inputManager.getMouseY(), 5);
        boolean clicked = menuClickThisFrame && hover >= 0;
        if (hover >= 0 && (mouseMovedThisFrame || clicked)) {
            pauseMenuSelectedIndex = hover;
        }

        boolean enterPressed = isConfirmPressed();
        if ((enterPressed && !enterKeyWasPressed) || clicked) {
            if (clicked) {
                inputManager.swallowCurrentClick();
            }
            switch (pauseMenuSelectedIndex) {
                case 0 -> paused = false;
                case 1 -> {
                    gameWorld.restart();
                    paused = false;
                }
                case 2 -> openSettings(true);
                case 3 -> {
                    gameStarted = false;
                    paused = false;
                    mainMenuSelectedIndex = 0;
                    focusCanvasAction.run();
                }
                case 4 -> exitAction.run();
                default -> throw new IllegalStateException("Opção de pausa inválida.");
            }
        }
        enterKeyWasPressed = enterPressed;
    }

    private void handleSettingsMenu() {
        if (awaitingBinding) {
            KeyCode pressedKey = inputManager.consumeLastPressedKey();
            if (pressedKey == KeyCode.ESCAPE) {
                awaitingBinding = false;
                settingsMessage = "Alteração cancelada.";
                escapeKeyWasPressed = true;
            } else if (pressedKey != null) {
                Action action = Action.values()[settingsSelectedIndex];
                if (inputManager.tryRebind(action, pressedKey)) {
                    settingsMessage = action.getLabel() + ": " + pressedKey.getName();
                } else {
                    settingsMessage = "Tecla indisponível ou já está em uso.";
                }
                awaitingBinding = false;
            }
            upKeyWasPressed = isMenuUpPressed();
            downKeyWasPressed = isMenuDownPressed();
            return;
        }

        int rowCount = Action.values().length + 2;
        navigateMenu(rowCount);

        // Mouse: passar o cursor seleciona a linha; clicar equivale ao Enter
        int hover = MenuLayout.SETTINGS.hit(inputManager.getMouseX(), inputManager.getMouseY(), rowCount);
        boolean clicked = menuClickThisFrame && hover >= 0;
        if (hover >= 0 && (mouseMovedThisFrame || clicked)) {
            settingsSelectedIndex = hover;
        }

        boolean escapePressed = inputManager.isKeyPressed(KeyCode.ESCAPE);
        boolean enterPressed = isConfirmPressed();
        if (escapePressed && !escapeKeyWasPressed) {
            closeSettings();
        } else if ((enterPressed && !enterKeyWasPressed) || clicked) {
            if (clicked) {
                inputManager.swallowCurrentClick();
            }
            if (settingsSelectedIndex < Action.values().length) {
                awaitingBinding = true;
                settingsMessage = "Pressione a nova tecla (Esc cancela).";
                inputManager.clearPendingKeyPress();
            } else if (settingsSelectedIndex == Action.values().length) {
                renderer.cycleHudDetailLevel();
            } else {
                closeSettings();
            }
        }
        escapeKeyWasPressed = escapePressed;
        enterKeyWasPressed = enterPressed;
    }

    private void openSettings(boolean fromPause) {
        settingsOpen = true;
        settingsFromPause = fromPause;
        settingsSelectedIndex = Action.values().length + 1;
        settingsMessage = "";
        awaitingBinding = false;
        inputManager.clearPendingKeyPress();
    }

    private void closeSettings() {
        settingsOpen = false;
        awaitingBinding = false;
        settingsMessage = "";
        pauseKeyWasPressed = inputManager.isActionPressed(Action.PAUSE)
                || (paused && inputManager.isKeyPressed(KeyCode.ESCAPE));
        escapeKeyWasPressed = true;
        enterKeyWasPressed = true;
    }

    private void navigateMenu(int optionCount) {
        boolean upPressed = isMenuUpPressed();
        if (upPressed && !upKeyWasPressed) {
            int selectedIndex = currentSelectedIndex();
            selectedIndex = (selectedIndex + optionCount - 1) % optionCount;
            setSelectedIndex(selectedIndex);
        }
        upKeyWasPressed = upPressed;

        boolean downPressed = isMenuDownPressed();
        if (downPressed && !downKeyWasPressed) {
            int selectedIndex = currentSelectedIndex();
            selectedIndex = (selectedIndex + 1) % optionCount;
            setSelectedIndex(selectedIndex);
        }
        downKeyWasPressed = downPressed;
    }

    private boolean isMenuUpPressed() {
        return inputManager.isKeyPressed(KeyCode.UP) || inputManager.isActionPressed(Action.MOVE_UP);
    }

    private boolean isMenuDownPressed() {
        return inputManager.isKeyPressed(KeyCode.DOWN) || inputManager.isActionPressed(Action.MOVE_DOWN);
    }

    /** Opção selecionada do menu que está na tela agora. */
    private int currentSelectedIndex() {
        if (settingsOpen) {
            return settingsSelectedIndex;
        }
        if (gameStarted && isEndScreen()) {
            return gameOverSelectedIndex;
        }
        return gameStarted ? pauseMenuSelectedIndex : mainMenuSelectedIndex;
    }

    private void setSelectedIndex(int index) {
        if (settingsOpen) {
            settingsSelectedIndex = index;
        } else if (gameStarted && isEndScreen()) {
            gameOverSelectedIndex = index;
        } else if (gameStarted && paused) {
            pauseMenuSelectedIndex = index;
        } else {
            mainMenuSelectedIndex = index;
        }
    }

    private boolean isConfirmPressed() {
        return inputManager.isKeyPressed(KeyCode.ENTER) || inputManager.isKeyPressed(KeyCode.SPACE);
    }

    /**
     * Avalia atalhos de diagnóstico utilizando detecção de transição (borda de subida),
     * garantindo exatamente uma ação por pressionamento físico de tecla.
     */
    private void handleDebugShortcuts() {
        // [H] - Alterna ciclicamente o nível de detalhe dos painéis de telemetria overhead (0 -> 1 -> 2)
        boolean hPressed = inputManager.isActionPressed(Action.HUD);
        if (hPressed && !hKeyWasPressed) {
            renderer.cycleHudDetailLevel();
            gameWorld.setNotification("Modo de HUD Overhead alternado");
        }
        hKeyWasPressed = hPressed;

        // [T] - Percorre os três biomas do projeto para testes rápidos sem cruzar portais
        boolean tPressed = inputManager.isActionPressed(Action.CHANGE_BIOME);
        if (tPressed && !tKeyWasPressed) {
            MapType current = gameWorld.getTileMap().getCurrentMapType();
            MapType next = switch (current) {
                case FOREST -> MapType.DUNGEON;
                case DUNGEON -> MapType.LAVA;
                case LAVA -> MapType.FOREST;
            };
            gameWorld.changeMap(next, next.getSpawnCol(), next.getSpawnRow());
        }
        tKeyWasPressed = tPressed;

        // [F12] - Exporta instantaneamente o framebuffer atual do Canvas para arquivo PNG carimbado
        boolean f12Pressed = inputManager.isKeyPressed(KeyCode.F12);
        if (f12Pressed && !f12KeyWasPressed) {
            String filename = "sentinela_" + System.currentTimeMillis() + ".png";
            ScreenshotUtil.saveCanvasScreenshot(canvas, filename);
            gameWorld.setNotification("Screenshot salva: " + filename);
        }
        f12KeyWasPressed = f12Pressed;
    }

    /**
     * Avança a simulação lógica e física do universo de jogo em um passo {@code deltaTime}.
     * Exposto publicamente para permitir simulação determinística fora do loop em capturas automáticas.
     *
     * @param deltaTime Intervalo de simulação em segundos.
     */
    public void update(double deltaTime) {
        gameWorld.update(deltaTime, inputManager);
    }

    /**
     * Inicia o jogo sem passar pelo menu, utilizado pelo modo automatizado de capturas.
     */
    public void startGame() {
        gameStarted = true;
    }

    /**
     * Renderiza o estado atual do {@link GameWorld} sobre o {@link Canvas}.
     *
     * @param deltaTime Intervalo do último quadro em segundos, usado na estimativa de FPS da HUD.
     */
    public void render(double deltaTime) {
        if (!gameStarted) {
            if (settingsOpen) {
                renderer.drawSettingsMenu(inputManager, settingsSelectedIndex, awaitingBinding,
                        settingsMessage, false, renderer.getHudDetailLevel());
            } else {
                renderer.drawThemedMainMenu(mainMenuSelectedIndex, inputManager);
            }
            return;
        }

        renderer.render(gameWorld, deltaTime);
        if (settingsOpen) {
            renderer.drawSettingsMenu(inputManager, settingsSelectedIndex, awaitingBinding,
                    settingsMessage, settingsFromPause, renderer.getHudDetailLevel());
        } else if (gameWorld.isVictory()) {
            renderer.drawVictory(gameOverSelectedIndex, gameOverElapsed);
        } else if (isEndScreen()) {
            renderer.drawGameOver(gameOverSelectedIndex, gameOverElapsed);
        } else if (paused) {
            renderer.drawThemedPauseMenu(pauseMenuSelectedIndex);
        }
    }

    /**
     * Solicita a gravação imediata do conteúdo atual do Canvas em {@code docs/screenshots}.
     *
     * @param filename Nome do arquivo PNG de saída (incluindo extensão).
     */
    public void takeScreenshot(String filename) {
        ScreenshotUtil.saveCanvasScreenshot(canvas, filename);
    }

    /**
     * Retorna a instância de domínio gerenciada pelo motor.
     *
     * @return Mundo ativo do jogo.
     */
    public GameWorld getGameWorld() {
        return gameWorld;
    }

    /**
     * Retorna o renderizador gráfico acoplado ao Canvas.
     *
     * @return Instância do renderizador.
     */
    public Renderer getRenderer() {
        return renderer;
    }

    /**
     * Retorna a superfície {@link Canvas} gerenciada pelo motor.
     *
     * @return Canvas principal de renderização.
     */
    public Canvas getCanvas() {
        return canvas;
    }
}

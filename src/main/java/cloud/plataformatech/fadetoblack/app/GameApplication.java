package cloud.plataformatech.fadetoblack.app;

import cloud.plataformatech.fadetoblack.core.GameEngine;
import cloud.plataformatech.fadetoblack.world.MapType;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.layout.StackPane;
import javafx.stage.Screen;
import javafx.stage.Stage;

import java.util.List;

/**
 * Ponto de entrada da camada JavaFX para o {@code Project Fade to Black}.
 *
 * <p>Orquestra a criação da janela gráfica ({@link Stage}), a resolução lógica base vs. escala HiDPI,
 * a inicialização do {@link GameEngine} e o roteamento opcional para geração automatizada de
 * capturas de tela em lote via linha de comando ({@code --capture-screenshots}).</p>
 */
public class GameApplication extends Application {

    /**
     * Largura lógica fixa da área de jogo em pixels (equivalente a 20 colunas de 40 px).
     * Todas as regras de colisão, posicionamento de entidades e layout de HUD utilizam
     * este sistema de coordenadas lógico, independentemente da resolução física da janela.
     */
    public static final int WIDTH = 800;

    /**
     * Altura lógica fixa da área de jogo em pixels (equivalente a 15 linhas de 40 px).
     */
    public static final int HEIGHT = 600;

    /**
     * Configura e inicializa a interface gráfica principal do JavaFX.
     *
     * @param primaryStage Palco principal gerenciado pelo runtime JavaFX.
     */
    @Override
    public void start(Stage primaryStage) {
        primaryStage.setTitle("Project Fade to Black - IA & Telemetria");

        // Verifica antecipadamente se foi solicitado o modo headless/CLI de capturas
        List<String> rawArgs = getParameters().getRaw();
        boolean captureMode = rawArgs.contains("--capture-screenshots");

        Rectangle2D screenBounds = Screen.getPrimary().getVisualBounds();
        double renderScale = 1.0;
        if (!captureMode) {
            double fitScale = Math.min(screenBounds.getWidth() / WIDTH,
                    screenBounds.getHeight() / HEIGHT);
            renderScale = fitScale * 0.9;
            String scaleProp = System.getProperty("render.scale");
            if (scaleProp != null && !scaleProp.isBlank()) {
                try {
                    renderScale = Double.parseDouble(scaleProp.trim());
                } catch (NumberFormatException exception) {
                    throw new IllegalArgumentException("A propriedade render.scale deve ser numérica.", exception);
                }
            }
        }

        double sceneWidth = WIDTH * renderScale;
        double sceneHeight = HEIGHT * renderScale;

        // A área de jogo acompanha toda a janela. O renderizador converte as coordenadas
        // lógicas 800x600 para o tamanho atual do Canvas em cada quadro.
        StackPane root = new StackPane();
        root.setMinSize(0, 0);
        root.setFocusTraversable(true);
        root.setStyle("-fx-background-color: #050505;");
        Scene scene = new Scene(root, sceneWidth, sceneHeight);
        primaryStage.setScene(scene);

        Canvas canvas = new Canvas(WIDTH, HEIGHT);
        canvas.setFocusTraversable(true);
        root.getChildren().add(canvas);

        if (captureMode) {
            GameEngine engine = new GameEngine(scene, canvas);
            System.out.println("[Automated Capture] Iniciando geração de capturas de tela do projeto...");
            engine.startGame();
            generateScreenshots(engine);
            // Encerra a thread gráfica JavaFX imediatamente após gerar os arquivos sem abrir janela
            Platform.exit();
            return;
        }

        canvas.widthProperty().bind(root.widthProperty());
        canvas.heightProperty().bind(root.heightProperty());

        Runnable focusCanvas = () -> Platform.runLater(canvas::requestFocus);
        GameEngine engine = new GameEngine(scene, canvas,
                () -> Platform.runLater(primaryStage::close), focusCanvas);

        primaryStage.sizeToScene();
        primaryStage.centerOnScreen();
        engine.start();
        primaryStage.show();
        Platform.runLater(canvas::requestFocus);
    }

    /**
     * Simula cenários determinísticos em memória e exporta as capturas PNG de todos os biomas
     * e mecânicas para {@code docs/screenshots}, mantendo a documentação visual sincronizada com o código.
     *
     * @param engine Instância do motor utilizada para avançar ticks de simulação e desenhar o quadro.
     */
    private void generateScreenshots(GameEngine engine) {
        // 1. Mapa da Masmorra Sombria: executa 10 passos de 50 ms para que os inimigos calculem e iniciem rotas A*
        engine.getGameWorld().changeMap(MapType.DUNGEON, 4, 4);
        engine.getGameWorld().setNotification("Bioma 1: Masmorra Sombria - Multi-Agentes A* e Piche");
        for (int i = 0; i < 10; i++) engine.update(0.05);
        engine.render(0.016);
        engine.takeScreenshot("1_masmorra_sombras_astar.png");

        // 2. Mapa da Floresta Corrompida: demonstra rio vertical, lamaçais e pontes levadiças alternadas
        engine.getGameWorld().changeMap(MapType.FOREST, 3, 7);
        engine.getGameWorld().setNotification("Bioma 2: Floresta Corrompida - Rio e Pontes Levadiças");
        for (int i = 0; i < 10; i++) engine.update(0.05);
        engine.render(0.016);
        engine.takeScreenshot("2_floresta_corrompida_pontes.png");

        // 3. Mapa das Terras do Fogo: posiciona o protagonista junto às placas de obsidiana e ao rio de lava
        engine.getGameWorld().changeMap(MapType.LAVA, 4, 7);
        engine.getGameWorld().setNotification("Bioma 3: Terras do Fogo - Obsidiana, Cinzas e Rios de Lava");
        for (int i = 0; i < 10; i++) engine.update(0.05);
        engine.render(0.016);
        engine.takeScreenshot("3_terras_do_fogo.png");

        // 4. Demonstração de Obstáculos Dinâmicos: posiciona junto à ponte norte e aciona abertura/fechamento manual
        engine.getGameWorld().changeMap(MapType.FOREST, 18, 4);
        engine.getGameWorld().toggleNearestObstacle();
        engine.getGameWorld().setNotification("Mecânica: Portões Mecânicos e Pontes Móveis Interativas");
        for (int i = 0; i < 5; i++) engine.update(0.05);
        engine.render(0.016);
        engine.takeScreenshot("4_obstaculos_dinamicos_portas_pontes.png");

        // 5. Demonstração de Telemetria: enquadra jogador e painéis overhead exibindo métricas de A* (F = G + H)
        engine.getGameWorld().changeMap(MapType.DUNGEON, 9, 8);
        engine.getGameWorld().setNotification("Telemetria: Latência A*, Nós Expandidos e Custo F=G+H");
        for (int i = 0; i < 8; i++) engine.update(0.05);
        engine.render(0.016);
        engine.takeScreenshot("5_telemetria_metricas_ia.png");

        System.out.println("[Automated Capture] Concluída com sucesso!");
    }

    /**
     * Inicializa o toolkit JavaFX disparando o método {@link #start(Stage)}.
     *
     * @param args Argumentos de linha de comando recebidos da JVM ou de {@link Launcher}.
     */
    public static void main(String[] args) {
        launch(args);
    }
}

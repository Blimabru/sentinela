package cloud.plataformatech.fadetoblack.input;

import cloud.plataformatech.fadetoblack.app.GameApplication;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Subsistemas de captura e consulta de estado de teclado por amostragem (Polling).
 *
 * <p>Em vez de acoplar regras de física diretamente aos ouvintes assíncronos de eventos
 * do sistema operacional (que sofrem com atraso inicial de repetição de tecla e cadência irregular),
 * esta classe converte eventos discretos de pressionamento e soltura do JavaFX em um registro
 * contínuo em memória consultável sincronamente pelo Game Loop.</p>
 */
public class InputManager {

    public enum Action {
        MOVE_UP("Mover para cima", KeyCode.W),
        MOVE_DOWN("Mover para baixo", KeyCode.S),
        MOVE_LEFT("Mover para esquerda", KeyCode.A),
        MOVE_RIGHT("Mover para direita", KeyCode.D),
        INTERACT("Acionar mecanismos", KeyCode.SPACE),
        HUD("Alternar telemetria", KeyCode.H),
        CHANGE_BIOME("Trocar de bioma", KeyCode.T),
        PAUSE("Pausar jogo", KeyCode.ESCAPE),
        HEAL("Lançar cura", KeyCode.Q),
        LIGHT_BOLT("Lançar Raio de Luz", KeyCode.E);

        private final String label;
        private final KeyCode defaultKey;

        Action(String label, KeyCode defaultKey) {
            this.label = label;
            this.defaultKey = defaultKey;
        }

        public String getLabel() {
            return label;
        }

        public KeyCode getDefaultKey() {
            return defaultKey;
        }
    }

    // Utiliza HashSet pela busca em tempo constante médio O(1) a cada quadro e por eliminar
    // duplicatas automaticamente caso o sistema operacional emita eventos repetidos enquanto segurada
    private final Set<KeyCode> activeKeys = new HashSet<>();
    private final Map<Action, KeyCode> bindings = new EnumMap<>(Action.class);
    private KeyCode lastPressedKey;
    private double mouseX = GameApplication.WIDTH / 2.0;
    private double mouseY = GameApplication.HEIGHT / 2.0;
    private boolean primaryDown;
    private boolean primaryPending;
    // Clique para os menus (consumido pelo GameEngine a cada quadro) e trava que impede que o clique
    // usado para escolher uma opção de menu também vire um golpe quando o jogo começa
    private boolean menuClickPending;
    private boolean ignoreAttackUntilRelease;

    /**
     * Registra manipuladores de eventos na cena gráfica para manter o conjunto de teclas ativas
     * sincronizado em tempo real com a entrada física do usuário.
     *
     * @param scene Cena JavaFX alvo cujo foco captura as interações de teclado.
     */
    public InputManager(Scene scene) {
        for (Action action : Action.values()) {
            bindings.put(action, action.getDefaultKey());
        }

        // Insere o código da tecla no conjunto imediatamente ao evento de pressionamento
        scene.setOnKeyPressed(e -> {
            if (activeKeys.add(e.getCode())) {
                lastPressedKey = e.getCode();
            }
        });

        // Remove o código da tecla no momento da soltura, encerrando o estado contínuo
        scene.setOnKeyReleased(e -> activeKeys.remove(e.getCode()));
    }

    /**
     * Consulta instantaneamente se determinada tecla encontra-se pressionada no quadro corrente.
     * Utilizado por {@code Player}, {@code GameWorld} e {@code GameEngine} sem bloquear o loop.
     *
     * @param code Constante {@link KeyCode} correspondente à tecla monitorada (ex.: {@code KeyCode.W}).
     * @return {@code true} se a tecla estiver ativa no momento da leitura; {@code false} caso contrário.
     */
    public boolean isKeyPressed(KeyCode code) {
        return activeKeys.contains(code);
    }

    public void attachMouse(Canvas canvas) {
        canvas.setOnMouseMoved(e -> updateMouse(canvas, e));
        canvas.setOnMouseDragged(e -> updateMouse(canvas, e));
        canvas.setOnMousePressed(e -> {
            updateMouse(canvas, e);
            if (e.getButton() == MouseButton.PRIMARY) {
                primaryDown = true;
                primaryPending = true;
                menuClickPending = true;
            }
        });
        canvas.setOnMouseReleased(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                primaryDown = false;
                ignoreAttackUntilRelease = false;
            }
        });
    }

    private void updateMouse(Canvas canvas, MouseEvent e) {
        mouseX = e.getX() / (canvas.getWidth() / GameApplication.WIDTH);
        mouseY = e.getY() / (canvas.getHeight() / GameApplication.HEIGHT);
    }

    public double getMouseX() {
        return mouseX;
    }

    public double getMouseY() {
        return mouseY;
    }

    /**
     * Informa (uma única vez) se houve um clique com o botão primário desde a última chamada.
     * Usado pelos menus.
     */
    public boolean consumeMenuClick() {
        boolean clicked = menuClickPending;
        menuClickPending = false;
        return clicked;
    }

    /**
     * Impede que o clique em andamento seja tratado como ataque (o botão precisa ser solto antes).
     * Chamado quando um clique escolhe uma opção de menu.
     */
    public void swallowCurrentClick() {
        primaryPending = false;
        ignoreAttackUntilRelease = primaryDown;
    }

    public boolean consumeAttackRequest() {
        if (ignoreAttackUntilRelease) {
            primaryPending = false;
            return false;
        }
        boolean requested = primaryPending || primaryDown;
        primaryPending = false;
        return requested;
    }

    public boolean isActionPressed(Action action) {
        return isKeyPressed(bindings.get(action));
    }

    public KeyCode getBinding(Action action) {
        return bindings.get(action);
    }

    public boolean tryRebind(Action action, KeyCode key) {
        if (key == KeyCode.ESCAPE || key == KeyCode.ENTER
                || (key == KeyCode.SPACE && action != Action.INTERACT)
                || key == KeyCode.TAB || key == KeyCode.UP || key == KeyCode.DOWN
                || key == KeyCode.LEFT || key == KeyCode.RIGHT || key == KeyCode.SHIFT
                || key == KeyCode.CONTROL || key == KeyCode.ALT || key == KeyCode.META) {
            return false;
        }
        for (Map.Entry<Action, KeyCode> binding : bindings.entrySet()) {
            if (binding.getKey() != action && binding.getValue() == key) {
                return false;
            }
        }
        bindings.put(action, key);
        return true;
    }

    public KeyCode consumeLastPressedKey() {
        KeyCode key = lastPressedKey;
        lastPressedKey = null;
        return key;
    }

    public void clearPendingKeyPress() {
        lastPressedKey = null;
    }
}

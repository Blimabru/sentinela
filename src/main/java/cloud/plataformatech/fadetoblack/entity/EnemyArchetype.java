package cloud.plataformatech.fadetoblack.entity;

import cloud.plataformatech.fadetoblack.world.Tile;
import javafx.scene.paint.Color;

/**
 * Catálogo tipado (padrão Strategy baseado em Enumeração) que especifica os quatro arquétipos
 * de agentes autônomos presentes na simulação.
 *
 * <p>Cada constante centraliza parâmetros locomotores (velocidade base e cadência de replanejamento
 * do grafo), identidade cromática para renderização de rotas/HUD e funções biológicas que alteram
 * tanto a percepção de custo no algoritmo A* quanto o atrito físico real sobre cada terreno.</p>
 */
public enum EnemyArchetype {

    /** Predador terrestre ágil, com velocidade elevada. */
    WOLF(
            "Lobo",
            "Predador Ágil",
            165.0,
            Color.web("#6b4f3a"),
            Color.web("#d6b98c"),
            0.25,
            false
    ),

    /** Perseguidor terrestre lento, que mantém a perseguição constante. */
    ZOMBIE(
            "Zumbi",
            "Perseguidor Lento",
            65.0,
            Color.web("#536b4f"),
            Color.web("#a3b18a"),
            0.45,
            false
    ),

    /** Feiticeiro terrestre de velocidade moderada, que prefere manter espaço para o alvo. */
    SORCERER(
            "Feiticeiro",
            "Perseguidor Tático",
            100.0,
            Color.web("#4c3b78"),
            Color.web("#b8a1e3"),
            0.35,
            false
    ),

    /** Dragão voador que ignora os modificadores de velocidade e custo dos terrenos caminháveis. */
    DRAGON(
            "Dragão",
            "Predador Voador",
            120.0,
            Color.web("#8f2d24"),
            Color.web("#e07a3f"),
            0.30,
            true
    );

    // Metadados textuais para painéis de diagnóstico
    private final String displayName;
    private final String roleDescription;
    // Velocidade nominal em pixels por segundo sobre terreno neutro (custo 1)
    private final double baseSpeed;
    // Paleta visual usada nos personagens vetoriais, rotas e bordas da HUD de telemetria
    private final Color primaryColor;
    private final Color accentColor;
    // Intervalo em segundos entre recálculos periódicos do algoritmo A* (evita picos de CPU por quadro)
    private final double recalculationDelay;
    private final boolean flying;

    EnemyArchetype(String displayName, String roleDescription, double baseSpeed,
                   Color primaryColor, Color accentColor, double recalculationDelay, boolean flying) {
        this.displayName = displayName;
        this.roleDescription = roleDescription;
        this.baseSpeed = baseSpeed;
        this.primaryColor = primaryColor;
        this.accentColor = accentColor;
        this.recalculationDelay = recalculationDelay;
        this.flying = flying;
    }

    /**
     * Traduz o custo nominal de travessia de um {@link Tile} segundo a biologia deste arquétipo.
     * Esse valor alimenta o cálculo {@code G(n)} no A*, produzindo rotas distintas entre os quatro
     * agentes sobre o mesmo cenário; o dragão voador não atribui custo extra a terrenos lentos.
     *
     * @param tile Célula do mapa avaliada durante a expansão de vizinhos no A*.
     * @return Peso inteiro positivo percebido por este arquétipo ao cruzar o tile.
     */
    public int modifyTerrainCost(Tile tile) {
        return switch (this) {
            case WOLF, ZOMBIE, SORCERER -> tile.getMovementCost();
            case DRAGON -> 1;
        };
    }

    /**
     * Calcula o fator multiplicador aplicado à velocidade física do agente sobre o tile atual.
     * Mantém coerência comportamental entre o planejamento heurístico (A*) e a execução motora.
     *
     * @param tile Célula sob o centro de massa atual da entidade.
     * @return Fator escalar aplicado sobre a velocidade base (ex.: {@code 0.25} no piche, {@code 1.0} imune).
     */
    public double calculateSpeedFactor(Tile tile) {
        return switch (this) {
            case WOLF, ZOMBIE, SORCERER -> tile.getSpeedMultiplier();
            case DRAGON -> 1.0;
        };
    }

    public boolean isFlying() {
        return flying;
    }

    /**
     * Retorna o nome de exibição em português do arquétipo para HUD e rótulos.
     *
     * @return Nome curto da criatura.
     */
    public String getDisplayName() {
        return displayName;
    }

    /**
     * Retorna a classificação tática descritiva da criatura.
     *
     * @return Descrição sintética do papel comportamental.
     */
    public String getRoleDescription() {
        return roleDescription;
    }

    /**
     * Retorna a velocidade locomotora nominal em pixels por segundo.
     *
     * @return Velocidade base antes da aplicação de terrenos ou estados especiais.
     */
    public double getBaseSpeed() {
        return baseSpeed;
    }

    /**
     * Retorna a cor primária característica utilizada no sprite e nos marcadores de rota.
     *
     * @return Cor principal JavaFX do arquétipo.
     */
    public Color getPrimaryColor() {
        return primaryColor;
    }

    /**
     * Retorna a cor de destaque utilizada nas linhas de trajetória A* e cabeçalhos de HUD.
     *
     * @return Cor secundária JavaFX do arquétipo.
     */
    public Color getAccentColor() {
        return accentColor;
    }

    /**
     * Retorna o intervalo padrão (em segundos) entre replanejamentos periódicos do caminho A*.
     * Valores escalonados distribuem a carga de pathfinding e modelam o tempo de reação da IA.
     *
     * @return Período de atualização heurística em segundos.
     */
    public double getRecalculationDelay() {
        return recalculationDelay;
    }
}


package cloud.plataformatech.fadetoblack.entity;

import cloud.plataformatech.fadetoblack.input.InputManager;
import cloud.plataformatech.fadetoblack.input.InputManager.Action;
import cloud.plataformatech.fadetoblack.world.TerrainType;
import cloud.plataformatech.fadetoblack.world.Tile;
import cloud.plataformatech.fadetoblack.world.TileMap;
import javafx.scene.input.KeyCode;

/**
 * Entidade controlada diretamente pelo usuário (O Paladino).
 *
 * <p>Implementa física locomotora sensível à natureza do solo (atrito viscoso em lama/piche/cinzas,
 * conservação inercial exponencial em obsidiana polida), resolução de colisão por eixos
 * desacoplados (AABB com deslizamento em paredes), controle de histerese para portais e exposição
 * de métricas ao painel de telemetria sobre a cabeça.</p>
 */
public class Player {

    // Posição lógica do canto superior esquerdo e caixa de colisão (32x32 dentro de tiles 40x40)
    private double x;
    private double y;
    private final double width = 32.0;
    private final double height = 32.0;
    // Velocidade nominal padrão em pixels por segundo sobre piso neutro
    private final double baseSpeed = 200.0;

    // Vetor de velocidade instantânea utilizado tanto em resposta direta quanto na inércia sobre obsidiana
    private double velocityX = 0.0;
    private double velocityY = 0.0;

    // Temporizador de imunidade pós-teletransporte (histerese) que impede reentrada imediata em loop de portais
    private double portalCooldownTimer = 0.0;

    // --- Métricas de Telemetria em Tempo Real ---
    private double currentSpeed = 0.0;
    private double currentSlowPercent = 0.0;
    private String currentTerrainName = "Pedra";
    private int currentTerrainCost = 1;
    private String statusEffect = "NORMAL";

    // --- Atributos vitais exibidos na HUD gótica ---
    // Vida: quando chega a zero o Paladino tomba (reservado para regras de combate futuras)
    private final double maxHealth = 100.0;
    private double health = 100.0;
    // Fé na Luz: funciona como experiência; o Paladino começa desesperançado e a recupera
    // purgando o mal ou encontrando relíquias, conforme o documento de temática
    private final double maxFaith = 100.0;
    private double faith = 0.0;

    // --- Combate: valores de equilíbrio (centralizados para fácil ajuste) ---
    /** Fé gerada a cada inimigo atingido pelo golpe corpo a corpo. */
    public static final double FAITH_PER_ATTACK = 20.0;
    /** Dano do golpe corpo a corpo. */
    public static final double MELEE_DAMAGE = 25.0;
    /** Intervalo mínimo entre golpes, em segundos. */
    public static final double ATTACK_COOLDOWN = 0.40;
    /** Alcance do golpe além da hitbox, em pixels (curto alcance, ~1 tile). */
    public static final double MELEE_REACH = 34.0;
    /** Largura da zona de golpe perpendicular à direção, em pixels. */
    public static final double MELEE_SPAN = 48.0;
    /** Custo em Fé da magia de cura [Q]. */
    public static final double HEAL_COST = 50.0;
    /** Vida restaurada pela cura. */
    public static final double HEAL_AMOUNT = 30.0;
    /** Custo em Fé do Raio de Luz [E]. */
    public static final double BOLT_COST = 20.0;

    /** Dano que cada inimigo causa ao encostar no Paladino. */
    public static final double CONTACT_DAMAGE = 20.0;
    /** Dano contínuo (vida por segundo) enquanto o centro do Paladino está sobre a lava. */
    public static final double LAVA_DAMAGE_PER_SECOND = 15.0;
    /** Imunidade após levar dano, em segundos (evita perder vida a cada quadro). */
    public static final double HURT_INVULNERABILITY = 1.0;

    private static final double SWING_TIME = 0.18;
    private static final double HEAL_FX_TIME = 0.70;

    // Direção atual da mira (definida pelo cursor) e temporizadores de combate/efeitos
    private Direction facing = Direction.DOWN;
    private double attackCooldownTimer = 0.0;
    private double swingTimer = 0.0;
    private double healFxTimer = 0.0;
    private double hurtTimer = 0.0;
    // Verdadeiro no quadro em que o Paladino está dentro da lava (alimenta o brilho vermelho de dano)
    private boolean burning = false;

    // Animação de caminhada do sprite: avança só enquanto o Paladino se move (mais rápido quanto maior a velocidade)
    private double walkTimer = 0.0;
    private boolean moving = false;

    /**
     * Instancia o jogador nas coordenadas lógicas fornecidas.
     *
     * @param startX Coordenada X inicial em pixels.
     * @param startY Coordenada Y inicial em pixels.
     */
    public Player(double startX, double startY) {
        this.x = startX;
        this.y = startY;
    }

    /**
     * Atualiza a física do protagonista, amostrando entrada direcional, atrito do terreno e colisões AABB.
     *
     * @param deltaTime Intervalo de simulação do quadro em segundos.
     * @param input     Gerenciador de teclado consultado para intenções de movimento (WASD ou Setas).
     * @param tileMap   Mapa ativo consultado para leitura de terreno atual e validação de paredes.
     */
    public void update(double deltaTime, InputManager input, TileMap tileMap) {
        if (portalCooldownTimer > 0) {
            portalCooldownTimer -= deltaTime;
        }

        // Identifica a célula exatamente sob o centro do corpo do jogador (centro da hitbox)
        int currentTileCol = (int) ((this.x + width / 2.0) / TileMap.TILE_SIZE);
        int currentTileRow = (int) ((this.y + height / 2.0) / TileMap.TILE_SIZE);
        Tile currentTile = tileMap.getTile(currentTileCol, currentTileRow);
        TerrainType terrainType = currentTile.getEffectiveType();

        // Atualiza dados de solo consumidos pelo painel HUD overhead
        this.currentTerrainName = terrainType.getDisplayName();
        this.currentTerrainCost = currentTile.getMovementCost();

        double speedMultiplier = currentTile.getSpeedMultiplier();
        // Trava o mínimo em 1.0 no cálculo de lentidão para não exibir percentuais negativos sobre a obsidiana (+35%)
        this.currentSlowPercent = (1.0 - Math.min(1.0, speedMultiplier)) * 100.0;

        // Traduz o efeito mecânico do solo em etiqueta diagnóstica para o usuário
        if (terrainType == TerrainType.MUD) {
            this.statusEffect = "LENTIDÃO (-50%)";
        } else if (terrainType == TerrainType.TAR) {
            this.statusEffect = "ATOLADO (-75%)";
        } else if (terrainType == TerrainType.ASH) {
            this.statusEffect = "CINZAS DENSAS (-65%)";
        } else if (terrainType == TerrainType.OBSIDIAN) {
            this.statusEffect = "DESLIZANDO (+35%)";
        } else if (terrainType == TerrainType.LAVA) {
            this.statusEffect = "QUEIMANDO NA LAVA";
        } else {
            this.statusEffect = "NORMAL";
        }

        // Lava: o Paladino pode atravessá-la, mas perde vida continuamente enquanto estiver dentro
        this.burning = terrainType == TerrainType.LAVA;
        if (burning) {
            takeDamage(LAVA_DAMAGE_PER_SECOND * deltaTime);
        }

        double targetSpeed = baseSpeed * speedMultiplier;

        // Compõe vetor discreto de intenção direcional suportando WASD e setas simultaneamente
        double inputX = 0.0;
        double inputY = 0.0;

        if (input.isActionPressed(Action.MOVE_UP) || input.isKeyPressed(KeyCode.UP)) inputY -= 1.0;
        if (input.isActionPressed(Action.MOVE_DOWN) || input.isKeyPressed(KeyCode.DOWN)) inputY += 1.0;
        if (input.isActionPressed(Action.MOVE_LEFT) || input.isKeyPressed(KeyCode.LEFT)) inputX -= 1.0;
        if (input.isActionPressed(Action.MOVE_RIGHT) || input.isKeyPressed(KeyCode.RIGHT)) inputX += 1.0;

        // Normalização vetorial diagonal: sem dividir pela hipotenusa, andar na diagonal somaria
        // componentes unitários resultando em velocidade sqrt(2) (~41,4%) superior ao limite físico
        if (inputX != 0 && inputY != 0) {
            double len = Math.hypot(inputX, inputY);
            inputX /= len;
            inputY /= len;
        }

        // --- Modelo Físico Dual: Inércia Contínua (Obsidiana) vs. Resposta Imediata (Demais Solos) ---
        if (terrainType == TerrainType.OBSIDIAN) {
            // Integra aceleração gradual e aplica amortecimento exponencial independente de FPS
            // (normalizado para base 60 Hz) de modo que o jogador deslize após soltar as teclas
            double iceFriction = 0.94;
            double iceAcceleration = 600.0 * deltaTime;

            velocityX += inputX * iceAcceleration;
            velocityY += inputY * iceAcceleration;

            velocityX *= Math.pow(iceFriction, deltaTime * 60.0);
            velocityY *= Math.pow(iceFriction, deltaTime * 60.0);

            // Saturação circular de velocidade: limita a magnitude vetorial ao teto máximo da obsidiana
            double currentLen = Math.hypot(velocityX, velocityY);
            if (currentLen > targetSpeed) {
                velocityX = (velocityX / currentLen) * targetSpeed;
                velocityY = (velocityY / currentLen) * targetSpeed;
            }
        } else {
            // Solos convencionais ou viscosos oferecem alto atrito: resposta cinemática imediata sem derrapagem
            velocityX = inputX * targetSpeed;
            velocityY = inputY * targetSpeed;
        }

        this.currentSpeed = Math.hypot(velocityX, velocityY);
        this.moving = currentSpeed > 5.0;
        if (moving) {
            walkTimer += deltaTime * currentSpeed * 0.045;
        }

        // --- Resolução de Colisão AABB com Eixos Desacoplados ---
        // Testar Y e X separadamente permite que o jogador deslize suavemente ao longo de uma parede
        // mesmo enquanto segura uma tecla diagonal contra o obstáculo, evitando travamentos secos
        double nextX = this.x + velocityX * deltaTime;
        double nextY = this.y + velocityY * deltaTime;

        // Valida deslocamento vertical mantendo X atual constante
        if (!checkCollision(this.x, nextY, tileMap)) {
            this.y = nextY;
        } else {
            this.velocityY = 0;
        }

        // Valida deslocamento horizontal usando o Y já resolvido no passo anterior
        if (!checkCollision(nextX, this.y, tileMap)) {
            this.x = nextX;
        } else {
            this.velocityX = 0;
        }
    }

    /**
     * Verifica colisão Axis-Aligned Bounding Box (AABB) testando os quatro vértices extremos da hitbox.
     * Subtrai {@code 0.01 px} nas bordas direita e inferior para que um alinhamento exato com a divisa
     * de um tile sólido adjacente não acuse falsa penetração por arredondamento de ponto flutuante.
     *
     * @param testX   Posição X candidata do canto superior esquerdo.
     * @param testY   Posição Y candidata do canto superior esquerdo.
     * @param tileMap Grade consultada para verificar passabilidade de cada célula tocada.
     * @return {@code true} se qualquer canto tocar um tile não caminhável; {@code false} se livre.
     */
    private boolean checkCollision(double testX, double testY, TileMap tileMap) {
        int leftTile = (int) (testX / TileMap.TILE_SIZE);
        int rightTile = (int) ((testX + width - 0.01) / TileMap.TILE_SIZE);
        int topTile = (int) (testY / TileMap.TILE_SIZE);
        int bottomTile = (int) ((testY + height - 0.01) / TileMap.TILE_SIZE);

        // A lava conta como chão para o Paladino (ele se queima), mas paredes, água e portões continuam bloqueando
        if (!tileMap.getTile(leftTile, topTile).isWalkableForPlayer()) return true;
        if (!tileMap.getTile(rightTile, topTile).isWalkableForPlayer()) return true;
        if (!tileMap.getTile(leftTile, bottomTile).isWalkableForPlayer()) return true;
        if (!tileMap.getTile(rightTile, bottomTile).isWalkableForPlayer()) return true;

        return false;
    }

    /**
     * Teleporta o jogador para novas coordenadas e zera o vetor de velocidade inercial acumulado,
     * impedindo que o impulso remanescente do mapa anterior cause derrapagem no destino.
     *
     * @param newX Nova coordenada horizontal em pixels.
     * @param newY Nova coordenada vertical em pixels.
     */
    public void setPosition(double newX, double newY) {
        this.x = newX;
        this.y = newY;
        this.velocityX = 0;
        this.velocityY = 0;
    }

    /**
     * Indica se o jogador já cumpriu o intervalo de recarga necessário para atravessar outro portal.
     *
     * @return {@code true} se o temporizador de histerese estiver zerado.
     */
    public boolean canTeleport() {
        return portalCooldownTimer <= 0;
    }

    /**
     * Ativa a janela de proteção pós-teletransporte (1,5 segundos) logo após uma troca de bioma.
     */
    public void triggerPortalCooldown() {
        this.portalCooldownTimer = 1.5;
    }

    // --- Getters ---

    /**
     * Retorna a coordenada horizontal lógica em pixels.
     *
     * @return Posição X atual do jogador.
     */
    public double getX() {
        return x;
    }

    /**
     * Retorna a coordenada vertical lógica em pixels.
     *
     * @return Posição Y atual do jogador.
     */
    public double getY() {
        return y;
    }

    /**
     * Retorna a largura da hitbox do jogador em pixels.
     *
     * @return Largura lógica (32 px).
     */
    public double getWidth() {
        return width;
    }

    /**
     * Retorna a altura da hitbox do jogador em pixels.
     *
     * @return Altura lógica (32 px).
     */
    public double getHeight() {
        return height;
    }

    /**
     * Retorna a magnitude escalar da velocidade atual do jogador em pixels por segundo.
     *
     * @return Velocidade resultante atual.
     */
    public double getCurrentSpeed() {
        return currentSpeed;
    }

    /**
     * Retorna a velocidade nominal de referência sobre terreno plano neutro.
     *
     * @return Velocidade base (200 px/s).
     */
    public double getBaseSpeed() {
        return baseSpeed;
    }

    /**
     * Retorna o percentual de penalidade de velocidade aplicado pelo terreno sob o jogador.
     *
     * @return Percentual de lentidão entre 0.0 e 100.0.
     */
    public double getCurrentSlowPercent() {
        return currentSlowPercent;
    }

    /**
     * Retorna o nome descritivo do tipo efetivo de terreno sob os pés do jogador.
     *
     * @return Rótulo do terreno atual.
     */
    public String getCurrentTerrainName() {
        return currentTerrainName;
    }

    /**
     * Retorna o custo nominal de travessia A* associado ao terreno atualmente pisado.
     *
     * @return Peso inteiro do tile atual.
     */
    public int getCurrentTerrainCost() {
        return currentTerrainCost;
    }

    /**
     * Retorna o texto indicador do efeito de status físico ativo para exibição na HUD.
     *
     * @return Rótulo descritivo (ex.: {@code "NORMAL"}, {@code "DESLIZANDO (+35%)"}).
     */
    public String getStatusEffect() {
        return statusEffect;
    }

    // ==========================================================================
    // VIDA E FÉ (alimentam a HUD temática)
    // ==========================================================================

    /** @return Pontos de vida atuais, entre 0 e {@link #getMaxHealth()}. */
    public double getHealth() {
        return health;
    }

    /** @return Capacidade máxima de vida. */
    public double getMaxHealth() {
        return maxHealth;
    }

    /** @return Fé na Luz atual, entre 0 e {@link #getMaxFaith()}. */
    public double getFaith() {
        return faith;
    }

    /** @return Capacidade máxima de fé. */
    public double getMaxFaith() {
        return maxFaith;
    }

    /**
     * Aplica dano ao Paladino, limitando a vida em zero.
     *
     * @param amount Pontos de vida a remover (valores negativos são ignorados).
     */
    public void takeDamage(double amount) {
        health = Math.max(0.0, health - Math.max(0.0, amount));
    }

    /**
     * Restaura vida, limitada ao máximo.
     *
     * @param amount Pontos de vida a recuperar (valores negativos são ignorados).
     */
    public void heal(double amount) {
        health = Math.min(maxHealth, health + Math.max(0.0, amount));
    }

    /**
     * Concede Fé na Luz (purgar inimigos, relíquias, altares), limitada ao máximo.
     *
     * @param amount Pontos de fé a ganhar (valores negativos são ignorados).
     */
    public void gainFaith(double amount) {
        faith = Math.min(maxFaith, faith + Math.max(0.0, amount));
    }

    // ==========================================================================
    // COMBATE
    // ==========================================================================

    /** @return Centro horizontal da hitbox. */
    public double getCenterX() {
        return x + width / 2.0;
    }

    /** @return Centro vertical da hitbox. */
    public double getCenterY() {
        return y + height / 2.0;
    }

    /** Avança os temporizadores de recarga e de efeitos visuais de combate. */
    public void tickCombat(double deltaTime) {
        attackCooldownTimer = Math.max(0.0, attackCooldownTimer - deltaTime);
        swingTimer = Math.max(0.0, swingTimer - deltaTime);
        healFxTimer = Math.max(0.0, healFxTimer - deltaTime);
        hurtTimer = Math.max(0.0, hurtTimer - deltaTime);
    }

    /** @return {@code true} se o Paladino está andando neste quadro (anima as pernas do sprite). */
    public boolean isMoving() {
        return moving;
    }

    /** @return Acumulador de passos: a parte inteira indica o passo atual do ciclo de caminhada. */
    public double getWalkTimer() {
        return walkTimer;
    }

    /** @return Direção cardeal para a qual o Paladino está mirando. */
    public Direction getFacing() {
        return facing;
    }

    /** Atualiza a direção da mira (chamado a cada quadro a partir do cursor). */
    public void setFacing(Direction direction) {
        this.facing = direction;
    }

    /** @return {@code true} se a recarga do golpe terminou. */
    public boolean canAttack() {
        return attackCooldownTimer <= 0.0;
    }

    /** Inicia um golpe: trava a recarga e dispara a animação do corte. */
    public void beginAttack() {
        attackCooldownTimer = ATTACK_COOLDOWN;
        swingTimer = SWING_TIME;
    }

    /** @return Progresso do corte de 0 a 1, ou -1 se não há golpe em andamento. */
    public double getSwingProgress() {
        return swingTimer > 0.0 ? 1.0 - swingTimer / SWING_TIME : -1.0;
    }

    /** Dispara o efeito visual da cura. */
    public void triggerHealFx() {
        healFxTimer = HEAL_FX_TIME;
    }

    /** @return Progresso do efeito de cura de 0 a 1, ou -1 se inativo. */
    public double getHealFxProgress() {
        return healFxTimer > 0.0 ? 1.0 - healFxTimer / HEAL_FX_TIME : -1.0;
    }

    /**
     * Gasta Fé se houver saldo suficiente.
     *
     * @return {@code true} se o custo foi pago; {@code false} (sem alterar a Fé) se faltou saldo.
     */
    public boolean spendFaith(double cost) {
        if (faith < cost) {
            return false;
        }
        faith -= cost;
        return true;
    }

    /**
     * Retângulo do golpe corpo a corpo na direção atual, colado à hitbox do jogador.
     *
     * @return {@code {x, y, largura, altura}} no espaço lógico.
     */
    public double[] getMeleeHitbox() {
        double cx = getCenterX();
        double cy = getCenterY();
        return switch (facing) {
            case RIGHT -> new double[]{x + width, cy - MELEE_SPAN / 2.0, MELEE_REACH, MELEE_SPAN};
            case LEFT -> new double[]{x - MELEE_REACH, cy - MELEE_SPAN / 2.0, MELEE_REACH, MELEE_SPAN};
            case UP -> new double[]{cx - MELEE_SPAN / 2.0, y - MELEE_REACH, MELEE_SPAN, MELEE_REACH};
            case DOWN -> new double[]{cx - MELEE_SPAN / 2.0, y + height, MELEE_SPAN, MELEE_REACH};
        };
    }

    /**
     * Recebe um golpe de inimigo, respeitando a imunidade temporária pós-dano.
     *
     * @param amount Dano a aplicar.
     * @return {@code true} se o dano foi aplicado; {@code false} se estava imune.
     */
    public boolean hurt(double amount) {
        if (hurtTimer > 0.0) {
            return false;
        }
        takeDamage(amount);
        hurtTimer = HURT_INVULNERABILITY;
        return true;
    }

    /** @return Intensidade do brilho de dano, de 1 (recém-ferido) a 0 (sem efeito). */
    public double getHurtFlash() {
        // Dentro da lava o brilho vermelho fica aceso, mesmo sem a janela de imunidade de um golpe
        return Math.max(hurtTimer / HURT_INVULNERABILITY, burning ? 0.5 : 0.0);
    }

    /** Restaura vida total e zera a Fé (usado ao despertar após cair em combate). */
    public void restoreAfterDeath() {
        health = maxHealth;
        faith = 0.0;
        hurtTimer = HURT_INVULNERABILITY;
    }
}

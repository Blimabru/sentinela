package cloud.plataformatech.fadetoblack.entity;

import cloud.plataformatech.fadetoblack.ai.AStarPathfinder;
import cloud.plataformatech.fadetoblack.ai.Node;
import cloud.plataformatech.fadetoblack.world.Tile;
import cloud.plataformatech.fadetoblack.world.TileMap;

import java.util.ArrayDeque;
import java.util.List;

/**
 * Entidade de Inteligência Artificial autônoma responsável por perseguir o jogador.
 *
 * <p>Cada agente instancia seu próprio {@link AStarPathfinder} parametrizado pelas regras de
 * {@link EnemyArchetype}, combina replanejamento periódico com detecção antecipada de bloqueios
 * em obstáculos dinâmicos e publica telemetria completa para o painel overhead.</p>
 */
public class Enemy {

    // Perfil comportamental, biológico e estético deste agente
    private final EnemyArchetype archetype;
    // Coordenadas de canto superior esquerdo no espaço lógico (800x600)
    private double x;
    private double y;
    // Dimensões reduzidas em relação ao tile (32 vs 40 px) para garantir folga de 4 px nas bordas de corredores
    private final double width;
    private final double height;
    // Chefe final: Demônio gigante com muito mais vida e ataques em leque (veja createBoss)
    private final boolean boss;

    // Referência ao ambiente e motor exclusivo de busca heurística desta entidade
    private final TileMap tileMap;
    private final AStarPathfinder pathfinder;
    private List<Node> currentPath;

    // Acumuladores temporais para cadência de recálculo A* e oscilação de sprites animados
    private double pathCalculationTimer = 0.0;
    private double animationTimer = 0.0;

    // --- Métricas de Telemetria e Diagnóstico da IA ---
    private String aiState = "INICIANDO";
    private double currentSpeed = 0.0;
    private double currentSlowPercent = 0.0;
    private String currentTerrainName = "Pedra";
    private int currentTerrainCost = 1;
    private double astarLatencyMs = 0.0;
    private int nodesExplored = 0;
    private int pathCost = 0;
    private int heuristicDistance = 0;

    // --- Vida e reação a golpes ---
    private final double maxHealth;
    private double health;
    // Brilho branco ao ser atingido (segundos restantes)
    private static final double HIT_FLASH_TIME = 0.12;
    private double hitFlashTimer = 0.0;

    // --- Habilidades por arquétipo (valores de equilíbrio centralizados para fácil ajuste) ---
    /** Morcego: distância (px) a partir da qual ele dá o bote rasante. */
    public static final double BAT_LUNGE_RANGE = 120.0;
    /** Morcego: duração do bote, em segundos. */
    public static final double BAT_LUNGE_TIME = 0.40;
    /** Morcego: intervalo mínimo entre botes, em segundos. */
    public static final double BAT_LUNGE_COOLDOWN = 2.2;
    /** Morcego: multiplicador de velocidade durante o bote. */
    public static final double BAT_LUNGE_SPEED_FACTOR = 1.5;
    /** Demônio: alcance mínimo para conjurar (mais perto que isso ele parte para o corpo a corpo). */
    public static final double FIREBALL_MIN_RANGE = 90.0;
    /** Demônio: alcance máximo para conjurar. */
    public static final double FIREBALL_MAX_RANGE = 340.0;
    /** Demônio: intervalo mínimo entre Bolas de Fogo, em segundos. */
    public static final double FIREBALL_COOLDOWN = 2.8;
    /** Demônio: tempo parado "carregando" a bola antes de lançá-la (dá tempo de reagir), em segundos. */
    public static final double FIREBALL_CAST_TIME = 0.55;

    // --- Chefe final (Senhor do Fogo) ---
    /** Chefe: lado do corpo em pixels (um Demônio comum tem 32). */
    public static final double BOSS_SIZE = 56.0;
    /** Chefe: pontos de vida (o golpe do Paladino tira {@link Player#MELEE_DAMAGE}). */
    public static final double BOSS_HEALTH = 500.0;
    /** Chefe: nome exibido na barra de vida. */
    public static final String BOSS_NAME = "Senhor do Fogo";
    /** Chefe: abaixo dessa fração de vida ele entra em fúria (mais rápido e com mais Bolas de Fogo). */
    public static final double BOSS_ENRAGE_RATIO = 0.5;
    /** Chefe: alcance máximo para conjurar. */
    public static final double BOSS_FIREBALL_MAX_RANGE = 420.0;
    // Ponto de mira: metade da largura do Paladino (o alvo é sempre o corpo dele, não o do atirador)
    private static final double TARGET_HALF = 16.0;

    // Direção cardeal para a qual o sprite está virado (4 lados) e animação de caminhada
    private Direction facing = Direction.DOWN;
    private double walkTimer = 0.0;
    private boolean moving = false;

    // Estado das habilidades especiais
    private double lungeTimer = 0.0;
    private double lungeCooldown = 0.0;
    private double castTimer = 0.0;
    // Duração total da conjuração em andamento (o chefe conjura em tempos diferentes do Demônio comum)
    private double castTotal = FIREBALL_CAST_TIME;
    private double fireballCooldown = 1.0;
    private boolean phasing = false;
    // Fila de Bolas de Fogo recém-lançadas (o chefe dispara várias de uma vez, em leque)
    private final ArrayDeque<Fireball> pendingFireballs = new ArrayDeque<>();

    // --- Percepção: o inimigo só persegue quando o Paladino chega perto (ou quando é ferido) ---
    // Ponto de origem (para onde volta ao perder o Paladino) e alcance de detecção em pixels.
    // Alcance infinito reproduz o comportamento antigo (persegue de qualquer distância).
    private final double homeX;
    private final double homeY;
    private final double aggroRange;
    private boolean aggro = false;
    private boolean provoked = false;
    // O inimigo desiste da perseguição quando o Paladino passa de aggroRange * LEASH_FACTOR
    private static final double LEASH_FACTOR = 1.6;

    /**
     * Construtor retrocompatível que cria um agente padrão do arquétipo {@link EnemyArchetype#DEMON}.
     *
     * @param startX  Posição horizontal inicial em pixels.
     * @param startY  Posição vertical inicial em pixels.
     * @param tileMap Referência à grade do mapa ativo.
     */
    public Enemy(double startX, double startY, TileMap tileMap) {
        this(EnemyArchetype.DEMON, startX, startY, tileMap);
    }

    /**
     * Inicializa um agente autônomo configurando posição inicial, motor A* e disparo imediato de rota.
     *
     * @param archetype Arquétipo biológico e comportamental do inimigo.
     * @param startX    Posição horizontal inicial em pixels.
     * @param startY    Posição vertical inicial em pixels.
     * @param tileMap   Mapa de referência para consultas de colisão e navegação.
     */
    public Enemy(EnemyArchetype archetype, double startX, double startY, TileMap tileMap) {
        this(archetype, startX, startY, tileMap, Double.POSITIVE_INFINITY);
    }

    /**
     * Cria um agente que fica vigiando seu ponto de origem e só persegue o Paladino ao detectá-lo.
     *
     * @param archetype  Arquétipo biológico e comportamental do inimigo.
     * @param startX     Posição horizontal inicial (também o ponto de retorno) em pixels.
     * @param startY     Posição vertical inicial (também o ponto de retorno) em pixels.
     * @param tileMap    Mapa de referência para consultas de colisão e navegação.
     * @param aggroRange Distância (px) em que passa a perseguir; {@link Double#POSITIVE_INFINITY} = sempre.
     */
    public Enemy(EnemyArchetype archetype, double startX, double startY, TileMap tileMap, double aggroRange) {
        this(archetype, startX, startY, tileMap, aggroRange, false);
    }

    /**
     * Cria o chefe final: um Demônio gigante ({@value #BOSS_SIZE} px) com {@value #BOSS_HEALTH} de vida que dispara
     * Bolas de Fogo em leque e entra em fúria com metade da vida.
     *
     * @param startX     Posição horizontal inicial (canto superior esquerdo) em pixels.
     * @param startY     Posição vertical inicial (canto superior esquerdo) em pixels.
     * @param tileMap    Mapa de referência para consultas de colisão e navegação.
     * @param aggroRange Distância (px) em que passa a perseguir o Paladino.
     * @return O chefe pronto para entrar em combate.
     */
    public static Enemy createBoss(double startX, double startY, TileMap tileMap, double aggroRange) {
        return new Enemy(EnemyArchetype.DEMON, startX, startY, tileMap, aggroRange, true);
    }

    private Enemy(EnemyArchetype archetype, double startX, double startY, TileMap tileMap, double aggroRange,
                  boolean boss) {
        this.boss = boss;
        this.width = boss ? BOSS_SIZE : 32.0;
        this.height = boss ? BOSS_SIZE : 32.0;
        this.archetype = archetype;
        this.x = startX;
        this.y = startY;
        this.homeX = startX;
        this.homeY = startY;
        this.aggroRange = aggroRange;
        this.tileMap = tileMap;
        this.pathfinder = new AStarPathfinder(tileMap);
        this.currentSpeed = archetype.getBaseSpeed();
        // Pré-carrega o timer no limite de atraso para forçar o cálculo da primeira rota logo no 1º tick
        this.pathCalculationTimer = archetype.getRecalculationDelay();
        // Resistência por arquétipo: o Demônio é o mais robusto, o Morcego o mais frágil
        this.maxHealth = boss ? BOSS_HEALTH : switch (archetype) {
            case DEMON -> 90.0;
            case BAT -> 40.0;
            case GHOST -> 50.0;
        };
        this.health = this.maxHealth;
    }

    /**
     * Executa o ciclo de percepção, decisão e atuação da IA para o quadro corrente.
     *
     * @param deltaTime Tempo decorrido desde o quadro anterior em segundos.
     * @param targetX   Coordenada X do alvo (jogador) em pixels.
     * @param targetY   Coordenada Y do alvo (jogador) em pixels.
     */
    public void update(double deltaTime, double targetX, double targetY) {
        // Multiplica por 5.0 rad/s para obter batimento de asas e flutuação fluidos no Renderer
        animationTimer += deltaTime * 5.0;
        hitFlashTimer = Math.max(0.0, hitFlashTimer - deltaTime);
        pathCalculationTimer += deltaTime;
        moving = false;

        // Amostra o tile exatamente sob o centro geométrico da hitbox do agente
        int currentTileCol = (int) ((this.x + width / 2.0) / TileMap.TILE_SIZE);
        int currentTileRow = (int) ((this.y + height / 2.0) / TileMap.TILE_SIZE);
        Tile currentTile = tileMap.getTile(currentTileCol, currentTileRow);

        // Avalia atrito físico e registra indicadores de terreno para a telemetria overhead
        double terrainSpeedFactor = archetype.calculateSpeedFactor(currentTile);
        this.currentTerrainName = currentTile.getEffectiveType().getDisplayName();
        this.currentTerrainCost = archetype.modifyTerrainCost(currentTile);
        this.currentSlowPercent = (1.0 - terrainSpeedFactor) * 100.0;

        // Aplica regra tática exclusiva do arquétipo sobre a velocidade base
        double effectiveBaseSpeed = archetype.getBaseSpeed();
        if (boss) {
            // O chefe é um pouco mais rápido que um Demônio e fica ainda mais veloz em fúria
            effectiveBaseSpeed *= isEnraged() ? 1.30 : 1.12;
        }
        double distToPlayer = Math.hypot((targetX - this.x), (targetY - this.y));

        // Percepção: decide se persegue o Paladino ou volta a vigiar o ponto de origem
        updateAggro(distToPlayer);
        double goalX = aggro ? targetX : homeX;
        double goalY = aggro ? targetY : homeY;

        if (!aggro) {
            castTimer = 0.0;
            lungeTimer = 0.0;
            if (Math.hypot(homeX - this.x, homeY - this.y) < 6.0) {
                // Em casa e sem ver o Paladino: fica parado de guarda
                this.aiState = "VIGIANDO";
                this.currentSpeed = 0.0;
                this.currentPath = null;
                this.phasing = !archetype.canWalkOn(currentTile);
                return;
            }
            this.aiState = "RETORNANDO";
        } else if (archetype == EnemyArchetype.DEMON) {
            fireballCooldown = Math.max(0.0, fireballCooldown - deltaTime);

            // Conjurando: o Demônio para, vira para o Paladino e, ao fim do tempo, lança a Bola de Fogo
            if (castTimer > 0.0) {
                castTimer -= deltaTime;
                this.aiState = "CONJURANDO FOGO";
                this.currentSpeed = 0.0;
                this.facing = Direction.fromVector(targetX - this.x, targetY - this.y);
                if (castTimer <= 0.0) {
                    castTimer = 0.0;
                    launchFireball(targetX, targetY);
                }
                return;
            }

            // Máquina de estados tática do Demônio: ao entrar em alcance de emboscada (< 160 px),
            // ativa estado de Fúria Melee com bônus de +30% sobre a velocidade nominal
            if (distToPlayer < 160.0) {
                effectiveBaseSpeed *= 1.30;
                this.aiState = "FÚRIA MELEE";
            } else {
                this.aiState = "PERSEGUINDO";
            }

            // Ataque à distância: precisa de cooldown pronto, alcance válido e linha de visão livre de paredes
            if (fireballCooldown <= 0.0
                    && distToPlayer >= FIREBALL_MIN_RANGE
                    && distToPlayer <= (boss ? BOSS_FIREBALL_MAX_RANGE : FIREBALL_MAX_RANGE)
                    && hasLineOfSight(targetX, targetY)) {
                castTotal = boss ? (isEnraged() ? 0.45 : 0.65) : FIREBALL_CAST_TIME;
                castTimer = castTotal;
                fireballCooldown = boss ? (isEnraged() ? 1.5 : 2.2) : FIREBALL_COOLDOWN;
            }
        } else if (archetype == EnemyArchetype.BAT) {
            lungeCooldown = Math.max(0.0, lungeCooldown - deltaTime);
            if (lungeTimer > 0.0) {
                // Bote rasante: rajada de velocidade em cima do Paladino
                lungeTimer -= deltaTime;
                effectiveBaseSpeed *= BAT_LUNGE_SPEED_FACTOR;
                this.aiState = "BOTE RASANTE";
            } else {
                this.aiState = "ECO-CAÇADA";
                if (distToPlayer < BAT_LUNGE_RANGE && lungeCooldown <= 0.0) {
                    lungeTimer = BAT_LUNGE_TIME;
                    lungeCooldown = BAT_LUNGE_COOLDOWN;
                }
            }
        }

        // Velocidade linear resultante combinando estado tático e penalidade do terreno
        this.currentSpeed = effectiveBaseSpeed * terrainSpeedFactor;

        // Espírito: não usa A*. Flutua em linha reta até o Paladino, atravessando paredes, portões e pontes
        if (archetype.canPhaseThroughWalls()) {
            this.phasing = !archetype.canWalkOn(currentTile);
            if (aggro) {
                this.aiState = phasing ? "ATRAVESSANDO PAREDE" : "FLUTUANDO";
            }
            floatTowards(deltaTime, goalX, goalY);
            return;
        }

        // Replanejamento reativo + periódico: força recálculo imediato caso um obstáculo bloqueie os
        // próximos nós antes mesmo de expirar o intervalo periódico do arquétipo
        if (isCurrentPathBlocked()) {
            recalculatePath(goalX, goalY);
        } else if (pathCalculationTimer >= archetype.getRecalculationDelay()) {
            recalculatePath(goalX, goalY);
        }

        // Converte os waypoints discretos do grafo em movimento vetorial contínuo
        followPath(deltaTime);
    }

    /**
     * Atualiza o estado de alerta com histerese: entra em alerta ao chegar dentro do alcance de detecção
     * (ou ao ser ferido) e só desiste quando o Paladino passa de {@code aggroRange * LEASH_FACTOR}.
     */
    private void updateAggro(double distToPlayer) {
        if (provoked || distToPlayer <= aggroRange) {
            aggro = true;
        }
        if (distToPlayer > aggroRange * LEASH_FACTOR) {
            aggro = false;
            provoked = false;
        }
    }

    /**
     * Pede o recálculo da rota no próximo {@link #update}, já com o destino correto (Paladino ou ponto de
     * origem). Usado pelo mundo quando portões/pontes mudam a topologia do mapa.
     */
    public void requestReplan() {
        pathCalculationTimer = archetype.getRecalculationDelay();
    }

    /**
     * Voo direto do Espírito: avança em linha reta rumo ao alvo ignorando completamente o mapa
     * (só é mantido dentro da área de jogo).
     */
    private void floatTowards(double deltaTime, double targetX, double targetY) {
        double dx = targetX - this.x;
        double dy = targetY - this.y;
        double distance = Math.hypot(dx, dy);
        if (distance <= 2.0) {
            return;
        }
        double step = Math.min(currentSpeed * deltaTime, distance);
        this.x += (dx / distance) * step;
        this.y += (dy / distance) * step;

        double maxX = tileMap.getCols() * TileMap.TILE_SIZE - width;
        double maxY = tileMap.getRows() * TileMap.TILE_SIZE - height;
        this.x = Math.max(0.0, Math.min(maxX, this.x));
        this.y = Math.max(0.0, Math.min(maxY, this.y));

        this.facing = Direction.fromVector(dx, dy);
        this.moving = true;
        this.walkTimer += deltaTime * currentSpeed * 0.045;
    }

    /**
     * Cria a Bola de Fogo mirada no centro do Paladino no instante do disparo. O {@code GameWorld}
     * recolhe o projétil com {@link #pollFireball()}.
     */
    private void launchFireball(double targetX, double targetY) {
        double originX = this.x + width / 2.0;
        double originY = this.y + height / 2.0;
        double dirX = (targetX + TARGET_HALF) - originX;
        double dirY = (targetY + TARGET_HALF) - originY;
        // Demônio comum: 1 bola. Chefe: leque de 3 bolas (5 em fúria), com 0,30 rad entre elas
        int shots = !boss ? 1 : (isEnraged() ? 5 : 3);
        double spread = 0.30;
        double spawnDistance = boss ? width / 2.0 + 4.0 : 18.0;
        for (int i = 0; i < shots; i++) {
            double angle = (i - (shots - 1) / 2.0) * spread;
            double dx = dirX * Math.cos(angle) - dirY * Math.sin(angle);
            double dy = dirX * Math.sin(angle) + dirY * Math.cos(angle);
            double len = Math.max(1e-6, Math.hypot(dx, dy));
            // Nasce um pouco à frente do corpo do Demônio, na direção do tiro
            pendingFireballs.add(new Fireball(originX + dx / len * spawnDistance,
                    originY + dy / len * spawnDistance, dx, dy));
        }
    }

    /**
     * Linha de visão: amostra o segmento centro-do-Demônio -> centro-do-alvo a cada 8 px e falha se
     * alguma célula for intransponível (parede, portão ou ponte fechados).
     */
    private boolean hasLineOfSight(double targetX, double targetY) {
        double ox = this.x + width / 2.0;
        double oy = this.y + height / 2.0;
        double tx = targetX + TARGET_HALF;
        double ty = targetY + TARGET_HALF;
        double dist = Math.hypot(tx - ox, ty - oy);
        int steps = (int) Math.ceil(dist / 8.0);
        for (int i = 1; i < steps; i++) {
            double t = (double) i / steps;
            int col = (int) Math.floor((ox + (tx - ox) * t) / TileMap.TILE_SIZE);
            int row = (int) Math.floor((oy + (ty - oy) * t) / TileMap.TILE_SIZE);
            if (tileMap.getTile(col, row).blocksProjectiles()) {
                return false;
            }
        }
        return true;
    }

    /**
     * Entrega (uma única vez) a Bola de Fogo recém-conjurada, se houver.
     *
     * @return O projétil criado neste quadro ou {@code null}.
     */
    public Fireball pollFireball() {
        return pendingFireballs.poll();
    }

    /**
     * Invoca diretamente o algoritmo A* e atualiza as métricas de desempenho armazenadas nesta entidade.
     * Chamado periodicamente em {@link #update} ou imediatamente pelo {@code GameWorld} quando
     * um portão/ponte altera a topologia do mapa.
     *
     * @param targetX Posição X de destino em pixels.
     * @param targetY Posição Y de destino em pixels.
     */
    public void recalculatePath(double targetX, double targetY) {
        pathCalculationTimer = 0.0;
        // O Espírito atravessa paredes em linha reta: não há rota de grafo para calcular
        if (archetype.canPhaseThroughWalls()) {
            return;
        }

        // Converte os centros geométricos de origem e alvo do espaço contínuo (px) para índices da grade
        int startCol = (int) ((this.x + width / 2.0) / TileMap.TILE_SIZE);
        int startRow = (int) ((this.y + height / 2.0) / TileMap.TILE_SIZE);

        int targetCol = (int) ((targetX + width / 2.0) / TileMap.TILE_SIZE);
        int targetRow = (int) ((targetY + height / 2.0) / TileMap.TILE_SIZE);

        // Paladino dentro da lava e este agente não anda nela (só o Demônio anda): persegue até a margem mais próxima
        if (!archetype.canWalkOn(tileMap.getTile(targetCol, targetRow))) {
            int[] shore = nearestWalkableCell(targetCol, targetRow);
            targetCol = shore[0];
            targetRow = shore[1];
        }

        // Injeta via expressão lambda o modificador biológico do arquétipo no motor A*
        currentPath = pathfinder.findPath(startCol, startRow, targetCol, targetRow,
                tile -> archetype.modifyTerrainCost(tile), archetype::canWalkOn);

        // Sincroniza instantaneamente os contadores de telemetria pós-busca
        this.astarLatencyMs = pathfinder.getLastCalculationTimeMs();
        this.nodesExplored = pathfinder.getNodesExplored();
        this.pathCost = pathfinder.getLastPathCost();
        this.heuristicDistance = pathfinder.getLastInitialHCost();
    }

    /**
     * Procura, em anéis crescentes (até 6 células), a célula transitável mais próxima de {@code (col, row)}.
     * Usada quando o alvo está sobre a lava: o A* não aceita destino bloqueado, então o monstro vai até a margem.
     *
     * @return {@code {coluna, linha}} da margem; a própria célula se nada transitável for encontrado.
     */
    private int[] nearestWalkableCell(int col, int row) {
        int[] best = {col, row};
        double bestDist = Double.MAX_VALUE;
        for (int radius = 1; radius <= 6 && bestDist == Double.MAX_VALUE; radius++) {
            for (int dc = -radius; dc <= radius; dc++) {
                for (int dr = -radius; dr <= radius; dr++) {
                    if (Math.max(Math.abs(dc), Math.abs(dr)) != radius) continue;
                    if (!archetype.canWalkOn(tileMap.getTile(col + dc, row + dr))) continue;
                    double dist = Math.hypot(dc, dr);
                    if (dist < bestDist) {
                        bestDist = dist;
                        best = new int[]{col + dc, row + dr};
                    }
                }
            }
        }
        return best;
    }

    /**
     * Realiza inspeção antecipada (lookahead) nos próximos 3 waypoints da rota planejada para detectar
     * se algum obstáculo dinâmico (portão ou ponte) fechou subitamente à frente do agente.
     *
     * @return {@code true} se ao menos um dos 3 próximos nós estiver intransponível; {@code false} caso contrário.
     */
    private boolean isCurrentPathBlocked() {
        if (currentPath == null || currentPath.isEmpty()) return false;
        int lookahead = Math.min(3, currentPath.size());
        for (int i = 0; i < lookahead; i++) {
            Node node = currentPath.get(i);
            Tile t = tileMap.getTile(node.getCol(), node.getRow());
            if (!archetype.canWalkOn(t)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Executa o seguimento de trajetória (waypoint steering) em direção ao próximo nó do A*.
     * Normaliza o vetor direção para manter velocidade escalar constante e remove o nó da fila ao
     * aproximar-se dentro da tolerância de chegada ({@code <= 3.0 px}), prevenindo oscilação sobre o centro.
     *
     * @param deltaTime Intervalo de simulação do quadro em segundos.
     */
    private void followPath(double deltaTime) {
        if (currentPath == null || currentPath.isEmpty()) {
            return;
        }

        Node nextStep = currentPath.get(0);
        // Calcula a posição superior esquerda que alinha exatamente o centro da entidade ao centro do tile alvo
        double targetPixelX = (nextStep.getCol() * TileMap.TILE_SIZE) + (TileMap.TILE_SIZE - width) / 2.0;
        double targetPixelY = (nextStep.getRow() * TileMap.TILE_SIZE) + (TileMap.TILE_SIZE - height) / 2.0;

        double dx = targetPixelX - this.x;
        double dy = targetPixelY - this.y;
        double distance = Math.hypot(dx, dy);

        if (distance > 3.0) {
            // Vetor unitário (dx/distance, dy/distance) garante velocidade exatamente igual a currentSpeed;
            // o passo é limitado à distância restante para que o Morcego (rápido) não ultrapasse o waypoint
            double step = Math.min(currentSpeed * deltaTime, distance);
            this.x += (dx / distance) * step;
            this.y += (dy / distance) * step;
            this.facing = Direction.fromVector(dx, dy);
            this.moving = true;
            this.walkTimer += deltaTime * currentSpeed * 0.045;
        } else {
            // Waypoint alcançado: consome a cabeça da fila para avançar imediatamente ao próximo passo
            currentPath.remove(0);
        }
    }

    /**
     * Reposiciona o agente abruptamente (por exemplo, após transições de mapa) e invalida a rota antiga.
     *
     * @param newX Nova coordenada horizontal em pixels.
     * @param newY Nova coordenada vertical em pixels.
     */
    public void setPosition(double newX, double newY) {
        this.x = newX;
        this.y = newY;
        this.currentPath = null;
        this.pathCalculationTimer = archetype.getRecalculationDelay();
        this.castTimer = 0.0;
        this.lungeTimer = 0.0;
        this.pendingFireballs.clear();
    }

    // --- Getters de Renderização e Métricas ---

    /**
     * Retorna o arquétipo definidor deste inimigo.
     *
     * @return Instância de {@link EnemyArchetype}.
     */
    public EnemyArchetype getArchetype() {
        return archetype;
    }

    /**
     * Retorna a coordenada horizontal do canto superior esquerdo em pixels.
     *
     * @return Posição X lógica.
     */
    public double getX() {
        return x;
    }

    /**
     * Retorna a coordenada vertical do canto superior esquerdo em pixels.
     *
     * @return Posição Y lógica.
     */
    public double getY() {
        return y;
    }

    /**
     * Retorna a largura da hitbox do agente em pixels.
     *
     * @return Largura padrão (32 px).
     */
    public double getWidth() {
        return width;
    }

    /**
     * Retorna a altura da hitbox do agente em pixels.
     *
     * @return Altura padrão (32 px).
     */
    public double getHeight() {
        return height;
    }

    /**
     * Retorna a lista de nós restante da rota A* atualmente seguida.
     *
     * @return Lista de waypoints ou {@code null} se ainda não calculada.
     */
    public List<Node> getCurrentPath() {
        return currentPath;
    }

    /**
     * Retorna o rótulo do estado comportamental atual (ex.: {@code "FÚRIA MELEE"}, {@code "ECO-CAÇADA"}).
     *
     * @return Texto identificador do estado tático da IA.
     */
    public String getAiState() {
        return aiState;
    }

    /**
     * Retorna a velocidade efetiva final em pixels por segundo neste quadro.
     *
     * @return Velocidade escalar corrente.
     */
    public double getCurrentSpeed() {
        return currentSpeed;
    }

    /**
     * Retorna a redução percentual de velocidade causada pelo terreno atual.
     *
     * @return Percentual de lentidão entre 0.0 e 100.0.
     */
    public double getCurrentSlowPercent() {
        return currentSlowPercent;
    }

    /**
     * Retorna o nome legível do terreno sob os pés do agente.
     *
     * @return Nome do tipo efetivo do tile atual.
     */
    public String getCurrentTerrainName() {
        return currentTerrainName;
    }

    /**
     * Retorna o peso heurístico do tile atual já ajustado pelo arquétipo do agente.
     *
     * @return Custo efetivo percebido no solo corrente.
     */
    public int getCurrentTerrainCost() {
        return currentTerrainCost;
    }

    /**
     * Retorna o tempo de processamento da última busca A* em milissegundos.
     *
     * @return Latência registrada pelo pathfinder.
     */
    public double getAstarLatencyMs() {
        return astarLatencyMs;
    }

    /**
     * Retorna quantos vértices da grade foram avaliados na última execução do A*.
     *
     * @return Número de nós expandidos.
     */
    public int getNodesExplored() {
        return nodesExplored;
    }

    /**
     * Retorna o custo real {@code G} acumulado do caminho planejado pelo A*.
     *
     * @return Soma dos pesos ao longo da trajetória.
     */
    public int getPathCost() {
        return pathCost;
    }

    /**
     * Retorna a estimativa heurística inicial {@code H} calculada no início da última busca.
     *
     * @return Distância de Manhattan até o alvo na última busca.
     */
    public int getHeuristicDistance() {
        return heuristicDistance;
    }

    /**
     * Retorna o número de passos restantes até alcançar o jogador na rota atual.
     *
     * @return Quantidade de waypoints pendentes ou 0 se vazia.
     */
    public int getStepsRemaining() {
        return currentPath != null ? currentPath.size() : 0;
    }

    /**
     * Retorna o acumulador de fase em radianos utilizado na animação procedural do sprite.
     *
     * @return Valor temporal contínuo de animação.
     */
    public double getAnimationTimer() {
        return animationTimer;
    }

    /** @return Direção cardeal para a qual o sprite está virado (4 lados). */
    public Direction getFacing() {
        return facing;
    }

    /** @return Acumulador de passos: a parte inteira indica o passo atual do ciclo de caminhada. */
    public double getWalkTimer() {
        return walkTimer;
    }

    /** @return {@code true} se o agente se moveu neste quadro. */
    public boolean isMoving() {
        return moving;
    }

    /** @return {@code true} se o Espírito está com o centro dentro de uma parede/obstáculo (atravessando). */
    public boolean isPhasing() {
        return phasing;
    }

    /** @return Progresso da conjuração do Demônio de 0 a 1, ou -1 se ele não está conjurando. */
    public double getCastProgress() {
        return castTimer > 0.0 ? 1.0 - castTimer / castTotal : -1.0;
    }

    /** @return {@code true} se este inimigo é o chefe final. */
    public boolean isBoss() {
        return boss;
    }

    /** @return {@code true} se é o chefe e a vida caiu abaixo de {@link #BOSS_ENRAGE_RATIO} (fase de fúria). */
    public boolean isEnraged() {
        return boss && health <= maxHealth * BOSS_ENRAGE_RATIO;
    }

    /** @return {@code true} se o inimigo está em alerta (perseguindo o Paladino). */
    public boolean isAggro() {
        return aggro;
    }

    /** @return {@code true} enquanto o Morcego está no bote rasante. */
    public boolean isLunging() {
        return lungeTimer > 0.0;
    }

    // ==========================================================================
    // VIDA
    // ==========================================================================

    /** @return Vida atual. */
    public double getHealth() {
        return health;
    }

    /** @return Vida máxima do arquétipo. */
    public double getMaxHealth() {
        return maxHealth;
    }

    /** @return {@code true} quando a vida chegou a zero. */
    public boolean isDead() {
        return health <= 0.0;
    }

    /** @return Intensidade do brilho de impacto, de 0 (nenhum) a 1 (recém-atingido). */
    public double getHitFlash() {
        return hitFlashTimer / HIT_FLASH_TIME;
    }

    /**
     * Aplica dano e liga o brilho de impacto.
     *
     * @param amount Pontos de vida a remover (negativos são ignorados).
     */
    public void takeDamage(double amount) {
        health = Math.max(0.0, health - Math.max(0.0, amount));
        hitFlashTimer = HIT_FLASH_TIME;
        provoked = true;
    }
}

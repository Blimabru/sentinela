package cloud.plataformatech.fadetoblack.world;

import cloud.plataformatech.fadetoblack.app.GameApplication;
import cloud.plataformatech.fadetoblack.entity.Direction;
import cloud.plataformatech.fadetoblack.entity.Enemy;
import cloud.plataformatech.fadetoblack.entity.EnemyArchetype;
import cloud.plataformatech.fadetoblack.entity.Fireball;
import cloud.plataformatech.fadetoblack.entity.Player;
import cloud.plataformatech.fadetoblack.entity.Projectile;
import cloud.plataformatech.fadetoblack.input.InputManager;
import cloud.plataformatech.fadetoblack.input.InputManager.Action;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/**
 * Fachada central do domínio de simulação do jogo.
 *
 * <p>Orquestra o estado completo do universo ativo: grade espacial ({@link TileMap}), entidade
 * controlada pelo usuário ({@link Player}), equipe de três agentes autônomos ({@link Enemy}),
 * transições entre biomas via portais, interação manual com obstáculos dinâmicos e sistema de
 * notificações flutuantes na HUD.</p>
 */
public class GameWorld {

    // Protagonista controlado pelo usuário
    private final Player player;
    // Conjunto ativo dos três arquétipos de IA perseguindo o jogador simultaneamente
    private final List<Enemy> enemies = new ArrayList<>();
    // Matriz do mapa corrente com bioma, terrenos, obstáculos e portais
    private final TileMap tileMap;

    // Câmera: canto superior esquerdo da janela de 800x600 sobre o mapa (inteiros, para pixels nítidos).
    // Só rola em mapas maiores que a tela (ex.: Masmorra 40x30); nos demais fica em (0, 0).
    private double cameraX = 0.0;
    private double cameraY = 0.0;
    // Fim de jogo: ligado quando a vida do Paladino chega a zero (o mundo para até o GameEngine reiniciar)
    private boolean gameOver = false;
    // Chefe final das Terras do Fogo (null fora delas ou depois de morto) e fim de jogo por vitória
    private Enemy boss = null;
    private boolean victory = false;
    // Quantos inimigos o bioma atual criou (a lista diminui conforme eles morrem)
    private int enemiesSpawned = 0;

    // Raios de Luz em voo
    private final List<Projectile> projectiles = new ArrayList<>();
    // Bolas de Fogo lançadas pelos Demônios
    private final List<Fireball> fireballs = new ArrayList<>();

    // Travas edge-trigger: uma ação por pressionamento de ESPAÇO (portões), Q (cura) e E (Raio de Luz)
    private boolean spaceKeyWasPressed = false;
    private boolean qKeyWasPressed = false;
    private boolean eKeyWasPressed = false;
    // Mensagem de aviso temporária renderizada em destaque na HUD superior
    private String lastNotification = "Bem-vindo ao Project Fade to Black";
    private double notificationTimer = 5.0;

    /**
     * Inicializa o mundo de jogo posicionando o jogador no bioma inicial ({@link MapType#FOREST})
     * e gerando a primeira formação de inimigos autônomos.
     */
    public GameWorld() {
        this.tileMap = new TileMap(MapType.FOREST);
        this.player = new Player(MapType.FOREST.getSpawnCol() * TileMap.TILE_SIZE,
                MapType.FOREST.getSpawnRow() * TileMap.TILE_SIZE);
        spawnEnemiesForMap(MapType.FOREST);
        updateCamera();
    }

    /**
     * Limpa a lista anterior e posiciona os três arquétipos ({@code DEMON}, {@code BAT}, {@code GHOST})
     * em coordenadas estratégicas próprias de cada bioma para evidenciar divergências de rota no A*.
     *
     * @param mapType Bioma recém-carregado onde os agentes serão instanciados.
     */
    private void spawnEnemiesForMap(MapType mapType) {
        enemies.clear();
        enemiesSpawned = 0;
        boss = null;

        switch (mapType) {
            case DUNGEON -> spawnDungeonEnemies();
            case FOREST -> spawnForestEnemies();
            case LAVA -> spawnLavaEnemies();
        }
        enemiesSpawned = enemies.size();
    }

    // Alcance de detecção (px) por arquétipo nos biomas grandes (Floresta, Masmorra e Terras do Fogo): os inimigos vigiam suas salas e só perseguem
    // quando o Paladino chega perto (o Morcego "ouve" de mais longe; o Demônio é o menos atento).
    private static final double DEMON_AGGRO = 280.0;
    private static final double BAT_AGGRO = 360.0;
    private static final double GHOST_AGGRO = 320.0;
    // O chefe enxerga bem de longe: acorda assim que o Paladino entra na câmara do portal
    private static final double BOSS_AGGRO = 420.0;

    /**
     * Posiciona os 16 inimigos da Masmorra (8 Demônios, 4 Morcegos e 4 Espíritos) distribuídos pelas salas:
     * a sala inicial (A) é tranquila e a dificuldade sobe no salão central (G) e na sala do portal (H).
     */
    private void spawnDungeonEnemies() {
        // A - sala inicial: só um morcego distante, que acorda se o Paladino se aproximar
        spawn(EnemyArchetype.BAT, 11, 8, 240.0);
        // B - câmara norte (piche no centro)
        spawn(EnemyArchetype.DEMON, 23, 8, DEMON_AGGRO);
        spawn(EnemyArchetype.BAT, 16, 2, BAT_AGGRO);
        // C - câmara nordeste
        spawn(EnemyArchetype.GHOST, 36, 7, GHOST_AGGRO);
        spawn(EnemyArchetype.DEMON, 30, 8, DEMON_AGGRO);
        // W - ala oeste
        spawn(EnemyArchetype.DEMON, 7, 18, DEMON_AGGRO);
        // G - salão central: arena com mais inimigos, o altar e os pilares dão cobertura contra o fogo
        spawn(EnemyArchetype.DEMON, 15, 14, DEMON_AGGRO);
        spawn(EnemyArchetype.DEMON, 24, 15, DEMON_AGGRO);
        spawn(EnemyArchetype.BAT, 22, 12, BAT_AGGRO);
        spawn(EnemyArchetype.GHOST, 28, 13, GHOST_AGGRO);
        // E - ala leste
        spawn(EnemyArchetype.GHOST, 36, 13, GHOST_AGGRO);
        // D - cripta sudoeste
        spawn(EnemyArchetype.DEMON, 10, 27, DEMON_AGGRO);
        // F - pântano sul
        spawn(EnemyArchetype.GHOST, 20, 23, GHOST_AGGRO);
        // H - sala do portal: guardas finais
        spawn(EnemyArchetype.DEMON, 33, 23, DEMON_AGGRO);
        spawn(EnemyArchetype.DEMON, 36, 27, DEMON_AGGRO);
        spawn(EnemyArchetype.BAT, 30, 27, BAT_AGGRO);
    }

    /**
     * Posiciona os 13 inimigos da Floresta (5 Demônios, 4 Morcegos e 4 Espíritos). É o primeiro bioma, então
     * o acampamento inicial fica vazio e os grupos se espalham pelas duas margens do rio.
     */
    private void spawnForestEnemies() {
        // Margem oeste
        spawn(EnemyArchetype.BAT, 10, 8, 240.0);
        spawn(EnemyArchetype.DEMON, 6, 13, DEMON_AGGRO);
        spawn(EnemyArchetype.GHOST, 17, 5, GHOST_AGGRO);
        spawn(EnemyArchetype.BAT, 16, 12, BAT_AGGRO);
        spawn(EnemyArchetype.DEMON, 15, 17, DEMON_AGGRO);
        spawn(EnemyArchetype.GHOST, 12, 25, GHOST_AGGRO);
        // Margem leste, parte norte (perto do portal da Masmorra)
        spawn(EnemyArchetype.DEMON, 26, 4, DEMON_AGGRO);
        spawn(EnemyArchetype.BAT, 31, 8, BAT_AGGRO);
        spawn(EnemyArchetype.GHOST, 35, 3, GHOST_AGGRO);
        spawn(EnemyArchetype.DEMON, 36, 4, DEMON_AGGRO);
        // Margem leste, parte sul
        spawn(EnemyArchetype.BAT, 26, 19, BAT_AGGRO);
        spawn(EnemyArchetype.DEMON, 30, 22, DEMON_AGGRO);
        spawn(EnemyArchetype.GHOST, 34, 26, GHOST_AGGRO);
    }

    /**
     * Posiciona os 15 inimigos comuns das Terras do Fogo (7 Demônios, 4 Morcegos e 4 Espíritos) distribuídos pelos
     * setores do vulcão, mais o chefe final. É o último bioma: o setor da chegada é mais calmo e a câmara do
     * portal de saída, do outro lado do riacho de lava, tem os guardas e o chefe.
     */
    private void spawnLavaEnemies() {
        // Setor noroeste (chegada): um morcego distante, que só acorda se o Paladino se aproximar
        spawn(EnemyArchetype.BAT, 12, 6, 240.0);
        spawn(EnemyArchetype.DEMON, 16, 4, DEMON_AGGRO);
        spawn(EnemyArchetype.GHOST, 18, 10, GHOST_AGGRO);
        spawn(EnemyArchetype.DEMON, 9, 12, DEMON_AGGRO);
        // Setor nordeste (além do paredão de basalto)
        spawn(EnemyArchetype.DEMON, 25, 5, DEMON_AGGRO);
        spawn(EnemyArchetype.BAT, 30, 12, BAT_AGGRO);
        spawn(EnemyArchetype.GHOST, 35, 7, GHOST_AGGRO);
        spawn(EnemyArchetype.DEMON, 28, 10, DEMON_AGGRO);
        // Câmara sudoeste
        spawn(EnemyArchetype.DEMON, 11, 19, DEMON_AGGRO);
        spawn(EnemyArchetype.GHOST, 7, 27, GHOST_AGGRO);
        // Centro-sul: vigia o pouso das pontes do rio principal
        spawn(EnemyArchetype.DEMON, 21, 17, DEMON_AGGRO);
        spawn(EnemyArchetype.BAT, 24, 22, BAT_AGGRO);
        spawn(EnemyArchetype.GHOST, 17, 26, GHOST_AGGRO);
        // Câmara do portal (sudeste): guardas finais
        spawn(EnemyArchetype.DEMON, 31, 23, DEMON_AGGRO);
        spawn(EnemyArchetype.BAT, 30, 19, BAT_AGGRO);
        // Chefe final: o Senhor do Fogo guarda o portal de saída, no canto sudeste
        double bossOffset = (TileMap.TILE_SIZE - Enemy.BOSS_SIZE) / 2.0;
        boss = Enemy.createBoss(35 * TileMap.TILE_SIZE + bossOffset, 26 * TileMap.TILE_SIZE + bossOffset,
                tileMap, BOSS_AGGRO);
        enemies.add(boss);
    }

    /** Cria um inimigo centralizado no tile (col, row) com o alcance de detecção informado. */
    private void spawn(EnemyArchetype archetype, int col, int row, double aggroRange) {
        double offset = (TileMap.TILE_SIZE - 32.0) / 2.0;
        enemies.add(new Enemy(archetype, col * TileMap.TILE_SIZE + offset, row * TileMap.TILE_SIZE + offset,
                tileMap, aggroRange));
    }

    /**
     * Executa uma transição imediata de cenário (disparada por portais, tecla {@code T} ou modo de captura).
     * Reconstrói o mapa, reposiciona o jogador zerando sua inércia, ativa cooldown de portal,
     * recria os inimigos e exibe notificação visual na HUD.
     *
     * @param newMap    Bioma de destino a carregar.
     * @param targetCol Coluna de surgimento do protagonista no novo cenário.
     * @param targetRow Linha de surgimento do protagonista no novo cenário.
     */
    public void changeMap(MapType newMap, int targetCol, int targetRow) {
        tileMap.loadMap(newMap);
        projectiles.clear();
        fireballs.clear();
        player.setPosition(targetCol * TileMap.TILE_SIZE, targetRow * TileMap.TILE_SIZE);
        // Evita disparo em cascata caso o ponto de chegada fique próximo a outro portal
        player.triggerPortalCooldown();
        spawnEnemiesForMap(newMap);
        updateCamera();
        setNotification("Entrando em: " + newMap.getTitle());
    }

    /**
     * Avança todas as regras de simulação do mundo em ordem determinística para o quadro corrente.
     *
     * @param deltaTime Intervalo de simulação do quadro em segundos.
     * @param input     Gerenciador de teclado consultado para movimentação e interação com obstáculos.
     */
    public void update(double deltaTime, InputManager input) {
        if (gameOver || victory) {
            return;
        }
        if (notificationTimer > 0) {
            notificationTimer -= deltaTime;
        }

        // 1. Atualiza ciclos de obstáculos móveis e registra se houve abertura/fechamento topológico
        boolean obstacleStateChanged = tileMap.update(deltaTime);

        // 1b. Portão, porta ou ponte que acabou de fechar não pode prender ninguém: empurra Paladino e monstros para fora
        if (obstacleStateChanged) {
            for (DynamicObstacle obs : tileMap.getDynamicObstacles()) {
                if (obs.isStateChangedThisFrame()) {
                    ejectTrappedEntities(obs);
                }
            }
        }

        // 2. Processa movimentação, física de terreno e colisões AABB do protagonista
        player.update(deltaTime, input, tileMap);
        updateCamera();

        // 3. Detecta acionamento manual de obstáculo próximo via borda de subida em [ESPAÇO]
        boolean spacePressed = input.isActionPressed(Action.INTERACT);
        if (spacePressed && !spaceKeyWasPressed) {
            toggleNearestObstacle();
        }
        spaceKeyWasPressed = spacePressed;

        // 3b. Combate: golpe (mouse), cura [Q], Raio de Luz [E], projéteis e remoção de inimigos mortos
        updateCombat(deltaTime, input);
        if (victory) {
            // O chefe caiu neste quadro: congela o mundo sem aplicar mais dano ao Paladino
            return;
        }

        // 4. Verifica colisão central com portais interdimensionais respeitando o cooldown pós-viagem
        if (player.canTeleport()) {
            for (Portal portal : tileMap.getPortals()) {
                if (portal.touches(player.getX(), player.getY(), player.getWidth(), player.getHeight())) {
                    changeMap(portal.getTargetMap(), portal.getTargetCol(), portal.getTargetRow());
                    break;
                }
            }
        }

        // 5. Atualiza os agentes de IA; caso algum portão/ponte tenha mudado neste quadro,
        // força o replanejamento imediato do A* antes mesmo de vencer o timer do arquétipo
        for (Enemy enemy : enemies) {
            if (obstacleStateChanged) {
                enemy.requestReplan();
            }
            enemy.update(deltaTime, player.getX(), player.getY());
        }

        // 5b. Bolas de Fogo: recolhe as recém-conjuradas e avança todas (podem ferir o Paladino)
        updateFireballs(deltaTime);

        // 6. Contato com inimigos causa dano ao Paladino; se a vida zerar, começa o game over
        resolveEnemyContact();
    }

    /**
     * Recolhe as Bolas de Fogo criadas pelos Demônios neste quadro e simula as que já estão em voo.
     * Acertar o Paladino aplica {@link Fireball#DAMAGE} (respeitando a imunidade pós-dano).
     */
    private void updateFireballs(double deltaTime) {
        for (Enemy enemy : enemies) {
            Fireball shot;
            while ((shot = enemy.pollFireball()) != null) {
                fireballs.add(shot);
            }
        }
        for (Fireball fireball : fireballs) {
            fireball.update(deltaTime, tileMap, player);
        }
        fireballs.removeIf(f -> !f.isAlive());
    }

    /**
     * Aplica {@link Player#CONTACT_DAMAGE} quando um inimigo sobrepõe o Paladino (hitboxes reduzidas em
     * 4 px por lado, para que só encostões reais machuquem). Zerar a vida encerra a partida (game over).
     */
    private void resolveEnemyContact() {
        double inset = 4.0;
        for (Enemy enemy : enemies) {
            boolean touching = player.getX() + inset < enemy.getX() + enemy.getWidth() - inset
                    && player.getX() + player.getWidth() - inset > enemy.getX() + inset
                    && player.getY() + inset < enemy.getY() + enemy.getHeight() - inset
                    && player.getY() + player.getHeight() - inset > enemy.getY() + inset;
            if (touching) {
                player.hurt(Player.CONTACT_DAMAGE);
            }
        }

        // Vida zerada: o Paladino morre e começa a tela de game over (o mundo congela)
        if (player.getHealth() <= 0.0) {
            gameOver = true;
        }
    }

    // ==========================================================================
    // PORTAS FECHANDO: NINGUÉM FICA PRESO
    // ==========================================================================

    /**
     * Se o obstáculo está fechado, move para fora dele o Paladino e os monstros que ficaram presos na sua área
     * (um portão ou porta fechando por cima, ou uma ponte erguida revelando água). Chamado no quadro exato em
     * que o obstáculo fecha, por ciclo automático ou por acionamento manual. Espíritos atravessam paredes e
     * não precisam ser movidos. Como o Paladino pode pisar na lava, uma ponte erguida sobre lava não o prende.
     *
     * @param obs Obstáculo que acabou de mudar de estado.
     */
    private void ejectTrappedEntities(DynamicObstacle obs) {
        if (obs.isOpen()) {
            return;
        }

        if (isTrapped(player.getX(), player.getY(), player.getWidth(), player.getHeight(), obs, Tile::isWalkableForPlayer)) {
            double[] spot = findFreeSpot(player.getX(), player.getY(), player.getWidth(), player.getHeight(), obs);
            if (spot != null) {
                player.setPosition(spot[0], spot[1]);
                setNotification("Você foi empurrado para fora da passagem!");
            }
        }

        for (Enemy enemy : enemies) {
            if (enemy.getArchetype().canPhaseThroughWalls()) {
                continue;
            }
            if (isTrapped(enemy.getX(), enemy.getY(), enemy.getWidth(), enemy.getHeight(), obs, enemy.getArchetype()::canWalkOn)) {
                double[] spot = findFreeSpot(enemy.getX(), enemy.getY(), enemy.getWidth(), enemy.getHeight(), obs);
                if (spot != null) {
                    enemy.setPosition(spot[0], spot[1]);
                }
            }
        }
    }

    /**
     * Indica se a hitbox toca alguma célula do obstáculo que, no estado atual, não pode ser ocupada por quem a
     * carrega ({@code passable} decide: o Paladino aceita lava, os monstros não).
     */
    private boolean isTrapped(double x, double y, double w, double h, DynamicObstacle obs, Predicate<Tile> passable) {
        int ts = TileMap.TILE_SIZE;
        int c0 = (int) Math.floor(x / ts);
        int c1 = (int) Math.floor((x + w - 0.01) / ts);
        int r0 = (int) Math.floor(y / ts);
        int r1 = (int) Math.floor((y + h - 0.01) / ts);
        for (int c = c0; c <= c1; c++) {
            for (int r = r0; r <= r1; r++) {
                if (obs.occupies(c, r) && !passable.test(tileMap.getTile(c, r))) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Procura, num raio de 6 células (passo de 8 px), a posição livre mais próxima da hitbox atual: toda a
     * hitbox sobre chão seguro (lava não vale, nem para o Paladino) e fora da área do obstáculo.
     *
     * @return Canto superior esquerdo {@code {x, y}} do ponto escolhido, ou {@code null} se não houver espaço.
     */
    private double[] findFreeSpot(double x, double y, double w, double h, DynamicObstacle obs) {
        double range = 6.0 * TileMap.TILE_SIZE;
        double step = 8.0;
        double cx = x + w / 2.0;
        double cy = y + h / 2.0;
        double bestDist = Double.MAX_VALUE;
        double[] best = null;
        for (double px = x - range; px <= x + range; px += step) {
            for (double py = y - range; py <= y + range; py += step) {
                double dist = Math.hypot(px + w / 2.0 - cx, py + h / 2.0 - cy);
                if (dist < bestDist && isFreeBox(px, py, w, h, obs)) {
                    bestDist = dist;
                    best = new double[]{px, py};
                }
            }
        }
        return best;
    }

    /** Verifica se a hitbox cabe inteira em chão caminhável, sem encostar nas células do obstáculo. */
    private boolean isFreeBox(double x, double y, double w, double h, DynamicObstacle obs) {
        int ts = TileMap.TILE_SIZE;
        int c0 = (int) Math.floor(x / ts);
        int c1 = (int) Math.floor((x + w - 0.01) / ts);
        int r0 = (int) Math.floor(y / ts);
        int r1 = (int) Math.floor((y + h - 0.01) / ts);
        for (int c = c0; c <= c1; c++) {
            for (int r = r0; r <= r1; r++) {
                if (obs.occupies(c, r) || !tileMap.getTile(c, r).isWalkable()) {
                    return false;
                }
            }
        }
        return true;
    }

    // ==========================================================================
    // COMBATE
    // ==========================================================================

    /**
     * Resolve o combate do quadro: mira pelo cursor, golpe corpo a corpo (gera Fé ao acertar), cura e Raio de Luz.
     */
    private void updateCombat(double deltaTime, InputManager input) {
        player.tickCombat(deltaTime);

        // A mira segue o cursor continuamente, travada nas quatro direções
        Direction aim = Direction.fromVector(
                input.getMouseX() + cameraX - player.getCenterX(),
                input.getMouseY() + cameraY - player.getCenterY());
        player.setFacing(aim);

        // Golpe corpo a corpo: concede Fé apenas por inimigo atingido
        if (player.canAttack() && input.consumeAttackRequest()) {
            player.beginAttack();
            double[] hit = player.getMeleeHitbox();
            for (Enemy enemy : enemies) {
                if (hit[0] < enemy.getX() + enemy.getWidth() && hit[0] + hit[2] > enemy.getX()
                        && hit[1] < enemy.getY() + enemy.getHeight() && hit[1] + hit[3] > enemy.getY()) {
                    enemy.takeDamage(Player.MELEE_DAMAGE);
                    player.gainFaith(Player.FAITH_PER_ATTACK);
                }
            }
        }

        // [Q] Cura
        boolean qPressed = input.isActionPressed(Action.HEAL);
        if (qPressed && !qKeyWasPressed) {
            castHeal();
        }
        qKeyWasPressed = qPressed;

        // [E] Raio de Luz
        boolean ePressed = input.isActionPressed(Action.LIGHT_BOLT);
        if (ePressed && !eKeyWasPressed) {
            castLightBolt(aim);
        }
        eKeyWasPressed = ePressed;

        for (Projectile projectile : projectiles) {
            projectile.update(deltaTime, tileMap, enemies);
        }
        projectiles.removeIf(p -> !p.isAlive());
        enemies.removeIf(Enemy::isDead);

        // Chefe derrotado: o Paladino venceu o jogo (a tela de vitória assume no GameEngine)
        if (boss != null && boss.isDead()) {
            victory = true;
            boss = null;
            projectiles.clear();
            fireballs.clear();
        }
    }

    /** Cura do Paladino ({@link Player#HEAL_COST} de Fé). Não gasta Fé se a vida já está cheia. */
    private void castHeal() {
        if (player.getHealth() >= player.getMaxHealth()) {
            setNotification("Sua vida já está cheia");
            return;
        }
        if (!player.spendFaith(Player.HEAL_COST)) {
            setNotification("Fé insuficiente: a Cura custa " + (int) Player.HEAL_COST);
            return;
        }
        player.heal(Player.HEAL_AMOUNT);
        player.triggerHealFx();
    }

    /** Raio de Luz de longo alcance ({@link Player#BOLT_COST} de Fé) na direção da mira. */
    private void castLightBolt(Direction aim) {
        if (!player.spendFaith(Player.BOLT_COST)) {
            setNotification("Fé insuficiente: o Raio de Luz custa " + (int) Player.BOLT_COST);
            return;
        }
        projectiles.add(new Projectile(
                player.getCenterX() + aim.getDx() * 18.0,
                player.getCenterY() + aim.getDy() * 18.0,
                aim));
    }

    /**
     * Centraliza a câmera no Paladino sem sair dos limites do mapa. Em mapas do tamanho da tela
     * (ou menores) a câmera fica parada em (0, 0).
     */
    private void updateCamera() {
        double maxX = Math.max(0.0, tileMap.getCols() * TileMap.TILE_SIZE - (double) GameApplication.WIDTH);
        double maxY = Math.max(0.0, tileMap.getRows() * TileMap.TILE_SIZE - (double) GameApplication.HEIGHT);
        cameraX = Math.round(Math.max(0.0, Math.min(maxX, player.getCenterX() - GameApplication.WIDTH / 2.0)));
        cameraY = Math.round(Math.max(0.0, Math.min(maxY, player.getCenterY() - GameApplication.HEIGHT / 2.0)));
    }

    /** @return Posição X (mundo) do canto esquerdo da área visível. */
    public double getCameraX() {
        return cameraX;
    }

    /** @return Posição Y (mundo) do canto superior da área visível. */
    public double getCameraY() {
        return cameraY;
    }

    /** @return Quantos inimigos o bioma atual criou (inclui os já derrotados). */
    public int getEnemiesSpawned() {
        return enemiesSpawned;
    }

    /** @return {@code true} quando o Paladino morreu e a tela de game over deve ser exibida. */
    public boolean isGameOver() {
        return gameOver;
    }

    /** @return {@code true} quando o chefe final foi derrotado e a tela de vitória deve ser exibida. */
    public boolean isVictory() {
        return victory;
    }

    /** @return O chefe final vivo do bioma atual, ou {@code null} se não há chefe em campo. */
    public Enemy getBoss() {
        return boss;
    }

    /**
     * Reinicia o jogo do começo: Paladino com vida cheia e Fé zerada na sala inicial da Floresta, com todos
     * os inimigos de volta aos seus lugares.
     */
    public void restart() {
        gameOver = false;
        victory = false;
        changeMap(MapType.FOREST, MapType.FOREST.getSpawnCol(), MapType.FOREST.getSpawnRow());
        player.restoreAfterDeath();
        setNotification("A jornada recomeça...");
    }

    /**
     * Retorna as Bolas de Fogo inimigas em voo.
     *
     * @return Lista dos projéteis inimigos ativos.
     */
    public List<Fireball> getFireballs() {
        return fireballs;
    }

    /**
     * Retorna os Raios de Luz em voo.
     *
     * @return Lista dos projéteis ativos.
     */
    public List<Projectile> getProjectiles() {
        return projectiles;
    }

    /**
     * Permite ao jogador acionar manualmente o primeiro portão, porta deslizante ou ponte levadiça
     * encontrado dentro do raio euclidiano de interação ({@code 100 px} entre os centros).
     * Após alternar o estado, invalida imediatamente as rotas de todos os inimigos ativos.
     */
    public void toggleNearestObstacle() {
        double px = player.getX() + player.getWidth() / 2.0;
        double py = player.getY() + player.getHeight() / 2.0;

        for (DynamicObstacle obs : tileMap.getDynamicObstacles()) {
            double obsCenterX = (obs.getCol() + obs.getWidthTiles() / 2.0) * TileMap.TILE_SIZE;
            double obsCenterY = (obs.getRow() + obs.getHeightTiles() / 2.0) * TileMap.TILE_SIZE;

            if (Math.hypot(px - obsCenterX, py - obsCenterY) < 100.0) {
                obs.toggle(tileMap);
                ejectTrappedEntities(obs);
                setNotification(obs.getType().getLabel() + " " + (obs.isOpen() ? "ABERTO" : "FECHADO") + " manualmente!");
                // Replaneja todas as rotas no mesmo quadro para demonstração instantânea do A* reativo
                for (Enemy enemy : enemies) {
                    enemy.requestReplan();
                }
                break;
            }
        }
    }

    /**
     * Agenda uma notificação textual temporária na faixa superior do HUD por 3,5 segundos.
     *
     * @param message Texto informativo a exibir ao usuário.
     */
    public void setNotification(String message) {
        this.lastNotification = message;
        this.notificationTimer = 3.5;
    }

    /**
     * Retorna a notificação ativa enquanto seu temporizador estiver positivo.
     *
     * @return Texto da notificação vigente, ou {@code null} após expiração do tempo.
     */
    public String getLastNotification() {
        return notificationTimer > 0 ? lastNotification : null;
    }

    /**
     * Retorna o mapa bidimensional atualmente gerenciado pelo mundo.
     *
     * @return Instância ativa de {@link TileMap}.
     */
    public TileMap getTileMap() {
        return tileMap;
    }

    /**
     * Retorna a instância única do protagonista.
     *
     * @return Jogador controlado pelo usuário.
     */
    public Player getPlayer() {
        return player;
    }

    /**
     * Retorna visão imutável dos agentes de IA em perseguição ativa no bioma atual.
     *
     * @return Lista somente leitura de inimigos.
     */
    public List<Enemy> getEnemies() {
        return Collections.unmodifiableList(enemies);
    }

    /**
     * Método auxiliar retrocompatível com testes antigos para recuperar o primeiro inimigo da lista.
     *
     * @return Primeiro {@link Enemy} ativo ou {@code null} se a lista estiver vazia.
     */
    public Enemy getEnemy() {
        return enemies.isEmpty() ? null : enemies.get(0);
    }
}

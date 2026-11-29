package cloud.plataformatech.fadetoblack.world;

import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Orquestra a matriz bidimensional discreta (grade de tiles) do cenário ativo.
 *
 * <p>Cada bioma define seu próprio tamanho em {@link MapType} (células de {@value #TILE_SIZE} px). Mapas de
 * {@code 20 x 15} cabem exatamente na tela ({@code 800 x 600} pixels lógicos em {@code GameApplication});
 * mapas maiores, como a Masmorra, a Floresta e as Terras do Fogo ({@code 40 x 30}), rolam com a câmera do {@link GameWorld}.
 * Constrói a topografia estratégica de cada bioma para
 * evidenciar decisões de custo no algoritmo A* (desvios de piche, travessias por pontes alternadas
 * e escolhas entre obsidiana veloz vs. cinzas densas) e sincroniza obstáculos móveis e portais.</p>
 */
public class TileMap {

    /** Dimensão quadrada padrão de cada célula em coordenadas lógicas (pixels). */
    public static final int TILE_SIZE = 40;
    // Dimensões da grade do bioma carregado (definidas por MapType a cada loadMap)
    private int cols = 20;
    private int rows = 15;

    // Matriz bidimensional armazenando [coluna][linha]
    private Tile[][] map;
    private MapType currentMapType;
    // Coleções de entidades estruturais associadas exclusivamente ao mapa atualmente carregado
    private final List<DynamicObstacle> dynamicObstacles = new ArrayList<>();
    private final List<Portal> portals = new ArrayList<>();

    /**
     * Inicializa o mapa carregando por padrão o bioma inicial {@link MapType#DUNGEON}.
     */
    public TileMap() {
        this(MapType.DUNGEON);
    }

    /**
     * Inicializa a grade e constrói imediatamente o bioma especificado.
     *
     * @param initialType Bioma inicial a ser carregado na criação do mundo.
     */
    public TileMap(MapType initialType) {
        loadMap(initialType);
    }

    /**
     * Limpa elementos transitórios anteriores e reconstrói integralmente a topografia, os obstáculos
     * dinâmicos e os portais do bioma selecionado, sincronizando seu estado inicial sobre a matriz.
     *
     * @param mapType Bioma a construir na grade ativa.
     */
    public void loadMap(MapType mapType) {
        this.currentMapType = mapType;
        this.cols = mapType.getCols();
        this.rows = mapType.getRows();
        this.map = new Tile[cols][rows];
        this.dynamicObstacles.clear();
        this.portals.clear();

        switch (mapType) {
            case FOREST -> buildForestMap();
            case LAVA -> buildLavaMap();
            case DUNGEON -> buildDungeonMap();
        }

        // Projeta os estados iniciais (ex.: portão fechado / ponte erguida) sobre os tiles afetados
        for (DynamicObstacle obstacle : dynamicObstacles) {
            obstacle.applyToMap(this);
        }
    }

    /**
     * Atualiza cronômetros de obstáculos mecânicos e animações de portais para o quadro atual.
     *
     * @param deltaTime Intervalo decorrido em segundos desde o quadro anterior.
     * @return {@code true} se ao menos um obstáculo alterou sua passabilidade neste quadro,
     *         sinalizando ao {@link GameWorld} para invalidar e recalcular imediatamente todas as rotas A*.
     */
    public boolean update(double deltaTime) {
        boolean anyStateChanged = false;

        for (DynamicObstacle obstacle : dynamicObstacles) {
            obstacle.update(deltaTime, this);
            if (obstacle.isStateChangedThisFrame()) {
                anyStateChanged = true;
            }
        }

        for (Portal portal : portals) {
            portal.update(deltaTime);
        }

        return anyStateChanged;
    }

    // ==========================================================================
    // 1. CONSTRUTOR DO MAPA: MASMORRA SOMBRIA (40 x 30 tiles = 1600 x 1200 px, 4x a tela)
    // ==========================================================================
    /**
     * Monta a Masmorra Sombria como um nível de 3 x 3 salas ligadas por corredores de 2 tiles:
     *
     * <pre>
     *   A (início, portal Floresta)  B (piche)            C (piche)
     *   W (piche)                    G (salão central)    E (lama)
     *   D (piche)                    F (pântano de lama)  H (piche, portal Terras do Fogo)
     * </pre>
     *
     * Cada sala se liga às vizinhas (horizontal e verticalmente) por corredores de 2 tiles, alguns
     * fechados por portões e portas que alternam sozinhos.
     *
     * Os bolsões de piche (custo 4) e lama (custo 2), o altar central e os pilares forçam desvios de
     * rota diferentes para Demônio, Morcego e Espírito; os portões e portas alternam gargalos.
     */
    private void buildDungeonMap() {
        // Tudo começa sólido; as salas e corredores são "escavados"
        fillRect(0, 0, cols - 1, rows - 1, TerrainType.WALL);

        // Salas: {colunaIni, linhaIni, colunaFim, linhaFim}
        int[][] rooms = {
                {1, 1, 12, 9},      // A - salão inicial
                {15, 1, 25, 9},     // B - câmara norte
                {28, 1, 38, 9},     // C - câmara nordeste
                {1, 12, 8, 19},     // W - ala oeste
                {11, 12, 28, 19},   // G - salão central
                {31, 12, 38, 19},   // E - ala leste
                {1, 22, 12, 28},    // D - cripta sudoeste
                {15, 22, 25, 28},   // F - pântano sul
                {28, 22, 38, 28}    // H - câmara sudeste
        };
        for (int[] room : rooms) {
            fillRect(room[0], room[1], room[2], room[3], TerrainType.STONE_FLOOR);
        }

        // Corredores de 2 tiles entre as salas
        fillRect(13, 4, 14, 5, TerrainType.STONE_FLOOR);    // A - B
        fillRect(26, 4, 27, 5, TerrainType.STONE_FLOOR);    // B - C
        fillRect(4, 10, 5, 11, TerrainType.STONE_FLOOR);    // A - W
        fillRect(19, 10, 20, 11, TerrainType.STONE_FLOOR);  // B - G
        fillRect(33, 10, 34, 11, TerrainType.STONE_FLOOR);  // C - E
        fillRect(9, 15, 10, 16, TerrainType.STONE_FLOOR);   // W - G
        fillRect(29, 15, 30, 16, TerrainType.STONE_FLOOR);  // G - E
        fillRect(4, 20, 5, 21, TerrainType.STONE_FLOOR);    // W - D
        fillRect(19, 20, 20, 21, TerrainType.STONE_FLOOR);  // G - F
        fillRect(33, 20, 34, 21, TerrainType.STONE_FLOOR);  // E - H
        fillRect(13, 25, 14, 26, TerrainType.STONE_FLOOR);  // D - F
        fillRect(26, 25, 27, 26, TerrainType.STONE_FLOOR);  // F - H

        // Pilares (cobertura contra Bolas de Fogo e obstáculos para o A*)
        fillRect(7, 3, 7, 4, TerrainType.WALL);
        fillRect(7, 6, 7, 7, TerrainType.WALL);
        fillRect(31, 3, 31, 3, TerrainType.WALL);
        fillRect(31, 6, 31, 6, TerrainType.WALL);
        fillRect(13, 13, 13, 14, TerrainType.WALL);
        fillRect(26, 13, 26, 14, TerrainType.WALL);
        fillRect(13, 17, 13, 17, TerrainType.WALL);
        fillRect(26, 17, 26, 17, TerrainType.WALL);
        fillRect(9, 24, 9, 24, TerrainType.WALL);
        fillRect(9, 26, 9, 26, TerrainType.WALL);
        fillRect(34, 15, 35, 15, TerrainType.WALL);

        // Altar central do salão G
        fillRect(18, 14, 21, 17, TerrainType.WALL);

        // Piche (custo 4): agentes terrestres tendem a contorná-lo
        fillRect(18, 3, 22, 6, TerrainType.TAR);     // B
        fillRect(33, 3, 36, 5, TerrainType.TAR);     // C
        fillRect(3, 14, 5, 17, TerrainType.TAR);     // W
        fillRect(3, 24, 6, 26, TerrainType.TAR);     // D
        fillRect(31, 24, 35, 26, TerrainType.TAR);   // H

        // Lama (custo 2)
        fillRect(13, 18, 26, 19, TerrainType.MUD);   // G (faixa sul)
        fillRect(32, 17, 37, 19, TerrainType.MUD);   // E
        fillRect(17, 24, 23, 27, TerrainType.MUD);   // F (pântano)

        // Obstáculos dinâmicos em tempos assíncronos para alternar os gargalos
        dynamicObstacles.add(new DynamicObstacle("gate_dungeon_main",
                DynamicObstacle.ObstacleType.GATE, 13, 4, 1, 2, false, 4.0, 3.5));
        dynamicObstacles.add(new DynamicObstacle("door_dungeon_east",
                DynamicObstacle.ObstacleType.SLIDING_DOOR, 26, 4, 1, 2, true, 3.5, 4.0));
        dynamicObstacles.add(new DynamicObstacle("door_dungeon_west",
                DynamicObstacle.ObstacleType.SLIDING_DOOR, 9, 15, 1, 2, false, 4.0, 3.0));
        dynamicObstacles.add(new DynamicObstacle("gate_dungeon_south",
                DynamicObstacle.ObstacleType.GATE, 33, 20, 2, 1, true, 3.5, 4.0));
        dynamicObstacles.add(new DynamicObstacle("door_dungeon_swamp",
                DynamicObstacle.ObstacleType.SLIDING_DOOR, 26, 25, 1, 2, true, 4.5, 3.5));

        // Portais em cantos opostos do nível: Floresta (sala inicial) e Terras do Fogo (sala sudeste)
        portals.add(new Portal(1, 1, MapType.FOREST, cols - 4, 3, "Floresta Corrompida", Color.web("#2d6a4f")));
        portals.add(new Portal(cols - 2, rows - 2, MapType.LAVA, 4, 5, "Terras do Fogo", Color.web("#ff6b2c")));

        map[1][1] = new Tile(1, 1, TerrainType.PORTAL);
        map[cols - 2][rows - 2] = new Tile(cols - 2, rows - 2, TerrainType.PORTAL);
    }

    /**
     * Preenche um retângulo (extremos inclusivos) da grade com um tipo de terreno.
     */
    private void fillRect(int c1, int r1, int c2, int r2, TerrainType type) {
        for (int c = c1; c <= c2; c++) {
            for (int r = r1; r <= r2; r++) {
                map[c][r] = new Tile(c, r, type);
            }
        }
    }

    // ==========================================================================
    // 2. CONSTRUTOR DO MAPA: FLORESTA CORROMPIDA (40 x 30 tiles, primeiro bioma)
    // ==========================================================================
    /**
     * Monta a Floresta Corrompida, o primeiro bioma. O Paladino começa no acampamento cercado por paliçada
     * (sudoeste) e segue para o portal da Masmorra, no extremo nordeste:
     *
     * <ul>
     *   <li>um rio intransponível na coluna 20 divide o mapa em margem oeste e margem leste; as três pontes
     *       levadiças (norte, meio e sul) abrem e fecham em fases diferentes;</li>
     *   <li>um afluente na linha 15 separa a margem leste em nordeste e sudeste, com uma ponte própria;</li>
     *   <li>bosques sólidos, lamaçais (custo 2) e poças de piche (custo 4) forçam desvios de rota.</li>
     * </ul>
     */
    private void buildForestMap() {
        for (int c = 0; c < cols; c++) {
            for (int r = 0; r < rows; r++) {
                map[c][r] = new Tile(c, r, isBorder(c, r) ? TerrainType.WALL : TerrainType.GRASS);
            }
        }

        // Rio principal (coluna 20) e afluente leste (linha 15)
        fillRect(20, 1, 20, rows - 2, TerrainType.WATER);
        fillRect(21, 15, cols - 2, 15, TerrainType.WATER);

        // Bosques de vegetação sólida: {colunaIni, linhaIni, colunaFim, linhaFim}
        int[][] trees = {
                {4, 3, 5, 4}, {12, 2, 13, 3}, {14, 5, 15, 6}, {16, 8, 17, 9}, {3, 13, 4, 14}, {14, 13, 15, 14},
                {8, 16, 9, 17}, {16, 22, 17, 23}, {11, 26, 12, 27},
                {24, 3, 25, 5}, {33, 2, 34, 4}, {28, 9, 29, 10}, {36, 10, 37, 12}, {22, 11, 23, 12},
                {24, 18, 25, 20}, {33, 20, 35, 22}, {28, 25, 29, 27}, {36, 25, 37, 27}
        };
        for (int[] t : trees) {
            fillRect(t[0], t[1], t[2], t[3], TerrainType.WALL);
        }

        // Acampamento inicial (sudoeste): paliçada a leste com porta deslizante e abertura ao norte
        fillRect(8, 19, 8, 28, TerrainType.WALL);
        fillRect(1, 19, 7, 19, TerrainType.WALL);
        fillRect(3, 19, 4, 19, TerrainType.GRASS);

        // Lamaçais (custo 2)
        fillRect(3, 6, 8, 9, TerrainType.MUD);
        fillRect(11, 10, 15, 12, TerrainType.MUD);
        fillRect(24, 7, 27, 10, TerrainType.MUD);
        fillRect(22, 23, 27, 27, TerrainType.MUD);

        // Poças tóxicas de piche (custo 4)
        fillRect(10, 18, 13, 21, TerrainType.TAR);
        fillRect(33, 6, 36, 8, TerrainType.TAR);
        fillRect(30, 3, 32, 5, TerrainType.TAR);

        // Pontes levadiças em fases diferentes (norte aberta, meio fechada, sul aberta, leste fechada)
        dynamicObstacles.add(new DynamicObstacle("bridge_north",
                DynamicObstacle.ObstacleType.DRAWBRIDGE, 20, 4, 1, 2, true, 5.0, 3.5));
        dynamicObstacles.add(new DynamicObstacle("bridge_mid",
                DynamicObstacle.ObstacleType.DRAWBRIDGE, 20, 13, 1, 2, false, 4.5, 4.0));
        dynamicObstacles.add(new DynamicObstacle("bridge_south",
                DynamicObstacle.ObstacleType.DRAWBRIDGE, 20, 24, 1, 2, true, 3.5, 4.0));
        dynamicObstacles.add(new DynamicObstacle("bridge_east",
                DynamicObstacle.ObstacleType.DRAWBRIDGE, 30, 15, 2, 1, false, 4.0, 3.5));

        // Porta deslizante na paliçada do acampamento
        dynamicObstacles.add(new DynamicObstacle("gate_forest_wood",
                DynamicObstacle.ObstacleType.SLIDING_DOOR, 8, 24, 1, 1, false, 3.5, 3.5));

        // Portal para a Masmorra Sombria no extremo nordeste
        portals.add(new Portal(cols - 2, 1, MapType.DUNGEON, 4, 4, "Masmorra Sombria", Color.web("#800e13")));
        map[cols - 2][1] = new Tile(cols - 2, 1, TerrainType.PORTAL);
    }

    // ==========================================================================
    // 3. CONSTRUTOR DO MAPA: TERRAS DO FOGO (40 x 30 tiles, terceiro bioma)
    // ==========================================================================
    /**
     * Monta as Terras do Fogo, o terceiro bioma. O Paladino chega pelo portal da Masmorra (noroeste) e segue
     * até o portal de retorno à Floresta, no extremo sudeste:
     *
     * <ul>
     *   <li>um rio de lava horizontal (linhas 14 e 15) divide a área em metade norte e metade sul; as três
     *       pontes levadiças (oeste, meio e leste) abrem e fecham em fases diferentes;</li>
     *   <li>na metade norte, um paredão de basalto (coluna 22) separa os dois setores, com uma porta deslizante
     *       e uma passagem livre; na metade sul, outro paredão (coluna 14) isola a câmara sudoeste;</li>
     *   <li>um riacho de lava vertical (coluna 27) protege a câmara do portal, com duas pontes;</li>
     *   <li>placas de obsidiana polida (+35% e inércia), campos de cinzas (custo 3, -65%) e poças de lava
     *       forçam escolhas de rota diferentes para Demônio, Morcego e Espírito.</li>
     * </ul>
     */
    private void buildLavaMap() {
        for (int c = 0; c < cols; c++) {
            for (int r = 0; r < rows; r++) {
                map[c][r] = new Tile(c, r, isBorder(c, r) ? TerrainType.WALL : TerrainType.BASALT_FLOOR);
            }
        }

        // Rio de lava principal: atravessa a área de ponta a ponta (linhas 14 e 15)
        fillRect(1, 14, cols - 2, 15, TerrainType.LAVA);

        // Paredões de basalto: dividem os setores norte e sul
        fillRect(22, 1, 22, 13, TerrainType.WALL);
        fillRect(22, 4, 22, 5, TerrainType.BASALT_FLOOR);      // passagem com porta deslizante
        fillRect(22, 10, 22, 11, TerrainType.BASALT_FLOOR);    // passagem livre
        fillRect(14, 16, 14, rows - 2, TerrainType.WALL);
        fillRect(14, 21, 14, 22, TerrainType.BASALT_FLOOR);    // passagem com porta deslizante

        // Riacho de lava vertical na metade sul (coluna 27), isolando a câmara do portal
        fillRect(27, 16, 27, rows - 2, TerrainType.LAVA);

        // Poças de lava (obstáculos intransponíveis, sem ponte)
        fillRect(8, 2, 13, 3, TerrainType.LAVA);       // norte-oeste
        fillRect(27, 3, 33, 6, TerrainType.LAVA);      // norte-leste
        fillRect(4, 22, 9, 25, TerrainType.LAVA);      // câmara sudoeste
        fillRect(31, 18, 36, 21, TerrainType.LAVA);    // câmara do portal

        // Formações de basalto sólido (cobertura contra Bolas de Fogo): {colunaIni, linhaIni, colunaFim, linhaFim}
        int[][] rocks = {
                {6, 11, 7, 12}, {16, 2, 17, 3}, {18, 11, 19, 12}, {25, 11, 26, 12}, {30, 9, 31, 10},
                {37, 3, 37, 6}, {9, 18, 10, 19}, {18, 23, 19, 24}, {23, 18, 24, 19}, {34, 22, 35, 23}, {30, 28, 32, 28}
        };
        for (int[] rock : rocks) {
            fillRect(rock[0], rock[1], rock[2], rock[3], TerrainType.WALL);
        }

        // Obsidiana polida (+35% e inércia): pistas de deslizamento
        fillRect(4, 8, 12, 10, TerrainType.OBSIDIAN);
        fillRect(24, 8, 32, 8, TerrainType.OBSIDIAN);
        fillRect(16, 25, 25, 27, TerrainType.OBSIDIAN);
        fillRect(29, 24, 37, 25, TerrainType.OBSIDIAN);

        // Cinzas vulcânicas (custo 3): exigem desvio estratégico pelos agentes terrestres
        fillRect(14, 6, 19, 9, TerrainType.ASH);
        fillRect(34, 8, 37, 12, TerrainType.ASH);
        fillRect(16, 18, 21, 22, TerrainType.ASH);
        fillRect(2, 17, 6, 19, TerrainType.ASH);
        fillRect(29, 26, 33, 27, TerrainType.ASH);

        // Pontes levadiças sobre o rio principal, em fases diferentes (oeste aberta, meio fechada, leste aberta)
        dynamicObstacles.add(new DynamicObstacle("bridge_lava_west",
                DynamicObstacle.ObstacleType.DRAWBRIDGE, 6, 14, 2, 2, true, 5.0, 3.5));
        dynamicObstacles.add(new DynamicObstacle("bridge_lava_mid",
                DynamicObstacle.ObstacleType.DRAWBRIDGE, 19, 14, 2, 2, false, 4.5, 4.0));
        dynamicObstacles.add(new DynamicObstacle("bridge_lava_east",
                DynamicObstacle.ObstacleType.DRAWBRIDGE, 24, 14, 2, 2, true, 3.5, 4.0));

        // Pontes sobre o riacho vertical que guarda a câmara do portal
        dynamicObstacles.add(new DynamicObstacle("bridge_lava_stream_north",
                DynamicObstacle.ObstacleType.DRAWBRIDGE, 27, 17, 1, 2, false, 4.0, 3.5));
        dynamicObstacles.add(new DynamicObstacle("bridge_lava_stream_south",
                DynamicObstacle.ObstacleType.DRAWBRIDGE, 27, 22, 1, 2, true, 4.5, 3.5));

        // Portas deslizantes nos paredões de basalto
        dynamicObstacles.add(new DynamicObstacle("door_lava_north",
                DynamicObstacle.ObstacleType.SLIDING_DOOR, 22, 4, 1, 2, false, 4.0, 3.5));
        dynamicObstacles.add(new DynamicObstacle("door_lava_vault",
                DynamicObstacle.ObstacleType.SLIDING_DOOR, 14, 21, 1, 2, true, 3.5, 4.0));

        // Portais: Masmorra Sombria (noroeste, junto à chegada) e Floresta Corrompida (extremo sudeste)
        portals.add(new Portal(1, 1, MapType.DUNGEON, 36, 27, "Masmorra Sombria", Color.web("#800e13")));
        portals.add(new Portal(cols - 2, rows - 2, MapType.FOREST, 4, 25, "Floresta Corrompida", Color.web("#2d6a4f")));

        map[1][1] = new Tile(1, 1, TerrainType.PORTAL);
        map[cols - 2][rows - 2] = new Tile(cols - 2, rows - 2, TerrainType.PORTAL);
    }

    /**
     * Verifica se a coordenada pertence à moldura externa do mapa para fechar o perímetro com muralhas.
     *
     * @param c Índice da coluna.
     * @param r Índice da linha.
     * @return {@code true} se estiver na primeira/última coluna ou primeira/última linha.
     */
    private boolean isBorder(int c, int r) {
        return c == 0 || c == cols - 1 || r == 0 || r == rows - 1;
    }

    /**
     * Recupera a célula na coordenada solicitada de forma segura.
     * Caso receba índices fora dos limites da matriz, retorna uma parede defensiva para impedir
     * {@link ArrayIndexOutOfBoundsException} durante testes de borda em colisões AABB.
     *
     * @param col Índice de coluna consultado.
     * @param row Índice de linha consultado.
     * @return Instância de {@link Tile} da posição ou uma célula sintética {@link TerrainType#WALL}.
     */
    public Tile getTile(int col, int row) {
        if (col < 0 || col >= cols || row < 0 || row >= rows) {
            return new Tile(col, row, TerrainType.WALL);
        }
        return map[col][row];
    }

    /**
     * Retorna a largura total da grade em número de colunas.
     *
     * @return Número de colunas do bioma carregado.
     */
    public int getCols() {
        return cols;
    }

    /**
     * Retorna a altura total da grade em número de linhas.
     *
     * @return Número de linhas do bioma carregado.
     */
    public int getRows() {
        return rows;
    }

    /**
     * Retorna o bioma temático atualmente carregado na matriz.
     *
     * @return Constante {@link MapType} ativa.
     */
    public MapType getCurrentMapType() {
        return currentMapType;
    }

    /**
     * Retorna uma visão somente leitura dos obstáculos dinâmicos presentes no mapa atual,
     * protegendo a integridade estrutural da coleção interna contra modificações externas indevidas.
     *
     * @return Lista imutável de obstáculos dinâmicos.
     */
    public List<DynamicObstacle> getDynamicObstacles() {
        return Collections.unmodifiableList(dynamicObstacles);
    }

    /**
     * Retorna uma visão somente leitura dos portais dimensionais ativos neste mapa.
     *
     * @return Lista imutável de portais.
     */
    public List<Portal> getPortals() {
        return Collections.unmodifiableList(portals);
    }
}

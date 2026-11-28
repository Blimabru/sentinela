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
 * mapas maiores, como a Masmorra ({@code 40 x 30}), rolam com a câmera do {@link GameWorld}.
 * Constrói a topografia estratégica de cada bioma para
 * evidenciar decisões de custo no algoritmo A* (desvios de piche, travessias por pontes alternadas
 * e escolhas entre gelo veloz vs. neve densa) e sincroniza obstáculos móveis e portais.</p>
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
            case SNOW -> buildSnowMap();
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
     *   D (piche)                    F (pântano de lama)  H (piche, portal Pico Nevado)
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

        // Portais em cantos opostos do nível: Floresta (sala inicial) e Pico Nevado (sala sudeste)
        portals.add(new Portal(1, 1, MapType.FOREST, 2, 7, "Floresta Corrompida", Color.web("#2d6a4f")));
        portals.add(new Portal(cols - 2, rows - 2, MapType.SNOW, 3, 7, "Pico Nevado", Color.web("#48cae4")));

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
    // 2. CONSTRUTOR DO MAPA: FLORESTA CORROMPIDA
    // ==========================================================================
    /**
     * Monta a Floresta Corrompida: um rio intransponível na coluna 10 corta o mapa de norte a sul,
     * tornando as duas pontes levadiças alternadas as únicas travessias possíveis e demonstrando
     * replanejamento completo de rota do A* entre os extremos norte e sul do rio.
     */
    private void buildForestMap() {
        for (int c = 0; c < cols; c++) {
            for (int r = 0; r < rows; r++) {
                if (isBorder(c, r)) {
                    map[c][r] = new Tile(c, r, TerrainType.WALL);
                } else {
                    map[c][r] = new Tile(c, r, TerrainType.GRASS);
                }
            }
        }

        // Barreira fluvial vertical dividindo o mapa em duas margens na coluna 10
        for (int r = 1; r < rows - 1; r++) {
            map[10][r] = new Tile(10, r, TerrainType.WATER);
        }

        // Aglomerados naturais de vegetação sólida e paliçada oeste
        map[4][3] = new Tile(4, 3, TerrainType.WALL);
        map[4][4] = new Tile(4, 4, TerrainType.WALL);
        map[5][3] = new Tile(5, 3, TerrainType.WALL);

        map[15][9] = new Tile(15, 9, TerrainType.WALL);
        map[15][10] = new Tile(15, 10, TerrainType.WALL);
        map[16][10] = new Tile(16, 10, TerrainType.WALL);

        for (int r = 7; r <= 10; r++) map[5][r] = new Tile(5, r, TerrainType.WALL);
        // Passagem estreita na paliçada controlada por barricada deslizante
        map[5][8] = new Tile(5, 8, TerrainType.GRASS);

        // Zonas alagadiças de lamaçal (custo 2) nos dois lados da clareira
        for (int c = 2; c <= 4; c++) {
            for (int r = 10; r <= 13; r++) {
                map[c][r] = new Tile(c, r, TerrainType.MUD);
            }
        }
        for (int c = 12; c <= 15; c++) {
            for (int r = 2; r <= 5; r++) {
                map[c][r] = new Tile(c, r, TerrainType.MUD);
            }
        }

        // Poças tóxicas de piche (custo 4) na margem sudeste
        for (int c = 14; c <= 17; c++) {
            for (int r = 11; r <= 13; r++) {
                map[c][r] = new Tile(c, r, TerrainType.TAR);
            }
        }

        // Pontes levadiças em fase complementar sobre o rio (quando uma fecha, a outra tende a abrir)
        dynamicObstacles.add(new DynamicObstacle("bridge_north",
                DynamicObstacle.ObstacleType.DRAWBRIDGE, 10, 4, 1, 2, true, 5.0, 3.5));

        dynamicObstacles.add(new DynamicObstacle("bridge_south",
                DynamicObstacle.ObstacleType.DRAWBRIDGE, 10, 10, 1, 2, false, 4.5, 4.0));

        // Porta deslizante na paliçada ocidental
        dynamicObstacles.add(new DynamicObstacle("gate_forest_wood",
                DynamicObstacle.ObstacleType.SLIDING_DOOR, 5, 8, 1, 1, false, 3.5, 3.5));

        // Portais de retorno à Masmorra ou avanço para o Pico Nevado
        portals.add(new Portal(1, 13, MapType.DUNGEON, 4, 4, "Masmorra Sombria", Color.web("#800e13")));
        portals.add(new Portal(18, 1, MapType.SNOW, 3, 7, "Pico Nevado", Color.web("#48cae4")));

        map[1][13] = new Tile(1, 13, TerrainType.PORTAL);
        map[18][1] = new Tile(18, 1, TerrainType.PORTAL);
    }

    // ==========================================================================
    // 3. CONSTRUTOR DO MAPA: PICO NEVADO
    // ==========================================================================
    /**
     * Monta o Pico Nevado: explora o contraste físico entre pistas de gelo escorregadio (+35% com inércia),
     * bancos de neve profunda (custo 3, -65%) e um abismo glacial transponível apenas por ponte central.
     */
    private void buildSnowMap() {
        for (int c = 0; c < cols; c++) {
            for (int r = 0; r < rows; r++) {
                if (isBorder(c, r)) {
                    map[c][r] = new Tile(c, r, TerrainType.WALL);
                } else {
                    map[c][r] = new Tile(c, r, TerrainType.SNOW_FLOOR);
                }
            }
        }

        // Fenda glacial central (coluna 10) criando gargalo estratégico no platô
        for (int r = 4; r <= 10; r++) {
            map[10][r] = new Tile(10, r, TerrainType.ABYSS);
        }

        // Formações rochosas e geleiras sólidas
        for (int c = 3; c <= 7; c++) map[c][3] = new Tile(c, 3, TerrainType.WALL);
        for (int c = 13; c <= 17; c++) map[c][11] = new Tile(c, 11, TerrainType.WALL);

        // Corredores de gelo polido (custo 1, +35% velocidade, ativa inércia no Player)
        for (int c = 4; c <= 8; c++) {
            for (int r = 6; r <= 8; r++) {
                map[c][r] = new Tile(c, r, TerrainType.ICE);
            }
        }
        for (int c = 12; c <= 16; c++) {
            for (int r = 6; r <= 8; r++) {
                map[c][r] = new Tile(c, r, TerrainType.ICE);
            }
        }

        // Acúmulos de neve densa (custo 3): exigem desvio estratégico pelos agentes terrestres
        for (int c = 2; c <= 5; c++) {
            for (int r = 10; r <= 13; r++) {
                map[c][r] = new Tile(c, r, TerrainType.DEEP_SNOW);
            }
        }
        for (int c = 14; c <= 18; c++) {
            for (int r = 2; r <= 4; r++) {
                map[c][r] = new Tile(c, r, TerrainType.DEEP_SNOW);
            }
        }

        // Passadiço retrátil central sobre o abismo e portão cristalino na rota norte
        dynamicObstacles.add(new DynamicObstacle("bridge_ice_abyss",
                DynamicObstacle.ObstacleType.DRAWBRIDGE, 10, 7, 1, 1, true, 4.0, 3.5));

        dynamicObstacles.add(new DynamicObstacle("gate_crystal_west",
                DynamicObstacle.ObstacleType.GATE, 5, 3, 1, 1, false, 3.5, 4.0));

        // Portais interligando de volta à Floresta Corrompida e à Masmorra Sombria
        portals.add(new Portal(1, 1, MapType.FOREST, 2, 7, "Floresta Corrompida", Color.web("#2d6a4f")));
        portals.add(new Portal(18, 13, MapType.DUNGEON, 4, 4, "Masmorra Sombria", Color.web("#800e13")));

        map[1][1] = new Tile(1, 1, TerrainType.PORTAL);
        map[18][13] = new Tile(18, 13, TerrainType.PORTAL);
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

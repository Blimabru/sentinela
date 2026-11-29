package cloud.plataformatech.fadetoblack.world;

import javafx.scene.paint.Color;

/**
 * Catálogo dos biomas jogáveis disponíveis no universo de {@code Project Fade to Black}.
 *
 * <p>Centraliza metadados descritivos exibidos na barra global e nas notificações de transição,
 * além das cores atmosféricas empregadas na limpeza do plano de fundo pelo {@code Renderer}.</p>
 */
public enum MapType {
    /** Primeiro bioma: bosque pantanoso cortado por rios, com lamaçais, piche e pontes levadiças alternadas. */
    FOREST("Floresta Corrompida", "Bosque pantanoso amaldiçoado com lama e pontes levadiças", Color.web("#081c15"), Color.web("#2d6a4f"), 40, 30, 4, 25),
    /** Segundo bioma: subterrâneo estruturado em salas de pedra, poças de piche e portões mecânicos. */
    DUNGEON("Masmorra Sombria", "Catacumbas subterrâneas com piche e portões de ferro", Color.web("#100c14"), Color.web("#800e13"), 40, 30, 4, 4),
    /** Terceiro bioma: caldeira vulcânica com rios de lava, placas de obsidiana inercial e campos de cinzas densas. */
    LAVA("Terras do Fogo", "Vulcão em erupção com rios de lava, obsidiana polida e cinzas", Color.web("#1f0a06"), Color.web("#ff6b2c"), 40, 30, 4, 5);

    private final String title;
    private final String description;
    private final Color ambientColor;
    private final Color themeAccent;
    // Tamanho do mapa em tiles. Mapas maiores que a tela (20x15) rolam com a câmera.
    private final int cols;
    private final int rows;
    // Tile onde o Paladino começa o bioma (início da partida, reinício e atalho de troca de mapa)
    private final int spawnCol;
    private final int spawnRow;

    MapType(String title, String description, Color ambientColor, Color themeAccent, int cols, int rows,
            int spawnCol, int spawnRow) {
        this.title = title;
        this.description = description;
        this.ambientColor = ambientColor;
        this.themeAccent = themeAccent;
        this.cols = cols;
        this.rows = rows;
        this.spawnCol = spawnCol;
        this.spawnRow = spawnRow;
    }

    /** @return Coluna (em tiles) onde o Paladino começa este bioma. */
    public int getSpawnCol() {
        return spawnCol;
    }

    /** @return Linha (em tiles) onde o Paladino começa este bioma. */
    public int getSpawnRow() {
        return spawnRow;
    }

    /**
     * Retorna a largura do bioma em tiles.
     *
     * @return Número de colunas do mapa.
     */
    public int getCols() {
        return cols;
    }

    /**
     * Retorna a altura do bioma em tiles.
     *
     * @return Número de linhas do mapa.
     */
    public int getRows() {
        return rows;
    }

    /**
     * Retorna o título oficial do bioma em português para exibição na HUD superior.
     *
     * @return Nome temático do mapa.
     */
    public String getTitle() {
        return title;
    }

    /**
     * Retorna uma descrição breve das características ambientais deste bioma.
     *
     * @return Texto descritivo do cenário.
     */
    public String getDescription() {
        return description;
    }

    /**
     * Retorna a cor de fundo atmosférica utilizada na limpeza inicial do quadro pelo {@code Renderer}.
     *
     * @return Cor ambiente do mapa.
     */
    public Color getAmbientColor() {
        return ambientColor;
    }

    /**
     * Retorna a cor temática de destaque associada ao bioma (utilizada em acentos visuais e portais).
     *
     * @return Cor de destaque JavaFX.
     */
    public Color getThemeAccent() {
        return themeAccent;
    }
}


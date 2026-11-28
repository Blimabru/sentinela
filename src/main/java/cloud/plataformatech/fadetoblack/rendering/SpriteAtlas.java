package cloud.plataformatech.fadetoblack.rendering;

import cloud.plataformatech.fadetoblack.entity.Direction;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Base64;
import java.util.EnumMap;
import java.util.Map;

/**
 * Carrega e desenha os sprites pixel art do jogo (gerados por {@code tools/gerar_sprites.py}).
 *
 * <p>Cada folha tem células de 16x16 px: 4 linhas de direção (DOWN, LEFT, RIGHT, UP, nessa ordem) e
 * 3 colunas de frames. O desenho é ampliado 2x (32x32 = hitbox das entidades) com a suavização
 * desligada, para manter os pixels nítidos.</p>
 *
 * <p>Se algum PNG faltar, {@link #isReady()} retorna {@code false} e o {@link Renderer} cai de volta
 * para os desenhos vetoriais antigos, então o jogo nunca fica sem personagens.</p>
 */
public final class SpriteAtlas {

    /** Folhas de personagens disponíveis. */
    public enum Sheet {
        PALADIN("paladino"),
        DEMON("demonio"),
        BAT("morcego"),
        GHOST("fantasma");

        private final String fileName;

        Sheet(String fileName) {
            this.fileName = fileName;
        }
    }

    /** Lado de uma célula do PNG, em pixels. */
    public static final int CELL = 16;
    /** Fator de ampliação na tela (16 * 2 = 32 px = hitbox). */
    public static final int SCALE = 2;
    /** Lado do sprite já ampliado. */
    public static final int SIZE = CELL * SCALE;
    /** Número de frames por direção nas folhas de personagem. */
    public static final int FRAMES = 3;

    private final Map<Sheet, Image> sheets = new EnumMap<>(Sheet.class);
    private final Image fireball;
    private final boolean ready;

    public SpriteAtlas() {
        boolean ok = true;
        for (Sheet sheet : Sheet.values()) {
            Image image = load(sheet.fileName);
            if (image == null) {
                ok = false;
            } else {
                sheets.put(sheet, image);
            }
        }
        this.fireball = load("bola_de_fogo");
        this.ready = ok && fireball != null;
        System.out.println(ready ? "[SpriteAtlas] sprites pixel art carregados."
                : "[SpriteAtlas] ATENÇÃO: sprites não carregaram; usando os desenhos vetoriais antigos.");
    }

    /**
     * Carrega um sprite: primeiro do recurso {@code /sprites/<nome>.png}; se ele não for encontrado
     * (JAR antigo, empacotamento sem recursos...), usa a cópia embutida em {@link SpriteData}.
     */
    private static Image load(String name) {
        Image image = loadFromResource(name);
        if (image == null) {
            image = loadFromEmbeddedData(name);
            if (image != null) {
                System.err.println("[SpriteAtlas] usando cópia embutida de " + name + ".png");
            }
        }
        return image;
    }

    private static Image loadFromResource(String name) {
        try (InputStream in = SpriteAtlas.class.getResourceAsStream("/sprites/" + name + ".png")) {
            if (in == null) {
                return null;
            }
            Image image = new Image(in);
            return image.isError() ? null : image;
        } catch (Exception e) {
            System.err.println("[SpriteAtlas] falha ao ler o recurso " + name + ".png: " + e.getMessage());
            return null;
        }
    }

    private static Image loadFromEmbeddedData(String name) {
        try {
            String base64 = SpriteData.PNG.get(name);
            if (base64 == null) {
                return null;
            }
            Image image = new Image(new ByteArrayInputStream(Base64.getDecoder().decode(base64)));
            return image.isError() ? null : image;
        } catch (Exception e) {
            System.err.println("[SpriteAtlas] falha ao ler os dados embutidos de " + name + ": " + e.getMessage());
            return null;
        }
    }

    /** @return {@code true} se todos os PNGs foram carregados. */
    public boolean isReady() {
        return ready;
    }

    /** Linha da folha correspondente à direção. */
    private static int rowOf(Direction direction) {
        return switch (direction) {
            case DOWN -> 0;
            case LEFT -> 1;
            case RIGHT -> 2;
            case UP -> 3;
        };
    }

    /**
     * Desenha um frame de personagem.
     *
     * @param x     Canto superior esquerdo (da hitbox 32x32) na tela lógica.
     * @param y     Canto superior esquerdo (da hitbox 32x32) na tela lógica.
     * @param frame Coluna da folha (0 a {@link #FRAMES} - 1).
     */
    public void draw(GraphicsContext gc, Sheet sheet, Direction direction, int frame, double x, double y) {
        Image image = sheets.get(sheet);
        if (image == null) return;
        int col = Math.floorMod(frame, FRAMES);
        boolean smoothing = gc.isImageSmoothing();
        gc.setImageSmoothing(false);
        gc.drawImage(image, col * CELL, rowOf(direction) * CELL, CELL, CELL, x, y, SIZE, SIZE);
        gc.setImageSmoothing(smoothing);
    }

    /**
     * Desenha a Bola de Fogo centrada em (cx, cy).
     *
     * @param frame Frame de tremulação (qualquer inteiro; é reduzido a 0..2).
     */
    public void drawFireball(GraphicsContext gc, int frame, double cx, double cy) {
        if (fireball == null) return;
        int col = Math.floorMod(frame, FRAMES);
        boolean smoothing = gc.isImageSmoothing();
        gc.setImageSmoothing(false);
        gc.drawImage(fireball, col * CELL, 0, CELL, CELL, cx - SIZE / 2.0, cy - SIZE / 2.0, SIZE, SIZE);
        gc.setImageSmoothing(smoothing);
    }
}

package cloud.plataformatech.fadetoblack.entity;

import cloud.plataformatech.fadetoblack.world.TileMap;

/**
 * Bola de Fogo: projétil disparado pelo Demônio em direção ao Paladino.
 *
 * <p>Voa em linha reta (qualquer ângulo, não só as quatro direções) numa velocidade menor que a do
 * jogador, de modo que dá para desviar. Some ao atingir parede (ou portão/ponte fechados), o Paladino
 * ou o alcance máximo.</p>
 */
public class Fireball {

    /** Velocidade em pixels por segundo (o Paladino corre a 200, então dá para esquivar). */
    public static final double SPEED = 230.0;
    /** Alcance máximo em pixels. */
    public static final double MAX_RANGE = 460.0;
    /** Dano causado ao Paladino. */
    public static final double DAMAGE = 15.0;
    /** Raio de colisão em pixels. */
    public static final double RADIUS = 8.0;

    private double x;
    private double y;
    private final double vx;
    private final double vy;
    private double traveled = 0.0;
    private boolean alive = true;

    /**
     * @param startX Centro X de origem.
     * @param startY Centro Y de origem.
     * @param dirX   Componente X da direção (não precisa estar normalizada).
     * @param dirY   Componente Y da direção (não precisa estar normalizada).
     */
    public Fireball(double startX, double startY, double dirX, double dirY) {
        this.x = startX;
        this.y = startY;
        double len = Math.hypot(dirX, dirY);
        if (len < 1e-6) {
            dirX = 0.0;
            dirY = 1.0;
            len = 1.0;
        }
        this.vx = dirX / len;
        this.vy = dirY / len;
    }

    /**
     * Avança em micro-passos de no máximo 8 px (evita atravessar paredes finas em quadros longos)
     * e testa colisão com paredes e com o Paladino.
     */
    public void update(double deltaTime, TileMap tileMap, Player player) {
        double remaining = SPEED * deltaTime;
        while (alive && remaining > 0) {
            double step = Math.min(8.0, remaining);
            x += vx * step;
            y += vy * step;
            traveled += step;
            remaining -= step;

            int col = (int) Math.floor(x / TileMap.TILE_SIZE);
            int row = (int) Math.floor(y / TileMap.TILE_SIZE);
            if (tileMap.getTile(col, row).blocksProjectiles()) {
                alive = false;
                break;
            }

            if (touchesPlayer(player)) {
                // Se o Paladino está imune (acabou de levar dano), a bola se dissipa sem ferir
                player.hurt(DAMAGE);
                alive = false;
                break;
            }

            if (traveled >= MAX_RANGE) {
                alive = false;
            }
        }
    }

    /** Círculo (bola) contra retângulo (hitbox do Paladino reduzida em 4 px por lado). */
    private boolean touchesPlayer(Player player) {
        double inset = 4.0;
        double left = player.getX() + inset;
        double right = player.getX() + player.getWidth() - inset;
        double top = player.getY() + inset;
        double bottom = player.getY() + player.getHeight() - inset;
        double nearestX = Math.max(left, Math.min(x, right));
        double nearestY = Math.max(top, Math.min(y, bottom));
        return Math.hypot(x - nearestX, y - nearestY) <= RADIUS;
    }

    /** @return Centro X atual. */
    public double getX() {
        return x;
    }

    /** @return Centro Y atual. */
    public double getY() {
        return y;
    }

    /** @return Componente X unitária da direção de voo. */
    public double getDirX() {
        return vx;
    }

    /** @return Componente Y unitária da direção de voo. */
    public double getDirY() {
        return vy;
    }

    /** @return Distância já percorrida em pixels (usada para animar o sprite). */
    public double getTraveled() {
        return traveled;
    }

    /** @return {@code true} enquanto a bola está em voo. */
    public boolean isAlive() {
        return alive;
    }
}

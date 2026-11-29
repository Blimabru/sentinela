package cloud.plataformatech.fadetoblack.entity;

import cloud.plataformatech.fadetoblack.world.TileMap;

import java.util.List;

/**
 * Raio de Luz: projétil de longo alcance disparado pelo Paladino em uma das quatro direções.
 * Some ao atingir uma parede (ou portão/ponte fechados), um inimigo ou o alcance máximo.
 */
public class Projectile {

    /** Velocidade em pixels por segundo. */
    public static final double SPEED = 460.0;
    /** Alcance máximo em pixels (~9 tiles). */
    public static final double MAX_RANGE = 380.0;
    /** Dano causado ao inimigo atingido. */
    public static final double DAMAGE = 20.0;
    /** Raio de colisão em pixels. */
    public static final double RADIUS = 6.0;

    // Posição do centro do projétil no espaço lógico
    private double x;
    private double y;
    private final Direction direction;
    private double traveled = 0.0;
    private boolean alive = true;

    public Projectile(double startX, double startY, Direction direction) {
        this.x = startX;
        this.y = startY;
        this.direction = direction;
    }

    /**
     * Avança o projétil em micro-passos de no máximo 8 px, o que impede atravessar paredes finas
     * ou inimigos (tunneling) mesmo em quadros longos.
     */
    public void update(double deltaTime, TileMap tileMap, List<Enemy> enemies) {
        double remaining = SPEED * deltaTime;
        while (alive && remaining > 0) {
            double step = Math.min(8.0, remaining);
            x += direction.getDx() * step;
            y += direction.getDy() * step;
            traveled += step;
            remaining -= step;

            int col = (int) Math.floor(x / TileMap.TILE_SIZE);
            int row = (int) Math.floor(y / TileMap.TILE_SIZE);
            if (tileMap.getTile(col, row).blocksProjectiles()) {
                alive = false;
                break;
            }

            for (Enemy enemy : enemies) {
                if (enemy.isDead()) continue;
                if (x > enemy.getX() - RADIUS && x < enemy.getX() + enemy.getWidth() + RADIUS
                        && y > enemy.getY() - RADIUS && y < enemy.getY() + enemy.getHeight() + RADIUS) {
                    enemy.takeDamage(DAMAGE);
                    alive = false;
                    break;
                }
            }

            if (traveled >= MAX_RANGE) {
                alive = false;
            }
        }
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public Direction getDirection() {
        return direction;
    }

    public boolean isAlive() {
        return alive;
    }
}

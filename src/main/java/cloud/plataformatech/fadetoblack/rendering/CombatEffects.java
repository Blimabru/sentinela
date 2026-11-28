package cloud.plataformatech.fadetoblack.rendering;

import cloud.plataformatech.fadetoblack.entity.Direction;
import cloud.plataformatech.fadetoblack.entity.Enemy;
import cloud.plataformatech.fadetoblack.entity.Player;
import cloud.plataformatech.fadetoblack.entity.Projectile;
import cloud.plataformatech.fadetoblack.world.GameWorld;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.ArcType;

import java.util.List;

/**
 * Efeitos visuais do sistema de combate: marcador de mira, corte do golpe, Raio de Luz, aura de
 * cura e barras de vida/brilho de impacto dos inimigos. Desenhado entre os sprites e a telemetria.
 */
public class CombatEffects {

    private static final Color GOLD = Color.web("#ffd166");
    private static final Color HOLY = Color.web("#fff3b0");
    private static final Color HEAL = Color.web("#95d5b2");

    // Relógio interno (segundos) para pulsos do projétil
    private double time = 0.0;

    public void render(GraphicsContext gc, GameWorld world, double deltaTime) {
        time += deltaTime;
        Player player = world.getPlayer();
        drawEnemyFeedback(gc, world.getEnemies());
        drawHurtFlash(gc, player);
        drawAimMarker(gc, player);
        drawSwing(gc, player);
        drawProjectiles(gc, world.getProjectiles());
        drawHealAura(gc, player);
    }

    /** Barra de vida (só de quem já foi ferido) e flash branco de impacto. */
    private void drawEnemyFeedback(GraphicsContext gc, List<Enemy> enemies) {
        for (Enemy e : enemies) {
            double flash = e.getHitFlash();
            if (flash > 0) {
                gc.setFill(Color.web("#ffffff", 0.55 * Math.min(1.0, flash)));
                gc.fillRoundRect(e.getX(), e.getY(), e.getWidth(), e.getHeight(), 6, 6);
            }
            if (e.getHealth() < e.getMaxHealth()) {
                double bw = e.getWidth();
                double bx = e.getX();
                double by = e.getY() - 9;
                gc.setFill(Color.web("#0b090a", 0.85));
                gc.fillRect(bx - 1, by - 1, bw + 2, 6);
                gc.setFill(Color.web("#d90429"));
                gc.fillRect(bx, by, bw * (e.getHealth() / e.getMaxHealth()), 4);
                gc.setStroke(Color.web("#6b4f2a"));
                gc.setLineWidth(1.0);
                gc.strokeRect(bx - 1, by - 1, bw + 2, 6);
            }
        }
    }

    /** Pisca em vermelho enquanto o Paladino está imune após levar dano. */
    private void drawHurtFlash(GraphicsContext gc, Player player) {
        double flash = player.getHurtFlash();
        if (flash <= 0) return;
        boolean on = ((int) (time * 14.0)) % 2 == 0;
        if (!on) return;
        gc.setFill(Color.web("#ff1a1a", 0.35 + 0.35 * flash));
        gc.fillRoundRect(player.getX(), player.getY(), player.getWidth(), player.getHeight(), 6, 6);
    }

    /** Pequeno triângulo dourado na borda do personagem indicando a direção da mira. */
    private void drawAimMarker(GraphicsContext gc, Player player) {
        Direction d = player.getFacing();
        double cx = player.getCenterX();
        double cy = player.getCenterY();
        double dx = d.getDx();
        double dy = d.getDy();
        // Vetor perpendicular para a largura da base do triângulo
        double px = -dy;
        double py = dx;
        double[] xs = {cx + dx * 31, cx + dx * 23 + px * 5, cx + dx * 23 - px * 5};
        double[] ys = {cy + dy * 31, cy + dy * 23 + py * 5, cy + dy * 23 - py * 5};
        gc.setFill(Color.web("#ffd166", 0.65));
        gc.fillPolygon(xs, ys, 3);
    }

    /** Corte em arco que se abre e some durante a animação do golpe. */
    private void drawSwing(GraphicsContext gc, Player player) {
        double p = player.getSwingProgress();
        if (p < 0) return;
        double cx = player.getCenterX();
        double cy = player.getCenterY();
        double r = 30 + 14 * p;
        double start = player.getFacing().getArcAngle() - 55;
        double alpha = 1.0 - p;

        gc.setStroke(Color.web("#ffd166", 0.35 * alpha));
        gc.setLineWidth(9);
        gc.strokeArc(cx - r, cy - r, r * 2, r * 2, start, 110, ArcType.OPEN);
        gc.setStroke(Color.web("#fffdf0", 0.95 * alpha));
        gc.setLineWidth(2.5);
        gc.strokeArc(cx - r, cy - r, r * 2, r * 2, start, 110, ArcType.OPEN);
    }

    /** Raio de Luz com brilho pulsante e rastro. */
    private void drawProjectiles(GraphicsContext gc, List<Projectile> projectiles) {
        for (Projectile p : projectiles) {
            double dx = p.getDirection().getDx();
            double dy = p.getDirection().getDy();
            for (int i = 3; i >= 1; i--) {
                double back = i * 9.0;
                double rr = 5.0 - i;
                gc.setFill(Color.web("#ffd166", 0.32 * (1.0 - i / 4.0)));
                gc.fillOval(p.getX() - dx * back - rr, p.getY() - dy * back - rr, rr * 2, rr * 2);
            }
            double glow = 11 + 2 * Math.sin(time * 20.0);
            gc.setFill(Color.web("#ffd166", 0.28));
            gc.fillOval(p.getX() - glow, p.getY() - glow, glow * 2, glow * 2);
            gc.setFill(GOLD);
            gc.fillOval(p.getX() - 6.5, p.getY() - 6.5, 13, 13);
            gc.setFill(HOLY);
            gc.fillOval(p.getX() - 4, p.getY() - 4, 8, 8);
        }
    }

    /** Anéis verde-claros que se expandem e cruzes que sobem ao redor do Paladino. */
    private void drawHealAura(GraphicsContext gc, Player player) {
        double p = player.getHealFxProgress();
        if (p < 0) return;
        double cx = player.getCenterX();
        double cy = player.getCenterY();

        for (int ring = 0; ring < 2; ring++) {
            double q = p - ring * 0.25;
            if (q <= 0) continue;
            double r = 14 + 28 * q;
            gc.setStroke(Color.color(HEAL.getRed(), HEAL.getGreen(), HEAL.getBlue(), 0.9 * (1.0 - q)));
            gc.setLineWidth(2.5);
            gc.strokeOval(cx - r, cy - r, r * 2, r * 2);
        }

        double[] offsets = {-13, -4, 5, 14};
        for (int i = 0; i < offsets.length; i++) {
            double px = cx + offsets[i];
            double py = cy + 8 - 34 * p - i * 3;
            gc.setFill(Color.web("#d8f3dc", 1.0 - p));
            gc.fillRect(px - 1, py - 3.5, 2, 7);
            gc.fillRect(px - 3.5, py - 1, 7, 2);
        }
    }
}

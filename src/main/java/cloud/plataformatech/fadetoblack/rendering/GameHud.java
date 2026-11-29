package cloud.plataformatech.fadetoblack.rendering;

import cloud.plataformatech.fadetoblack.app.GameApplication;
import cloud.plataformatech.fadetoblack.entity.Enemy;
import cloud.plataformatech.fadetoblack.entity.Player;
import cloud.plataformatech.fadetoblack.world.GameWorld;
import cloud.plataformatech.fadetoblack.world.MapType;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.text.Font;
import javafx.scene.text.FontPosture;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

/**
 * Interface de jogador (HUD) de {@code Project Fade to Black}, no tom Dark Fantasy do projeto
 * (Diablo / Dark Souls): ferro escurecido, ouro envelhecido, orbes de sangue e de luz.
 *
 * <p>Ocupa apenas as faixas de parede do mapa (34 px no topo e 40 px na base, a primeira e a última
 * linha do {@code TileMap}), de modo que nenhuma célula jogável é encoberta. Desenhada sempre por
 * último pelo {@link Renderer}, em espaço lógico {@code 800 x 600}.</p>
 *
 * <ul>
 *   <li><b>Topo:</b> placa com o nome do bioma;</li>
 *   <li><b>Base:</b> orbe de Vida (esquerda) e orbe de Fé na Luz (direita);</li>
 *   <li><b>Centro:</b> aviso temporário em forma de pergaminho sombrio;</li>
 *   <li><b>Tela:</b> vinheta de sangue pulsante quando a vida está crítica.</li>
 * </ul>
 */
public class GameHud {

    // Alturas das faixas de moldura (coincidem com as linhas de parede de 40 px do mapa)
    private static final double TOP_H = 34.0;
    private static final double BOT_H = 40.0;

    // Paleta: ferro, ouro envelhecido e osso
    private static final Color IRON_DARK = Color.web("#0b090a");
    private static final Color IRON_MID = Color.web("#1b1517");
    private static final Color GOLD_DIM = Color.web("#6b4f2a");
    private static final Color GOLD = Color.web("#c9a227");
    private static final Color BONE = Color.web("#e8dcc2");
    private static final Color ASH = Color.web("#8d8579");

    private static final String SERIF = "Georgia";
    private static final String MONO = "Consolas";

    // Relógio interno (segundos) para animações de onda, pulso e brilho
    private double time = 0.0;
    // Níveis suavizados (0..1) para que as orbes drenem/encham de forma fluida
    private double shownHealth = 1.0;
    private double shownFaith = 0.0;

    /**
     * Desenha toda a HUD sobre o quadro já renderizado.
     *
     * @param gc        Contexto gráfico com a transformação de escala já aplicada.
     * @param world     Estado do jogo (jogador, inimigos, mapa e aviso ativo).
     * @param deltaTime Intervalo do quadro em segundos.
     * @param telemetry {@code true} quando a HUD de IA está visível (mostra FPS e Δt na barra superior).
     */
    public void render(GraphicsContext gc, GameWorld world, double deltaTime, boolean telemetry) {
        time += deltaTime;
        Player player = world.getPlayer();
        double blend = Math.min(1.0, deltaTime * 6.0);
        shownHealth += (player.getHealth() / player.getMaxHealth() - shownHealth) * blend;
        shownFaith += (player.getFaith() / player.getMaxFaith() - shownFaith) * blend;

        drawLowHealthVignette(gc, player);
        drawTopBar(gc, world, deltaTime, telemetry);
        drawBossBar(gc, world);
        drawBottomBar(gc, player);
        drawNotification(gc, world.getLastNotification());
    }

    // ==========================================================================
    // BARRA SUPERIOR: bioma, telemetria e ameaças
    // ==========================================================================
    private void drawTopBar(GraphicsContext gc, GameWorld world, double deltaTime, boolean telemetry) {
        double w = GameApplication.WIDTH;
        drawFrame(gc, 0, 0, w, TOP_H, false);

        MapType map = world.getTileMap().getCurrentMapType();
        Color accent = biomeAccent(map);

        // Sigilo em losango + nome do bioma em versalete
        drawDiamond(gc, 20, 17, 7, accent);
        gc.setTextAlign(TextAlignment.LEFT);
        gc.setFont(Font.font(SERIF, FontWeight.BOLD, 13));
        gc.setFill(accent);
        gc.fillText(map.getTitle().toUpperCase(), 36, 22);

        if (telemetry) {
            int fps = (int) (1.0 / Math.max(0.0001, deltaTime));
            gc.setTextAlign(TextAlignment.RIGHT);
            gc.setFont(Font.font(MONO, FontWeight.NORMAL, 9));
            gc.setFill(BONE);
            gc.fillText(String.format("FPS: %d | Delta: %.3fs | Agentes IA: %d/%d",
                    fps, deltaTime, world.getEnemies().size(), world.getEnemiesSpawned()), w - 10, 20);
        }

        if (telemetry) {
            int fps = (int) (1.0 / Math.max(0.0001, deltaTime));
            gc.setTextAlign(TextAlignment.RIGHT);
            gc.setFont(Font.font(MONO, FontWeight.NORMAL, 9));
            gc.setFill(BONE);
            gc.fillText(String.format("FPS: %d | Delta: %.3fs | Agentes IA: %d/%d",
                    fps, deltaTime, world.getEnemies().size(), world.getEnemiesSpawned()), w - 10, 20);
        }
    }

    // ==========================================================================
    // BARRA DO CHEFE: aparece sob a barra superior enquanto o chefe final persegue o Paladino
    // ==========================================================================
    private void drawBossBar(GraphicsContext gc, GameWorld world) {
        Enemy boss = world.getBoss();
        if (boss == null || !boss.isAggro()) {
            return;
        }
        double barW = 320.0;
        double barH = 12.0;
        double x = (GameApplication.WIDTH - barW) / 2.0;
        double y = TOP_H + 22.0;
        double ratio = Math.max(0.0, Math.min(1.0, boss.getHealth() / boss.getMaxHealth()));

        gc.setTextAlign(TextAlignment.CENTER);
        gc.setFont(Font.font(SERIF, FontWeight.BOLD, 12));
        gc.setFill(boss.isEnraged() ? Color.web("#ff9e4a") : GOLD);
        gc.fillText(Enemy.BOSS_NAME.toUpperCase() + (boss.isEnraged() ? "  -  EM FÚRIA" : ""),
                GameApplication.WIDTH / 2.0, y - 6);

        gc.setFill(withAlpha(IRON_DARK, 0.9));
        gc.fillRect(x - 2, y - 2, barW + 4, barH + 4);
        gc.setFill(boss.isEnraged() ? Color.web("#ff6b00") : Color.web("#d90429"));
        gc.fillRect(x, y, barW * ratio, barH);
        gc.setStroke(GOLD_DIM);
        gc.setLineWidth(1.5);
        gc.strokeRect(x - 2, y - 2, barW + 4, barH + 4);
    }

    // ==========================================================================
    // BARRA INFERIOR: orbes de Vida e Fé + atalhos
    // ==========================================================================
    private void drawBottomBar(GraphicsContext gc, Player player) {
        double w = GameApplication.WIDTH;
        double top = GameApplication.HEIGHT - BOT_H;
        drawFrame(gc, 0, top, w, BOT_H, true);

        double cy = top + BOT_H / 2.0;
        double r = 17.0;

        // Orbe de Vida (esquerda): sangue
        double hpRatio = player.getHealth() / player.getMaxHealth();
        double pulse = hpRatio <= 0.3 ? 0.5 + 0.5 * Math.sin(time * 7.0) : 0.0;
        drawOrb(gc, 28, cy, r, shownHealth, Color.web("#ff4d4d"), Color.web("#5c0a10"), pulse);

        gc.setTextAlign(TextAlignment.LEFT);
        gc.setFont(Font.font(SERIF, FontWeight.BOLD, 8));
        gc.setFill(GOLD);
        gc.fillText("V I D A", 54, cy - 3);
        gc.setFont(Font.font(MONO, FontWeight.BOLD, 11));
        gc.setFill(hpRatio <= 0.3 ? Color.web("#ff6b6b") : BONE);
        gc.fillText(String.format("%.0f / %.0f", player.getHealth(), player.getMaxHealth()), 54, cy + 10);

        // Orbe de Fé na Luz (direita): luz dourada com cruz de paladino
        double fRatio = player.getFaith() / player.getMaxFaith();
        double fx = w - 28;
        drawOrb(gc, fx, cy, r, shownFaith, Color.web("#fff1a8"), Color.web("#9a6b00"), 0.0);
        gc.setFill(Color.web("#fffdf0", 0.55));
        gc.fillRect(fx - 1.5, cy - 8, 3, 16);
        gc.fillRect(fx - 6, cy - 3, 12, 3);

        gc.setTextAlign(TextAlignment.RIGHT);
        gc.setFont(Font.font(SERIF, FontWeight.BOLD, 8));
        gc.setFill(GOLD);
        gc.fillText("F É   N A   L U Z", w - 54, cy - 3);
        gc.setFont(Font.font(MONO, FontWeight.BOLD, 11));
        gc.setFill(BONE);
        gc.fillText(String.format("%.0f / %.0f", player.getFaith(), player.getMaxFaith()), w - 54, cy + 10);
        gc.setFont(Font.font(SERIF, FontWeight.NORMAL, FontPosture.ITALIC, 9));
        gc.setFill(ASH);
        gc.fillText(faithRank(fRatio), w - 54 - 62, cy + 10);

    }

    /** Título do Paladino conforme a Fé recuperada (espelha a narrativa de redenção do jogo). */
    private String faithRank(double ratio) {
        if (ratio < 0.20) return "Descrente";
        if (ratio < 0.40) return "Hesitante";
        if (ratio < 0.60) return "Devoto";
        if (ratio < 0.85) return "Iluminado";
        return "Renascido";
    }

    // ==========================================================================
    // ORBE LÍQUIDA
    // ==========================================================================
    /**
     * Orbe de vidro com líquido ondulante. {@code glow} (0..1) acende um halo de alerta ao redor.
     */
    private void drawOrb(GraphicsContext gc, double cx, double cy, double r, double ratio,
                         Color bright, Color deep, double glow) {
        if (glow > 0) {
            gc.setFill(withAlpha(bright, 0.22 * glow));
            gc.fillOval(cx - r - 6, cy - r - 6, (r + 6) * 2, (r + 6) * 2);
        }

        // Soquete de ferro e fundo vazio da orbe
        gc.setFill(IRON_DARK);
        gc.fillOval(cx - r - 3, cy - r - 3, (r + 3) * 2, (r + 3) * 2);
        gc.setFill(Color.web("#140d0f"));
        gc.fillOval(cx - r, cy - r, r * 2, r * 2);

        double clamped = Math.max(0.0, Math.min(1.0, ratio));
        if (clamped > 0.002) {
            gc.save();
            gc.beginPath();
            gc.arc(cx, cy, r, r, 0, 360);
            gc.closePath();
            gc.clip();

            double level = cy + r - 2 * r * clamped;
            int steps = (int) (r * 2 / 2) + 1;
            double[] xs = new double[steps + 2];
            double[] ys = new double[steps + 2];
            double amp = (clamped > 0.98) ? 0.0 : 1.5;
            for (int i = 0; i < steps; i++) {
                double px = cx - r + i * 2.0;
                xs[i] = px;
                ys[i] = level + Math.sin(px * 0.4 + time * 3.0) * amp;
            }
            xs[steps] = cx + r;
            ys[steps] = cy + r + 2;
            xs[steps + 1] = cx - r;
            ys[steps + 1] = cy + r + 2;

            gc.setFill(new LinearGradient(0, cy - r, 0, cy + r, false, CycleMethod.NO_CYCLE,
                    new Stop(0.0, bright), new Stop(1.0, deep)));
            gc.fillPolygon(xs, ys, steps + 2);
            gc.restore();
        }

        // Reflexo do vidro e aro dourado envelhecido
        gc.setFill(Color.web("#ffffff", 0.16));
        gc.fillOval(cx - r * 0.62, cy - r * 0.84, r * 0.9, r * 0.45);
        gc.setStroke(GOLD_DIM);
        gc.setLineWidth(2.0);
        gc.strokeOval(cx - r, cy - r, r * 2, r * 2);
        gc.setStroke(Color.web("#c9a227", 0.35));
        gc.setLineWidth(0.8);
        gc.strokeOval(cx - r - 3, cy - r - 3, (r + 3) * 2, (r + 3) * 2);
    }

    // ==========================================================================
    // MOLDURA, AVISO E EFEITOS
    // ==========================================================================
    /** Faixa de ferro com filete dourado na borda voltada ao cenário e rebites nos cantos. */
    private void drawFrame(GraphicsContext gc, double x, double y, double w, double h, boolean bottom) {
        gc.setFill(new LinearGradient(0, y, 0, y + h, false, CycleMethod.NO_CYCLE,
                new Stop(0.0, bottom ? IRON_MID : IRON_DARK),
                new Stop(1.0, bottom ? IRON_DARK : IRON_MID)));
        gc.fillRect(x, y, w, h);

        double edge = bottom ? y : y + h;
        gc.setStroke(GOLD_DIM);
        gc.setLineWidth(1.5);
        gc.strokeLine(x, edge, x + w, edge);
        double inner = bottom ? edge + 2.5 : edge - 2.5;
        gc.setStroke(Color.web("#c9a227", 0.18));
        gc.setLineWidth(0.8);
        gc.strokeLine(x, inner, x + w, inner);

        // Rebites nos cantos
        double ry = bottom ? y + 5 : y + h - 5;
        gc.setFill(GOLD_DIM);
        gc.fillOval(x + 3, ry - 1.5, 3, 3);
        gc.fillOval(x + w - 6, ry - 1.5, 3, 3);
    }

    /** Aviso temporário: pergaminho sombrio com filete dourado e losangos nas pontas. */
    private void drawNotification(GraphicsContext gc, String message) {
        if (message == null) return;
        double notifW = Math.max(220.0, message.length() * 6.4 + 48.0);
        double notifH = 22.0;
        double nx = (GameApplication.WIDTH - notifW) / 2.0;
        double ny = TOP_H + 8.0;

        gc.setFill(Color.web("#0b090a", 0.9));
        gc.fillRoundRect(nx, ny, notifW, notifH, 4, 4);
        gc.setStroke(GOLD_DIM);
        gc.setLineWidth(1.2);
        gc.strokeRoundRect(nx, ny, notifW, notifH, 4, 4);
        drawDiamond(gc, nx + 10, ny + notifH / 2.0, 3.5, GOLD);
        drawDiamond(gc, nx + notifW - 10, ny + notifH / 2.0, 3.5, GOLD);

        gc.setTextAlign(TextAlignment.CENTER);
        gc.setFont(Font.font(SERIF, FontWeight.NORMAL, FontPosture.ITALIC, 11));
        gc.setFill(BONE);
        gc.fillText(message, GameApplication.WIDTH / 2.0, ny + 15);
    }

    /** Vinheta vermelha nas bordas da tela quando a vida cai a 30% ou menos. */
    private void drawLowHealthVignette(GraphicsContext gc, Player player) {
        double ratio = player.getHealth() / player.getMaxHealth();
        if (ratio > 0.3) return;
        double severity = 1.0 - ratio / 0.3;
        double pulse = 0.6 + 0.4 * Math.sin(time * 5.0);
        double alpha = 0.10 + 0.28 * severity * pulse;
        gc.setFill(new RadialGradient(0, 0, GameApplication.WIDTH / 2.0, GameApplication.HEIGHT / 2.0,
                GameApplication.WIDTH * 0.68, false, CycleMethod.NO_CYCLE,
                new Stop(0.55, Color.web("#8b0000", 0.0)),
                new Stop(1.0, Color.web("#8b0000", alpha))));
        gc.fillRect(0, 0, GameApplication.WIDTH, GameApplication.HEIGHT);
    }

    // ==========================================================================
    // UTILITÁRIOS
    // ==========================================================================
    private void drawDiamond(GraphicsContext gc, double cx, double cy, double r, Color c) {
        double[] xs = {cx, cx + r, cx, cx - r};
        double[] ys = {cy - r, cy, cy + r, cy};
        gc.setFill(c);
        gc.fillPolygon(xs, ys, 4);
        gc.setStroke(IRON_DARK);
        gc.setLineWidth(1.0);
        gc.strokePolygon(xs, ys, 4);
    }

    /** Versão clara de cada bioma, legível sobre ferro escuro. */
    private Color biomeAccent(MapType map) {
        return switch (map) {
            case DUNGEON -> Color.web("#e5383b");
            case FOREST -> Color.web("#74c69d");
            case LAVA -> Color.web("#ff9e4a");
        };
    }

    private Color withAlpha(Color c, double alpha) {
        return Color.color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0.0, Math.min(1.0, alpha)));
    }
}

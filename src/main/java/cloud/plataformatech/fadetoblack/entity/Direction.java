package cloud.plataformatech.fadetoblack.entity;

/**
 * As quatro direções cardeais de combate. A mira do Paladino é "travada" nelas: o cursor do mouse
 * escolhe a direção dominante (horizontal ou vertical) em relação ao centro do personagem.
 */
public enum Direction {
    UP(0, -1, 90.0),
    DOWN(0, 1, 270.0),
    LEFT(-1, 0, 180.0),
    RIGHT(1, 0, 0.0);

    private final int dx;
    private final int dy;
    // Ângulo em graus no sentido anti-horário a partir do leste (convenção de arcos do JavaFX)
    private final double arcAngle;

    Direction(int dx, int dy, double arcAngle) {
        this.dx = dx;
        this.dy = dy;
        this.arcAngle = arcAngle;
    }

    /** @return Componente horizontal unitária (-1, 0 ou 1). */
    public int getDx() {
        return dx;
    }

    /** @return Componente vertical unitária (-1, 0 ou 1); positivo aponta para baixo na tela. */
    public int getDy() {
        return dy;
    }

    /** @return Ângulo central do golpe em graus, no padrão de {@code strokeArc} do JavaFX. */
    public double getArcAngle() {
        return arcAngle;
    }

    /**
     * Converte um vetor (personagem -> cursor) na direção cardeal dominante.
     * Em caso de empate exato, prevalece a vertical.
     */
    public static Direction fromVector(double vx, double vy) {
        if (Math.abs(vx) > Math.abs(vy)) {
            return vx < 0 ? LEFT : RIGHT;
        }
        return vy < 0 ? UP : DOWN;
    }
}

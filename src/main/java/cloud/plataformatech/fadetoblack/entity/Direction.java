package cloud.plataformatech.fadetoblack.entity;

/**
 * Orientação cardinal persistente usada pelos personagens vetoriais.
 */
public enum Direction {
    DOWN,
    LEFT,
    UP,
    RIGHT;

    public static Direction fromVector(double dx, double dy, Direction fallback) {
        if (Math.abs(dx) < 0.001 && Math.abs(dy) < 0.001) {
            return fallback;
        }
        if (Math.abs(dx) > Math.abs(dy)) {
            return dx < 0 ? LEFT : RIGHT;
        }
        return dy < 0 ? UP : DOWN;
    }
}

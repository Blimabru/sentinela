package cloud.plataformatech.fadetoblack.rendering;

/**
 * Geometria dos menus (em coordenadas lógicas 800x600), compartilhada entre o {@link Renderer}, que
 * desenha os botões, e o {@code GameEngine}, que descobre qual botão está sob o mouse.
 */
public final class MenuLayout {

    private MenuLayout() {
    }

    /**
     * Lista vertical de botões de mesma largura/altura.
     *
     * @param x             Borda esquerda dos botões.
     * @param firstBaseline Linha de base (centro vertical) do primeiro botão.
     * @param step          Distância vertical entre um botão e o próximo.
     * @param width         Largura de cada botão.
     * @param height        Altura de cada botão.
     */
    public record Grid(double x, double firstBaseline, double step, double width, double height) {

        /**
         * Descobre qual botão está sob o ponto (mx, my).
         *
         * @param count Quantidade de botões da lista.
         * @return Índice do botão ou -1 se o ponto não está sobre nenhum.
         */
        public int hit(double mx, double my, int count) {
            if (mx < x || mx > x + width) {
                return -1;
            }
            for (int i = 0; i < count; i++) {
                double top = firstBaseline + i * step - height / 2.0;
                if (my >= top && my <= top + height) {
                    return i;
                }
            }
            return -1;
        }
    }

    /** Menu inicial: Iniciar jornada / Configurações / Sair. */
    public static final Grid MAIN = new Grid(72, 302, 53, 326, 42);
    /** Menu de pausa: Continuar / Novo jogo / Configurações / Menu inicial / Sair. */
    public static final Grid PAUSE = new Grid(240, 245, 48, 320, 38);
    /** Tela de game over: Tentar novamente / Sair. */
    public static final Grid GAME_OVER = new Grid(250, 320, 56, 300, 42);
    /** Linhas da tela de configurações (uma por ação, mais telemetria e voltar). */
    public static final Grid SETTINGS = new Grid(84, 164, 29, 632, 26);
}

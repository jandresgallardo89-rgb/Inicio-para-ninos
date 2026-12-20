package app.miinicio.launcher;

/** Colour themes the adult can choose for the child's home screen. */
final class Themes {
    static final int COUNT = 4;

    static final String[] NAMES = {"Cielo", "Selva", "Atardecer", "Espacio"};
    static final String[] EMOJI = {"☁️", "🌿", "🌅", "🚀"};

    /** Top and bottom colour of each theme's background. */
    static final int[][] GRADIENTS = {
            {0xFF5EC8F7, 0xFF7B6CF6},
            {0xFF4CD4A0, 0xFF178F86},
            {0xFFFFB26B, 0xFFEE5D8C},
            {0xFF3C40A8, 0xFF140F3A},
    };

    /** Pastel colours for the app cards; each app takes the next one. */
    static final int[] CARD_COLORS = {
            0xFFFFE27A, 0xFFA8E6A1, 0xFF9AD0FF, 0xFFFFB3CC,
            0xFFD3B5FF, 0xFFFFC59E, 0xFF8EE8E4, 0xFFF4F08A,
    };

    static final int CARD_TEXT = 0xFF2B2B45;

    private Themes() {
    }

    static boolean starry(int theme) {
        return theme == 3;
    }
}

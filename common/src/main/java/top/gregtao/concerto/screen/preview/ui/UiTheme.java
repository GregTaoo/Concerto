package top.gregtao.concerto.screen.preview.ui;

/**
 * Modern pixel-art design tokens for the Concerto Preview UI.
 * All colors are ARGB 32-bit integers aligned to crisp 1px pixel surfaces.
 */
public final class UiTheme {

    private UiTheme() {}

    // Surfaces (obsidian / deep slate glass)
    public static final int BACKDROP = 0xCC0B0F17;
    public static final int RAIL_BG = 0xF0111722;
    public static final int PANEL_BG = 0xE6161E2B;
    public static final int CARD_BG = 0xE61C2536;
    public static final int CARD_HOVER = 0xF0253147;
    public static final int CARD_ACTIVE = 0xF01B3447;
    public static final int MINI_BAR_BG = 0xF4101621;

    // Pixel borders & bevels
    public static final int BORDER = 0xFF2B374B;
    public static final int BORDER_STRONG = 0xFF3E4F6B;
    public static final int BORDER_ACCENT = 0xFF38BDF8;
    public static final int BEVEL_TOP = 0x26FFFFFF;
    public static final int DIVIDER = 0xFF232D3F;

    // Accents
    public static final int ACCENT_CYAN = 0xFF38BDF8;
    public static final int ACCENT_MINT = 0xFF34D399;
    public static final int ACCENT_AMBER = 0xFFFBBF24;
    public static final int ACCENT_ROSE = 0xFFFB7185;
    public static final int ACCENT_CYAN_DIM = 0x3338BDF8;
    public static final int ACCENT_MINT_DIM = 0x3334D399;

    // Typography
    public static final int TEXT_PRIMARY = 0xFFF1F5F9;
    public static final int TEXT_SECONDARY = 0xFF94A3B8;
    public static final int TEXT_MUTED = 0xFF64748B;
    public static final int TEXT_ON_ACCENT = 0xFF09111B;

    // Progress & Spectrum
    public static final int PROGRESS_BG = 0xFF253042;
    public static final int PROGRESS_BUF = 0xFF3B536E;
    public static final int PROGRESS_FILL = ACCENT_CYAN;
    public static final int SPECTRUM_TOP = ACCENT_CYAN;
    public static final int SPECTRUM_BOTTOM = ACCENT_MINT;
    public static final int SPECTRUM_PEAK = ACCENT_AMBER;

    // Spacing & Dimensions
    public static final int SPACE_XS = 4;
    public static final int SPACE_SM = 6;
    public static final int SPACE_MD = 10;
    public static final int SPACE_LG = 14;

    public static final int RAIL_WIDTH_WIDE = 104;
    public static final int RAIL_WIDTH_COMPACT = 38;
    public static final int COMPACT_BREAKPOINT = 470;
    public static final int MINI_PLAYER_HEIGHT = 42;
    public static final int HEADER_HEIGHT = 26;
    public static final int ROW_HEIGHT = 24;
    public static final int BUTTON_HEIGHT = 20;
}

package top.gregtao.concerto.screen.modern.ui;

/**
 * Minimal, Minecraft-natural design tokens for the Concerto Preview UI.
 * Built around Minecraft's native blurred backdrop with neutral translucent
 * stone/obsidian washes, crisp 1px hairlines, and restrained semantic accents.
 */
public final class UiTheme {

    private UiTheme() {}

    // Neutral translucent washes over Minecraft's native blurred background
    public static final int SCRIM = 0x24000000;
    public static final int BAR_BG = 0x66000000;
    public static final int SURFACE_SUBTLE = 0x36000000;
    public static final int SURFACE_INPUT = 0x60000000;
    public static final int SURFACE_HOVER = 0x1AFFFFFF;
    public static final int SURFACE_ACTIVE = 0x28FFFFFF;
    public static final int SURFACE_MODAL = 0xCC121212;
    public static final int MODAL_DIM = 0x78000000;

    // Buttons (flat translucent Minecraft stone)
    public static final int BTN_BG = 0x20FFFFFF;
    public static final int BTN_HOVER = 0x34FFFFFF;
    public static final int BTN_ACTIVE = 0x3CFFFFFF;
    public static final int BTN_DISABLED = 0x10FFFFFF;

    // Crisp 1px hairlines & borders
    public static final int HAIRLINE = 0x24FFFFFF;
    public static final int ROW_DIVIDER = 0x14FFFFFF;
    public static final int BORDER = 0x36FFFFFF;
    public static final int BORDER_HOVER = 0x66FFFFFF;
    public static final int BORDER_FOCUS = 0xCCFFFFFF;

    // Restrained Minecraft-natural accents
    public static final int ACCENT = 0xFFFFFFFF;
    public static final int ACCENT_GREEN = 0xFF55CC66;
    public static final int ACCENT_GREEN_DIM = 0x3355CC66;
    public static final int ACCENT_GOLD = 0xFFE5C07B;
    public static final int ACCENT_RED = 0xFFE06C75;

    // Typography
    public static final int TEXT_PRIMARY = 0xFFFFFFFF;
    public static final int TEXT_SECONDARY = 0xFFC6C6C6;
    public static final int TEXT_MUTED = 0xFF8A8A8A;
    public static final int TEXT_DISABLED = 0xFF606060;

    // Progress & Spectrum
    public static final int PROGRESS_BG = 0x34FFFFFF;
    public static final int PROGRESS_BUF = 0x55FFFFFF;
    public static final int PROGRESS_FILL = 0xFFFFFFFF;
    public static final int SPECTRUM_TOP = 0xCCFFFFFF;
    public static final int SPECTRUM_BOTTOM = 0x55FFFFFF;
    public static final int SPECTRUM_PEAK = ACCENT_GREEN;

    // Spacing & Layout grid
    public static final int SPACE_XS = 4;
    public static final int SPACE_SM = 6;
    public static final int SPACE_MD = 10;
    public static final int SPACE_LG = 14;

    public static final int MAX_CONTENT_WIDTH = 640;
    public static final int TOP_BAR_HEIGHT = 30;
    public static final int DOCK_HEIGHT = 38;
    public static final int CONTROL_HEIGHT = 20;
    public static final int ROW_HEIGHT = 26;
}

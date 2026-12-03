package com.wisteso.wirc.ui.theme;

import java.awt.Color;
import javax.swing.UIManager;

/**
 * Named colours of the current theme. Read on every use (not cached) so that switching
 * themes at runtime takes effect after {@code updateComponentTreeUI}.
 */
public final class Palette {

    private Palette() {
    }

    public static Color rail()         { return get("wirc.rail.background"); }
    public static Color sidebar()      { return get("wirc.sidebar.background"); }
    public static Color chat()         { return get("wirc.chat.background"); }
    public static Color footer()       { return get("wirc.footer.background"); }
    public static Color hover()        { return get("wirc.hover.background"); }
    public static Color selected()     { return get("wirc.selected.background"); }
    public static Color input()        { return get("wirc.input.background"); }
    public static Color divider()      { return get("wirc.divider"); }
    public static Color text()         { return get("wirc.text"); }
    public static Color textBright()   { return get("wirc.text.bright"); }
    public static Color textMuted()    { return get("wirc.text.muted"); }
    public static Color textFaint()    { return get("wirc.text.faint"); }
    public static Color accent()       { return get("wirc.accent"); }
    public static Color onAccent()     { return get("wirc.accent.foreground"); }
    public static Color addNode()      { return get("wirc.add.foreground"); }
    public static Color danger()       { return get("wirc.danger"); }
    public static Color link()         { return get("wirc.link"); }
    public static Color lineWarning()  { return get("wirc.line.warning"); }
    public static Color lineNotice()   { return get("wirc.line.notice"); }
    public static Color lineOutgoing() { return get("wirc.line.outgoing"); }

    private static Color get(String key) {
        Color c = UIManager.getColor(key);
        return c != null ? c : Color.MAGENTA; // loud on purpose: a missing key is a theme bug
    }
}

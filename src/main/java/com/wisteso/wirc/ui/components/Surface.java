package com.wisteso.wirc.ui.components;

import java.awt.Color;
import java.awt.LayoutManager;
import java.util.function.Supplier;
import javax.swing.JPanel;

/** An opaque panel whose background follows a {@link com.wisteso.wirc.ui.theme.Palette} colour. */
public class Surface extends JPanel {

    private final Supplier<Color> background;

    public Surface(LayoutManager layout, Supplier<Color> background) {
        super(layout);
        this.background = background;
        setOpaque(true);
    }

    @Override
    public Color getBackground() {
        // Called by the super constructor before our field is set.
        return background != null ? background.get() : super.getBackground();
    }
}

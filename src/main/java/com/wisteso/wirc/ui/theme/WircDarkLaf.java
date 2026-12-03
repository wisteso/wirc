package com.wisteso.wirc.ui.theme;

import com.formdev.flatlaf.FlatDarkLaf;

/**
 * The default wIRC look and feel: FlatLaf Dark with a softer charcoal palette, lightly rounded
 * corners and a hotrod orange accent. Colours and arcs live in {@code WircDarkLaf.properties}
 * next to this class, which FlatLaf loads automatically.
 */
public class WircDarkLaf extends FlatDarkLaf {

    public static final String NAME = "wIRC Dark";

    public static boolean setup() {
        return setup(new WircDarkLaf());
    }

    @Override
    public String getName() {
        return NAME;
    }
}

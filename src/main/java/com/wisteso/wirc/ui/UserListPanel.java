package com.wisteso.wirc.ui;

import com.wisteso.wirc.ui.components.HeaderBar;
import com.wisteso.wirc.ui.components.Surface;
import com.wisteso.wirc.ui.theme.Palette;
import java.awt.BorderLayout;
import java.awt.Dimension;

/** The right-hand column listing a channel's users, grouped by rank. Empty until milestone 3. */
public class UserListPanel extends Surface {

    static final int WIDTH = 220;

    public UserListPanel() {
        super(new BorderLayout(), Palette::sidebar);
        add(new HeaderBar(Palette::sidebar), BorderLayout.NORTH);
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(WIDTH, super.getPreferredSize().height);
    }
}

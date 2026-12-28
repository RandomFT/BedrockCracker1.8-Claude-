package com.cracker.gui.components;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;

/* A FlowLayout that asks for the height it needs once its components no longer fit in one row. */
@SuppressWarnings("serial")
public class WrapLayout extends FlowLayout {

    public WrapLayout() {
        super(FlowLayout.LEFT, 4, 0);
    }

    @Override
    public Dimension preferredLayoutSize(Container target) {

        int width = target.getWidth() > 0 ? target.getWidth() : 440;
        int x = getHgap(), height = 0, row = 0;

        for (Component component : target.getComponents()) {
            Dimension size = component.getPreferredSize();

            if (x + size.width + getHgap() > width && row > 0) {
                height += row;
                x = getHgap();
                row = 0;
            }

            x += size.width + getHgap();
            row = Math.max(row, size.height);
        }

        return new Dimension(width, height + row);
    }
}

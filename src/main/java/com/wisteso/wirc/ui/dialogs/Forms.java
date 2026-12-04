package com.wisteso.wirc.ui.dialogs;

import com.formdev.flatlaf.FlatClientProperties;
import java.awt.GridBagConstraints;
import java.awt.Insets;
import java.nio.file.Path;
import java.util.Locale;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextField;

/** The two-column form the dialogs share: small uppercase headings, labels on the left, fields on the right. */
final class Forms {

    private Forms() {
    }

    /** Faint small text under a field. */
    static JLabel hint(String text) {
        JLabel label = new JLabel(text);
        label.putClientProperty(FlatClientProperties.STYLE, "font: -2; foreground: $wirc.text.faint");
        return label;
    }

    /** @return the next row */
    static int heading(JPanel form, int row, String text) {
        JLabel label = new JLabel(text.toUpperCase(Locale.ROOT));
        label.putClientProperty(FlatClientProperties.STYLE, "font: bold -2; foreground: $wirc.text.faint");
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = row;
        c.gridwidth = 2;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(row == 0 ? 0 : 14, 0, 6, 0);
        form.add(label, c);
        return row + 1;
    }

    /**
     * @param labelText the label on the left, or "" for none (checkboxes, hints)
     * @return the next row
     */
    static int field(JPanel form, int row, String labelText, JComponent field) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.insets = new Insets(3, 0, 3, 12);
        c.anchor = GridBagConstraints.WEST;
        if (!labelText.isEmpty()) {
            c.gridx = 0;
            form.add(new JLabel(labelText), c);
        }
        c.gridx = 1;
        c.insets = new Insets(3, 0, 3, 0);
        c.fill = field instanceof JTextField || field instanceof JComboBox ? GridBagConstraints.HORIZONTAL
                : GridBagConstraints.NONE;
        c.weightx = 1;
        form.add(field, c);
        return row + 1;
    }

    /** "~/.wirc/networks.json" for a path in the home folder; the full path otherwise. */
    static String homePath(Path file) {
        Path home = Path.of(System.getProperty("user.home"));
        return file.startsWith(home) ? "~/" + home.relativize(file).toString().replace('\\', '/') : file.toString();
    }

    /** Keeps a spinner from growing to the form's width. */
    static JSpinner narrow(JSpinner spinner, int columns) {
        ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField().setColumns(columns);
        return spinner;
    }
}

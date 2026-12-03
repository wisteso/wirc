package com.wisteso.wirc.ui.dialogs;

import com.formdev.flatlaf.FlatClientProperties;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.util.Optional;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** A small dialog that asks for one line of text: a channel to join, a nick to message… */
public final class PromptDialog extends JDialog {

    private final JTextField field = new JTextField(26);
    private final JLabel error = new JLabel(" ");
    private final Function<String, String> validator;
    private String result;

    private PromptDialog(Window owner, String title, String message, String placeholder, String okText,
                         Function<String, String> validator) {
        super(owner, title, ModalityType.APPLICATION_MODAL);
        this.validator = validator;

        JLabel heading = new JLabel(message);
        heading.putClientProperty(FlatClientProperties.STYLE, "foreground: $wirc.text.muted");
        field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, placeholder);
        field.putClientProperty(FlatClientProperties.STYLE, "margin: 6,8,6,8");
        error.putClientProperty(FlatClientProperties.STYLE, "font: -1; foreground: $wirc.danger");
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                error.setText(" ");
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                error.setText(" ");
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
            }
        });

        JPanel form = new JPanel();
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.setBorder(BorderFactory.createEmptyBorder(16, 20, 4, 20));
        for (JComponent c : new JComponent[] {heading, field, error}) {
            c.setAlignmentX(LEFT_ALIGNMENT);
        }
        form.add(heading);
        form.add(Box.createVerticalStrut(8));
        form.add(field);
        form.add(Box.createVerticalStrut(4));
        form.add(error);

        JButton cancel = new JButton("Cancel");
        cancel.addActionListener(e -> dispose());
        JButton ok = new JButton(okText);
        ok.putClientProperty(FlatClientProperties.STYLE,
                "background: $wirc.accent; foreground: $wirc.accent.foreground; font: bold; borderWidth: 0");
        ok.addActionListener(e -> submit());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setBorder(BorderFactory.createEmptyBorder(4, 20, 16, 20));
        buttons.add(cancel);
        buttons.add(ok);

        JPanel content = new JPanel(new BorderLayout());
        content.add(form, BorderLayout.CENTER);
        content.add(buttons, BorderLayout.SOUTH);
        setContentPane(content);
        getRootPane().setDefaultButton(ok);
        getRootPane().registerKeyboardAction(e -> dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
    }

    /**
     * Shows the dialog and waits.
     *
     * @param validator gets the stripped text; returns an error message to show, or null if it's fine
     * @return the stripped text, or empty if cancelled
     */
    public static Optional<String> ask(Window owner, String title, String message, String placeholder,
                                       String okText, Function<String, String> validator) {
        PromptDialog dialog = new PromptDialog(owner, title, message, placeholder, okText, validator);
        dialog.setVisible(true);
        return Optional.ofNullable(dialog.result);
    }

    private void submit() {
        String text = field.getText().strip();
        String problem = text.isEmpty() ? "" : validator.apply(text);
        if (problem != null) {
            error.setText(problem.isEmpty() ? " " : problem);
            field.requestFocusInWindow();
            return;
        }
        result = text;
        dispose();
    }
}

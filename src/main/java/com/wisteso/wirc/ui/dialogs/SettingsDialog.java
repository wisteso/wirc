package com.wisteso.wirc.ui.dialogs;

import com.formdev.flatlaf.FlatClientProperties;
import com.wisteso.wirc.config.Settings;
import java.awt.BorderLayout;
import java.awt.Desktop;
import java.awt.FlowLayout;
import java.awt.GridBagLayout;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.KeyStroke;
import javax.swing.SpinnerNumberModel;

/** The gear's dialog: chat, typing and logging preferences, saved to {@code settings.json}. */
public final class SettingsDialog extends JDialog {

    private final Settings existing;
    private final Path logs;
    private final JCheckBox clock24h = new JCheckBox("24-hour clock (14:05 rather than 2:05 PM)");
    private final JCheckBox timeOnEveryMessage = new JCheckBox("Show the time next to every message");
    private final JCheckBox showTyping = new JCheckBox("Show when others are typing");
    private final JCheckBox sendTyping = new JCheckBox("Let others see when I'm typing");
    private final JCheckBox logging = new JCheckBox("Save chat logs");
    private final JSpinner backlog = new JSpinner(new SpinnerNumberModel(100, 0, Settings.Logging.MAX_BACKLOG, 50));
    private final JLabel backlogBefore = new JLabel("Show the last");
    private final JLabel backlogAfter = new JLabel("logged messages when a channel opens");
    private Settings result;

    private SettingsDialog(Window owner, Settings existing, Path logs) {
        super(owner, "Settings", ModalityType.APPLICATION_MODAL);
        this.existing = existing;
        this.logs = logs;

        clock24h.setSelected(existing.chat().clock24h());
        timeOnEveryMessage.setSelected(existing.chat().timeOnEveryMessage());
        showTyping.setSelected(existing.typing().showOthers());
        sendTyping.setSelected(existing.typing().sendMine());
        logging.setSelected(existing.logging().enabled());
        backlog.setValue(existing.logging().backlogLines());
        logging.addActionListener(e -> updateEnabled());
        updateEnabled();

        JButton openLogs = new JButton("Open logs folder");
        openLogs.addActionListener(e -> openLogsFolder());

        JPanel backlogRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        backlogRow.setOpaque(false);
        backlogRow.add(backlogBefore);
        backlogRow.add(Box.createHorizontalStrut(8));
        backlogRow.add(Forms.narrow(backlog, 4));
        backlogRow.add(Box.createHorizontalStrut(8));
        backlogRow.add(backlogAfter);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(16, 20, 8, 20));
        int row = 0;
        row = Forms.heading(form, row, "Chat");
        row = Forms.field(form, row, "", clock24h);
        row = Forms.field(form, row, "", timeOnEveryMessage);
        row = Forms.heading(form, row, "Typing");
        row = Forms.field(form, row, "", showTyping);
        row = Forms.field(form, row, "", sendTyping);
        row = Forms.field(form, row, "", Forms.hint("Only on servers that support typing notifications."));
        row = Forms.heading(form, row, "Logging");
        row = Forms.field(form, row, "", logging);
        row = Forms.field(form, row, "", Forms.hint("Plain text in " + Forms.homePath(logs)
                + ", one file per channel per day."));
        row = Forms.field(form, row, "", backlogRow);
        Forms.field(form, row, "", openLogs);

        JButton cancel = new JButton("Cancel");
        cancel.addActionListener(e -> dispose());
        JButton ok = new JButton("Save");
        ok.putClientProperty(FlatClientProperties.STYLE,
                "background: $wirc.accent; foreground: $wirc.accent.foreground; font: bold; borderWidth: 0");
        ok.addActionListener(e -> submit());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setBorder(BorderFactory.createEmptyBorder(12, 20, 16, 20));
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
     * @return the changed settings (the window position is kept as it was), or empty if cancelled
     */
    public static Optional<Settings> show(Window owner, Settings existing, Path logs) {
        SettingsDialog dialog = new SettingsDialog(owner, existing, logs);
        dialog.setVisible(true);
        return Optional.ofNullable(dialog.result);
    }

    private void updateEnabled() {
        backlog.setEnabled(logging.isSelected());
        backlogBefore.setEnabled(logging.isSelected());
        backlogAfter.setEnabled(logging.isSelected());
    }

    private void openLogsFolder() {
        try {
            Files.createDirectories(logs);
            Desktop.getDesktop().open(logs.toFile());
        } catch (IOException | UnsupportedOperationException | IllegalArgumentException e) {
            JOptionPane.showMessageDialog(this, "Couldn't open " + logs + ": " + e.getMessage(), "Settings",
                    JOptionPane.WARNING_MESSAGE);
        }
    }

    private void submit() {
        result = existing
                .withChat(new Settings.Chat(clock24h.isSelected(), timeOnEveryMessage.isSelected()))
                .withTyping(new Settings.Typing(showTyping.isSelected(), sendTyping.isSelected()))
                .withLogging(new Settings.Logging(logging.isSelected(), (Integer) backlog.getValue()));
        dispose();
    }
}

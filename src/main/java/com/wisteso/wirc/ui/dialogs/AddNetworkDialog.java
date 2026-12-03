package com.wisteso.wirc.ui.dialogs;

import com.formdev.flatlaf.FlatClientProperties;
import com.wisteso.wirc.irc.net.ServerAddress;
import com.wisteso.wirc.irc.session.SaslCredentials;
import com.wisteso.wirc.irc.session.SessionConfig;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Asks for the details of a new network. Nothing is saved yet: persistence arrives in milestone 4.
 */
public final class AddNetworkDialog extends JDialog {

    /** What the user entered; {@code name} is null when left empty (the server's name is used then). */
    public record Result(String name, SessionConfig config) {
    }

    private static final Pattern NICK = Pattern.compile("[A-Za-z\\[\\]\\\\`_^{|}][A-Za-z0-9\\[\\]\\\\`_^{|}-]*");

    private final JTextField host = new JTextField(22);
    private final JTextField port = new JTextField(String.valueOf(ServerAddress.DEFAULT_TLS_PORT), 5);
    private final JCheckBox tls = new JCheckBox("Use TLS (recommended)", true);
    private final JCheckBox acceptInvalid = new JCheckBox("Accept invalid certificates");
    private final JTextField name = new JTextField(22);
    private final JTextField nick = new JTextField(defaultNick(), 22);
    private final JTextField username = new JTextField(22);
    private final JTextField realName = new JTextField(22);
    private final JPasswordField serverPassword = new JPasswordField(22);
    private final JTextField saslAccount = new JTextField(22);
    private final JPasswordField saslPassword = new JPasswordField(22);
    private final JLabel error = new JLabel(" ");
    private Result result;

    private AddNetworkDialog(Window owner) {
        super(owner, "Add network", ModalityType.APPLICATION_MODAL);

        host.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "irc.libera.chat");
        name.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Announced by the server if empty");
        username.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Same as nickname");
        realName.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Same as nickname");
        saslAccount.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Your registered account name");
        error.putClientProperty(FlatClientProperties.STYLE, "foreground: $wirc.danger");

        tls.addActionListener(e -> swapDefaultPort());
        DocumentListener clearError = new DocumentListener() {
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
        };
        for (JTextField field : new JTextField[] {host, port, nick, saslAccount}) {
            field.getDocument().addDocumentListener(clearError);
        }

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(16, 20, 8, 20));
        int row = 0;
        row = heading(form, row, "Server");
        row = field(form, row, "Host", host);
        row = field(form, row, "Port", port);
        row = field(form, row, "", tls);
        row = field(form, row, "", acceptInvalid);
        row = field(form, row, "Display name", name);
        row = heading(form, row, "Identity");
        row = field(form, row, "Nickname", nick);
        row = field(form, row, "Username", username);
        row = field(form, row, "Real name", realName);
        row = heading(form, row, "Login (optional)");
        row = field(form, row, "SASL account", saslAccount);
        row = field(form, row, "SASL password", saslPassword);
        row = field(form, row, "Server password", serverPassword);
        field(form, row, "", error);

        JButton cancel = new JButton("Cancel");
        cancel.addActionListener(e -> dispose());
        JButton connect = new JButton("Connect");
        connect.putClientProperty(FlatClientProperties.STYLE,
                "background: $wirc.accent; foreground: $wirc.accent.foreground; font: bold; borderWidth: 0");
        connect.addActionListener(e -> submit());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setBorder(BorderFactory.createEmptyBorder(4, 20, 16, 20));
        buttons.add(cancel);
        buttons.add(connect);

        JPanel content = new JPanel(new BorderLayout());
        content.add(form, BorderLayout.CENTER);
        content.add(buttons, BorderLayout.SOUTH);
        setContentPane(content);
        getRootPane().setDefaultButton(connect);
        getRootPane().registerKeyboardAction(e -> dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);

        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
    }

    /** Shows the dialog and waits; empty if the user cancelled. */
    public static Optional<Result> show(Window owner) {
        AddNetworkDialog dialog = new AddNetworkDialog(owner);
        dialog.setVisible(true);
        return Optional.ofNullable(dialog.result);
    }

    private void submit() {
        String hostText = host.getText().strip();
        if (hostText.isEmpty()) {
            showError("Enter the server's host name, e.g. irc.libera.chat.", host);
            return;
        }
        int portNumber;
        try {
            portNumber = Integer.parseInt(port.getText().strip());
        } catch (NumberFormatException e) {
            portNumber = -1;
        }
        if (portNumber < 1 || portNumber > 65535) {
            showError("The port must be a number from 1 to 65535.", port);
            return;
        }
        String nickText = nick.getText().strip();
        if (!NICK.matcher(nickText).matches()) {
            showError("Nicknames start with a letter and can't contain spaces.", nick);
            return;
        }
        String account = saslAccount.getText().strip();
        char[] saslPass = saslPassword.getPassword();
        if (account.isEmpty() != (saslPass.length == 0)) {
            showError("Enter both the SASL account and its password, or neither.", account.isEmpty() ? saslAccount : saslPassword);
            return;
        }

        ServerAddress server = new ServerAddress(hostText, portNumber, tls.isSelected(), acceptInvalid.isSelected());
        SaslCredentials sasl = account.isEmpty() ? null : new SaslCredentials(account, new String(saslPass));
        SessionConfig config = new SessionConfig(server, nickText, username.getText(), realName.getText(),
                new String(serverPassword.getPassword()), sasl);
        result = new Result(name.getText().isBlank() ? null : name.getText().strip(), config);
        dispose();
    }

    private void showError(String message, JComponent field) {
        error.setText(message);
        field.requestFocusInWindow();
    }

    private void swapDefaultPort() {
        String current = port.getText().strip();
        if (tls.isSelected() && current.equals(String.valueOf(ServerAddress.DEFAULT_PLAIN_PORT))) {
            port.setText(String.valueOf(ServerAddress.DEFAULT_TLS_PORT));
        } else if (!tls.isSelected() && current.equals(String.valueOf(ServerAddress.DEFAULT_TLS_PORT))) {
            port.setText(String.valueOf(ServerAddress.DEFAULT_PLAIN_PORT));
        }
        acceptInvalid.setEnabled(tls.isSelected());
    }

    private static String defaultNick() {
        String user = System.getProperty("user.name", "").replaceAll("[^A-Za-z0-9_\\-\\[\\]\\\\`^{|}]", "");
        return NICK.matcher(user).matches() ? user : "";
    }

    private static int heading(JPanel form, int row, String text) {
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

    private static int field(JPanel form, int row, String labelText, JComponent field) {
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
        c.fill = field instanceof JTextField ? GridBagConstraints.HORIZONTAL : GridBagConstraints.NONE;
        c.weightx = 1;
        form.add(field, c);
        return row + 1;
    }
}

package com.wisteso.wirc.ui.dialogs;

import com.formdev.flatlaf.FlatClientProperties;
import com.wisteso.wirc.config.NetworkSettings;
import com.wisteso.wirc.config.WircHome;
import com.wisteso.wirc.irc.net.ServerAddress;
import com.wisteso.wirc.irc.session.AccountLogin;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.JTextComponent;

/** Adds a network, or edits a saved one. The result is saved to {@code networks.json} by the caller. */
public final class NetworkDialog extends JDialog {

    private static final Pattern NICK = Pattern.compile("[A-Za-z\\[\\]\\\\`_^{|}][A-Za-z0-9\\[\\]\\\\`_^{|}-]*");

    /** The login choices, in the order the combo box shows them. */
    private enum LoginChoice {
        AUTO(AccountLogin.Method.AUTO, "Automatic (SASL, or NickServ if not offered)"),
        SASL(AccountLogin.Method.SASL, "SASL only"),
        NICKSERV(AccountLogin.Method.NICKSERV, "NickServ IDENTIFY only");

        final AccountLogin.Method method;
        final String label;

        LoginChoice(AccountLogin.Method method, String label) {
            this.method = method;
            this.label = label;
        }

        static LoginChoice of(AccountLogin.Method method) {
            for (LoginChoice choice : values()) {
                if (choice.method == method) {
                    return choice;
                }
            }
            return AUTO;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final NetworkSettings existing;
    private final JTextField host = new JTextField(24);
    private final JTextField port = new JTextField(String.valueOf(ServerAddress.DEFAULT_TLS_PORT), 5);
    private final JCheckBox tls = new JCheckBox("Use TLS (recommended)", true);
    private final JCheckBox acceptInvalid = new JCheckBox("Accept invalid certificates");
    private final JTextField name = new JTextField(24);
    private final JTextField nick = new JTextField(defaultNick(), 24);
    private final JTextField username = new JTextField(24);
    private final JTextField realName = new JTextField(24);
    private final JComboBox<LoginChoice> loginMethod = new JComboBox<>(LoginChoice.values());
    private final JTextField account = new JTextField(24);
    private final JPasswordField password = new JPasswordField(24);
    private final JPasswordField serverPassword = new JPasswordField(24);
    private final JTextField channels = new JTextField(24);
    private final JCheckBox connectOnStartup = new JCheckBox("Connect when wIRC starts", true);
    private final JLabel error = new JLabel(" ");
    private NetworkSettings result;

    private NetworkDialog(Window owner, NetworkSettings existing) {
        super(owner, existing == null ? "Add network" : "Edit network", ModalityType.APPLICATION_MODAL);
        this.existing = existing;

        host.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "irc.libera.chat");
        name.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Announced by the server if empty");
        username.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Same as nickname");
        realName.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Same as nickname");
        account.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Same as nickname");
        password.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Leave empty to not log in");
        channels.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "#wirc ##chat");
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
        for (JTextComponent field : new JTextComponent[] {host, port, nick, account, password}) {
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
        row = field(form, row, "Method", loginMethod);
        row = field(form, row, "Account", account);
        row = field(form, row, "Password", password);
        row = field(form, row, "", hint("Registering a nick is a one-time step you do by hand."));
        row = field(form, row, "Server password", serverPassword);
        row = heading(form, row, "Startup");
        row = field(form, row, "Pinned channels", channels);
        row = field(form, row, "", hint("Always listed, and joined whenever you connect."));
        row = field(form, row, "", connectOnStartup);
        row = field(form, row, "", hint("Saved in " + savedWhere() + ", passwords included."));
        field(form, row, "", error);

        JButton cancel = new JButton("Cancel");
        cancel.addActionListener(e -> dispose());
        JButton ok = new JButton(existing == null ? "Connect" : "Save");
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

        if (existing != null) {
            fill(existing);
        }
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
    }

    /**
     * Shows the dialog and waits.
     *
     * @param existing the network to edit, or null to add one
     * @return the new settings (keeping the existing network's id), or empty if cancelled
     */
    public static Optional<NetworkSettings> show(Window owner, NetworkSettings existing) {
        NetworkDialog dialog = new NetworkDialog(owner, existing);
        dialog.setVisible(true);
        return Optional.ofNullable(dialog.result);
    }

    private void fill(NetworkSettings s) {
        if (s.server() != null) {
            host.setText(s.server().host());
            port.setText(String.valueOf(s.server().port()));
            tls.setSelected(s.server().tls());
            acceptInvalid.setSelected(s.server().acceptInvalidCertificates());
            acceptInvalid.setEnabled(s.server().tls());
        }
        name.setText(orEmpty(s.name()));
        nick.setText(orEmpty(s.nick()));
        username.setText(orEmpty(s.username()));
        realName.setText(orEmpty(s.realName()));
        if (s.login() != null) {
            loginMethod.setSelectedItem(LoginChoice.of(s.login().method()));
            account.setText(orEmpty(s.login().account()));
            password.setText(orEmpty(s.login().password()));
        }
        serverPassword.setText(orEmpty(s.serverPassword()));
        channels.setText(String.join(" ", s.channels()));
        connectOnStartup.setSelected(s.connectOnStartup());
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
        String accountText = account.getText().strip();
        String passwordText = new String(password.getPassword());
        if (!accountText.isEmpty() && passwordText.isEmpty()) {
            showError("Enter the password for account " + accountText + ".", password);
            return;
        }

        NetworkSettings.Login login = passwordText.isEmpty() ? null : new NetworkSettings.Login(
                ((LoginChoice) loginMethod.getSelectedItem()).method, blankToNull(accountText), passwordText);
        result = new NetworkSettings(
                existing == null ? null : existing.id(),
                blankToNull(name.getText().strip()),
                new NetworkSettings.Server(hostText, portNumber, tls.isSelected(),
                        tls.isSelected() && acceptInvalid.isSelected()),
                nickText,
                blankToNull(username.getText().strip()),
                blankToNull(realName.getText().strip()),
                blankToNull(new String(serverPassword.getPassword())),
                login,
                connectOnStartup.isSelected(),
                parseChannels(channels.getText()));
        dispose();
    }

    /** "#a, b  ##c" becomes [#a, #b, ##c]: commas or spaces between names, '#' added when missing. */
    static List<String> parseChannels(String text) {
        Set<String> names = new LinkedHashSet<>();
        for (String part : text.split("[,\\s]+")) {
            if (!part.isBlank()) {
                names.add(part.startsWith("#") || part.startsWith("&") ? part : "#" + part);
            }
        }
        return new ArrayList<>(names);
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

    private static String savedWhere() {
        Path file = WircHome.directory().resolve("networks.json");
        Path home = Path.of(System.getProperty("user.home"));
        return file.startsWith(home) ? "~/" + home.relativize(file).toString().replace('\\', '/') : file.toString();
    }

    private static String defaultNick() {
        String user = System.getProperty("user.name", "").replaceAll("[^A-Za-z0-9_\\-\\[\\]\\\\`^{|}]", "");
        return NICK.matcher(user).matches() ? user : "";
    }

    private static String orEmpty(String s) {
        return s == null ? "" : s;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    private static JLabel hint(String text) {
        JLabel label = new JLabel(text);
        label.putClientProperty(FlatClientProperties.STYLE, "font: -2; foreground: $wirc.text.faint");
        return label;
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
        c.fill = field instanceof JTextField || field instanceof JComboBox ? GridBagConstraints.HORIZONTAL
                : GridBagConstraints.NONE;
        c.weightx = 1;
        form.add(field, c);
        return row + 1;
    }
}

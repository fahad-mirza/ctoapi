package ctoapi;

import java.awt.Color;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * ctoapi login: a small window asks for the server, the username and the password. The password
 * goes from the window straight into the session, so it is never on a Stata command line: any
 * character works, and it does not show in the Results window, a log file or a do-file.
 */
final class CmdLogin {

    private CmdLogin() {}

    /** What was typed in the window. */
    static final class Answer {
        String server = "", username = "", file = "";
        String note = "";            // a line shown at the top of the window (the by-hand test uses it)
        char[] password = new char[0];
        boolean save;
    }

    /** Asks for the login details; returns null when the person pressed Cancel. */
    interface Prompt {
        Answer ask(Answer before, String problem) throws ApiException;
    }

    /** The real window. The self-test puts its own answers here. */
    static Prompt prompt = CmdLogin::window;

    static void login(Args a) throws ApiException {
        Answer ans = new Answer();
        ans.server = a.get("server", "");
        ans.username = a.get("username", "");
        ans.file = a.get("save", "");
        ans.save = a.has("save");
        ans.note = a.get("note", "");
        final String note = ans.note;
        String problem = null;
        int refused = 0;
        while (true) {
            ans = prompt.ask(ans, problem);
            if (ans == null) {
                Out.line("{txt}(login cancelled; nothing was changed)");
                throw new ApiException.Break();
            }
            ans.server = ans.server.trim();
            ans.username = ans.username.trim();
            ans.file = ans.file.trim();
            ans.note = note;
            if (ans.server.isEmpty()) { problem = "Type the server name."; continue; }
            if (ans.username.isEmpty()) { problem = "Type the username."; continue; }
            if (ans.password.length == 0) { problem = "Type the password."; continue; }
            if (ans.save && ans.file.isEmpty()) { problem = "Choose where to save the credentials file, or untick the box."; continue; }
            String pw = new String(ans.password);
            Arrays.fill(ans.password, '\0');
            ans.password = new char[0];
            List<String> args = new ArrayList<>(Arrays.asList("server=" + ans.server, "username=" + ans.username, "password=" + pw));
            for (String k : new String[] {"ratelimit", "timeout"}) if (a.has(k)) args.add(k + "=" + a.get(k));
            for (String k : new String[] {"nowait", "notest", "verbose"}) if (a.flag(k)) args.add(k + "=1");
            try {
                CmdConnect.connect(new Args(args.toArray(new String[0])));
            } catch (ApiException e) {
                // a refused login opens the window again (three times at most); anything else stops
                if (e.status == 401 && ++refused < 3) {
                    problem = "The server refused this login. Check the username and the password.";
                    continue;
                }
                throw e;
            }
            if (ans.save) save(ans, pw);
            return;
        }
    }

    /** Writes the credentials file that ctoapi connect, credentials() reads. */
    private static void save(Answer ans, String pw) throws ApiException {
        if (!pw.equals(pw.trim()) || pw.indexOf('\n') >= 0 || pw.indexOf('\r') >= 0) {
            Out.note("the password starts or ends with a space, which a credentials file cannot hold; you are connected, but no file was saved");
            return;
        }
        Path p = Main.path(ans.file).toAbsolutePath().normalize();
        String text = "# SurveyCTO login for ctoapi, saved by ctoapi login. Keep this file private.\n"
                + "server: " + Session.baseUrl + "\n"
                + "username: " + ans.username + "\n"
                + "password: " + pw + "\n";
        try {
            Files.write(p, text.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new ApiException(0, "you are connected, but the credentials file could not be written: "
                    + Out.smclSafe(CmdAttach.slashes(p)) + " (does the folder exist, and may you write there?)", 603);
        }
        // on Mac and Linux: readable by the owner only (Windows keeps the folder's own permissions)
        try {
            Files.setPosixFilePermissions(p, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
        } catch (Exception e) {
            // not a POSIX file system
        }
        String shown = CmdAttach.slashes(p);
        Out.local("_ctoapi_file", shown);
        Out.line("{txt}(login details saved to {res}" + Out.smclSafe(shown) + "{txt}; the password in it is plain text, so keep the file private)");
        Out.line("{txt}From now on a do-file can connect with: {cmd}ctoapi connect, credentials(\"" + Out.smclSafe(shown) + "\")");
        String by = Safety.syncedBy(p.getParent() == null ? p : p.getParent());
        if (by != null) {
            Out.line("{txt}note: that folder is synced by " + by + ", so your SurveyCTO password is also copied to the cloud."
                    + " Keeping the file in a folder that is not synced is safer.");
        }
    }

    // ------------------------------------------------------------------ the window

    /** The window that is open now, so that Break in Stata can close it. */
    private static final java.util.concurrent.atomic.AtomicReference<JDialog> open = new java.util.concurrent.atomic.AtomicReference<>();

    private static Answer window(Answer before, String problem) throws ApiException {
        String instead = " Use a credentials file instead: {bf:ctoapi connect, credentials(file)}; see {help ctoapi##connect}";
        if (GraphicsEnvironment.isHeadless()) {
            throw new ApiException("{bf:ctoapi login} shows a window, and this Stata has no screen to show it on (batch mode or a server)." + instead);
        }
        final Answer[] out = new Answer[1];
        final Throwable[] err = new Throwable[1];
        Runnable r = () -> {
            try {
                out[0] = show(before, problem);
            } catch (Throwable t) {
                err[0] = t;
            }
        };
        // The window runs on Java's own window thread. This thread (Stata's) keeps asking Stata to
        // look after its windows while it waits, so Windows does not mark Stata "Not Responding".
        // Break in Stata closes the window like Cancel.
        final java.util.concurrent.atomic.AtomicBoolean done = new java.util.concurrent.atomic.AtomicBoolean();
        try {
            if (SwingUtilities.isEventDispatchThread()) {
                r.run();
            } else {
                SwingUtilities.invokeLater(() -> {
                    try { r.run(); } finally { done.set(true); }
                });
                while (!done.get()) {
                    int brk;
                    try { brk = com.stata.sfi.SFIToolkit.pollnow(); } catch (Throwable t) { brk = 0; }
                    if (brk != 0) {
                        SwingUtilities.invokeLater(() -> {
                            JDialog d = open.get();
                            if (d != null) d.dispose();
                        });
                    }
                    Thread.sleep(40);
                }
            }
        } catch (Throwable t) {
            err[0] = t;
        }
        if (err[0] != null) {
            throw new ApiException("the login window could not be opened (" + Out.smclSafe(String.valueOf(err[0])) + ")." + instead);
        }
        return out[0];
    }

    private static Answer show(Answer before, String problem) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            // the default look works too
        }
        JTextField server = new JTextField(before.server, 36);
        JTextField user = new JTextField(before.username, 36);
        JPasswordField pass = new JPasswordField(36);
        String home = System.getProperty("user.home", "");
        String suggested = before.file.isEmpty() ? (home.isEmpty() ? "cto_cred.txt" : home.replace('\\', '/') + "/cto_cred.txt") : before.file;
        JCheckBox save = new JCheckBox("Save these details to a credentials file, for do-files", before.save);
        JTextField file = new JTextField(suggested, 36);
        file.setCaretPosition(0);
        JButton browse = new JButton("Browse...");
        JLabel warn = new JLabel("The file holds the password as plain text: keep it private.");
        JLabel hint = new JLabel("the name before .surveycto.com, for example myserver");
        // explanations in plain (not bold) type, so the box names stand out
        warn.setFont(warn.getFont().deriveFont(java.awt.Font.PLAIN));
        hint.setFont(hint.getFont().deriveFont(java.awt.Font.PLAIN));
        file.setEnabled(before.save);
        browse.setEnabled(before.save);
        warn.setEnabled(before.save);
        save.addActionListener(e -> {
            file.setEnabled(save.isSelected());
            browse.setEnabled(save.isSelected());
            warn.setEnabled(save.isSelected());
        });
        browse.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            fc.setDialogTitle("Save the credentials file as");
            fc.setSelectedFile(new java.io.File(file.getText().trim()));
            if (fc.showSaveDialog(SwingUtilities.getWindowAncestor(browse)) == JFileChooser.APPROVE_OPTION) {
                file.setText(fc.getSelectedFile().getPath().replace('\\', '/'));
                file.setCaretPosition(0);
            }
        });

        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 4);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        int row = 0;
        if (!before.note.isEmpty()) {
            // wrapped over several lines when it is long
            String safe = before.note.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
            JLabel n = new JLabel("<html><body style='width:380px'>" + safe + "</body></html>");
            n.setForeground(new Color(0x0B5394));
            c.gridx = 0; c.gridy = row++; c.gridwidth = 3;
            panel.add(n, c);
        }
        if (problem != null) {
            JLabel p = new JLabel(problem);
            p.setForeground(new Color(0xB00020));
            c.gridx = 0; c.gridy = row++; c.gridwidth = 3;
            panel.add(p, c);
        }
        c.gridwidth = 1;
        c.gridx = 0; c.gridy = row; panel.add(new JLabel("Server"), c);
        c.gridx = 1; c.gridwidth = 2; panel.add(server, c);
        row++;
        c.gridx = 1; c.gridy = row++; c.gridwidth = 2;
        panel.add(hint, c);
        c.gridwidth = 1;
        c.gridx = 0; c.gridy = row; panel.add(new JLabel("Username"), c);
        c.gridx = 1; c.gridwidth = 2; panel.add(user, c);
        row++;
        c.gridwidth = 1;
        c.gridx = 0; c.gridy = row; panel.add(new JLabel("Password"), c);
        c.gridx = 1; c.gridwidth = 2; panel.add(pass, c);
        row++;
        c.gridx = 0; c.gridy = row++; c.gridwidth = 3; c.insets = new Insets(14, 4, 4, 4);
        panel.add(save, c);
        c.insets = new Insets(4, 4, 4, 4);
        c.gridwidth = 1;
        c.gridx = 0; c.gridy = row; panel.add(new JLabel("File"), c);
        c.gridx = 1; c.weightx = 1; panel.add(file, c);
        c.gridx = 2; c.weightx = 0; panel.add(browse, c);
        row++;
        c.gridx = 1; c.gridy = row; c.gridwidth = 2;
        panel.add(warn, c);

        while (true) {
            JOptionPane pane = new JOptionPane(panel, JOptionPane.PLAIN_MESSAGE, JOptionPane.OK_CANCEL_OPTION);
            JDialog d = pane.createDialog(null, "ctoapi login: connect to a SurveyCTO server");
            d.setAlwaysOnTop(true);
            // start typing in the first box that is still empty
            JTextField first = server.getText().trim().isEmpty() ? server : user.getText().trim().isEmpty() ? user : pass;
            d.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override public void windowOpened(java.awt.event.WindowEvent e) {
                    SwingUtilities.invokeLater(first::requestFocusInWindow);
                }
            });
            open.set(d);
            d.setVisible(true);          // waits here until OK, Cancel or the window is closed
            open.set(null);
            Object v = pane.getValue();
            d.dispose();
            if (!(v instanceof Integer) || (Integer) v != JOptionPane.OK_OPTION) {
                Arrays.fill(pass.getPassword(), '\0');
                pass.setText("");
                return null;
            }
            if (save.isSelected() && !file.getText().trim().isEmpty()
                    && Files.exists(Main.path(file.getText().trim()))) {
                JOptionPane q = new JOptionPane("That file already exists. Replace it?", JOptionPane.QUESTION_MESSAGE, JOptionPane.YES_NO_OPTION);
                JDialog qd = q.createDialog(null, "ctoapi login");
                qd.setAlwaysOnTop(true);
                qd.setVisible(true);
                Object qv = q.getValue();
                qd.dispose();
                if (!(qv instanceof Integer) || (Integer) qv != JOptionPane.YES_OPTION) continue;
            }
            Answer ans = new Answer();
            ans.server = server.getText();
            ans.username = user.getText();
            ans.password = pass.getPassword();
            ans.save = save.isSelected();
            ans.file = file.getText();
            pass.setText("");
            return ans;
        }
    }
}

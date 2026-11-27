import java.awt.*;
import java.io.*;
import java.net.*;
import javax.swing.*;
import javax.swing.border.*;


public class ClientXO extends JFrame {

    // ===================== Composants jeu =====================
    private JButton[][] boutons = new JButton[3][3];
    private ObjectInputStream  in;
    private ObjectOutputStream out;
    private Socket socket;
    private String symbole;
    private volatile boolean monTour    = false;
    private volatile boolean jeuTermine = false;
    private String nom;

    // ===================== Composants UI =====================
    private JLabel    statusLabel;
    private JLabel    statsLabel;
    private JLabel    symbolLabel;
    private JTextArea chatArea;
    private JTextField chatField;
    private JButton   chatButton;

    // ===================== Statistiques personnelles =====================
    private int statVictoires = 0;
    private int statDefaites  = 0;
    private int statNuls      = 0;

    // ===================== Couleurs du thème =====================
    private static final Color COULEUR_FOND        = new Color(255, 244, 248);
    private static final Color COULEUR_PRIMAIRE    = new Color(183, 76, 126);
    private static final Color COULEUR_MON_TOUR    = new Color(255, 211, 229);
    private static final Color COULEUR_VICTOIRE    = new Color(255, 236, 243);
    private static final Color COULEUR_X           = new Color(173, 35, 93);
    private static final Color COULEUR_O           = new Color(136, 84, 157);

    // ===================== Constructeur =====================
    public ClientXO(String hote, int port, String nom) throws IOException {
        this.nom = nom;

        // Connexion réseau
        socket = new Socket(hote, port);
        this.out = new ObjectOutputStream(socket.getOutputStream());
        this.out.flush();
        this.in  = new ObjectInputStream(socket.getInputStream());
        send(new Message("NOM").put("text", nom));

        // Configuration de la fenêtre
        setTitle("🎮 Morpion XO — " + nom);
        setSize(720, 620);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLayout(new BorderLayout(6, 6));
        getContentPane().setBackground(COULEUR_FOND);

        buildUI();

        resetBoard();
        setVisible(true);
        setLocationRelativeTo(null);

        // Démarrer la réception des messages
        new Thread(this::recevoirMessages).start();
    }

    // ===================== Construction de l'interface =====================
    private void buildUI() {
        // ---- NORD : Statut + Statistiques ----
        add(buildTopPanel(), BorderLayout.NORTH);

        // ---- CENTRE : Grille + Chat ----
        JPanel mainPanel = new JPanel(new BorderLayout(8, 0));
        mainPanel.setOpaque(false);
        mainPanel.setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 8));
        mainPanel.add(buildGrillePanel(), BorderLayout.CENTER);
        mainPanel.add(buildChatPanel(),   BorderLayout.EAST);
        add(mainPanel, BorderLayout.CENTER);
    }

    /** Construit le panneau supérieur (statut + stats + symbole). */
    private JPanel buildTopPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 2));
        panel.setBackground(COULEUR_PRIMAIRE);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));

        // Statut principal
        statusLabel = new JLabel("⏳ En attente d'un adversaire...", SwingConstants.CENTER);
        statusLabel.setFont(new Font("SansSerif", Font.BOLD, 16));
        statusLabel.setForeground(Color.WHITE);
        statusLabel.setOpaque(true);
        statusLabel.setBackground(COULEUR_PRIMAIRE);
        statusLabel.setBorder(BorderFactory.createEmptyBorder(4, 0, 4, 0));

        // Ligne inférieure : symbole + stats
        JPanel subPanel = new JPanel(new BorderLayout());
        subPanel.setOpaque(false);

        symbolLabel = new JLabel("", SwingConstants.LEFT);
        symbolLabel.setFont(new Font("SansSerif", Font.BOLD, 13));
        symbolLabel.setForeground(new Color(200, 230, 255));

        statsLabel = new JLabel("Victoires: 0 | Défaites: 0 | Nuls: 0", SwingConstants.RIGHT);
        statsLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));
        statsLabel.setForeground(new Color(200, 220, 255));

        subPanel.add(symbolLabel, BorderLayout.WEST);
        subPanel.add(statsLabel,  BorderLayout.EAST);

        panel.add(statusLabel, BorderLayout.CENTER);
        panel.add(subPanel,    BorderLayout.SOUTH);
        return panel;
    }

    /** Construit la grille de jeu 3×3. */
    private JPanel buildGrillePanel() {
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setOpaque(false);

        JPanel grille = new JPanel(new GridLayout(3, 3, 5, 5));
        grille.setBackground(COULEUR_PRIMAIRE);
        grille.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(COULEUR_PRIMAIRE, 5),
            BorderFactory.createLineBorder(COULEUR_PRIMAIRE, 2)));

        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                JButton btn = new JButton("");
                btn.setFont(new Font("SansSerif", Font.BOLD, 52));
                btn.setFocusPainted(false);
                btn.setBackground(Color.WHITE);
                btn.setForeground(COULEUR_PRIMAIRE);
                btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                btn.setBorder(BorderFactory.createEmptyBorder());

                final int x = i, y = j;
                btn.addActionListener(e -> {
                    if (!monTour || jeuTermine || !btn.getText().isEmpty()) return;
                    send(new Message("MOVE").put("row", x).put("col", y));
                });

                boutons[i][j] = btn;
                grille.add(btn);
            }
        }

        wrapper.add(grille, BorderLayout.CENTER);
        return wrapper;
    }

    /** Construit le panneau de chat. */
    private JPanel buildChatPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 4));
        panel.setPreferredSize(new Dimension(200, 0));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(COULEUR_PRIMAIRE, 2),
                "💬 Chat", TitledBorder.CENTER, TitledBorder.TOP,
                new Font("SansSerif", Font.BOLD, 12), COULEUR_PRIMAIRE),
            BorderFactory.createEmptyBorder(4, 4, 4, 4)));

        chatArea = new JTextArea();
        chatArea.setEditable(false);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);
        chatArea.setFont(new Font("SansSerif", Font.PLAIN, 12));
        chatArea.setBackground(new Color(248, 249, 255));
        JScrollPane scroll = new JScrollPane(chatArea);
        scroll.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_ALWAYS);

        // Saisie
        JPanel inputPanel = new JPanel(new BorderLayout(4, 0));
        inputPanel.setOpaque(false);
        chatField = new JTextField();
        chatField.setFont(new Font("SansSerif", Font.PLAIN, 12));
        chatField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(180, 190, 220)),
            BorderFactory.createEmptyBorder(4, 6, 4, 6)));
        chatField.addActionListener(e -> envoyerMessageChat());

        chatButton = new JButton("→");
        chatButton.setFont(new Font("SansSerif", Font.BOLD, 14));
        chatButton.setBackground(COULEUR_PRIMAIRE);
        chatButton.setForeground(Color.WHITE);
        chatButton.setFocusPainted(false);
        chatButton.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
        chatButton.addActionListener(e -> envoyerMessageChat());

        inputPanel.add(chatField,  BorderLayout.CENTER);
        inputPanel.add(chatButton, BorderLayout.EAST);

        panel.add(scroll,      BorderLayout.CENTER);
        panel.add(inputPanel,  BorderLayout.SOUTH);
        return panel;
    }

    // ===================== Logique Chat =====================
    private void envoyerMessageChat() {
        String message = chatField.getText().trim();
        if (message.isEmpty() || jeuTermine) return;
        ajouterMessageChat("Moi", message);
        send(new Message("CHAT").put("text", message));
        chatField.setText("");
        chatField.requestFocus();
    }

    private void ajouterMessageChat(String expediteur, String texte) {
        SwingUtilities.invokeLater(() -> {
            if (expediteur.equals("Moi"))
                chatArea.append("👤 Vous : " + texte + "\n");
            else
                chatArea.append("👥 " + expediteur + " : " + texte + "\n");
            chatArea.setCaretPosition(chatArea.getDocument().getLength());
        });
    }

    private void ajouterMessageSysteme(String texte) {
        SwingUtilities.invokeLater(() -> {
            chatArea.append("📢 " + texte + "\n");
            chatArea.setCaretPosition(chatArea.getDocument().getLength());
        });
    }

    // ===================== Statistiques personnelles =====================
    private void mettreAJourStats(String resultat) {
        switch (resultat) {
            case "victoire": statVictoires++; break;
            case "defaite":  statDefaites++;  break;
            case "nul":      statNuls++;      break;
        }
        final int v = statVictoires, d = statDefaites, n = statNuls;
        SwingUtilities.invokeLater(() ->
            statsLabel.setText("Victoires: " + v + " | Défaites: " + d + " | Nuls: " + n));
    }

    // ===================== Réseau =====================
    private void send(Message message) {
        if (message == null) return;
        try {
            out.writeObject(message);
            out.flush();
        } catch (IOException e) {
            afficherErreur("Erreur d'envoi : " + e.getMessage());
            fermerConnexion();
        }
    }

    private Message lireMessage() {
        try {
            Object obj = in.readObject();
            if (obj instanceof Message) return (Message) obj;
        } catch (IOException | ClassNotFoundException e) {
            fermerConnexion();
        }
        return null;
    }

    // ===================== Gestion du plateau =====================
    private void setBoardEnabled(boolean enabled) {
        for (int i = 0; i < 3; i++)
            for (int j = 0; j < 3; j++)
                if (boutons[i][j].getText().isEmpty())
                    boutons[i][j].setEnabled(enabled);
    }

    private void setMyTurn(boolean actif) {
        monTour = actif;
        SwingUtilities.invokeLater(() -> {
            setBoardEnabled(actif);
            if (actif) {
                statusLabel.setText("✅ VOTRE TOUR — Cliquez sur une case");
                statusLabel.setBackground(COULEUR_MON_TOUR.darker());
                getContentPane().setBackground(new Color(230, 250, 230));
            } else {
                statusLabel.setText("⏳ Tour de l'adversaire...");
                statusLabel.setBackground(COULEUR_PRIMAIRE);
                getContentPane().setBackground(COULEUR_FOND);
            }
        });
    }

    private void resetBoard() {
        jeuTermine = false;
        monTour    = false;
        for (int i = 0; i < 3; i++)
            for (int j = 0; j < 3; j++) {
                boutons[i][j].setText("");
                boutons[i][j].setBackground(Color.WHITE);
                boutons[i][j].setForeground(COULEUR_PRIMAIRE);
                boutons[i][j].setEnabled(false);
            }
        getContentPane().setBackground(COULEUR_FOND);
    }

    private void prepareNewGame() {
        // Reset the board synchronously so that NEW_GAME is fully applied
        // before the next YOUR_TURN / WAIT message enables the buttons.
        if (SwingUtilities.isEventDispatchThread()) {
            resetBoard();
        } else {
            try {
                SwingUtilities.invokeAndWait(this::resetBoard);
            } catch (Exception e) {
                SwingUtilities.invokeLater(this::resetBoard);
            }
        }
    }

    // ===================== Boucle de réception =====================
    private void recevoirMessages() {
        while (true) {
            Message message = lireMessage();
            if (message == null) {
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("🔌 Connexion perdue.");
                    jeuTermine = true;
                });
                break;
            }

            switch (message.getType()) {

                case "SYMBOLE":
                    symbole = message.getString("symbol");
                    SwingUtilities.invokeLater(() -> {
                        setTitle("🎮 Morpion — " + nom + " (" + symbole + ")");
                        statusLabel.setText("Partie démarrée ! Vous jouez " + symbole);
                        symbolLabel.setText("  Vous êtes : " + symbole);
                        symbolLabel.setForeground(new Color(200, 230, 255));
                        ajouterMessageSysteme("Partie démarrée — Vous jouez " + symbole);
                    });
                    break;

                case "INFO":
                    SwingUtilities.invokeLater(() -> statusLabel.setText(message.getString("text")));
                    break;

                case "YOUR_TURN":
                    setMyTurn(true);
                    break;

                case "WAIT":
                    setMyTurn(false);
                    break;

                case "MOVE":
                    int row = message.getInt("row");
                    int col = message.getInt("col");
                    String sym = message.getString("symbol");
                    SwingUtilities.invokeLater(() -> {
                        boutons[row][col].setText(sym);
                        boutons[row][col].setForeground(sym.equals("X") ? COULEUR_X : COULEUR_O);
                        setBoardEnabled(false);
                    });
                    break;

                case "CHAT":
                    // Message de l'adversaire — bidirectionnel OK après correction Partie.java
                    String expediteur = message.getString("player");
                    String texte = message.getString("text");
                    ajouterMessageChat(expediteur, texte);
                    break;

                case "INVALID":
                    SwingUtilities.invokeLater(() -> {
                        statusLabel.setText("❌ Coup invalide");
                        JOptionPane.showMessageDialog(this,
                            message.getString("text"), "Coup invalide",
                            JOptionPane.WARNING_MESSAGE);
                    });
                    break;

                case "END":
                    jeuTermine = true;
                    monTour    = false;
                    if ("GAGNE".equals(message.getString("result"))) {
                        String gagnant = message.getString("winner");
                        int[][] positions = (int[][]) message.get("positions");
                        boolean jaiGagne = gagnant.equals(nom);
                        mettreAJourStats(jaiGagne ? "victoire" : "defaite");
                        SwingUtilities.invokeLater(() -> {
                            statusLabel.setText(gagnant + " a gagné !");
                            statusLabel.setBackground(jaiGagne ?
                                new Color(50, 180, 80) : new Color(200, 60, 60));
                            if (positions != null && positions.length > 0) {
                                for (int[] pos : positions)
                                    boutons[pos[0]][pos[1]].setBackground(COULEUR_VICTOIRE);
                            }
                            ajouterMessageSysteme(jaiGagne ?
                                "🎉 FÉLICITATIONS ! Vous avez gagné !" :
                                "😢 " + gagnant + " a gagné. Dommage !");
                            JOptionPane.showMessageDialog(this,
                                gagnant + " a gagné !", "Fin de partie",
                                JOptionPane.INFORMATION_MESSAGE);
                        });
                    } else {
                        mettreAJourStats("nul");
                        SwingUtilities.invokeLater(() -> {
                            statusLabel.setText("🤝 Match nul !");
                            ajouterMessageSysteme("🤝 Match nul !");
                            JOptionPane.showMessageDialog(this,
                                "Match nul !", "Fin de partie",
                                JOptionPane.INFORMATION_MESSAGE);
                        });
                    }
                    SwingUtilities.invokeLater(() -> setBoardEnabled(false));
                    break;

                case "DECONNECTION":
                    jeuTermine = true;
                    String raison = message.getString("text");
                    SwingUtilities.invokeLater(() -> {
                        statusLabel.setText("🔌 " + raison);
                        ajouterMessageSysteme("🔌 " + raison);
                        JOptionPane.showMessageDialog(this, raison,
                            "Déconnexion", JOptionPane.WARNING_MESSAGE);
                    });
                    fermerConnexion();
                    return;

                case "REPLAY_REQUEST":
                    SwingUtilities.invokeLater(() -> {
                        ajouterMessageSysteme("🔁 Demande de revanche !");
                        int choix = JOptionPane.showConfirmDialog(this,
                            "Voulez-vous une revanche ?", "Revanche",
                            JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
                        send(new Message("REPLAY_RESPONSE")
                            .put("answer", choix == JOptionPane.YES_OPTION ? "OUI" : "NON"));
                        ajouterMessageSysteme(choix == JOptionPane.YES_OPTION ?
                            "✅ Revanche acceptée !" : "❌ Revanche refusée.");
                    });
                    break;

                case "REPLAY_ACCEPTED":
                    SwingUtilities.invokeLater(() -> {
                        statusLabel.setText("🎮 Revanche ! Nouvelle partie...");
                        ajouterMessageSysteme("🎮 Revanche acceptée ! Nouvelle partie.");
                        prepareNewGame();
                    });
                    break;

                case "REPLAY_DECLINED":
                    SwingUtilities.invokeLater(() -> {
                        statusLabel.setText("Revanche refusée.");
                        ajouterMessageSysteme("❌ Revanche refusée.");
                        JOptionPane.showMessageDialog(this,
                            "Revanche refusée. À bientôt !", "Fin",
                            JOptionPane.INFORMATION_MESSAGE);
                    });
                    fermerConnexion();
                    return;

                case "NEW_GAME":
                    prepareNewGame();
                    SwingUtilities.invokeLater(() ->
                        statusLabel.setText("🎮 Nouvelle partie — En attente..."));
                    break;

                // ====== Messages Tournoi ======
                case "TOURNAMENT_WAITING":
                    SwingUtilities.invokeLater(() -> {
                        statusLabel.setText("🏆 " + message.getString("text"));
                        ajouterMessageSysteme("🏆 " + message.getString("text"));
                    });
                    break;

                case "TOURNAMENT_UPDATE":
                    SwingUtilities.invokeLater(() ->
                        ajouterMessageSysteme("📊 " + message.getString("text")));
                    break;

                case "TOURNAMENT_START":
                    SwingUtilities.invokeLater(() -> {
                        statusLabel.setText("🏆 Tournoi commencé !");
                        ajouterMessageSysteme("🏆 " + message.getString("text"));
                    });
                    break;

                case "TOURNAMENT_ROUND":
                    SwingUtilities.invokeLater(() ->
                        ajouterMessageSysteme("=== Tour " + message.getInt("round")
                            + " — " + message.getInt("players") + " joueurs ==="));
                    break;

                    case "TOURNAMENT_MATCH":
                    prepareNewGame();
                    SwingUtilities.invokeLater(() -> {
                        statusLabel.setText("⚔️ Match de tournoi !");
                        ajouterMessageSysteme("⚔️ " + message.getString("text"));
                    });
                    break;

                case "TOURNAMENT_BYE":
                    SwingUtilities.invokeLater(() ->
                        ajouterMessageSysteme("🎫 " + message.getString("text")));
                    break;

                case "TOURNAMENT_WIN_MATCH":
                    SwingUtilities.invokeLater(() ->
                        ajouterMessageSysteme("✅ " + message.getString("text")));
                    break;

                case "TOURNAMENT_NEXT_ROUND":
                    SwingUtilities.invokeLater(() -> {
                        statusLabel.setText("🏆 " + message.getString("text"));
                        ajouterMessageSysteme("🏆 " + message.getString("text"));
                        prepareNewGame();
                    });
                    break;

                case "TOURNAMENT_CHAMPION":
                    jeuTermine = true;
                    SwingUtilities.invokeLater(() -> {
                        statusLabel.setText("🏆 VOUS ÊTES CHAMPION !");
                        statusLabel.setBackground(new Color(200, 150, 0));
                        ajouterMessageSysteme("🏆 " + message.getString("text"));
                        JOptionPane.showMessageDialog(this,
                            message.getString("text"), "🏆 Champion du Tournoi !",
                            JOptionPane.INFORMATION_MESSAGE);
                    });
                    break;

                case "TOURNAMENT_ELIMINATED":
                    jeuTermine = true;
                    SwingUtilities.invokeLater(() -> {
                        statusLabel.setText("❌ Éliminé du tournoi.");
                        ajouterMessageSysteme("❌ " + message.getString("text"));
                        JOptionPane.showMessageDialog(this,
                            "Vous avez été éliminé du tournoi. Merci d'avoir participé !",
                            "Éliminé", JOptionPane.INFORMATION_MESSAGE);
                    });
                    fermerConnexion();
                    return;

                case "TOURNAMENT_FULL":
                    SwingUtilities.invokeLater(() -> {
                        ajouterMessageSysteme("⚠️ " + message.getString("text"));
                        JOptionPane.showMessageDialog(this,
                            message.getString("text"), "Tournoi complet",
                            JOptionPane.WARNING_MESSAGE);
                    });
                    break;

                default:
                    break;
            }
        }
    }

    // ===================== Utilitaires =====================
    private void fermerConnexion() {
        try { if (in  != null) in.close();  } catch (IOException ignored) {}
        try { if (out != null) out.close(); } catch (IOException ignored) {}
        try { if (socket != null && !socket.isClosed()) socket.close(); } catch (IOException ignored) {}
    }

    private void afficherErreur(String message) {
        SwingUtilities.invokeLater(() -> {
            statusLabel.setText("❌ Erreur: " + message);
            JOptionPane.showMessageDialog(this, message, "Erreur", JOptionPane.ERROR_MESSAGE);
        });
    }

    // ===================== Point d'entrée — Écran de connexion modernisé =====================
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JDialog dialog = new JDialog((Frame) null, "Connexion — Morpion XO", true);
            dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
            dialog.setResizable(false);

            JPanel root = new JPanel(new BorderLayout(12, 12));
            root.setBackground(new Color(255, 237, 244));
            root.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));

            JLabel header = new JLabel("Connexion au serveur", SwingConstants.CENTER);
            header.setFont(new Font("SansSerif", Font.BOLD, 18));
            header.setForeground(new Color(145, 40, 101));
            header.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
            root.add(header, BorderLayout.NORTH);

            JPanel content = new JPanel(new BorderLayout(10, 10));
            content.setOpaque(false);

            JPanel modePanel = new JPanel(new GridLayout(1, 2, 10, 0));
            modePanel.setOpaque(false);
            modePanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(229, 185, 205), 1),
                BorderFactory.createEmptyBorder(12, 12, 12, 12)));

            JButton btnClassique = new JButton("▶ Mode Classique");
            btnClassique.setBackground(new Color(214, 113, 147));
            btnClassique.setForeground(Color.WHITE);
            btnClassique.setFont(new Font("SansSerif", Font.BOLD, 14));
            btnClassique.setFocusPainted(false);
            btnClassique.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            btnClassique.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

            JButton btnTournoi = new JButton("🏆 Mode Tournoi");
            btnTournoi.setBackground(new Color(241, 167, 96));
            btnTournoi.setForeground(Color.WHITE);
            btnTournoi.setFont(new Font("SansSerif", Font.BOLD, 14));
            btnTournoi.setFocusPainted(false);
            btnTournoi.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            btnTournoi.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

            modePanel.add(btnClassique);
            modePanel.add(btnTournoi);
            content.add(modePanel, BorderLayout.NORTH);

            JPanel formPanel = new JPanel(new GridBagLayout());
            formPanel.setOpaque(false);
            formPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(229, 185, 205), 1),
                BorderFactory.createEmptyBorder(16, 16, 16, 16)));
            formPanel.setVisible(false);

            GridBagConstraints gbc = new GridBagConstraints();
            gbc.insets = new Insets(8, 8, 8, 8);
            gbc.fill = GridBagConstraints.HORIZONTAL;
            gbc.gridx = 0;
            gbc.weightx = 1;

            JLabel lblPseudo = label("👤 Prénom / pseudo :");
            JTextField pseudoField = champ("");
            pseudoField.setToolTipText("Entrez votre pseudo ou prénom");

            JLabel lblNom = label("📝 Nom (optionnel) :");
            JTextField nomField = champ("");
            nomField.setToolTipText("Facultatif");

            JLabel lblHote = label("🌐 Adresse du serveur :");
            JTextField hoteField = new JTextField("192.168.96.1");
            hoteField.setFont(new Font("SansSerif", Font.PLAIN, 14));
            hoteField.setForeground(new Color(95, 45, 80));
            hoteField.setBackground(new Color(255, 250, 252));
            hoteField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(229, 185, 205)),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));
            hoteField.setToolTipText("Adresse IP ou nom du serveur");

            JLabel lblPort = label("🔌 Port :");
            JTextField portField = new JTextField("1234");
            portField.setFont(new Font("SansSerif", Font.PLAIN, 14));
            portField.setForeground(new Color(95, 45, 80));
            portField.setBackground(new Color(255, 250, 252));
            portField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(229, 185, 205)),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));
            portField.setToolTipText("Port du serveur");

            gbc.gridy = 0;
            formPanel.add(lblPseudo, gbc);
            gbc.gridy = 1;
            formPanel.add(pseudoField, gbc);
            gbc.gridy = 2;
            formPanel.add(lblNom, gbc);
            gbc.gridy = 3;
            formPanel.add(nomField, gbc);
            gbc.gridy = 4;
            formPanel.add(lblHote, gbc);
            gbc.gridy = 5;
            formPanel.add(hoteField, gbc);
            gbc.gridy = 6;
            formPanel.add(lblPort, gbc);
            gbc.gridy = 7;
            formPanel.add(portField, gbc);

            JButton btnConnect = new JButton("Se connecter");
            btnConnect.setBackground(new Color(183, 76, 126));
            btnConnect.setForeground(Color.WHITE);
            btnConnect.setFont(new Font("SansSerif", Font.BOLD, 14));
            btnConnect.setFocusPainted(false);
            btnConnect.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            btnConnect.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

            gbc.gridy = 8;
            formPanel.add(btnConnect, gbc);
            content.add(formPanel, BorderLayout.CENTER);

            root.add(content, BorderLayout.CENTER);
            dialog.setContentPane(root);

            final String[] modeChoisi = {"classique"};
            final Color selectedColor = new Color(175, 55, 100);
            final Color defaultRose = new Color(214, 113, 147);
            final Color selectedTournoi = new Color(213, 120, 72);
            final Color defaultTournoi = new Color(241, 167, 96);

            Runnable choisirMode = () -> {
                formPanel.setVisible(true);
                btnClassique.setBackground(modeChoisi[0].equals("classique") ? selectedColor : defaultRose);
                btnTournoi.setBackground(modeChoisi[0].equals("tournoi") ? selectedTournoi : defaultTournoi);
                dialog.pack();
                pseudoField.requestFocusInWindow();
            };

            btnClassique.addActionListener(e -> {
                modeChoisi[0] = "classique";
                choisirMode.run();
            });
            btnTournoi.addActionListener(e -> {
                modeChoisi[0] = "tournoi";
                choisirMode.run();
            });

            Runnable lancer = () -> {
                String pseudo = pseudoField.getText().trim();
                String nom = nomField.getText().trim();
                String hote = hoteField.getText().trim();
                int port;
                try {
                    port = Integer.parseInt(portField.getText().trim());
                } catch (NumberFormatException ex) {
                    JOptionPane.showMessageDialog(dialog, "Port invalide.", "Erreur", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                if (pseudo.isEmpty()) {
                    JOptionPane.showMessageDialog(dialog, "Veuillez saisir un pseudo ou un prénom.", "Erreur", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                String nomComplet = nom.isEmpty() ? pseudo : pseudo + " " + nom;
                dialog.dispose();
                try {
                    ClientXO client = new ClientXO(hote, port, nomComplet);
                    client.send(new Message("MODE").put("mode", modeChoisi[0]));
                } catch (IOException ex) {
                    JOptionPane.showMessageDialog(null,
                        "Connexion impossible : " + ex.getMessage(),
                        "Erreur", JOptionPane.ERROR_MESSAGE);
                }
            };

            btnConnect.addActionListener(e -> lancer.run());

            dialog.pack();
            dialog.setLocationRelativeTo(null);
            dialog.setVisible(true);
        });
    }

    // Helpers pour le formulaire
    private static JLabel label(String texte) {
        JLabel l = new JLabel(texte);
        l.setFont(new Font("SansSerif", Font.BOLD, 13));
        l.setForeground(new Color(125, 40, 90));
        return l;
    }

    private static JTextField champ(String placeholder) {
        JTextField f = new JTextField();
        f.setFont(new Font("SansSerif", Font.PLAIN, 14));
        f.setForeground(new Color(95, 45, 80));
        f.setBackground(new Color(255, 250, 252));
        f.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(229, 185, 205)),
            BorderFactory.createEmptyBorder(10, 12, 10, 12)));

        if (placeholder != null && !placeholder.isEmpty()) {
            Color placeholderColor = new Color(170, 140, 170);
            f.setText(placeholder);
            f.setForeground(placeholderColor);
            f.addFocusListener(new java.awt.event.FocusAdapter() {
                @Override
                public void focusGained(java.awt.event.FocusEvent e) {
                    if (f.getText().equals(placeholder)) {
                        f.setText("");
                        f.setForeground(new Color(95, 45, 80));
                    }
                }

                @Override
                public void focusLost(java.awt.event.FocusEvent e) {
                    if (f.getText().isEmpty()) {
                        f.setText(placeholder);
                        f.setForeground(placeholderColor);
                    }
                }
            });
        }
        return f;
    }
}
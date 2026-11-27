import java.io.*;
import java.net.*;
import java.util.*;
import java.util.List;
import java.awt.*;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;


public class Serveur {

    // ===================== Classe interne historique =====================
    private static class EntreeHistorique {
        Date   date;
        int    numero;
        String joueur1, joueur2, resultat;
        EntreeHistorique(Date d, int n, String j1, String j2, String r) {
            date = d; numero = n; joueur1 = j1; joueur2 = j2; resultat = r;
        }
    }

    // ===================== Palette de couleurs — Thème rose =====================
    private static final Color C_ROSE_FONCE  = new Color(180, 60, 100);
    private static final Color C_ROSE_MOYEN  = new Color(220, 100, 140);
    private static final Color C_ROSE_CLAIR  = new Color(255, 220, 235);
    private static final Color C_FOND        = new Color(255, 248, 250);
    private static final Color C_BTN_ROUGE   = new Color(200, 50,  50);
    private static final Color C_BTN_OR      = new Color(200, 140,  0);
    private static final Color C_BTN_ROSE    = new Color(200, 80, 120);
    private static final Color C_BTN_VERT    = new Color(60, 170, 90);

    // ===================== Variables d'instance =====================
    private ServerSocket serverSocket;
    private final List<Partie>             allParties     = new ArrayList<>();
    private final List<Partie>             waitingParties = new ArrayList<>();
    private final List<EntreeHistorique>   historique     = new ArrayList<>();
    private int compteurParties = 1;

    // Mode tournoi
    private GestionnaireTournoi tournoi           = null;
    private boolean             modeTournoiActif  = false;

    // Statistiques globales serveur
    private int totalParties = 0, totalVictoires = 0, totalNuls = 0;

    // ===================== Composants GUI =====================
    private JFrame     frame;
    private JTextField portField;
    private JButton    startButton, forceCloseButton, exportTxtButton, exportJsonButton;
    private JButton    startTournoiButton, stopTournoiButton;
    private JLabel     serveurInfoLabel, statsServeurLabel, tournoiStatusLabel;
    private JTable     table;
    private DefaultTableModel tableModel;
    private JTextArea  logArea, historiqueArea, tournoiLogArea;
    private JPanel     plateauPanel;
    private Partie     partieSelectionnee;

    public Serveur() {
        createGUI();
    }

    // ===================== Construction de l'interface =====================

    private void createGUI() {
        frame = new JFrame("🌸 Serveur Morpion XO");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(1200, 750);
        frame.setLayout(new BorderLayout(5, 5));
        frame.getContentPane().setBackground(C_FOND);

        // ===================== Panneau supérieur =====================
        JPanel topPanel = new JPanel(new BorderLayout(10, 5));
        topPanel.setBackground(C_ROSE_FONCE);
        topPanel.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));

        // Sous-panneau gauche : port + boutons serveur
        JPanel controlPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        controlPanel.setOpaque(false);

        JLabel portLabel = new JLabel("Port :");
        portLabel.setForeground(Color.WHITE);
        portLabel.setFont(new Font("SansSerif", Font.BOLD, 13));

        portField = new JTextField("1234", 6);
        portField.setFont(new Font("SansSerif", Font.PLAIN, 13));
        portField.setBackground(new Color(255, 245, 250));
        portField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(C_ROSE_MOYEN),
            BorderFactory.createEmptyBorder(3, 6, 3, 6)));

        startButton = creerBouton("▶ Démarrer", C_BTN_VERT);
        startButton.addActionListener(e -> demarrerServeur());

        // Bouton rouge pour l'action "forcer fermeture" (alerte)
        forceCloseButton = creerBouton("⛔ Forcer fermeture", C_BTN_ROUGE);
        forceCloseButton.addActionListener(e -> forcerFermeture());

        controlPanel.add(portLabel);
        controlPanel.add(portField);
        controlPanel.add(startButton);
        controlPanel.add(forceCloseButton);

        serveurInfoLabel = new JLabel("  Serveur arrêté");
        serveurInfoLabel.setForeground(new Color(255, 210, 225));
        serveurInfoLabel.setFont(new Font("SansSerif", Font.ITALIC, 12));

        // Boutons tournoi (or = action importante)
        JPanel tournoiCtrlPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        tournoiCtrlPanel.setOpaque(false);

        startTournoiButton = creerBouton("🏆 Mode Tournoi ON", C_BTN_OR);
        startTournoiButton.addActionListener(e -> activerModeTournoi());

        stopTournoiButton = creerBouton("🔁 Mode Classique", C_BTN_ROSE);
        stopTournoiButton.addActionListener(e -> desactiverModeTournoi());
        stopTournoiButton.setEnabled(false);

        tournoiCtrlPanel.add(startTournoiButton);
        tournoiCtrlPanel.add(stopTournoiButton);

        topPanel.add(controlPanel,    BorderLayout.WEST);
        topPanel.add(serveurInfoLabel, BorderLayout.CENTER);
        topPanel.add(tournoiCtrlPanel, BorderLayout.EAST);
        frame.add(topPanel, BorderLayout.NORTH);

        // ===================== Panneau central (onglets) =====================
        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(new Font("SansSerif", Font.BOLD, 13));
        tabs.setBackground(C_FOND);

        tabs.addTab("🎲 Parties en cours", buildPartiesTab());
        tabs.addTab("🏆 Tournoi",           buildTournoiTab());

        historiqueArea = new JTextArea();
        historiqueArea.setEditable(false);
        historiqueArea.setFont(new Font("Monospaced", Font.PLAIN, 12));
        historiqueArea.setBackground(new Color(255, 245, 250));
        JScrollPane histScroll = new JScrollPane(historiqueArea);
        tabs.addTab("📜 Historique", histScroll);

        frame.add(tabs, BorderLayout.CENTER);

        // ===================== Panneau droit =====================
        JPanel rightPanel = new JPanel(new BorderLayout(5, 5));
        rightPanel.setBackground(C_FOND);
        rightPanel.setBorder(BorderFactory.createEmptyBorder(5, 0, 5, 8));

        // Mini-plateau en aperçu
        plateauPanel = new JPanel(new GridLayout(3, 3, 3, 3));
        plateauPanel.setBorder(BorderFactory.createTitledBorder(
            BorderFactory.createLineBorder(C_ROSE_MOYEN, 2),
            "Plateau sélectionné", TitledBorder.CENTER, TitledBorder.TOP,
            new Font("SansSerif", Font.BOLD, 12), C_ROSE_FONCE));
        plateauPanel.setPreferredSize(new Dimension(180, 180));
        plateauPanel.setBackground(C_ROSE_CLAIR);
        for (int i = 0; i < 9; i++) {
            JButton btn = new JButton("");
            btn.setFont(new Font("Arial", Font.BOLD, 26));
            btn.setEnabled(false);
            btn.setBackground(new Color(255, 240, 246));
            plateauPanel.add(btn);
        }

        // Journal d'événements
        logArea = new JTextArea();
        logArea.setEditable(false);
        logArea.setFont(new Font("Monospaced", Font.PLAIN, 11));
        logArea.setBackground(new Color(40, 10, 20));
        logArea.setForeground(new Color(255, 200, 220));
        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setBorder(BorderFactory.createTitledBorder(
            BorderFactory.createLineBorder(C_ROSE_MOYEN),
            "Journal d'événements", TitledBorder.LEFT, TitledBorder.TOP,
            new Font("SansSerif", Font.BOLD, 11), C_ROSE_FONCE));
        logScroll.setPreferredSize(new Dimension(280, 200));

        // Boutons d'export
        JPanel exportPanel = new JPanel(new GridLayout(1, 2, 5, 0));
        exportPanel.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
        exportTxtButton  = creerBouton("💾 Export TXT",  C_BTN_VERT);
        exportJsonButton = creerBouton("📄 Export JSON", new Color(70, 100, 170));
        exportTxtButton.addActionListener(e  -> exporterHistorique("txt"));
        exportJsonButton.addActionListener(e -> exporterHistorique("json"));
        exportPanel.add(exportTxtButton);
        exportPanel.add(exportJsonButton);

        statsServeurLabel = new JLabel("Parties: 0 | Victoires: 0 | Nuls: 0");
        statsServeurLabel.setFont(new Font("SansSerif", Font.ITALIC, 11));
        statsServeurLabel.setForeground(C_ROSE_FONCE);
        statsServeurLabel.setBorder(BorderFactory.createEmptyBorder(4, 4, 0, 0));

        JPanel bottomRight = new JPanel(new BorderLayout());
        bottomRight.add(statsServeurLabel, BorderLayout.NORTH);
        bottomRight.add(exportPanel,       BorderLayout.CENTER);

        rightPanel.add(plateauPanel, BorderLayout.NORTH);
        rightPanel.add(logScroll,    BorderLayout.CENTER);
        rightPanel.add(bottomRight,  BorderLayout.SOUTH);

        frame.add(rightPanel, BorderLayout.EAST);
        frame.setVisible(true);
    }

    /** Construit l'onglet des parties avec tableau. */
    private JPanel buildPartiesTab() {
        JPanel panel = new JPanel(new BorderLayout());

        tableModel = new DefaultTableModel(
            new String[]{"ID", "État", "Joueur X", "Joueur O", "IP X", "IP O", "Coups", "Résultat"}, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };
        table = new JTable(tableModel);
        table.setRowHeight(28);
        table.setFont(new Font("SansSerif", Font.PLAIN, 12));
        table.setBackground(new Color(255, 248, 250));
        table.getTableHeader().setFont(new Font("SansSerif", Font.BOLD, 12));
        table.getTableHeader().setBackground(C_ROSE_FONCE);
        table.getTableHeader().setForeground(Color.WHITE);
        table.setSelectionBackground(C_ROSE_CLAIR);
        table.setGridColor(new Color(240, 200, 215));

        // Sélection d'une ligne → afficher le plateau correspondant
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && table.getSelectedRow() >= 0) {
                int id = (Integer) tableModel.getValueAt(table.getSelectedRow(), 0);
                synchronized (allParties) {
                    for (Partie p : allParties) {
                        if (p.getNumeroPartie() == id) {
                            partieSelectionnee = p;
                            afficherPlateau(p);
                            break;
                        }
                    }
                }
            }
        });

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));
        scroll.getViewport().setBackground(new Color(255, 248, 250));
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    /** Construit l'onglet Tournoi. */
    private JPanel buildTournoiTab() {
        JPanel panel = new JPanel(new BorderLayout(5, 5));
        panel.setBackground(C_FOND);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        tournoiStatusLabel = new JLabel(
            "Mode tournoi inactif. Cliquez sur '🏆 Mode Tournoi ON' pour commencer.",
            SwingConstants.CENTER);
        tournoiStatusLabel.setFont(new Font("SansSerif", Font.BOLD, 14));
        tournoiStatusLabel.setForeground(C_ROSE_FONCE);
        tournoiStatusLabel.setBorder(BorderFactory.createEmptyBorder(10, 0, 10, 0));

        tournoiLogArea = new JTextArea();
        tournoiLogArea.setEditable(false);
        tournoiLogArea.setFont(new Font("Monospaced", Font.PLAIN, 12));
        tournoiLogArea.setBackground(new Color(40, 5, 20));
        tournoiLogArea.setForeground(new Color(255, 200, 220));
        JScrollPane scroll = new JScrollPane(tournoiLogArea);
        scroll.setBorder(BorderFactory.createTitledBorder(
            BorderFactory.createLineBorder(C_ROSE_MOYEN),
            "Journal du tournoi", TitledBorder.LEFT, TitledBorder.TOP,
            new Font("SansSerif", Font.BOLD, 11), C_ROSE_FONCE));

        panel.add(tournoiStatusLabel, BorderLayout.NORTH);
        panel.add(scroll,             BorderLayout.CENTER);
        return panel;
    }

    /** Crée un bouton stylisé avec fond coloré et texte blanc. */
    private JButton creerBouton(String texte, Color couleur) {
        JButton btn = new JButton(texte);
        btn.setBackground(couleur);
        btn.setForeground(Color.WHITE);
        btn.setFont(new Font("SansSerif", Font.BOLD, 12));
        btn.setFocusPainted(false);
        btn.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(couleur.darker(), 1),
            BorderFactory.createEmptyBorder(4, 10, 4, 10)));
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return btn;
    }

    // ===================== Gestion du serveur =====================

    private void demarrerServeur() {
        try {
            int port = Integer.parseInt(portField.getText().trim());
            serverSocket = new ServerSocket(port);
            String adresse = InetAddress.getLocalHost().getHostAddress();
            serveurInfoLabel.setText("  ✅ Serveur actif : " + adresse + ":" + port);
            appendLog("Serveur démarré sur " + adresse + ":" + port);
            startButton.setEnabled(false);
            portField.setEnabled(false);
            new Thread(this::accepterClients).start();
        } catch (Exception e) {
            JOptionPane.showMessageDialog(frame, "Erreur: " + e.getMessage(), "Erreur", JOptionPane.ERROR_MESSAGE);
            appendLog("Erreur démarrage: " + e.getMessage());
        }
    }

    private void accepterClients() {
        try {
            while (true) {
                Socket socket  = serverSocket.accept();
                Joueur joueur  = new Joueur(socket);
                appendLog("Nouveau joueur connecté : " + joueur.getNom() + " (" + joueur.getAdresse() + ")");

                boolean souhaiteTournoi = "tournoi".equals(joueur.getMode());

                // Mode tournoi actif → inscrire directement au tournoi
                if (modeTournoiActif && tournoi != null) {
                    appendTournoiLog("👤 " + joueur.getNom() + " rejoint le tournoi.");
                    tournoi.inscrireJoueur(joueur);
                    SwingUtilities.invokeLater(this::mettreAJourStatusTournoi);
                    continue;
                }

                // Le client souhaitait le tournoi, mais le serveur n'est pas en mode tournoi.
                if (souhaiteTournoi) {
                    joueur.send(new Message("TOURNAMENT_FULL")
                        .put("text", "Le serveur n'est pas en mode tournoi. Vous avez été connecté en mode classique."));
                }

                // Mode classique → appairage normal
                synchronized (waitingParties) {
                    if (!waitingParties.isEmpty()) {
                        Partie partie = waitingParties.remove(0);
                        partie.setJoueur2(joueur);
                        partie.setEtat("en cours");
                        updateTable();
                        partie.start();
                        appendLog(joueur.getNom() + " rejoint la partie #" + partie.getNumeroPartie());
                    } else {
                        Partie partie = new Partie(joueur, null, this, compteurParties++);
                        waitingParties.add(partie);
                        synchronized (allParties) { allParties.add(partie); }
                        updateTable();
                        appendLog("Partie #" + partie.getNumeroPartie() + " créée, en attente d'adversaire.");
                    }
                }
            }
        } catch (IOException e) {
            if (serverSocket != null && !serverSocket.isClosed())
                appendLog("Erreur acceptation: " + e.getMessage());
        }
    }

    // ===================== Gestion du tournoi =====================

    private void activerModeTournoi() {
        modeTournoiActif = true;
        tournoi = new GestionnaireTournoi(this, compteurParties);
        startTournoiButton.setEnabled(false);
        stopTournoiButton.setEnabled(true);
        tournoiStatusLabel.setText("🏆 Mode Tournoi ACTIF — En attente de "
            + GestionnaireTournoi.MIN_JOUEURS + " joueurs...");
        appendLog("Mode tournoi activé (min " + GestionnaireTournoi.MIN_JOUEURS + " joueurs).");
        appendTournoiLog("=== TOURNOI ACTIVÉ ===\nEn attente de "
            + GestionnaireTournoi.MIN_JOUEURS + " joueurs...");
    }

    private void desactiverModeTournoi() {
        modeTournoiActif = false;
        tournoi = null;
        startTournoiButton.setEnabled(true);
        stopTournoiButton.setEnabled(false);
        tournoiStatusLabel.setText("Mode tournoi inactif. Cliquez sur '🏆 Mode Tournoi ON' pour commencer.");
        appendLog("Mode tournoi désactivé. Retour au mode classique.");
    }

    private void mettreAJourStatusTournoi() {
        if (tournoi != null && modeTournoiActif) {
            if (!tournoi.isEnCours()) {
                tournoiStatusLabel.setText("🏆 Inscriptions : " + tournoi.getNbInscrits()
                    + "/" + GestionnaireTournoi.MIN_JOUEURS + " joueurs.");
            } else {
                tournoiStatusLabel.setText("🏆 Tournoi en cours — Tour "
                    + tournoi.getTourNumero() + " | "
                    + tournoi.getNbSurvivants() + " joueurs restants.");
            }
        }
    }

    /** Ajoute un message dans le journal du tournoi (public pour GestionnaireTournoi). */
    public void appendTournoiLog(String msg) {
        SwingUtilities.invokeLater(() -> {
            if (tournoiLogArea != null) {
                String horodatage = new java.text.SimpleDateFormat("HH:mm:ss").format(new Date());
                tournoiLogArea.append("[" + horodatage + "] " + msg + "\n");
                tournoiLogArea.setCaretPosition(tournoiLogArea.getDocument().getLength());
            }
            mettreAJourStatusTournoi();
        });
    }

    /** Ajoute une partie active au tableau (utilisé par le GestionnaireTournoi). */
    public synchronized void ajouterPartieActive(Partie partie) {
        synchronized (allParties) { allParties.add(partie); }
        updateTable();
    }

    // ===================== Historique & statistiques =====================

    public void ajouterHistorique(int num, String j1, String j2, String res) {
        synchronized (historique) {
            historique.add(new EntreeHistorique(new Date(), num, j1, j2, res));
        }
        totalParties++;
        if (res.contains("nul") || res.contains("Nul")) totalNuls++;
        else totalVictoires++;
        afficherHistorique();
        appendLog("Partie #" + num + " terminée: " + res);
        mettreAJourStatsServeur();
    }

    public void mettreAJourStats(int numeroPartie, int victoiresX, int victoiresO, int nuls) {
        SwingUtilities.invokeLater(() -> {
            for (int i = 0; i < tableModel.getRowCount(); i++) {
                if ((Integer) tableModel.getValueAt(i, 0) == numeroPartie) {
                    String stats = "X:" + victoiresX + " O:" + victoiresO + " Nuls:" + nuls;
                    String r = (String) tableModel.getValueAt(i, 7);
                    if (r != null && !r.contains("|"))
                        tableModel.setValueAt(r + " | " + stats, i, 7);
                    break;
                }
            }
        });
        appendLog("Partie #" + numeroPartie + " Stats: X=" + victoiresX
            + " O=" + victoiresO + " Nuls=" + nuls);
    }

    private void mettreAJourStatsServeur() {
        SwingUtilities.invokeLater(() -> statsServeurLabel.setText(
            "Parties: " + totalParties + " | Victoires: " + totalVictoires + " | Nuls: " + totalNuls));
    }

    private void afficherHistorique() {
        SwingUtilities.invokeLater(() -> {
            StringBuilder sb = new StringBuilder();
            synchronized (historique) {
                for (EntreeHistorique h : historique) {
                    sb.append(String.format("[%td/%<tm %<tH:%<tM] #%d: %s vs %s → %s\n",
                        h.date, h.numero, h.joueur1, h.joueur2, h.resultat));
                }
            }
            historiqueArea.setText(sb.toString());
        });
    }

    public void updateTable() {
        SwingUtilities.invokeLater(() -> {
            tableModel.setRowCount(0);
            synchronized (allParties) {
                for (Partie p : allParties) {
                    tableModel.addRow(new Object[]{
                        p.getNumeroPartie(), p.getEtat(),
                        p.getJoueur1Nom(),   p.getJoueur2Nom(),
                        p.getJoueur1IP(),    p.getJoueur2IP(),
                        p.getNombreCoups(),  p.getResultat()
                    });
                }
            }
            if (partieSelectionnee != null && allParties.contains(partieSelectionnee))
                afficherPlateau(partieSelectionnee);
        });
    }

    public void partieTerminee(Partie partie) {
        synchronized (waitingParties) { waitingParties.remove(partie); }
        synchronized (allParties)     { allParties.remove(partie); }
        updateTable();
        if (partieSelectionnee == partie) {
            partieSelectionnee = null;
            for (Component c : plateauPanel.getComponents())
                ((JButton) c).setText("");
        }
    }

    private void afficherPlateau(Partie p) {
        if (p == null) {
            for (Component c : plateauPanel.getComponents()) ((JButton) c).setText("");
            return;
        }
        String[][] grille = p.getPlateau().getGrille();
        Component[] comps = plateauPanel.getComponents();
        for (int i = 0; i < 3; i++)
            for (int j = 0; j < 3; j++) {
                JButton btn = (JButton) comps[i * 3 + j];
                String val = grille[i][j];
                btn.setText(val == null || val.isEmpty() ? "" : val);
                btn.setForeground(val != null && val.equals("X")
                    ? new Color(210, 60, 70) : new Color(170, 50, 120));
            }
    }

    // ===================== Actions admin =====================

    private void forcerFermeture() {
        if (partieSelectionnee == null) {
            JOptionPane.showMessageDialog(frame,
                "Sélectionnez une partie dans le tableau.", "Info",
                JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int confirm = JOptionPane.showConfirmDialog(frame,
            "Fermer la partie #" + partieSelectionnee.getNumeroPartie() + " ?",
            "Confirmation", JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) return;
        partieSelectionnee.fermerPartie("Fermeture forcée par l'administrateur.");
        appendLog("Partie #" + partieSelectionnee.getNumeroPartie() + " fermée par l'admin.");
        partieSelectionnee = null;
        updateTable();
        for (Component c : plateauPanel.getComponents()) ((JButton) c).setText("");
    }

    /** Export de l'historique en TXT ou JSON via JFileChooser. */
    private void exporterHistorique(String format) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Exporter l'historique en " + format.toUpperCase());
        chooser.setSelectedFile(new File("historique_parties." + format));
        int res = chooser.showSaveDialog(frame);
        if (res != JFileChooser.APPROVE_OPTION) return;

        File fichier = chooser.getSelectedFile();
        try (PrintWriter w = new PrintWriter(new FileWriter(fichier))) {
            synchronized (historique) {
                if ("json".equals(format)) {
                    w.println("[");
                    for (int i = 0; i < historique.size(); i++) {
                        EntreeHistorique h = historique.get(i);
                        w.println("  {");
                        w.println("    \"date\": \""    + h.date    + "\",");
                        w.println("    \"partie\": "    + h.numero  + ",");
                        w.println("    \"joueur1\": \"" + h.joueur1 + "\",");
                        w.println("    \"joueur2\": \"" + h.joueur2 + "\",");
                        w.println("    \"resultat\": \"" + h.resultat + "\"");
                        w.println("  }" + (i < historique.size() - 1 ? "," : ""));
                    }
                    w.println("]");
                } else {
                    for (EntreeHistorique h : historique) {
                        w.println(h.date + " - Partie #" + h.numero + ": "
                            + h.joueur1 + " vs " + h.joueur2 + " → " + h.resultat);
                    }
                }
            }
            appendLog("Historique exporté vers " + fichier.getAbsolutePath());
            JOptionPane.showMessageDialog(frame, "Exporté : " + fichier.getName(),
                "Export réussi", JOptionPane.INFORMATION_MESSAGE);
        } catch (IOException e) {
            appendLog("Erreur export: " + e.getMessage());
            JOptionPane.showMessageDialog(frame, "Erreur: " + e.getMessage(),
                "Erreur d'export", JOptionPane.ERROR_MESSAGE);
        }
    }

    // ===================== Journalisation =====================

    public void appendLog(String msg) {
        SwingUtilities.invokeLater(() -> {
            String horodatage = new java.text.SimpleDateFormat("HH:mm:ss").format(new Date());
            logArea.append("[" + horodatage + "] " + msg + "\n");
            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
    }

    // ===================== Point d'entrée =====================
    public static void main(String[] args) {
        SwingUtilities.invokeLater(Serveur::new);
    }
}
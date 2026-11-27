/**
 * Partie.java — Gère une partie de Morpion entre deux joueurs.
 *
 * CORRECTIONS :
 *  - Mode tournoi : envoi explicite de TOURNAMENT_ELIMINATED au perdant AVANT
 *    de notifier le callback. Cela permet au client perdant de se déconnecter
 *    proprement et d'afficher le message d'élimination.
 *  - Réinitialisation systématique avant chaque partie/match : NEW_GAME est envoyé
 *    avant SYMBOLE, ce qui force le client à remettre jeuTermine=false et à réactiver
 *    le plateau pour le tour d'ouverture.
 *  - Correction du bug plateau bloqué : le message TOURNAMENT_MATCH côté client
 *    appelle prepareNewGame() qui remet jeuTermine=false. Les messages SYMBOLE,
 *    YOUR_TURN et WAIT arrivent ensuite et activent correctement le plateau.
 */
public class Partie extends Thread {
    private Joueur joueur1;
    private Joueur joueur2;
    private Plateau plateau;
    private String[] symbols = {"X", "O"};
    private Serveur serveur;
    private int numeroPartie;
    private String etat;
    private String resultat;
    private volatile boolean active = true;
    private volatile int coups;

    private int victoiresX = 0;
    private int victoiresO = 0;
    private int nuls = 0;

    // Callback optionnel pour le mode tournoi
    private TournoiCallback tournoiCallback = null;

    /** Interface pour notifier le GestionnaireTournoi de la fin d'un match. */
    public interface TournoiCallback {
        void surFinDeMatch(Partie partie, Joueur gagnant);
    }

    public Partie(Joueur j1, Joueur j2, Serveur srv, int num) {
        this.joueur1      = j1;
        this.joueur2      = j2;
        this.plateau      = new Plateau();
        this.serveur      = srv;
        this.numeroPartie = num;
        this.etat         = (j2 == null) ? "en attente" : "en cours";
        this.resultat     = "";
        this.coups        = 0;
    }

    /** Définit le callback tournoi avant de démarrer la partie. */
    public void setTournoiCallback(TournoiCallback cb) {
        this.tournoiCallback = cb;
    }

    public int    getNumeroPartie()     { return numeroPartie; }
    public String getEtat()             { return etat; }
    public void   setEtat(String e)     { this.etat = e; serveur.updateTable(); }
    public String getJoueur1Nom()       { return joueur1 != null ? joueur1.getNom() : ""; }
    public String getJoueur2Nom()       { return joueur2 != null ? joueur2.getNom() : ""; }
    public String getJoueur1IP()        { return joueur1 != null ? joueur1.getAdresse() : ""; }
    public String getJoueur2IP()        { return joueur2 != null ? joueur2.getAdresse() : ""; }
    public String getResultat()         { return resultat; }
    public void   setResultat(String r) { this.resultat = r; }
    public void   setJoueur2(Joueur j)  { this.joueur2 = j; }
    public Plateau getPlateau()         { return plateau; }
    public int    getNombreCoups()      { return coups; }

    /** Ferme la partie de force (admin ou tournoi). */
    public void fermerPartie(String raison) {
        active = false;
        if (joueur1 != null) joueur1.send(new Message("DECONNECTION").put("text", raison));
        if (joueur2 != null) joueur2.send(new Message("DECONNECTION").put("text", raison));
        if (joueur1 != null) joueur1.close();
        if (joueur2 != null) joueur2.close();
        etat    = "terminée";
        resultat = "Interrompue";
        serveur.updateTable();
    }

    private void broadcast(Message message) {
        if (joueur1 != null) joueur1.send(message);
        if (joueur2 != null) joueur2.send(message);
    }

    private void envoyerTour(Joueur courant, Joueur adversaire) {
        if (courant    != null) courant.send(new Message("YOUR_TURN"));
        if (adversaire != null) adversaire.send(new Message("WAIT"));
    }

    @Override
    public void run() {
        boolean modeTournoi    = (tournoiCallback != null);
        Joueur  gagnantTournoi = null;

        try {
            boolean premierePartie = true;
            while (active) {
                plateau.reset();
                coups  = 0;
                etat   = "en cours";
                serveur.updateTable();

                // Toujours envoyer NEW_GAME avant SYMBOLE pour réinitialiser le client
                // et garantir que le plateau est cliquable dès le premier tour.
                broadcast(new Message("NEW_GAME").put("text",
                    modeTournoi ? "Nouvelle manche de tournoi !" : "Nouvelle partie !"));
                try { Thread.sleep(140); } catch (InterruptedException ignored) {}

                // Attribuer les symboles X et O
                joueur1.send(new Message("SYMBOLE").put("symbol", "X"));
                joueur2.send(new Message("SYMBOLE").put("symbol", "O"));

                broadcast(new Message("INFO").put("text", "Partie démarrée. X commence."));

                Joueur[] joueurs = {joueur1, joueur2};
                int tour = 0;
                boolean finie = false;

                while (active && !finie) {
                    int    index     = tour % 2;
                    Joueur courant   = joueurs[index];
                    Joueur adversaire = joueurs[1 - index];

                    envoyerTour(courant, adversaire);

                    // --- BOUCLE INTERNE : attend un MOVE valide, relaie le CHAT ---
                    // CORRECTION BUG CHAT : le joueur non actif peut envoyer du chat à tout moment.
                    Message coup = null;
                    while (active) {
                        coup = courant.receive(100);

                        if (coup != null) {
                            if ("CHAT".equals(coup.getType())) {
                                String texteChat = coup.getString("text");
                                if (adversaire != null && adversaire.isConnected()) {
                                    adversaire.send(new Message("CHAT")
                                        .put("player", courant.getNom())
                                        .put("text", texteChat));
                                }
                                coup = null;
                                continue;
                            }
                            if ("MODE".equals(coup.getType())) {
                                coup = null;
                                continue;
                            }
                            break;
                        }

                        if (!courant.isConnected()) {
                            break;
                        }

                        if (adversaire != null && adversaire.isConnected()) {
                            Message autre = adversaire.receive(50);
                            if (autre != null) {
                                if ("CHAT".equals(autre.getType())) {
                                    String texteChat = autre.getString("text");
                                    courant.send(new Message("CHAT")
                                        .put("player", adversaire.getNom())
                                        .put("text", texteChat));
                                    continue;
                                }
                                if ("MODE".equals(autre.getType())) {
                                    continue;
                                }
                                if ("MOVE".equals(autre.getType())) {
                                    adversaire.send(new Message("INVALID")
                                        .put("text", "Ce n'est pas votre tour."));
                                }
                                continue;
                            } else if (!adversaire.isConnected()) {
                                coup = new Message("OPPONENT_DISCONNECTED");
                                break;
                            }
                        }
                    }

                    // --- DÉCONNEXION du joueur courant ou de l'adversaire ---
                    if (coup == null) {
                        String nomGagnant = adversaire != null ? adversaire.getNom() : "Adversaire";
                        if (adversaire != null && adversaire.isConnected()) {
                            adversaire.send(new Message("END")
                                .put("result", "GAGNE")
                                .put("winner", nomGagnant)
                                .put("positions", new int[0][0]));
                        }
                        if (index == 0) victoiresO++;
                        else            victoiresX++;
                        resultat = nomGagnant + " a gagné par abandon";
                        serveur.ajouterHistorique(numeroPartie, joueur1.getNom(), joueur2.getNom(), resultat);
                        serveur.mettreAJourStats(numeroPartie, victoiresX, victoiresO, nuls);
                        gagnantTournoi = adversaire;
                        finie = true;
                        break;
                    }

                    if ("OPPONENT_DISCONNECTED".equals(coup.getType())) {
                        String nomGagnant = courant.getNom();
                        courant.send(new Message("END")
                            .put("result", "GAGNE")
                            .put("winner", nomGagnant)
                            .put("positions", new int[0][0]));
                        if (index == 0) victoiresX++;
                        else            victoiresO++;
                        resultat = nomGagnant + " a gagné par abandon";
                        serveur.ajouterHistorique(numeroPartie, joueur1.getNom(), joueur2.getNom(), resultat);
                        serveur.mettreAJourStats(numeroPartie, victoiresX, victoiresO, nuls);
                        gagnantTournoi = courant;
                        finie = true;
                        break;
                    }

                    // --- VALIDATION DU TYPE DE MESSAGE ---
                    if (!"MOVE".equals(coup.getType())) {
                        courant.send(new Message("INVALID")
                            .put("text", "Action invalide. Envoyez MOVE ou CHAT."));
                        continue; // Même joueur rejoue
                    }

                    int    row     = coup.getInt("row");
                    int    col     = coup.getInt("col");
                    String symbole = symbols[index];

                    if (!plateau.jouerCoup(row, col, symbole)) {
                        courant.send(new Message("INVALID")
                            .put("text", "Case invalide ou déjà occupée."));
                        continue; // Même joueur rejoue
                    }

                    coups++;
                    serveur.updateTable();

                    broadcast(new Message("MOVE")
                        .put("row", row)
                        .put("col", col)
                        .put("symbol", symbole));

                    // --- VÉRIFICATION VICTOIRE ---
                    String gagnantSymbole = plateau.getGagnant();
                    if (gagnantSymbole != null) {
                        String nomGagnant  = gagnantSymbole.equals("X") ? joueur1.getNom() : joueur2.getNom();
                        int[][] positions  = plateau.getPositionsGagnantes();

                        if (gagnantSymbole.equals("X")) victoiresX++;
                        else                            victoiresO++;

                        broadcast(new Message("END")
                            .put("result", "GAGNE")
                            .put("winner", nomGagnant)
                            .put("positions", positions));
                        resultat = nomGagnant + " a gagné";
                        serveur.ajouterHistorique(numeroPartie, joueur1.getNom(), joueur2.getNom(), resultat);
                        serveur.mettreAJourStats(numeroPartie, victoiresX, victoiresO, nuls);
                        gagnantTournoi = gagnantSymbole.equals("X") ? joueur1 : joueur2;
                        finie = true;
                        break;
                    }

                    // --- VÉRIFICATION MATCH NUL ---
                    if (plateau.estPlein()) {
                        nuls++;
                        broadcast(new Message("END").put("result", "NUL"));
                        resultat = "Match nul";
                        serveur.ajouterHistorique(numeroPartie, joueur1.getNom(), joueur2.getNom(), "Match nul");
                        serveur.mettreAJourStats(numeroPartie, victoiresX, victoiresO, nuls);
                        // En tournoi, match nul → X gagne (règle arbitrale)
                        gagnantTournoi = joueur1;
                        finie = true;
                        break;
                    }

                    tour++;
                }

                if (!active || !finie) break;

                // --- MODE TOURNOI : une seule manche, pas de revanche ---
                if (modeTournoi) {
                    // FIX BUG TOURNOI : envoyer TOURNAMENT_ELIMINATED au perdant
                    // AVANT de sortir de la boucle, pour qu'il reçoive bien le message.
                    if (gagnantTournoi != null) {
                        Joueur perdant = (gagnantTournoi == joueur1) ? joueur2 : joueur1;
                        if (perdant != null && perdant.isConnected()) {
                            perdant.send(new Message("TOURNAMENT_ELIMINATED")
                                .put("text", "Vous avez été éliminé du tournoi par "
                                    + gagnantTournoi.getNom()
                                    + ". Merci d'avoir participé !"));
                        }
                    }
                    break; // Sortir de la boucle while(active) — pas de revanche
                }

                // --- MODE CLASSIQUE : proposer une revanche ---
                premierePartie = false;
                if (!demanderRevanche()) {
                    String bilan = String.format(
                        "Bilan final — %s (X): %d | %s (O): %d | Nuls: %d",
                        joueur1.getNom(), victoiresX,
                        joueur2.getNom(), victoiresO, nuls);
                    broadcast(new Message("INFO").put("text", bilan));
                    break;
                }
            }
        } catch (Exception e) {
            System.err.println("Erreur partie #" + numeroPartie + ": " + e.getMessage());
            resultat = "Erreur";
        } finally {
            // En mode tournoi : ne PAS fermer le gagnant (il continue le tournoi).
            // Fermer uniquement les connexions en mode classique.
            if (!modeTournoi) {
                if (joueur1 != null) joueur1.close();
                if (joueur2 != null) joueur2.close();
            } else {
                // En mode tournoi, fermer uniquement le perdant (le gagnant reste connecté).
                if (gagnantTournoi != null) {
                    Joueur perdant = (gagnantTournoi == joueur1) ? joueur2 : joueur1;
                    if (perdant != null) perdant.close();
                }
            }

            serveur.partieTerminee(this);

            // Notifier le GestionnaireTournoi après fermeture du perdant
            if (modeTournoi && tournoiCallback != null) {
                tournoiCallback.surFinDeMatch(this, gagnantTournoi);
            }
        }
    }

    // ===================== Revanche (mode classique uniquement) =====================

    private boolean demanderRevanche() {
        try {
            broadcast(new Message("REPLAY_REQUEST").put("text", "Voulez-vous une revanche ?"));

            long   debut    = System.currentTimeMillis();
            Message reponse1 = null;
            Message reponse2 = null;

            while (reponse1 == null && (System.currentTimeMillis() - debut) < 30000) {
                reponse1 = joueur1.receive();
            }
            while (reponse2 == null && (System.currentTimeMillis() - debut) < 30000) {
                reponse2 = joueur2.receive();
            }

            if (reponse1 == null || reponse2 == null) return false;

            boolean accepte1 = "REPLAY_RESPONSE".equals(reponse1.getType())
                && "OUI".equalsIgnoreCase(reponse1.getString("answer"));
            boolean accepte2 = "REPLAY_RESPONSE".equals(reponse2.getType())
                && "OUI".equalsIgnoreCase(reponse2.getString("answer"));

            if (accepte1 && accepte2) {
                broadcast(new Message("REPLAY_ACCEPTED").put("text", "Revanche acceptée ! Nouvelle partie."));
                return true;
            }

            broadcast(new Message("REPLAY_DECLINED").put("text", "Revanche refusée. Déconnexion."));
            return false;
        } catch (Exception e) {
            return false;
        }
    }
}
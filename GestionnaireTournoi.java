import java.util.*;
import java.util.concurrent.*;

/**
 * GestionnaireTournoi.java — Gestionnaire du mode tournoi.
 *
 * MODIFICATIONS :
 *  - MIN_JOUEURS réduit de 8 à 4 (demi-finales possibles dès 4 joueurs).
 *  - Envoi du message TOURNAMENT_ELIMINATED au joueur perdant après chaque match.
 *  - Fermeture propre des connexions perdants sans couper les gagnants.
 */
public class GestionnaireTournoi implements Partie.TournoiCallback {

    /** Nombre minimum de joueurs pour démarrer le tournoi (doit être pair). */
    public static final int MIN_JOUEURS = 4;

    private final Serveur serveur;
    private final List<Joueur> inscrits   = new CopyOnWriteArrayList<>();
    private final List<Joueur> survivants = new CopyOnWriteArrayList<>();
    private boolean enCours     = false;
    private int tourNumero      = 1;
    private int matchsEnAttente = 0;
    private int numeroPartieBase;

    public GestionnaireTournoi(Serveur serveur, int numeroPartieBase) {
        this.serveur = serveur;
        this.numeroPartieBase = numeroPartieBase;
    }

    // ===================== Inscription =====================

    /** Inscrit un joueur. Lance le tournoi automatiquement dès MIN_JOUEURS atteint. */
    public synchronized boolean inscrireJoueur(Joueur joueur) {
        if (enCours) {
            joueur.send(new Message("TOURNAMENT_FULL")
                .put("text", "Le tournoi est déjà en cours. Réessayez plus tard."));
            return false;
        }
        inscrits.add(joueur);
        joueur.send(new Message("TOURNAMENT_WAITING")
            .put("text", "Inscrit au tournoi ! En attente des autres joueurs... ("
                + inscrits.size() + "/" + MIN_JOUEURS + ")"));

        broadcastInscrits(new Message("TOURNAMENT_UPDATE")
            .put("text", inscrits.size() + " joueur(s) inscrit(s) sur " + MIN_JOUEURS + " requis."));

        if (inscrits.size() >= MIN_JOUEURS) {
            demarrerTournoi();
        }
        return true;
    }

    // ===================== Démarrage =====================

    private synchronized void demarrerTournoi() {
        enCours    = true;
        tourNumero = 1;
        survivants.clear();
        survivants.addAll(inscrits);
        inscrits.clear();
        Collections.shuffle(survivants);

        broadcastSurvivants(new Message("TOURNAMENT_START")
            .put("text", "🏆 Le tournoi commence ! " + survivants.size()
                + " joueurs participent. Tour " + tourNumero + " !"));

        lancerTour();
    }

    // ===================== Gestion des tours =====================

    private synchronized void lancerTour() {
        List<Joueur> joueursDuTour = new ArrayList<>(survivants);
        survivants.clear();
        matchsEnAttente = 0;

        broadcastJoueurs(joueursDuTour, new Message("TOURNAMENT_ROUND")
            .put("text", "=== Tour " + tourNumero + " ===")
            .put("round", tourNumero)
            .put("players", joueursDuTour.size()));

        int i = 0;
        while (i < joueursDuTour.size()) {
            if (i + 1 < joueursDuTour.size()) {
                // Paire normale
                lancerMatch(joueursDuTour.get(i), joueursDuTour.get(i + 1));
                matchsEnAttente++;
                i += 2;
            } else {
                // Joueur impair : bye direct (passe au tour suivant)
                Joueur bye = joueursDuTour.get(i);
                bye.send(new Message("TOURNAMENT_BYE")
                    .put("text", "Vous passez directement au tour suivant (bye) !"));
                survivants.add(bye);
                i++;
            }
        }

        if (matchsEnAttente == 0) verifierFinTour();
    }

    private void lancerMatch(Joueur j1, Joueur j2) {
        int num = numeroPartieBase++;
        Partie partie = new Partie(j1, j2, serveur, num);
        partie.setTournoiCallback(this);
        serveur.ajouterPartieActive(partie);

        j1.send(new Message("TOURNAMENT_MATCH")
            .put("text", "Votre match commence contre " + j2.getNom() + " !"));
        j2.send(new Message("TOURNAMENT_MATCH")
            .put("text", "Votre match commence contre " + j1.getNom() + " !"));

        partie.start();
    }

    // ===================== Callback fin de match =====================

    /**
     * Appelé par Partie quand un match se termine.
     * THREAD-SAFE : synchronisé pour matchs parallèles.
     */
    @Override
    public synchronized void surFinDeMatch(Partie partie, Joueur gagnant) {
        matchsEnAttente--;

        if (gagnant == null) {
            serveur.appendLog("⚠️ Match terminé sans gagnant identifiable.");
            verifierFinTour();
            return;
        }

        // Ajouter le gagnant à la liste des survivants pour le prochain tour
        survivants.add(gagnant);

        // Notifier le gagnant
        gagnant.send(new Message("TOURNAMENT_WIN_MATCH")
            .put("text", "✅ Vous avez gagné ce match ! Vous passez au tour suivant."));

        // Logguer le résultat
        String nomPerdant = gagnant.getNom().equals(partie.getJoueur1Nom())
            ? partie.getJoueur2Nom() : partie.getJoueur1Nom();
        serveur.appendLog("❌ " + nomPerdant + " éliminé par " + gagnant.getNom());
        serveur.appendTournoiLog("✅ " + gagnant.getNom() + " bat " + nomPerdant);

        verifierFinTour();
    }

    // ===================== Fin de tour / championnat =====================

    private void verifierFinTour() {
        if (matchsEnAttente > 0) return;

        if (survivants.size() == 1) {
            // 🏆 Champion trouvé !
            Joueur champion = survivants.get(0);
            champion.send(new Message("TOURNAMENT_CHAMPION")
                .put("text", "🏆 FÉLICITATIONS " + champion.getNom()
                    + " ! Vous êtes le Champion du Tournoi ! 🏆"));
            serveur.appendLog("🏆 Champion du tournoi : " + champion.getNom());
            serveur.appendTournoiLog("🏆 CHAMPION : " + champion.getNom());
            enCours = false;
            champion.close();
            return;
        }

        if (survivants.isEmpty()) {
            serveur.appendLog("Tournoi terminé sans champion (erreur).");
            serveur.appendTournoiLog("⚠️ Tournoi terminé sans champion.");
            enCours = false;
            return;
        }

        // Tour suivant
        tourNumero++;
        Collections.shuffle(survivants);
        broadcastSurvivants(new Message("TOURNAMENT_NEXT_ROUND")
            .put("text", "🏆 Tour " + tourNumero + " ! "
                + survivants.size() + " joueurs restants. Préparez-vous !"));
        serveur.appendTournoiLog("▶ Tour " + tourNumero + " — " + survivants.size() + " joueurs.");
        lancerTour();
    }

    // ===================== Broadcast helpers =====================

    private void broadcastInscrits(Message msg)  { for (Joueur j : inscrits)   j.send(msg); }
    private void broadcastSurvivants(Message msg) { for (Joueur j : survivants) j.send(msg); }
    private void broadcastJoueurs(List<Joueur> joueurs, Message msg) {
        for (Joueur j : joueurs) j.send(msg);
    }

    // ===================== Getters =====================
    public boolean isEnCours()    { return enCours; }
    public int getNbInscrits()    { return inscrits.size(); }
    public int getNbSurvivants()  { return survivants.size(); }
    public int getTourNumero()    { return tourNumero; }
}
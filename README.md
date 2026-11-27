# 🎮 Morpion XO multijoueur en réseau (Java)

Jeu de morpion (Tic-Tac-Toe) **client-serveur** en Java : plusieurs joueurs se connectent à un serveur central par sockets TCP et s'affrontent en temps réel, en match classique ou en tournoi à élimination. Projet individuel.

## Fonctionnalités

- **Architecture client-serveur** : un serveur accepte plusieurs clients, chacun géré dans son propre thread.
- **Mode classique** : le serveur apparie deux joueurs et lance une partie.
- **Mode tournoi** : démarrage automatique dès 4 joueurs inscrits, tours à élimination directe, passage automatique au tour suivant pour un joueur sans adversaire (bye), annonce du champion.
- **Chat** intégré entre les joueurs.
- **Gestion de l'abandon** : un joueur qui se déconnecte en cours de partie perd par abandon.
- **Interface graphique Swing** pour le client (écran de connexion, plateau, chat) et pour le serveur (journal d'événements, historique des parties, journal du tournoi).
- **Export de l'historique** des parties du serveur au format **TXT** ou **JSON**.

## Architecture

| Classe | Rôle |
|---|---|
| `Serveur` | Interface du serveur, acceptation des connexions, historique et export |
| `ClientXO` | Interface graphique du joueur et communication avec le serveur |
| `Joueur` | Connexion d'un joueur côté serveur (flux d'objets, nom, mode de jeu) |
| `Partie` | Déroulement d'un match entre deux joueurs (un thread par partie) |
| `Plateau` | Grille 3x3, validation des coups, détection du gagnant |
| `GestionnaireTournoi` | Inscriptions, tours, élimination, champion |
| `Message` | Message sérialisable échangé entre client et serveur (type + données) |

Les échanges reposent sur des objets `Message` sérialisés (`ObjectInputStream` / `ObjectOutputStream`), avec un champ `type` (par exemple `MOVE`, `CHAT`, `NOM`, `MODE`).

## Compilation et exécution

Prérequis : **JDK 8 ou supérieur**.

```bash
javac *.java
```

1. Lancer le serveur (port par défaut : `1234`) :
   ```bash
   java Serveur
   ```
   puis cliquer sur le bouton de démarrage dans l'interface.
2. Lancer un client par joueur (dans un terminal différent) :
   ```bash
   java ClientXO
   ```
   puis saisir l'adresse du serveur, le port et son nom, et choisir le mode **Classique** ou **Tournoi**.

Pour tester en local, ouvrir plusieurs clients sur la même machine avec l'adresse `localhost`.

## Concepts mis en pratique

Programmation réseau TCP (`Socket`, `ServerSocket`) · multi-threading et synchronisation · sérialisation d'objets · conception d'un protocole applicatif · interfaces Swing · gestion d'un tournoi à élimination

## Auteure

**Farah Bounouara**, élève ingénieure en Télécommunications – Réseaux IP, ENSTTIC
[LinkedIn](https://www.linkedin.com/in/bounouara-farah-426b2a306)

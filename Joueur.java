import java.io.*;
import java.net.*;
import java.util.UUID;

public class Joueur {
    private Socket socket;
    private ObjectInputStream in;
    private ObjectOutputStream out;
    private String id;
    private String nom;
    private String mode = "classique";
    private volatile boolean connected = true;

    public Joueur(Socket socket) throws IOException {
        this.socket = socket;
        this.out = new ObjectOutputStream(socket.getOutputStream());
        this.out.flush();
        this.in = new ObjectInputStream(socket.getInputStream());
        this.id = UUID.randomUUID().toString();

        Message firstMessage = receive();
        if (firstMessage != null && "NOM".equals(firstMessage.getType())) {
            this.nom = firstMessage.getString("text").trim();
        }

        // Lire un message MODE optionnel envoyé immédiatement après le nom.
        try {
            socket.setSoTimeout(1200);
            Message secondMessage = receive();
            if (secondMessage != null && "MODE".equals(secondMessage.getType())) {
                String requestedMode = secondMessage.getString("mode").trim().toLowerCase();
                if ("tournoi".equals(requestedMode)) {
                    this.mode = "tournoi";
                }
            }
        } catch (SocketException ignored) {
        } finally {
            try {
                socket.setSoTimeout(0);
            } catch (SocketException ignored) {
            }
        }

        if (this.nom == null || this.nom.isEmpty()) {
            this.nom = "Anonyme";
        }
    }

    public Message receive() {
        return receive(0);
    }

    public Message receive(int timeoutMs) {
        int previousTimeout = 0;
        try {
            previousTimeout = socket.getSoTimeout();
            socket.setSoTimeout(timeoutMs);
            Object object = in.readObject();
            if (object instanceof Message) {
                return (Message) object;
            }
        } catch (SocketTimeoutException e) {
            // Aucun message reçu dans le délai imparti ; ne pas fermer la connexion.
        } catch (IOException | ClassNotFoundException e) {
            connected = false;
        } finally {
            try {
                socket.setSoTimeout(previousTimeout);
            } catch (SocketException ignored) {
            }
        }
        return null;
    }

    public synchronized void send(Message message) {
        if (message == null || !connected) {
            return;
        }
        try {
            out.writeObject(message);
            out.flush();
        } catch (IOException e) {
            connected = false;
        }
    }

    public synchronized void close() {
        connected = false;
        try { if (in != null) in.close(); } catch (IOException ignored) {}
        try { if (out != null) out.close(); } catch (IOException ignored) {}
        try { if (socket != null && !socket.isClosed()) socket.close(); } catch (IOException ignored) {}
    }

    public String getId() { return id; }
    public String getNom() { return nom; }
    public String getMode() { return mode; }
    public String getAdresse() { return socket.getInetAddress().getHostAddress(); }
    public int getPort() { return socket.getPort(); }
    public boolean isConnected() { return connected && socket != null && !socket.isClosed(); }
}
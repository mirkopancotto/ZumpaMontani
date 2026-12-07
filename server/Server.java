package server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

import Model.Room;
import Model.Player;
import Model.Card;

/** Accetta connessioni e inoltra ai client gli aggiornamenti della lobby e delle partite. */
public class Server {
    /** Porta TCP usata dal server e dai client. */
    private static final int PORT = 5000;
    /** Connessioni client attualmente attive. */
    private static List<ClientHandler> clients = new ArrayList<>();

    /** Invia un messaggio a tutti i client connessi. */
    public static synchronized void broadcast(String messaggio){
        for(ClientHandler client : clients){
            client.send(messaggio);
        }
    }

    /** Invia un messaggio ai soli client che appartengono alla stanza indicata. */
    public static synchronized void broadcastToRoom(Room room, String messaggio){
        for(ClientHandler client : clients){
            for(Player p:room.getPlayers()){
                if(client.getID()==p.getID()){
                    client.send(messaggio);
                    break;
                }
            }
        }
    }

    /** Invia un messaggio al client con l'ID indicato. */
    public static synchronized void sendToPlayer(int ID, String messaggio){
        for(ClientHandler c:clients){
            if(c.getID()==ID){
                c.send(messaggio);
                break;
            }
        }
    }

    /** Trasmette ad ogni player lo stato di ciascun player */
    // Il pacchetto viene strutturato in : GAME_STATE_BEGIN;playerID,GAME_PLAYER;playerID;playerName;lives;isDealer;revealedCard(True or False);suit;value,GAME_STATE_END
    public static void broadcastGameState(Room room){
        Player current = room.getCurrentPlayer();
        // -1 segnala che in questo momento non c'è un giocatore di turno.
        int currentPlayerID = -1;
        if(current != null){
            currentPlayerID = current.getID();
        }
        List<Player> players = room.getPlayers();
        for(Player recipient : players){
            List<String> state = new ArrayList<>();
            state.add("GAME_STATE_BEGIN;" + currentPlayerID);
            for(Player p : players){
                String name = "";
                // Il punto e virgola separa i campi del protocollo, quindi non va lasciato nel nome.
                if(p.getName() != null){
                    name = p.getName().trim().replace(';', ' ');
                }
                Card card = p.getCard();
                // Al client inviamo il volto solo per la sua carta o per una carta già rivelata.
                boolean faceUp = card != null && (p.getID() == recipient.getID() || card.isRevealed());
                String suit = "";
                int value = 0;
                if(faceUp){
                    suit = card.getSuit();
                    value = card.getValue();
                }
                state.add("GAME_PLAYER;" + p.getID() + ";" + name + ";" + p.getLives() + ";"
                        + p.isDealer() + ";" + faceUp + ";" + suit.replace(';', ' ') + ";" + value);
            }
            state.add("GAME_STATE_END");
            sendBatchToPlayer(recipient.getID(), state);
        }
    }

    /** Mostra a tutti le carte dei giocatori al termine della mano. */
    // Il pacchetto viene strutturato in : HAND_REVEAL_BEGIN, HAND_CARD;ID;Name;Lives;Dealer(True or False);Card Suit;Card Value, HAND_REVEAL_END
    public static void broadcastHandReveal(Room room){
        List<Player> players = room.getPlayers();
        List<String> reveal = new ArrayList<>();
        reveal.add("HAND_REVEAL_BEGIN");
        for(Player p : players){
            Card card = p.getCard();
            // A fine mano vengono incluse solo le carte ancora presenti nei giocatori.
            if(card != null){
                String name = "";
                if(p.getName() != null){
                    name = p.getName().trim().replace(';', ' ');
                }
                reveal.add("HAND_CARD;" + p.getID() + ";" + name + ";" + p.getLives()
                        + ";" + p.isDealer() + ";" + card.getSuit().replace(';', ' ')
                        + ";" + card.getValue());
            }
        }
        reveal.add("HAND_REVEAL_END");
        for(Player player : players){
            sendBatchToPlayer(player.getID(), reveal);
        }
    }

    /** Invia più righe consecutive a un singolo client con una sola operazione sincronizzata. */
    private static synchronized void sendBatchToPlayer(int ID, List<String> messages){
        for(ClientHandler client : clients){
            if(client.getID() == ID){
                client.sendBatch(messages);
                break;
            }
        }
    }

    /** Elimina dall'elenco la connessione terminata. */
    public static synchronized boolean removeClient(ClientHandler client){
        return clients.remove(client);
    }

    /** Registra una nuova connessione client. */
    public static synchronized boolean addClient(ClientHandler client){
        return clients.add(client);
    }

    /** Fotografa le vite iniziali dei partecipanti per calcolare poi le perdite della mano. */
    public static List<Integer> snapshotLives(List<Player> players) {
        List<Integer> lives = new ArrayList<>();
        for (Player p : players) {
            lives.add(p.getLives());
        }
        return lives;
    }

    /** Comunica perdite, eliminazioni, mazziere successivo e risultato della partita. */
    public static void broadcastHandResult(Room room, List<Player> participants, List<Integer> previousLives) {
        Server.broadcastToRoom(room, "Turn ended");

        for (int i = 0; i < participants.size(); i++) {
            Player p = participants.get(i);
            int currentLives = p.getLives();

            if (currentLives < previousLives.get(i)) {
                Server.broadcastToRoom(room, "Player " + p.getName() + " lost a life");

                if (currentLives == 0) {
                    Server.broadcastToRoom(room,"Player " + p.getName() + " has been eliminated");
                }
            }
        }

        if (room.isGameOver()) {
            Player winner = room.getWinner();
            if (winner == null) {
                Server.broadcastToRoom(room, "Game ended without a winner");
            } else {
                Server.broadcastToRoom(room,"Game ended - The winner is " + winner.getName());
            }
            Server.broadcastToRoom(room, "GAME_OVER");
            Server.broadcast("ROOMS_UPDATED");
            return;
        }

        for (Player p : room.getPlayers()) {
            if (p.isDealer()) {
                Server.broadcastToRoom(room,"New dealer is " + p.getName());
                break;
            }
        }
    }

    /** Avvia il socket server e crea un thread dedicato per ogni client accettato. */
    public static void main(String[] args) {
        try {
            ServerSocket serverSocket = new ServerSocket(PORT);
            System.out.println("Server avviato!");
            System.out.println("In attesa di connessioni...");
            int clientID=1;
            Lobby lobby=new Lobby();    
            while (true) {
                Socket socket = serverSocket.accept();

                System.out.println("Client " + clientID + " connesso");
                ClientHandler client = new ClientHandler(socket,clientID,lobby);
                Server.addClient(client);
                clientID++;

                client.start();
            }
        } catch (IOException e) {
            System.out.println("Errore del server: " + e.getMessage());
        }
    }
}

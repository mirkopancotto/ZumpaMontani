package server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

import Model.Room;
import Model.Player;
import Model.Card;

public class Server {
    private static final int PORT = 5000;
    private static List<ClientHandler> clients = new ArrayList<>();

    public static synchronized void broadcast(String messaggio){
        for(ClientHandler client : clients){
            client.send(messaggio);
        }
    }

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

    public static synchronized void sendToPlayer(int ID, String messaggio){
        for(ClientHandler c:clients){
            if(c.getID()==ID){
                c.send(messaggio);
                break;
            }
        }
    }

    public static void broadcastGameState(Room room){
        Player current = room.getCurrentPlayer();
        int currentPlayerID = current == null ? -1 : current.getID();
        List<Player> players = room.getPlayers();
        for(Player recipient : players){
            List<String> state = new ArrayList<>();
            state.add("GAME_STATE_BEGIN;" + currentPlayerID);
            for(Player p : players){
                String name = p.getName() == null ? "" : p.getName().trim().replace(';', ' ');
                Card card = p.getCard();
                boolean faceUp = card != null && (p.getID() == recipient.getID() || card.isRevealed());
                String suit = faceUp ? card.getSuit() : "";
                int value = faceUp ? card.getValue() : 0;
                state.add("GAME_PLAYER;" + p.getID() + ";" + name + ";" + p.getLives() + ";"
                        + p.isDealer() + ";" + faceUp + ";" + suit.replace(';', ' ') + ";" + value);
            }
            state.add("GAME_STATE_END");
            sendBatchToPlayer(recipient.getID(), state);
        }
    }

    public static void broadcastHandReveal(Room room){
        List<Player> players = room.getPlayers();
        List<String> reveal = new ArrayList<>();
        reveal.add("HAND_REVEAL_BEGIN");
        for(Player p : players){
            Card card = p.getCard();
            if(card != null){
                String name = p.getName() == null ? "" : p.getName().trim().replace(';', ' ');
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

    private static synchronized void sendBatchToPlayer(int ID, List<String> messages){
        for(ClientHandler client : clients){
            if(client.getID() == ID){
                client.sendBatch(messages);
                break;
            }
        }
    }

    public static synchronized boolean removeClient(ClientHandler client){
        return clients.remove(client);
    }

    public static synchronized boolean addClient(ClientHandler client){
        return clients.add(client);
    }

    public static List<Integer> snapshotLives(List<Player> players) {
        List<Integer> lives = new ArrayList<>();
        for (Player p : players) {
            lives.add(p.getLives());
        }
        return lives;
    }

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

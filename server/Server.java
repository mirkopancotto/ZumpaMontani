package server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

import Model.Room;
import Model.Player;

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

    public static synchronized boolean removeClient(ClientHandler client){
        return clients.remove(client);
    }

    public static synchronized boolean addClient(ClientHandler client){
        return clients.add(client);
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
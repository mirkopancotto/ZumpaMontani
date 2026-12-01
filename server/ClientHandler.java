package server;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;

import Model.Player;
import Model.Room;

public class ClientHandler extends Thread {

    private Socket socket;
    private int ID;
    private BufferedReader in;
    private BufferedWriter out;
    private Lobby lobby;


    public ClientHandler(Socket socket,int ID, Lobby lobby) {
        this.socket = socket;
        this.ID=ID;
        this.lobby=lobby;
    }

    public int getID(){
        return this.ID;
    }

    public synchronized void send(String messaggio){
        try{
            out.write(messaggio);
            out.newLine();
            out.flush();
        }catch(IOException e){
            System.out.println("Errore invio messaggio a: " + this.ID);
        }
    }


    @Override
    public void run() {

        try {

            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream()));

            out.write("Connessione stabilita con l'ID " + this.ID + "\n");
            out.flush();
            lobby.addPlayer(new Player(ID));

            String messaggio;

            while ((messaggio = in.readLine()) != null) {
                String parts[]=messaggio.split(";");
                String command=parts[0];
                switch(command){
                    case "GET_ROOMS":
                        //TODO restituisce tutte le stanze create
                        String rooms="Stanze create: ";
                        for(Room r : lobby.getRooms()){
                            rooms+=r.getHost().getID();
                            rooms+="'s room;";
                        }
                        send(rooms);    
                    break;

                    case "GET_ID":
                        send("ID: "+ID);
                    break;

                    case "GET_PLAYERS":
                        String players="Giocatori connessi: ";
                        for(Player p : lobby.getPlayers()){
                            players+=p.getID();
                            players+=";";
                        }
                        send(players);
                    break;

                    case "CREATE_ROOM":
                        //TODO dare messaggio di errore in caso gli input siano sbagliati ed eliminare una stanza quando un giocatore si disconnette
                        Room room= new Room(lobby.getPlayer(ID),Integer.parseInt(parts[1]),Integer.parseInt(parts[2]),Integer.parseInt(parts[3]));
                        lobby.addRoom(room);
                        send("Room created with pin: " + parts[1]);
                    break;
                    
                    default:
                        send("Error: unknown command");
                    break;
                }
            }

        } catch (IOException e) {
            System.out.println("Error client " + ID + "\n");

        } finally {
            System.out.println("Client " + this.ID + " disconnesso\n");
            if(!lobby.removePlayer(ID)){
                System.out.println("Error: player not found");
            }
            if(!Server.removeClient(this)){
                System.out.println("Error: client not found");
            }
            try {
                socket.close();
            } catch (IOException e) {
                System.out.println("Errore chiusura socket\n");
            }
        }
    }
}

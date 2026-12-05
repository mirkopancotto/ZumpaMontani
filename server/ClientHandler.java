package server;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

import Model.Player;
import Model.Room;
import Model.Card;
import Model.Game;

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
            //TODO add timeoutkick: after 3 times a player is AFK set him to spectator (default choice: cardValue<4 -> CHANGE)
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
                    case "GET_ROOMS":{
                        if(lobby.getRooms().size()==0){
                            send("No rooms created");
                            break;
                        }
                        String rooms="Created rooms: ";
                        for(Room r : lobby.getRooms()){
                            rooms+=r.getHost().getID();
                            rooms+="'s room";
                            rooms+=", PIN:";
                            rooms+=r.getPin();
                            rooms+=";";
                        }
                        send(rooms);    
                    break;
                    }

                    case "GET_ID":
                        send("ID: "+ID);
                    break;

                    case "GET_PLAYERS":{
                        String players="Giocatori connessi: ";
                        for(Player p : lobby.getPlayers()){
                            players+=p.getID();
                            players+=";";
                        }
                        send(players);
                    break;
                    }

                    case "CREATE_ROOM":{
                        if(parts.length != 4){
                            send("Error: the format must be CREATE_ROOM;pin;maxPlayers;initialLives");
                            break;
                        }
                        if(lobby.getRoomHostedBy(ID)!=null){
                            send("Error: you can only host one room");
                            break;
                        }
                        if(lobby.getRoomOfPlayer(ID)!=null){
                            send("Error: you're already in a room");
                            break;
                        }
                        try{
                            Player host = lobby.getPlayer(ID);
                            if (host == null) {
                                send("ERROR;giocatore non trovato");
                                break;
                            }
                            if(lobby.getRoomByPin(Integer.parseInt(parts[1]))!=null){
                                send("Error: pin already used");
                                break;
                            }
                            Room room= new Room(host,Integer.parseInt(parts[1]),Integer.parseInt(parts[2]),Integer.parseInt(parts[3]));
                            lobby.addRoom(room);
                            send("Room created with pin: " + parts[1]);
                        }catch(NumberFormatException e){
                            send("Error: parameters must be numbers");
                        }
                    break;
                    }

                    case "JOIN_ROOM" :{
                        if(parts.length!=2){
                            send("Error: the format must be JOIN_ROOM;pin");
                            break;
                        }
                        if(lobby.getRoomHostedBy(ID)!=null){
                            send("Error: you're already hosting a room");
                            break;
                        }
                        if(lobby.getRoomOfPlayer(ID)!=null){
                            send("Error: you can't join multiple rooms at the same time");
                            break;
                        }
                        try{
                            Room target=lobby.getRoomByPin(Integer.parseInt(parts[1]));
                            if(target!=null){
                                if(!target.addPlayer(lobby.getPlayer(ID))){
                                    send("Error: the room is full or you already joined it");
                                }else{
                                    send("Joined the room with pin: " + target.getPin());
                                }    
                            }else{
                                send("Error: room not found");
                            }
                        }catch(NumberFormatException e){
                            send("Error: the parameters must be numbers");
                        }
                    break;
                    }
                    case "EXIT_ROOM":{
                        if (parts.length != 1) {
                            send("Error: use EXIT_ROOM without parameters");
                            break;
                        }

                        Room room = lobby.getRoomOfPlayer(ID);

                        if (room == null) {
                            send("Error: you are not in a room");
                        } else if (room.getHost().getID() == ID) {
                            lobby.removeRoom(room.getPin());
                            send("The room has been cancelled");
                        } else if (room.removePlayer(ID)) {
                            send("Successfully exited the room");
                        } else {
                            send("Error: unable to leave the room");
                        }
                    break;
                    }
                    case "START_GAME":{
                        if (parts.length != 1) {
                            send("Error: use START_GAME without parameters");
                            break;
                        }
                    
                        Room room=lobby.getRoomHostedBy(ID);
                        if(room==null){
                            send("Error: you're not hosting any room");
                            break;
                        }
                        if(!room.startGame(ID)){
                            send("Error: can't start the game");
                        }else{
                            for(Player p:room.getPlayers()){
                                if(p.isDealer()){
                                    Server.broadcastToRoom(room, "Game started with dealer: " + p.getID());
                                    break;
                                }
                            }
                        }
                    break;
                    }

                    case "GET_CARD": {
                        if (parts.length != 1) {
                            send("Error: use GET_CARD without parameters");
                            break;
                        }

                        Player player = lobby.getPlayer(ID);
                        Room room = lobby.getRoomOfPlayer(ID);

                        if (player == null || room == null || !room.isGameStarted() || player.getCard() == null) {
                            send("Error: no card available");
                            break;
                        }

                        Card card = player.getCard();
                        send(card.toString());
                    break;
                    }

                    case "STAY":{
                        if (parts.length != 1) {
                            send("Error: use GET_CARD without parameters");
                            break;
                        }
                        
                        Player player = lobby.getPlayer(ID);
                        Room room = lobby.getRoomOfPlayer(ID);

                        if (player == null || room == null || !room.isGameStarted() || player.getCard() == null) {
                            send("Error: no card available");
                            break;
                        }
                        if(!room.isTurn(ID)){
                            send("Error: is not your turn");
                            break;
                        }
                        boolean wasDealer = player.isDealer();
                        List<Player> participants = room.getPlayers();
                        List<Integer> previousLives = snapshotLives(participants);
                        if(!room.stay()){
                            send("Error: can't stay");
                            break;
                        }
                        send("Stayed");
                        if(wasDealer){
                            broadcastHandResult(room, participants, previousLives);
                        }
                    break;
                    }

                    case "HIT":{
                        if (parts.length != 1) {
                            send("Error: use HIT without parameters");
                            break;
                        }

                        Player player = lobby.getPlayer(ID);
                        Room room = lobby.getRoomOfPlayer(ID);

                        if (player == null || room == null || !room.isGameStarted() || player.getCard() == null) {
                            send("Error: no card to change");
                            break;
                        }
                        if(!room.isTurn(ID)){
                            send("Error: is not your turn");
                            break;
                        }
                        boolean isDealer=player.isDealer();
                        List<Player> participants = room.getPlayers();
                        List<Integer> previousLives = snapshotLives(participants);
                        String result=room.change();
                        if(result==null){
                            send("Error: you can't change the card");     
                        }else if(result.equals("SWAPPED")){
                            send("Changed with card: " + player.getCard().toString());
                        }else if(result.equals("SWAPPED_DECK")&&isDealer){
                            send("Changed with card: " + player.getCard().toString());
                            room.finishHand();
                            broadcastHandResult(room, participants, previousLives);
                        }else if(result.startsWith("BLOCKED")){
                            send(result);
                        }else if(result.startsWith("JUMP BLOCKED")){
                            send(result);
                        }else if(result.equals("JUMP_DECK")){
                            send("Changed with the deck: "+player.getCard().toString());
                        }else if(result.equals("JUMP_SWAPPED")){
                            send("Jumped and swapped with: "+player.getCard().toString());
                        }
                    break;
                    }
                    default:
                        send("Error: unknown command");
                    break;
                }
            }
        } catch (IOException e) {
            System.out.println("Error client " + ID + "\n");
        } finally {
            System.out.println("Client " + this.ID + " disconnesso\n");
            for(Room r : lobby.getRooms()){
                if(r.getHost().getID()==ID){
                    lobby.removeRoom(r.getPin());
                }else{
                    r.removePlayer(ID);
                }
            }
            lobby.removePlayer(ID);
            Server.removeClient(this);
            try {
                socket.close();
            } catch (IOException e) {
                System.out.println("Errore chiusura socket\n");
            }
        }
    }

    private List<Integer> snapshotLives(List<Player> players) {
    List<Integer> lives = new ArrayList<>();
    for (Player p : players) {
        lives.add(p.getLives());
    }
    return lives;
    }

    private void broadcastHandResult(Room room, List<Player> participants, List<Integer> previousLives) {
        String message="Turn ended \n";


        for (int i = 0; i < participants.size(); i++) {
            Player p = participants.get(i);
            int currentLives = p.getLives();

            if (currentLives < previousLives.get(i)) {
                message+="Player "+p.getID()+" lost a life";
                Server.broadcastToRoom(room,message);

                if (currentLives == 0) {
                    Server.broadcastToRoom(room,"Player " + p.getID() + " has been eliminated");
                }
            }
        }

        if (room.isGameOver()) {
            Player winner = room.getWinner();
            if (winner == null) {
                Server.broadcastToRoom(room, "Game ended without a winner");
            } else {
                Server.broadcastToRoom(room,"Game ended - The winner is " + winner.getID());
            }
            return;
        }

        for (Player p : room.getPlayers()) {
            if (p.isDealer()) {
                Server.broadcastToRoom(room,
                        "New dealer is " + p.getID());
                break;
            }
        }
    }
}

package server;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.util.List;

import Model.Player;
import Model.Room;
import Model.Card;

/** Gestisce in un thread la comunicazione TCP con un singolo client. */
public class ClientHandler extends Thread {

    private Socket socket;
    private int ID;
    private BufferedReader in;
    private BufferedWriter out;
    private Lobby lobby;

    /** Prepara il gestore associandolo alla connessione e alla lobby condivisa. */
    public ClientHandler(Socket socket,int ID, Lobby lobby) {
        this.socket = socket;
        this.ID=ID;
        this.lobby=lobby;
    }

    /** Restituisce l'ID del client gestito da questo thread. */
    public int getID(){
        return this.ID;
    }

    /** Pulisce un campo prima di inserirlo in una riga del protocollo separata da ';'. */
    private String safeProtocolValue(String value){
        // I valori nulli o con il delimitatore del protocollo non devono rompere i messaggi.
        if(value == null){
            return "";
        }
        return value.trim().replace(';', ' ');
    }

    /** Invia una singola riga al client in modo sicuro rispetto agli altri invii. */
    public synchronized void send(String messaggio){
        try{
            out.write(messaggio);
            out.newLine();
            out.flush();
        }catch(IOException e){
            System.out.println("Errore invio messaggio a: " + this.ID);
        }
    }

    /** Invia un gruppo di righe consecutive e scarica il flusso una sola volta. */
    public synchronized void sendBatch(List<String> messaggi){
        try{
            for(String messaggio : messaggi){
                out.write(messaggio);
                out.newLine();
            }
            out.flush();
        }catch(IOException e){
            System.out.println("Errore invio messaggio a: " + this.ID);
        }
    }

    @Override
    /** Registra il client, riceve i comandi e rimuove le sue risorse alla disconnessione. */
    public void run() {

        try {
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream()));

            out.write("CLIENT_ID;" + this.ID + "\n");
            out.flush();
            lobby.addPlayer(new Player(ID));

            String messaggio;

            while ((messaggio = in.readLine()) != null) {
                String parts[]=messaggio.split(";");
                String command=parts[0];
                switch(command){
                    case "GET_ROOMS":{
                        // Il client delimita la risposta con BEGIN/END per ricostruire la lista.
                        send("ROOMS_BEGIN");
                        for(Room r : lobby.getRooms()){
                            String hostName = safeProtocolValue(r.getHost().getName());
                            send("ROOM;" + r.getHost().getID() + ";" + hostName + ";" + r.getPlayers().size()
                                    + ";" + r.getMaxPlayers() + ";" + r.isGameStarted());
                        }
                        send("ROOMS_END");
                    break;
                    }

                    case "GET_ROOM_PLAYERS":{
                        // Restituisce i nomi e indica host e client richiedente per aggiornare la GUI.
                        Room room = lobby.getRoomOfPlayer(ID);
                        if(room == null){
                            send("Error: you are not in a room");
                            break;
                        }
                        send("ROOM_PLAYERS_BEGIN");
                        for(Player p : room.getPlayers()){
                            send("ROOM_PLAYER;" + safeProtocolValue(p.getName()) + ";"
                                    + (p.getID() == room.getHost().getID()) + ";" + (p.getID() == ID));
                        }
                        send("ROOM_PLAYERS_END");
                    break;
                    }

                    case "GET_ID":
                        send("ID: "+ID);
                    break;

                    case "GET_PLAYERS":{
                        // Comando diagnostico che elenca gli ID registrati nella lobby.
                        String players="Giocatori connessi: ";
                        for(Player p : lobby.getPlayers()){
                            players+=p.getID();
                            players+=";";
                        }
                        send(players);
                    break;
                    }

                    case "CREATE_ROOM":{
                        // Convalida i parametri, registra l'host e notifica lobby e stanza.
                        if(parts.length != 4){
                            send("Error: the format must be CREATE_ROOM;maxPlayers;initialLives;username");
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
                        if(parts[3].trim().isEmpty()){
                            send("Error: insert a username");
                            break;
                        }
                        try{
                            Player host = lobby.getPlayer(ID);
                            if (host == null) {
                                send("ERROR;giocatore non trovato");
                                break;
                            }
                            int maxPlayers = Integer.parseInt(parts[1]);
                            int initialLives = Integer.parseInt(parts[2]);
                            Room room = new Room(host, maxPlayers, initialLives);
                            lobby.addRoom(room);
                            host.setName(safeProtocolValue(parts[3]));
                            send("ROOM_JOINED");
                            Server.broadcastToRoom(room, "ROOM_UPDATED");
                            Server.broadcast("ROOMS_UPDATED");
                        }catch(NumberFormatException e){
                            send("Error: parameters must be numbers");
                        }
                    break;
                    }

                    case "JOIN_ROOM" :{
                        // Cerca la stanza tramite l'ID dell'host e aggiunge il richiedente.
                        if(parts.length!=3){
                            send("Error: the format must be JOIN_ROOM;roomHostID;username");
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
                        if(parts[2].trim().isEmpty()){
                            send("Error: insert a username");
                            break;
                        }
                        try{
                            Room target=lobby.getRoomHostedBy(Integer.parseInt(parts[1]));
                            if(target!=null){
                                if(!target.addPlayer(lobby.getPlayer(ID))){
                                    send("Error: the room is full or you already joined it");
                                }else{
                                    lobby.getPlayer(ID).setName(safeProtocolValue(parts[2]));
                                    send("ROOM_JOINED");
                                    Server.broadcastToRoom(target, "ROOM_UPDATED");
                                    Server.broadcast("ROOMS_UPDATED");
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
                        // L'uscita dell'host chiude la stanza; gli altri rimuovono solo se stessi.
                        if (parts.length != 1) {
                            send("Error: use EXIT_ROOM without parameters");
                            break;
                        }

                        Room room = lobby.getRoomOfPlayer(ID);

                        if (room == null) {
                            send("Error: you are not in a room");
                        } else if (room.getHost().getID() == ID) {
                            Server.broadcastToRoom(room, "ROOM_CLOSED");
                            lobby.removeRoom(room);
                            Server.broadcast("ROOMS_UPDATED");
                        } else if (room.removePlayer(ID)) {
                            send("ROOM_LEFT");
                            Server.broadcastToRoom(room, "ROOM_UPDATED");
                            Server.broadcast("ROOMS_UPDATED");
                        } else {
                            send("Error: unable to leave the room");
                        }
                    break;
                    }
                    case "START_GAME":{
                        // Solo l'host può avviare la partita; poi si inviano dealer, vite e carte.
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
                            Server.broadcastToRoom(room, "GAME_STARTED");
                            for(Player p:room.getPlayers()){
                                if(p.isDealer()){
                                    Server.broadcastToRoom(room, "Game started with dealer: " + p.getName());
                                    break;
                                }
                            }
                            for(Player p: room.getPlayers()){
                                Server.sendToPlayer(p.getID(), "Remaining lives: " + p.getLives());
                            }
                            Server.broadcastGameState(room);
                            Server.broadcast("ROOMS_UPDATED");
                        }
                    break;
                    }

                    case "GET_CARD": {
                        // Il client può richiedere soltanto la propria carta.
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
                        // Verifica il turno e, se agisce il dealer, rivela e conclude la mano.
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
                        List<Integer> previousLives = Server.snapshotLives(participants);
                        if(wasDealer){
                            Server.broadcastHandReveal(room);
                        }
                        if(!room.stay()){
                            send("Error: can't stay");
                            break;
                        }
                        player.resetTimeOuts();
                        send("Stayed");
                        if(wasDealer){
                            Server.broadcastHandResult(room, participants, previousLives);
                            for(Player p: room.getPlayers()){
                                Server.sendToPlayer(p.getID(), "Remaining lives: " + p.getLives());
                            }
                        }
                        Server.broadcastGameState(room);
                    break;
                    }

                    case "HIT":{
                        // Esegue il cambio, comunica gli eventuali blocchi e pubblica il nuovo stato.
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
                        List<Integer> previousLives = Server.snapshotLives(participants);
                        String result=room.change();
                        if(result==null){
                            send("Error: you can't change the card");
                            break;     
                        }
                        if(result!= null){
                            player.resetTimeOuts();
                        }
                        if(result.startsWith("BLOCKED") || result.startsWith("JUMP")){
                            Server.broadcastToRoom(room,
                                    "Player " + player.getName() + " ha provato a cambiare la carta");
                        }
                        if(result.equals("SWAPPED")){
                            send("Changed with card: " + player.getCard().toString());
                        }else if(result.equals("SWAPPED_DECK") && isDealer){
                            send("Changed with card: " + player.getCard().toString());
                            Server.broadcastHandReveal(room);
                            room.finishHand();
                            Server.broadcastHandResult(room, participants, previousLives);
                            for(Player p: room.getPlayers()){
                                Server.sendToPlayer(p.getID(), "Remaining lives: " + p.getLives());
                            }
                        }else if(result.equals("JUMP_DECK")){
                            send("Changed with the deck: "+player.getCard().toString());
                        }else if(result.equals("JUMP_SWAPPED")){
                            send("Jumped and swapped with: "+player.getCard().toString());
                        }
                        Server.broadcastGameState(room);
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
            // Alla chiusura della connessione libera eventuali stanze e rimuove il giocatore.
            System.out.println("Client " + this.ID + " disconnesso\n");
            for(Room r : lobby.getRooms()){
                if(r.getHost().getID()==ID){
                    Server.broadcastToRoom(r, "ROOM_CLOSED");
                    lobby.removeRoom(r);
                    Server.broadcast("ROOMS_UPDATED");
                }else{
                    if(r.removePlayer(ID)){
                        Server.broadcastToRoom(r, "ROOM_UPDATED");
                        Server.broadcast("ROOMS_UPDATED");
                    }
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
}

package server;

import java.util.ArrayList;
import java.util.List;
import Model.Player;
import Model.Room;

/** Contenitore condiviso dei giocatori connessi e delle stanze attive. */
public class Lobby{
    /** Giocatori registrati sul server, indicizzati tramite il loro ID. */
    private List<Player> players = new ArrayList<>();
    /** Stanze attualmente disponibili o in corso. */
    private List<Room> rooms = new ArrayList<>(); 

    /** Cerca e restituisce un giocatore con l'ID indicato. */
    public synchronized Player getPlayer(int ID){
        for(Player p : players){
            if(p.getID()==ID){
                return p;
            }
        }
        return null;
    }

    /** Aggiunge un nuovo giocatore connesso alla lobby. */
    public synchronized void addPlayer(Player player){
        players.add(player);
    }

    /** Rimuove dalla lobby il giocatore identificato dall'ID. */
    public synchronized boolean removePlayer(int id){
        return players.removeIf(player->player.getID()==id);
    }

    /** Restituisce una copia della lista dei giocatori connessi. */
    public synchronized List <Player> getPlayers(){
        return new ArrayList<>(players);
    }

    /** Registra una stanza appena creata. */
    public synchronized void addRoom(Room room){
        rooms.add(room);
    }

    /** Restituisce una copia della lista delle stanze. */
    public synchronized List <Room> getRooms(){
        return new ArrayList<>(rooms);
    }

    /** Cerca la stanza di cui il giocatore indicato è host. */
    public synchronized Room getRoomHostedBy(int ID){
        for(Room r:rooms){
            if(r.getHost().getID()==ID){
                return r;
            }
        }
        return null;
    }

    /** Rimuove una stanza dalla lobby. */
    public synchronized boolean removeRoom(Room room){
        return rooms.remove(room);
    }

    /** Cerca la stanza che contiene un determinato giocatore. */
    public synchronized Room getRoomOfPlayer(int playerID) {
        for (Room room : rooms) {
            for (Player player : room.getPlayers()) {
                if (player.getID() == playerID) {
                    return room;
                }
            }
        }
        return null;
    }
}

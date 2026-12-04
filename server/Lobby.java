package server;

import java.util.ArrayList;
import java.util.List;
import Model.Player;
import Model.Room;

public class Lobby{
    private List<Player> players = new ArrayList<>();
    private List<Room> rooms = new ArrayList<>(); 

    public synchronized Player getPlayer(int ID){
        for(Player p : players){
            if(p.getID()==ID){
                return p;
            }
        }
        return null;
    }

    public synchronized void addPlayer(Player player){
        players.add(player);
    }

    public synchronized boolean removePlayer(int id){
        return players.removeIf(player->player.getID()==id);
    }

    public synchronized List <Player> getPlayers(){
        return new ArrayList<>(players);
    }

    public synchronized void addRoom(Room room){
        rooms.add(room);
    }

    public synchronized List <Room> getRooms(){
        return new ArrayList<>(rooms);
    }

    public synchronized Room getRoomByPin(int pin){
        for(Room r: rooms){
            if(r.getPin()==pin){
                return r;
            }
        }
        return null;
    }

    public synchronized Room getRoomHostedBy(int ID){
        for(Room r:rooms){
            if(r.getHost().getID()==ID){
                return r;
            }
        }
        return null;
    }

    public synchronized boolean removeRoom(int pin){
        return rooms.removeIf(room->room.getPin()==pin);
    }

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
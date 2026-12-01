package server;

import java.util.ArrayList;
import java.util.List;
import Model.Player;

public class Lobby{
    private List<Player> players = new ArrayList<>();

    public synchronized void addPlayer(Player player){
        players.add(player);
    }

    public synchronized boolean removePlayer(int id){
        return players.removeIf(player->player.getID()==id);
    }

    public synchronized List <Player> getPlayers(){
        return new ArrayList<>(players);
    }

}
package Model;

import java.util.ArrayList;
import java.util.List;

public class Room{
    private static final int ACTION_TIMER_SECONDS=15;
    private static final int DEFAULT_MAX_PLAYERS=30;
    private static final int DEFAULT_INITIAL_LIVES=3;

    private Player host;
    private List<Player> players;

    private int pin;
    private int maxPlayers;
    private int initialLives;

    public Room(Player host,int pin, int maxPlayers,int initialLives){
        this.host=host;
        this.pin=pin;

        this.players=new ArrayList<>();
        players.add(host);

        if(!isValidInitialLives(initialLives)){
            System.out.println("ERROR: initial lives must be between 1 and 5 - setting the default value to 3");
            this.initialLives=DEFAULT_INITIAL_LIVES;
        }else{
            this.initialLives=initialLives;
        }

        if(!isValidMaxPlayers(maxPlayers)){
            System.out.println("ERROR: maxplayers must be between 2 and 30 - setting the default value to 30");
            this.maxPlayers=DEFAULT_MAX_PLAYERS;
        }else{
            this.maxPlayers=maxPlayers;
        }
    }

    public Player getHost(){
        return this.host;
    }

    public List <Player> getPlayers(){
        return new ArrayList<>(players);
    }

    public int getPin(){
        return this.pin;
    }
    
    public int getMaxPlayers(){
        return this.maxPlayers;
    }

    public int getInitialLives(){
        return this.initialLives;
    }

    private boolean isValidMaxPlayers(int maxplayers){
        return maxplayers >= 2 && maxplayers <= 30;
    }

    private boolean isValidInitialLives(int initiallives){
        return initiallives>= 1 && initiallives <= 5;
    }
}
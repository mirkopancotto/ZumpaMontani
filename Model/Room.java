package Model;

import java.util.ArrayList;
import java.util.List;

public class Room{
    private static final int ACTION_TIMER_SECONDS=15;
    private static final int DEFAULT_MAX_PLAYERS=30;
    private static final int DEFAULT_INITIAL_LIVES=3;

    private Player host;
    private List<Player> players;
    private Game game;

    private int pin;
    private int maxPlayers;
    private int initialLives;
    private boolean gameStarted=false;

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

    public synchronized List <Player> getPlayers(){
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

    public synchronized boolean isGameStarted(){
        return gameStarted;
    }

    public synchronized boolean startGame(int requesterID){
        if(gameStarted || requesterID!=host.getID() || players.size()<2){
            return false;
        }
        game=new Game(players,initialLives);
        game.dealCards();
        gameStarted=true;
        return true;
    }

    private boolean isValidMaxPlayers(int maxplayers){
        return maxplayers >= 2 && maxplayers <= 30;
    }

    private boolean isValidInitialLives(int initiallives){
        return initiallives>= 1 && initiallives <= 5;
    }

    public synchronized boolean addPlayer(Player player){
        if(players.size()>=maxPlayers || players.contains(player) || gameStarted){
            return false;
        }else{
            players.add(player);
            return true;
        }
    }

    public synchronized boolean removePlayer(int ID){
        return players.removeIf(player->player.getID()==ID);
    }

    public synchronized boolean isTurn(int ID) {
        if (game == null || game.isGameOver()) {
            return false;
        }

        Player currentPlayer = game.getCurrentPlayer();
        return currentPlayer != null && currentPlayer.getID() == ID;
    }
    //ATTENZIONE PER IL VALORE DI RITORNO
    public synchronized boolean isGameOver(){
        return game!= null && game.isGameOver();
    }
    //ATTENZIONE PER IL VALORE DI RITORNO
    public synchronized Player getWinner(){
        if(game==null || !game.isGameOver()){
            return null;
        }
        
        return game.getWinner();
    }

    public synchronized String change(){
        if(game==null || game.isGameOver()){
            return null;
        }
        return game.change();
    }

    public synchronized boolean stay(){
        if(game==null || game.isGameOver()){
            return false;
        }
        if(game.getCurrentPlayer()==null){
            return false;
        }
        if(game.getCurrentPlayer().isDealer()){
            game.finishHand();
            return true;
        }
        return game.advanceTurn();
    }

    public synchronized void finishHand(){
        if(game==null || game.isGameOver()){
            return;
        }
        game.finishHand();
    }
}
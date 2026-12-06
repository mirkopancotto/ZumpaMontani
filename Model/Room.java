package Model;

import java.util.ArrayList;
import java.util.List;
import java.util.Timer;
import java.util.TimerTask;

import server.Server;

public class Room{
    private static final int ACTION_TIMER_SECONDS=30;

    private Player host;
    private List<Player> players;
    private Game game;

    private final Timer timer = new Timer(true);
    private TimerTask actionTimeout;

    private int maxPlayers;
    private int initialLives;
    private boolean gameStarted=false;

    public Room(Player host, int maxPlayers, int initialLives){
        this.host=host;

        this.players=new ArrayList<>();
        players.add(host);

        if(isValidInitialLives(initialLives)){
            this.initialLives=initialLives;    
        }

        if(isValidMaxPlayers(maxPlayers)){
            this.maxPlayers=maxPlayers;
        }
    }

    public Player getHost(){
        return this.host;
    }

    public synchronized List <Player> getPlayers(){
        return new ArrayList<>(players);
    }

    public synchronized Player getCurrentPlayer(){
        return game == null ? null : game.getCurrentPlayer();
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
        scheduleActionTimeout();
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

    public synchronized boolean isGameOver(){
        return game!= null && game.isGameOver();
    }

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
        String result=game.change();
        if(result!=null){
            scheduleActionTimeout();
        }
        return result;
    }

    public synchronized boolean stay(){
        if(game==null || game.isGameOver()){
            return false;
        }
        if(game.getCurrentPlayer()==null){
            return false;
        }
        if(game.getCurrentPlayer().isDealer()){
            finishCurrentHand();
            scheduleActionTimeout();
            return true;
        }
        boolean advance= game.advanceTurn();
        scheduleActionTimeout();
        return advance;
    }

    public synchronized void finishHand(){
        if(game==null || game.isGameOver()){
            return;
        }
        finishCurrentHand();
        scheduleActionTimeout();
    }

    private void finishCurrentHand(){
        game.finishHand();
        if(game.isGameOver()){
            gameStarted=false;
        }
    }

    public synchronized void handleTimeout(int expectedID){
        if(game==null || game.isGameOver()){
            return;
        }

        Player curr=game.getCurrentPlayer();
        if(curr==null || curr.getID()!=expectedID || curr.getCard()==null){
            return; //turn already changed
        }

        int timeouts=curr.addTimeOut();
        if(timeouts>=3){
            curr.setSpectator(true);
        }

        boolean hit = curr.getCard().getSuit().equals("Balotelli") || curr.getCard().getValue()<4;
    
        List<Player> participants = getPlayers();
        List<Integer> previousLives = Server.snapshotLives(participants);
        boolean wasDealer = curr.isDealer();
        if (hit){
            String result = game.change();
            if (result == null) {
                scheduleActionTimeout();
                return;
            }
            Server.broadcastToRoom(this, curr.getName() + " was afk - he hit");
            if (wasDealer) {
                Server.broadcastHandReveal(this);
                finishCurrentHand();
                Server.broadcastHandResult(this, participants, previousLives);
                for (Player p : getPlayers()) {
                    Server.sendToPlayer(p.getID(), "Remaining lives: " + p.getLives());
                }
            }
        } else {
            if (wasDealer) {
                Server.broadcastToRoom(this, curr.getName() + " was afk - he stayed");
                Server.broadcastHandReveal(this);
                finishCurrentHand();
                Server.broadcastHandResult(this, participants, previousLives);
                for (Player p : getPlayers()) {
                    Server.sendToPlayer(p.getID(), "Remaining lives: " + p.getLives());
                }
            } else {
                Server.broadcastToRoom(this, curr.getName() + " was afk - he stayed");
                game.advanceTurn();
            }
        }
        Server.broadcastGameState(this);
        scheduleActionTimeout();
    }

    private synchronized void cancelActionTimeout(){
        if(actionTimeout!=null){
            actionTimeout.cancel();
            actionTimeout=null;
        }
    }

    private synchronized void scheduleActionTimeout(){
        cancelActionTimeout();
        if (game == null || !gameStarted || game.isGameOver()) {
            return;
        }
        Player current = game.getCurrentPlayer();
        if (current == null || current.getCard() == null) {
            return;
        }
        int expectedID = current.getID();

        actionTimeout = new TimerTask() {
            @Override
            public void run() {
                handleTimeout(expectedID);
            }
        };
        timer.schedule(actionTimeout, ACTION_TIMER_SECONDS * 1000L);
    }
}

package Model;

import java.util.ArrayList;
import java.util.List;
import java.util.Collections;

public class Game {
    private List<Player> players;
    private List<Card> deck = new ArrayList<>();
    private List<Card> discardPile = new ArrayList<>();
    private int currentTurnIndex=0;
    private boolean gameOver;
    private Player winner;

    public Game(List<Player> players, int initialLives){
        this.players = new ArrayList<>(players);

        for(int i=0; i<this.players.size();i++){
            Player p=this.players.get(i);
            p.setLives(initialLives);
            p.setDealer(i==0);
        }
        Collections.rotate(this.players, -1);
        makeDeck();
        Collections.shuffle(deck);
    }

    public List<Player> getPlayers(){
        return new ArrayList<>(players);
    }

    public boolean isGameOver(){
        return this.gameOver;
    }

    public Player getWinner(){
        return this.winner;
    }

    private void makeDeck() {
        //TODO add special cards
        for (int value = 1; value <= 10; value++) {
            deck.add(new Card("Bastoni", value));
            deck.add(new Card("Spade", value));
            deck.add(new Card("Denari", value));
            deck.add(new Card("Coppe", value));
        }
    }

    public synchronized Card drawCard(){
        if(deck.isEmpty()){
            return null;
        }
        return deck.remove(0);
    }

    public synchronized boolean dealCards(){
        for(Player p : players){
            p.setCard(drawCard());
        }
        return true;
    }

    public synchronized void shiftDealer(){
        if(players.size()<2){
            return;
        }

        players.getLast().setDealer(false);
        Collections.rotate(players,-1);
        players.getLast().setDealer(true);
        currentTurnIndex=0;
    }

    public synchronized Player getCurrentPlayer(){
        if(currentTurnIndex<0 || currentTurnIndex>=players.size()){
            return null;
        }
        return players.get(currentTurnIndex);
    }

    public synchronized Player getNextPlayer(){
        Player currentPlayer=getCurrentPlayer();
        if(currentPlayer==null || currentPlayer.isDealer()){
            return null;
        }
        if(currentTurnIndex+1<players.size()){
            return players.get(currentTurnIndex+1);    
        }
        return null;
    }

    public synchronized boolean advanceTurn(){
        if(gameOver || currentTurnIndex>=players.size()-1){
            return false;
        }
        currentTurnIndex++;
        return true;
    }

    public synchronized String change(){
        //TODO add special cards rules
        if(gameOver || players.size()<2){
            return null;
        }
        
        Player currPlayer=getCurrentPlayer();
        if(currPlayer==null || currPlayer.getCard()==null){
            return null;
        }

        //Player=dealer
        if(currPlayer.isDealer()){
            Card drawnCard=drawCard();
            if(drawnCard==null){
                return null;
            }
            discardPile.add(currPlayer.getCard());
            currPlayer.setCard(drawnCard);
            currentTurnIndex=players.size();
            return "SWAPPED_DECK";
        }
        
        //Normal player
        Player nextPlayer=getNextPlayer();
        if(nextPlayer==null || nextPlayer.getCard()==null){
            return null;
        }
        
        //king reject
        if(nextPlayer.getCard().getValue()==10){
            advanceTurn();
            return "BLOCKED BY " + nextPlayer.getCard().toString();
        }

        //horse jump
        if(nextPlayer.getCard().getValue()==9){
            for(int i=currentTurnIndex+1;i<players.size();i++){
                Player target=players.get(i);
                
                if(target.getCard()==null){
                    return null;
                }

                if(target.getCard().getValue()==10){
                    advanceTurn();
                    return "JUMP BLOCKED BY "+target.getCard().toString();
                }
                if(target.getCard().getValue()==9){
                    if(target.isDealer()){
                        Card drawnCard=drawCard();
                        if(drawnCard==null){
                            return null;
                        }
                        discardPile.add(currPlayer.getCard());
                        currPlayer.setCard(drawnCard);
                        advanceTurn();
                        return "JUMP_DECK";
                    }
                    continue;
                }
                Card currentCard=currPlayer.getCard();
                currPlayer.setCard(target.getCard());
                target.setCard(currentCard);
                advanceTurn();
                return "JUMP_SWAPPED";
            }
        }
        Card currentCard=currPlayer.getCard();
        currPlayer.setCard(nextPlayer.getCard());
        nextPlayer.setCard(currentCard);
        advanceTurn();
        return "SWAPPED";
    }

    private void prepareNextHand(){
        for(Player p:players){
            deck.add(p.getCard());
            p.setCard(null);
        }

        for(Card c: discardPile){
            deck.add(c);
        }
        discardPile.clear();

        shiftDealer();
        Collections.shuffle(deck);
        dealCards();
    }

    public synchronized void deadPlayers(){
        List<Player> deadPlayers = new ArrayList<>();
        for(Player p:players){
            if(p!=null && p.getLives()==0){
                deadPlayers.add(p);
            }
        }
        if(deadPlayers.size()==0){
            return;
        }
        for(Player p:deadPlayers){
            if(p==null){
                return;
            }
            discardPile.add(p.getCard());
            p.setCard(null);
            p.setDealer(false);
            players.remove(p);
        }
    }

    public synchronized void finishHand(){
        if(gameOver || players.size()<2){
            return;
        }

        for (Player p : players) {
            if (p.getCard() == null) {
                return;
            }
        }

        int low=10;
        int high=1;

        //more players with the same card
        for (Player p : players) {
            int value = p.getCard().getValue();
            int count = 0;

            for (Player other : players) {
                if (other.getCard().getValue() == value) {
                    count++;
                }
            }
            //3 same cards loser=dealer
            if (count == 3) {
                for (Player candidate : players) {
                    if (candidate.isDealer()) {
                        candidate.subLives();
                        deadPlayers();
                        if(players.size()==1){
                            winner=players.get(0);
                            gameOver=true;    
                            return;
                        }
                        if(players.size()==0){
                            winner=null;
                            gameOver=true;
                            return;
                        }
                        prepareNextHand();
                        return;
                    }
                }
            }
            //4 same cards loser=everybody except the same 4
            if (count == 4) {
                for (Player candidate : players) {
                    if (candidate.getCard().getValue() != value) {
                        candidate.subLives();
                    }
                }
                deadPlayers();
                if(players.size()==1){
                    winner=players.get(0);
                    gameOver=true;    
                    return;
                }
                if(players.size()==0){
                    winner=null;
                    gameOver=true;
                    return;
                }
                prepareNextHand();
                return;
            }
        }

        //get lower/higher value
        for(Player p: players){
            low=Math.min(low,p.getCard().getValue());
            high=Math.max(high, p.getCard().getValue());
        }

        List<Player>lowest=new ArrayList<>();
        List<Player>highest=new ArrayList<>();
        
        //get lowest/highest players
        for(Player p: players){
            if(p.getCard().getValue()==low){
                lowest.add(p);
            }
            if(p.getCard().getValue()==high){
                highest.add(p);
            }
        }

        //normal ending
        if(lowest.size()==1){
            Player loser=lowest.get(0);
            loser.subLives();
        }
        //2 losers
        else if(lowest.size()==2){
            for(Player p:highest){
                p.subLives();
            }
        }

        //remove used cards,shift dealer and draw cards
        deadPlayers();
        if(players.size()==1){
            winner=players.get(0);
            gameOver=true;    
            return;
        }
        if(players.size()==0){
            winner=null;
            gameOver=true;
            return;
        }
        prepareNextHand();
    }
}

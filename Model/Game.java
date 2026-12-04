package Model;

import java.util.ArrayList;
import java.util.List;
import java.util.Collections;

public class Game {
    private List<Player> players;
    private List<Card> deck = new ArrayList<>();

    public Game(List<Player> players, int initialLives){
        this.players = new ArrayList<>(players);

        for(Player p : this.players){
            p.setLives(initialLives);
        }

        makeDeck();
        Collections.shuffle(deck);
    }

    public List<Player> getPlayers(){
        return new ArrayList<>(players);
    }

    private void makeDeck() {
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
        if(deck.size()<players.size()){
            return false;
        }

        for(Player p : players){
            p.setCard(drawCard());
        }
        return true;
    }
}

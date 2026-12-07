package Model;

import java.util.ArrayList;
import java.util.List;
import java.util.Collections;

/** Gestisce mazzo, turni, scambi, vite e conclusione della partita. */
public class Game {
    private List<Player> players;
    private List<Card> deck = new ArrayList<>();
    private List<Card> discardPile = new ArrayList<>();
    private int currentTurnIndex=0;
    private boolean gameOver;
    private Player winner;

    /** Inizializza i partecipanti, assegna vite e mazziere e prepara il mazzo mescolato. */
    public Game(List<Player> players, int initialLives){
        this.players = new ArrayList<>(players);

        for(int i=0; i<this.players.size();i++){
            Player p=this.players.get(i);
            p.setLives(initialLives);
            p.setDealer(i==0);
            p.setSpectator(false);
            p.resetTimeOuts();
        }
        //shifta verso sinistra in modo tale che il dealer giochi per ultimo
        Collections.rotate(this.players, -1);
        makeDeck();
        Collections.shuffle(deck);
    }

    /** Restituisce una copia dell'elenco dei giocatori ancora in partita. */
    public List<Player> getPlayers(){
        return new ArrayList<>(players);
    }

    /** Indica se la partita è terminata. */
    public boolean isGameOver(){
        return this.gameOver;
    }

    /** Restituisce il vincitore, se già determinato. */
    public Player getWinner(){
        return this.winner;
    }

    /** Costruisce un mazzo con i semi normali e le due carte speciali. */
    private void makeDeck() {
        for (int value = 1; value <= 10; value++) {
            deck.add(new Card("Bastoni", value));
            deck.add(new Card("Spade", value));
            deck.add(new Card("Denari", value));
            deck.add(new Card("Coppe", value));
        }
        deck.add(new Card("San Carlo Acutis",11));
        deck.add(new Card("Balotelli",11));
    }

    /** Pesca la prima carta del mazzo e la rende coperta. */
    public synchronized Card drawCard(){
        if(deck.isEmpty()){
            return null;
        }
        Card card = deck.remove(0);
        card.setRevealed(false);
        return card;
    }

    /** Distribuisce una carta a ogni giocatore ancora attivo. */
    public synchronized boolean dealCards(){
        for(Player p : players){
            p.setCard(drawCard());
        }
        return true;
    }

    /** Sposta il ruolo di mazziere al giocatore successivo e azzera l'indice del turno. */
    public synchronized void shiftDealer(){
        if(players.size()<2){
            return;
        }

        players.getLast().setDealer(false);
        Collections.rotate(players,-1);
        players.getLast().setDealer(true);
        currentTurnIndex=0;
    }

    /** Restituisce il giocatore di turno corrente, se l'indice è valido. */
    public synchronized Player getCurrentPlayer(){
        if(currentTurnIndex<0 || currentTurnIndex>=players.size()){
            return null;
        }
        return players.get(currentTurnIndex);
    }

    /** Restituisce il prossimo destinatario dello scambio, se non è il mazziere. */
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

    /** Passa al giocatore successivo quando esiste e la partita è ancora attiva. */
    public synchronized boolean advanceTurn(){
        if(gameOver || currentTurnIndex>=players.size()-1){
            return false;
        }
        currentTurnIndex++;
        return true;
    }

    /** Esegue HIT: applica blocchi e salti delle carte speciali oppure scambia la carta. */
    public synchronized String change(){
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
            nextPlayer.getCard().setRevealed(true);
            advanceTurn();
            return "BLOCKED BY " + nextPlayer.getCard().toString();
        }

        //horse jump
        if(nextPlayer.getCard().getValue()==9){
            nextPlayer.getCard().setRevealed(true);
            for(int i=currentTurnIndex+1;i<players.size();i++){
                Player target=players.get(i);
                
                if(target.getCard()==null){
                    return null;
                }

                if(target.getCard().getValue()==10){
                    target.getCard().setRevealed(true);
                    advanceTurn();
                    return "JUMP BLOCKED BY "+target.getCard().toString();
                }
                if(target.getCard().getValue()==9){
                    target.getCard().setRevealed(true);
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

    /** Rimette nel mazzo le carte usate, passa il mazziere e distribuisce la mano nuova. */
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

    /** Rimuove dalla partita chi ha finito le vite o è stato messo spettatore. */
    public synchronized void deadPlayers(){
        List<Player> deadPlayers = new ArrayList<>();
        for(Player p:players){
            if(p!=null && (p.getLives()==0 || p.isSpectator())){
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
            p.setSpectator(true);
            p.setCard(null);
            p.setDealer(false);
            players.remove(p);
        }
    }

    /** Valuta le carte, sottrae le vite dovute, elimina giocatori e avvia la mano seguente. */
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

        //get lower/higher value
        for(Player p: players){
            //carta speciale
            if(p.getCard().getValue()>10){
                continue;
            }
            low=Math.min(low,p.getCard().getValue());
            high=Math.max(high, p.getCard().getValue());
        }

        List<Player>lowest=new ArrayList<>();
        List<Player>highest=new ArrayList<>();
        
        //get lowest/highest players
        for(Player p: players){
            if(p.getCard().getValue()==low && p.getCard().getValue()!=11){
                lowest.add(p);
            }
            if(p.getCard().getValue()==high && p.getCard().getValue()!=11){
                highest.add(p);
            }
        }

        List<Player> loosers = new ArrayList<>();
        boolean balotelliPresent = false;
        //balotelli perde a prescindere
        for(Player p : players){
            if(p.getCard().getSuit().equals("Balotelli")){
                loosers.add(p);
                balotelliPresent = true;
                break;
            }
        }

        // Balotelli è l'unico a perdere una vita, indipendentemente dal confronto dei valori.
        if(!balotelliPresent){
            boolean specialGroupFound = false;

            // Conta quante carte hanno lo stesso valore per applicare le regole dei pareggi.
            for (Player p : players) {
                int value = p.getCard().getValue();
                int count = 0;

                for (Player other : players) {
                    if (other.getCard().getValue() == value) {
                        count++;
                    }
                }
                // Con tre carte uguali perde il mazziere, salvo la protezione di San Carlo.
                if (count == 3) {
                    specialGroupFound=true;
                    for (Player candidate : players) {
                        if (candidate.isDealer() && !candidate.getCard().getSuit().equals("San Carlo Acutis")) {
                            if(loosers.contains(candidate)){
                                continue;
                            }
                            loosers.add(candidate);
                            break;
                        }
                    }
                }
                // Con quattro carte uguali perdono gli altri giocatori, salvo San Carlo.
                if (count == 4) {
                    specialGroupFound=true;
                    for (Player candidate : players) {
                        if (candidate.getCard().getValue() != value && !candidate.getCard().getSuit().equals("San Carlo Acutis")) {
                            if (loosers.contains(candidate)){
                                continue;
                            }
                            loosers.add(candidate);
                        }
                    }
                }
            }

            if(!specialGroupFound){
                // Se non si applica una regola speciale, perde chi ha il valore più basso.
                if(lowest.size()==1){
                    loosers.add(lowest.get(0));
                }
                //2 losers
                else if(lowest.size()==2){
                    for(Player p:highest){
                        loosers.add(p);
                    }
                }    
            }
        }

        for(Player p: loosers){
            p.subLives();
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

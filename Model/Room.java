package Model;

import java.util.ArrayList;
import java.util.List;
import java.util.Timer;
import java.util.TimerTask;

import server.Server;

/** Coordina i giocatori di una stanza, la partita attiva e i timeout dei turni. */
public class Room{
    /** Durata massima consentita per un'azione, espressa in secondi. */
    private static final int ACTION_TIMER_SECONDS=30;

    /** Giocatore che ha creato la stanza e può avviare la partita. */
    private Player host;
    /** Partecipanti attualmente presenti nella stanza. */
    private List<Player> players;
    /** Partita attiva; rimane null finché la partita non viene avviata. */
    private Game game;

    /** Timer condiviso che esegue le scadenze in background. */
    private final Timer timer = new Timer(true);
    /** Attività pianificata per gestire la scadenza del turno corrente. */
    private TimerTask actionTimeout;

    /** Numero massimo di giocatori ammessi. */
    private int maxPlayers;
    /** Vite assegnate a ciascun partecipante all'avvio. */
    private int initialLives;
    /** Indica che la stanza ha una partita in corso. */
    private boolean gameStarted=false;

    /** Crea la stanza e registra l'host come primo partecipante. */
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

    /** Restituisce il proprietario della stanza. */
    public Player getHost(){
        return this.host;
    }

    /** Restituisce una copia dei partecipanti. */
    public synchronized List <Player> getPlayers(){
        return new ArrayList<>(players);
    }

    /** Restituisce il giocatore di turno, se la partita è già stata creata. */
    public synchronized Player getCurrentPlayer(){
        // Prima dell'avvio della partita non esiste ancora un giocatore di turno.
        if(game == null){
            return null;
        }
        return game.getCurrentPlayer();
    }

    /** Restituisce il limite di partecipanti configurato per la stanza. */
    public int getMaxPlayers(){
        return this.maxPlayers;
    }

    /** Restituisce le vite assegnate all'inizio della partita. */
    public int getInitialLives(){
        return this.initialLives;
    }

    /** Indica se la stanza ha una partita attiva. */
    public synchronized boolean isGameStarted(){
        return gameStarted;
    }

    /** Avvia una partita se la richiesta proviene dall'host e ci sono almeno due giocatori. */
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

    /** Verifica che il limite di giocatori rientri nell'intervallo ammesso. */
    private boolean isValidMaxPlayers(int maxplayers){
        return maxplayers >= 2 && maxplayers <= 30;
    }

    /** Verifica che il numero iniziale di vite sia valido. */
    private boolean isValidInitialLives(int initiallives){
        return initiallives>= 1 && initiallives <= 5;
    }

    /** Aggiunge un partecipante se la stanza è aperta, non piena e non già partecipata. */
    public synchronized boolean addPlayer(Player player){
        if(players.size()>=maxPlayers || players.contains(player) || gameStarted){
            return false;
        }else{
            players.add(player);
            return true;
        }
    }

    /** Rimuove dalla stanza il partecipante identificato dall'ID. */
    public synchronized boolean removePlayer(int ID){
        return players.removeIf(player->player.getID()==ID);
    }

    /** Controlla se l'ID indicato appartiene al giocatore cui spetta il turno. */
    public synchronized boolean isTurn(int ID) {
        if (game == null || game.isGameOver()) {
            return false;
        }

        Player currentPlayer = game.getCurrentPlayer();
        return currentPlayer != null && currentPlayer.getID() == ID;
    }

    /** Indica se la partita della stanza è terminata. */
    public synchronized boolean isGameOver(){
        return game!= null && game.isGameOver();
    }

    /** Restituisce il vincitore solo dopo la conclusione della partita. */
    public synchronized Player getWinner(){
        if(game==null || !game.isGameOver()){
            return null;
        }
        
        return game.getWinner();
    }

    /** Esegue HIT e riprogramma il timeout per il turno che ne segue. */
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

    /** Esegue STAY: passa il turno o conclude la mano se agisce il mazziere. */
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

    /** Conclude la mano corrente e aggiorna la pianificazione del timer. */
    public synchronized void finishHand(){
        if(game==null || game.isGameOver()){
            return;
        }
        finishCurrentHand();
        scheduleActionTimeout();
    }

    /** Aggiorna lo stato della stanza dopo il calcolo del risultato della mano. */
    private void finishCurrentHand(){
        game.finishHand();
        if(game.isGameOver()){
            gameStarted=false;
        }
    }

    /** Applica l'azione predefinita allo scadere del turno e aggiorna i client. */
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

    /** Annulla l'attività pianificata in precedenza, se presente. */
    private synchronized void cancelActionTimeout(){
        if(actionTimeout!=null){
            actionTimeout.cancel();
            actionTimeout=null;
        }
    }

    /** Pianifica il timeout del giocatore che deve agire adesso. */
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
            /** Delega alla stanza la gestione della scadenza del turno previsto. */
            public void run() {
                handleTimeout(expectedID);
            }
        };
        timer.schedule(actionTimeout, ACTION_TIMER_SECONDS * 1000L);
    }
}

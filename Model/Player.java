package Model;

/** Conserva i dati di un giocatore e il suo stato durante una partita. */
public class Player{
    private int ID;
    private String name;
    private int lives;
    private Card card;
    private boolean dealer;
    private int timeOuts;
    private boolean spectator;
    
    /** Crea il giocatore associandogli l'identificativo della connessione. */
    public Player(int ID){
        this.ID=ID;
    }

    /** Restituisce l'identificativo del giocatore. */
    public int getID(){
        return this.ID;
    }

    /** Restituisce il numero di vite rimaste. */
    public int getLives(){
        return this.lives;
    }
    
    /** Imposta il numero di vite del giocatore. */
    public void setLives(int lives){
        this.lives=lives;
    }

    /** Assegna o rimuove la carta corrente. */
    public void setCard(Card card){
        this.card=card;
    }
    
    /** Restituisce la carta corrente, oppure null se non ne ha una. */
    public Card getCard(){
        return this.card;
    }

    /** Indica se il giocatore è il mazziere. */
    public boolean isDealer(){
        return this.dealer;
    }

    /** Imposta il ruolo di mazziere. */
    public void setDealer(boolean dealer){
        this.dealer=dealer;
    }
    
    /** Salva il nome visualizzato nelle stanze e durante la partita. */
    public void setName(String name){
        this.name=name;
    }

    /** Incrementa e restituisce il conteggio dei turni scaduti consecutivi. */
    public int addTimeOut(){
        return ++timeOuts;
    }

    /** Azzera il conteggio dei turni scaduti dopo un'azione valida. */
    public void resetTimeOuts(){
        this.timeOuts=0;
    }

    /** Indica se il giocatore non partecipa più attivamente alla partita. */
    public boolean isSpectator(){
        return this.spectator;
    }

    /** Aggiorna lo stato di partecipazione del giocatore. */
    public void setSpectator(boolean spectator){
        this.spectator=spectator;
    }

    /** Restituisce il nome del giocatore. */
    public String getName(){
        return this.name;
    }

    /** Perde una vita, restituendo -1 se non ne aveva più. */
    public int subLives(){
        if(this.lives==0){
            return -1;
        }
        this.lives--;
        return 0;
    }
}

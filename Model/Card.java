package Model;

/** Rappresenta una carta del mazzo, incluse le due carte speciali. */
public class Card {
    private String suit;
    private int value;
    private boolean revealed;

    /** Crea una carta con il seme/nome e il valore specificati. */
    public Card(String suit, int value){
        this.suit=suit;
        this.value=value;
    }

    /** Restituisce il seme o il nome della carta speciale. */
    public String getSuit(){
        return this.suit;
    }

    /** Restituisce il valore numerico della carta. */
    public int getValue(){
        return this.value;
    }

    /** Indica se la carta è stata rivelata pubblicamente. */
    public boolean isRevealed(){
        return this.revealed;
    }

    /** Aggiorna lo stato di visibilità della carta. */
    public void setRevealed(boolean revealed){
        this.revealed=revealed;
    }

    /** Produce una descrizione leggibile, mostrando solo il nome per le carte speciali. */
    @Override 
    public String toString(){
        if(this.value==11){
            return this.suit;
        }
        return this.value + " di " + this.suit;
    }
}

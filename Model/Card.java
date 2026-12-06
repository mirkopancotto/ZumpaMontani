package Model;

public class Card {
    private String suit;
    private int value;
    private boolean revealed;

    public Card(String suit, int value){
        this.suit=suit;
        this.value=value;
    }

    public String getSuit(){
        return this.suit;
    }

    public int getValue(){
        return this.value;
    }

    public boolean isRevealed(){
        return this.revealed;
    }

    public void setRevealed(boolean revealed){
        this.revealed=revealed;
    }

    @Override 
    public String toString(){
        if(this.value==11){
            return this.suit;
        }
        return this.value + " di " + this.suit;
    }
}

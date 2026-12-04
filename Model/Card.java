package Model;

public class Card {
    private String suit;
    private int value;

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

    @Override 
    public String toString(){
        return this.value + " di " + this.suit;
    } 
}

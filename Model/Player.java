package Model;

public class Player{
    private int ID;
    private String name;
    private String room;
    private int lives;
    private Card card;

    public Player(int ID){
        this.ID=ID;
    }

    public Player(int ID, String nome, String room){
        this.ID=ID;
        this.name=nome;
        this.room=room;
    }

    public int getID(){
        return this.ID;
    }

    public int getLives(){
        return this.lives;
    }
    
    public void setLives(int lives){
        this.lives=lives;
    }

    public void setCard(Card card){
        this.card=card;
    }
    
    public Card getCard(){
        return this.card;
    }
}
package Model;

public class Player{
    private int ID;
    private String name;
    private String room;
    private int lives;
    private Card card;
    private boolean dealer;

    //TODO add a username
    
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

    public boolean isDealer(){
        return this.dealer;
    }

    public void setDealer(boolean dealer){
        this.dealer=dealer;
    }

    public int subLives(){
        if(this.lives==0){
            return -1;
        }
        this.lives--;
        return 0;
    }
}
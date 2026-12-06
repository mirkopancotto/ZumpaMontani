package Model;

public class Player{
    private int ID;
    private String name;
    private int lives;
    private Card card;
    private boolean dealer;
    private int timeOuts;
    private boolean spectator;
    
    public Player(int ID){
        this.ID=ID;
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
    
    public void setName(String name){
        this.name=name;
    }

    public int addTimeOut(){
        return ++timeOuts;
    }

    public void resetTimeOuts(){
        this.timeOuts=0;
    }

    public boolean isSpectator(){
        return this.spectator;
    }

    public void setSpectator(boolean spectator){
        this.spectator=spectator;
    }

    public String getName(){
        return this.name;
    }

    public int subLives(){
        if(this.lives==0){
            return -1;
        }
        this.lives--;
        return 0;
    }
}
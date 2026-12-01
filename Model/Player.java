package Model;

public class Player{
    private int ID;
    private String name;
    private String room;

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

    
}
package Client;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;

public class Client {

    public static void main(String[] args) {

        try {
            Socket socket = new Socket("localhost", 5000);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            BufferedWriter out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream()));
            BufferedReader tastiera = new BufferedReader(new InputStreamReader(System.in));

            //Ricezione messaggio iniziale
            System.out.println(in.readLine());
            String messaggio;

            while (true) {
                
                System.out.print("comando: ");
                messaggio = tastiera.readLine();

                if (messaggio.equalsIgnoreCase("exit")) {
                    break;
                }

                out.write(messaggio);
                out.newLine();
                out.flush();

                String risposta = in.readLine();

                System.out.println("Server: " + risposta);
            }
            socket.close();
        } catch (IOException e) {
            System.out.println("Errore: " + e.getMessage());
        }
    }
}

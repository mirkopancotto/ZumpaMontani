package Client;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;

public class Client {
//TODO da rivedere la scelta del thread
    public static void main(String[] args) {

        try {
            Socket socket = new Socket("localhost", 5000);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            Thread ricevitore = new Thread(() -> {
                try {
                    String risposta;

                    while ((risposta = in.readLine()) != null) {
                        System.out.println("\nServer: " + risposta);
                    }
                } catch (IOException e) {
                    System.out.println("\nConnessione al server chiusa");
                }
            });

            ricevitore.setDaemon(true);
            ricevitore.start();

            BufferedWriter out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream()));
            BufferedReader tastiera = new BufferedReader(new InputStreamReader(System.in));

            //Ricezione messaggio iniziale
            while (true) {
                System.out.print("comando: ");
                String messaggio = tastiera.readLine();

                if (messaggio == null || messaggio.equalsIgnoreCase("exit")) {
                    break;
                }

                out.write(messaggio);
                out.newLine();
                out.flush();
            }
            socket.close();
        } catch (IOException e) {
            System.out.println("Errore: " + e.getMessage());
        }
    }
}

package Client;

import javax.swing.SwingUtilities;

/** Punto di ingresso dell'applicazione client con interfaccia grafica. */
public class Client {
    /** Avvia Swing sul suo thread dedicato e mostra la finestra principale. */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new ClientGUI().setVisible(true));
    }
}

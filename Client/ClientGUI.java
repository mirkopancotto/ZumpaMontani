package Client;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.Ellipse2D;
import java.io.*;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

import javax.swing.*;

import Model.Card;

/** Finestra Swing: gestisce schermate lobby/stanza/partita e scambia messaggi col server. */
public class ClientGUI extends JFrame {
    private static final String SERVER_HOST = "localhost";
    private static final int SERVER_PORT = 5000;

    /** Gestisce il passaggio tra le schermate principali. */
    private final CardLayout cardLayout = new CardLayout();
    /** Pannello che contiene tutte le viste selezionabili dal layout. */
    private final JPanel screens = new JPanel(cardLayout);
    /** Ritagli delle immagini delle carte visualizzate sul tavolo. */
    private final CardImageAtlas cardImages;
    /** Componente grafico che disegna il tavolo e le postazioni. */
    private final GameTablePanel gameTable;
    /** Ultimo stato ricevuto per i partecipanti alla partita. */
    private final List<GamePlayer> gamePlayers = new ArrayList<>();
    /** Carte mostrate temporaneamente quando viene rivelata una mano conclusa. */
    private final List<GamePlayer> handRevealPlayers = new ArrayList<>();
    /** Modello dati della lista stanze nella schermata lobby. */
    private final DefaultListModel<RoomEntry> roomModel = new DefaultListModel<>();
    /** Modello dati dei partecipanti nella schermata stanza. */
    private final DefaultListModel<String> playerModel = new DefaultListModel<>();
    /** Elenco interattivo delle stanze disponibili. */
    private final JList<RoomEntry> roomList = new JList<>(roomModel);
    /** Elenco dei giocatori presenti nella stanza corrente. */
    private final JList<String> playerList = new JList<>(playerModel);
    /** Area di testo per notifiche e messaggi della partita. */
    private final JTextArea messages = new JTextArea(5, 50);
    /** Pulsante di avvio, abilitato solo per l'host nella stanza. */
    private final JButton startButton = new JButton("Inizia partita");
    /** Comando per tentare lo scambio della carta. */
    private final JButton hitButton = new JButton("HIT");
    /** Comando per mantenere la carta e passare il turno. */
    private final JButton stayButton = new JButton("STAY");
    /** Indicazione del giocatore che deve agire. */
    private final JLabel turnStatus = new JLabel("In attesa della partita");

    /** Connessione TCP attiva con il server. */
    private volatile Socket socket;
    /** Flusso usato per inviare i comandi al server. */
    private BufferedWriter out;
    /** Indica che questo client appartiene a una stanza. */
    private boolean inRoom;
    /** Indica se l'utente corrente è host della stanza. */
    private boolean currentPlayerIsHost;
    /** Evita di avviare più thread di connessione contemporaneamente. */
    private boolean connectionAttemptInProgress;
    /** Attende che la breve animazione di rivelazione finisca prima di tornare alla stanza. */
    private boolean gameOverPending;
    /** Testo del risultato finale, mostrato durante la rivelazione conclusiva. */
    private String gameResultText;
    /** Identificativo assegnato dal server a questo client. */
    private int clientID = -1;
    /** Identificativo del giocatore che deve agire nel turno corrente. */
    private int currentPlayerID = -1;
    /** Timer Swing che nasconde le carte rivelate al termine della mano. */
    private Timer handRevealTimer;

    /** Costruisce la finestra, prepara le viste e avvia la connessione. */
    public ClientGUI() {
        super("ZumpaMontani");
        CardImageAtlas loadedAtlas = null;
        IOException atlasError = null;
        try {
            loadedAtlas = new CardImageAtlas();
        } catch (IOException e) {
            atlasError = e;
        }
        cardImages = loadedAtlas;
        gameTable = new GameTablePanel(cardImages);

        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setLayout(new BorderLayout(8, 8));

        screens.add(createLobbyScreen(), "lobby");
        screens.add(createRoomScreen(), "room");
        screens.add(createGameScreen(), "game");
        add(screens, BorderLayout.CENTER);
        add(createMessagesPanel(), BorderLayout.SOUTH);

        messages.setEditable(false);
        messages.setLineWrap(true);
        messages.setWrapStyleWord(true);
        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(null);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                closeConnection();
                dispose();
            }
        });
        if (atlasError != null) {
            appendMessage("Immagini delle carte non caricate: " + atlasError.getMessage());
        }
        connect();
    }

    /** Crea la schermata iniziale con l'elenco delle stanze e i comandi di lobby. */
    private JPanel createLobbyScreen() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        panel.add(new JLabel("Stanze disponibili — selezionane una per entrare"), BorderLayout.NORTH);

        roomList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        roomList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                RoomEntry selected = roomList.getSelectedValue();
                if (selected != null) {
                    joinRoom(selected);
                    roomList.clearSelection();
                }
            }
        });
        panel.add(new JScrollPane(roomList), BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton refreshButton = new JButton("Aggiorna elenco");
        refreshButton.addActionListener(e -> refreshRooms());
        JButton createButton = new JButton("Crea stanza");
        createButton.addActionListener(e -> createRoom());
        buttons.add(refreshButton);
        buttons.add(createButton);
        panel.add(buttons, BorderLayout.SOUTH);
        return panel;
    }

    /** Crea la schermata che mostra i partecipanti e i comandi della stanza. */
    private JPanel createRoomScreen() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        panel.add(new JLabel("Giocatori nella stanza"), BorderLayout.NORTH);
        panel.add(new JScrollPane(playerList), BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        startButton.setEnabled(false);
        startButton.addActionListener(e -> send("START_GAME"));
        JButton leaveButton = new JButton("Esci dalla stanza");
        leaveButton.addActionListener(e -> send("EXIT_ROOM"));
        buttons.add(leaveButton);
        buttons.add(startButton);
        panel.add(buttons, BorderLayout.SOUTH);
        return panel;
    }

    /** Crea la schermata di gioco con tavolo, stato del turno e pulsanti azione. */
    private JPanel createGameScreen() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        panel.add(gameTable, BorderLayout.CENTER);

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.CENTER, 18, 5));
        hitButton.setEnabled(false);
        stayButton.setEnabled(false);
        hitButton.addActionListener(e -> {
            hitButton.setEnabled(false);
            stayButton.setEnabled(false);
            send("HIT");
        });
        stayButton.addActionListener(e -> {
            hitButton.setEnabled(false);
            stayButton.setEnabled(false);
            send("STAY");
        });
        controls.add(turnStatus);
        controls.add(hitButton);
        controls.add(stayButton);
        panel.add(controls, BorderLayout.SOUTH);
        return panel;
    }

    /** Crea il riquadro inferiore dedicato ai messaggi. */
    private JScrollPane createMessagesPanel() {
        JScrollPane pane = new JScrollPane(messages);
        pane.setBorder(BorderFactory.createTitledBorder("Messaggi"));
        return pane;
    }

    /** Apre il socket in background e inoltra ogni riga ricevuta al thread Swing. */
    private void connect() {
        if (connectionAttemptInProgress || (socket != null && !socket.isClosed())) {
            return;
        }
        connectionAttemptInProgress = true;
        Thread connectionThread = new Thread(() -> {
            try {
                Socket newSocket = new Socket(SERVER_HOST, SERVER_PORT);
                BufferedReader in = new BufferedReader(new InputStreamReader(newSocket.getInputStream()));
                BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(newSocket.getOutputStream()));
                socket = newSocket;
                out = writer;
                SwingUtilities.invokeLater(() -> refreshRooms());

                String line;
                while ((line = in.readLine()) != null) {
                    String message = line;
                    SwingUtilities.invokeLater(() -> handleServerMessage(message));
                }
                showMessage("Connessione al server chiusa.");
            } catch (IOException e) {
                showMessage("Connessione non riuscita: " + e.getMessage());
            } finally {
                closeConnection();
                connectionAttemptInProgress = false;
            }
        }, "client-gui-connection");
        connectionThread.setDaemon(true);
        connectionThread.start();
    }

    /** Interpreta i messaggi del protocollo e aggiorna la schermata appropriata. */
    private void handleServerMessage(String message) {
        //assegnazione ID al client
        if (message.startsWith("CLIENT_ID;")) {
            try {
                clientID = Integer.parseInt(message.substring("CLIENT_ID;".length()));
            } catch (NumberFormatException e) {
                appendMessage("ID client non valido.");
            }
          //inizio elenco stanze
        } else if (message.equals("ROOMS_BEGIN")) {
            roomModel.clear();
          //inizio elenco players
        } else if (message.equals("ROOM_PLAYERS_BEGIN")) {
            playerModel.clear();
            currentPlayerIsHost = false;
            startButton.setEnabled(false);
          //informazioni della stanza
        } else if (message.startsWith("ROOM;")) {
            String[] parts = message.split(";", 6);
            if (parts.length == 6) {
                try {
                    roomModel.addElement(new RoomEntry(
                            Integer.parseInt(parts[1]), parts[2], Integer.parseInt(parts[3]),
                            Integer.parseInt(parts[4]), Boolean.parseBoolean(parts[5])));
                } catch (NumberFormatException e) {
                    appendMessage("Risposta stanza non valida: " + message);
                }
            }
          //informazioni di un player
        } else if (message.startsWith("ROOM_PLAYER;")) {
            String[] parts = message.split(";", 4);
            if (parts.length == 4) {
                String playerName = parts[1];
                // Segnala visivamente quale giocatore ospita la stanza.
                if(Boolean.parseBoolean(parts[2])){
                    playerName += " (host)";
                }
                playerModel.addElement(playerName);
                if (Boolean.parseBoolean(parts[3])) {
                    currentPlayerIsHost = Boolean.parseBoolean(parts[2]);
                    startButton.setEnabled(currentPlayerIsHost);
                }
            }
          //fine elenco stanze
        } else if (message.equals("ROOMS_END")) {
            if (roomModel.isEmpty()) {
                roomModel.addElement(RoomEntry.empty());
            }
          //fine elenco players
        } else if (message.equals("ROOM_PLAYERS_END")) {
            if (playerModel.isEmpty()) {
                playerModel.addElement("Nessun giocatore nella stanza");
            }
          //flag ingresso in una stanza
        } else if (message.equals("ROOM_JOINED")) {
            inRoom = true;
            currentPlayerIsHost = false;
            playerModel.clear();
            startButton.setEnabled(false);
            cardLayout.show(screens, "room");
          //flag variazione della stanza corrente
        } else if (message.equals("ROOM_UPDATED")) {
            if (inRoom) {
                playerModel.clear();
                currentPlayerIsHost = false;
                startButton.setEnabled(false);
                //richiesta player della stanza corrente
                send("GET_ROOM_PLAYERS");
            }
          //stanza abbandonata o chiusa
        } else if (message.equals("ROOM_LEFT") || message.equals("ROOM_CLOSED")) {
            inRoom = false;
            currentPlayerIsHost = false;
            playerModel.clear();
            startButton.setEnabled(false);
            cardLayout.show(screens, "lobby");
            refreshRooms();
          //flag variazione delle stanze
        } else if (message.equals("ROOMS_UPDATED")) {
            if (!inRoom) {
                refreshRooms();
            }
          //flag inizio partita
        } else if (message.equals("GAME_STARTED")) {
            startButton.setEnabled(false);
            gamePlayers.clear();
            handRevealPlayers.clear();
            gameResultText = null;
            gameTable.setGamePlayers(gamePlayers, -1);
            turnStatus.setText("Partita iniziata");
            cardLayout.show(screens, "game");
            appendMessage("La partita è iniziata.");
          //inizio elenco informazioni stato partita e giocatore di turno
        } else if (message.startsWith("GAME_STATE_BEGIN;")) {
            try {
                currentPlayerID = Integer.parseInt(message.substring("GAME_STATE_BEGIN;".length()));
                gamePlayers.clear();
            } catch (NumberFormatException e) {
                appendMessage("Stato della partita non valido.");
            }
          //dati di un giocatore in partita
        } else if (message.startsWith("GAME_PLAYER;")) {
            String[] parts = message.split(";", 8);
            if (parts.length == 8) {
                try {
                    gamePlayers.add(new GamePlayer(Integer.parseInt(parts[1]), parts[2],
                            Integer.parseInt(parts[3]), Boolean.parseBoolean(parts[4]),
                            Boolean.parseBoolean(parts[5]), parts[6], Integer.parseInt(parts[7])));
                } catch (NumberFormatException e) {
                    appendMessage("Dati giocatore non validi: " + message);
                }
            }
          //inizio elenco carte da rivelare
        } else if (message.equals("HAND_REVEAL_BEGIN")) {
            handRevealPlayers.clear();
          //giocatore e carta rivelata
        } else if (message.startsWith("HAND_CARD;")) {
            String[] parts = message.split(";", 7);
            if (parts.length == 7) {
                try {
                    handRevealPlayers.add(new GamePlayer(Integer.parseInt(parts[1]), parts[2],
                            Integer.parseInt(parts[3]), Boolean.parseBoolean(parts[4]),
                            true, parts[5], Integer.parseInt(parts[6])));
                } catch (NumberFormatException e) {
                    appendMessage("Carta rivelata non valida: " + message);
                }
            }
          //fine elenco carte da rivelare
        } else if (message.equals("HAND_REVEAL_END")) {
            gameTable.showHandReveal(handRevealPlayers);
            if (handRevealTimer != null) {
                handRevealTimer.stop();
            }
            handRevealTimer = new Timer(3000, e -> {
                gameTable.clearHandReveal();
                if (gameOverPending) {
                    returnToRoom();
                }
            });
            handRevealTimer.setRepeats(false);
            handRevealTimer.start();
          //flag fine partita
        } else if (message.equals("GAME_OVER")) {
            hitButton.setEnabled(false);
            stayButton.setEnabled(false);
            gameOverPending = true;
            if (handRevealTimer == null || !handRevealTimer.isRunning()) {
                returnToRoom();
            }
          //fine elenco informazioni stato partita
        } else if (message.equals("GAME_STATE_END")) {
            gameTable.setGamePlayers(gamePlayers, currentPlayerID);
            GamePlayer current = findGamePlayer(currentPlayerID);
            boolean myTurn = currentPlayerID >= 0 && currentPlayerID == clientID;
            // Dopo GAME_OVER conserva il risultato invece di sovrascriverlo con lo stato senza turno.
            if (gameOverPending && gameResultText != null) {
                turnStatus.setText(gameResultText);
            } else if(myTurn){
                turnStatus.setText("È il tuo turno");
            }else if(current == null){
                turnStatus.setText("Mano terminata");
            }else{
                turnStatus.setText("Turno di " + current.name);
            }
            hitButton.setEnabled(myTurn);
            stayButton.setEnabled(myTurn);
        } else if (message.startsWith("Game ended - The winner is ")) {
            gameResultText = "Vincitore: " + message.substring("Game ended - The winner is ".length()).trim();
            turnStatus.setText(gameResultText);
        } else if (message.equals("Game ended without a winner")) {
            gameResultText = "Partita terminata senza vincitore";
            turnStatus.setText(gameResultText);
        } else {
            appendMessage(message);
        }
    }

    /** Cerca nei dati correnti il giocatore con l'identificativo specificato. */
    private GamePlayer findGamePlayer(int id) {
        for (GamePlayer player : gamePlayers) {
            if (player.id == id) {
                return player;
            }
        }
        return null;
    }

    /** Ripristina la schermata della stanza dopo la conclusione della partita. */
    private void returnToRoom() {
        gameOverPending = false;
        turnStatus.setText("Partita terminata");
        startButton.setEnabled(currentPlayerIsHost);
        cardLayout.show(screens, "room");
        appendMessage("Partita conclusa. Ritorno alla stanza.");
    }

    /** Richiede al server una nuova lista delle stanze disponibili. */
    private void refreshRooms() {
        if (inRoom) {
            return;
        }
        roomModel.clear();
        send("GET_ROOMS");
    }

    /** Chiede il nome e invia al server la richiesta di ingresso nella stanza selezionata. */
    private void joinRoom(RoomEntry room) {
        if (room.isPlaceholder()) {
            return;
        }
        if (room.isStarted() || room.getPlayers() >= room.getMaxPlayers()){
            showMessage("Questa stanza non è più disponibile.");
            refreshRooms();
            return;
        }
        String name = askName();
        if (name != null) {
            send("JOIN_ROOM;" + room.getHostID() + ";" + cleanName(name));
        }
    }

    /** Mostra il modulo per nome, capienza e vite, quindi invia la richiesta di creazione. */
    private void createRoom() {
        JTextField nameField = new JTextField(14);
        JSpinner maxPlayers = new JSpinner(new SpinnerNumberModel(5, 2, 30, 1));
        JSpinner initialLives = new JSpinner(new SpinnerNumberModel(3, 1, 5, 1));
        JPanel form = new JPanel(new java.awt.GridLayout(0, 2, 6, 6));
        form.add(new JLabel("Nome giocatore:"));
        form.add(nameField);
        form.add(new JLabel("Numero massimo giocatori:"));
        form.add(maxPlayers);
        form.add(new JLabel("Vite iniziali:"));
        form.add(initialLives);

        int answer = JOptionPane.showConfirmDialog(this, form, "Crea una stanza pubblica",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (answer == JOptionPane.OK_OPTION) {
            String name = cleanName(nameField.getText());
            if (name.isEmpty()) {
                showMessage("Inserisci un nome giocatore.");
                return;
            }
            send("CREATE_ROOM;" + maxPlayers.getValue() + ";" + initialLives.getValue() + ";" + name);
        }
    }

    /** Richiede e valida il nome da usare quando si entra in una stanza. */
    private String askName() {
        JTextField nameField = new JTextField(14);
        int answer = JOptionPane.showConfirmDialog(this, nameField, "Inserisci il tuo nome",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (answer != JOptionPane.OK_OPTION) {
            return null;
        }
        String name = cleanName(nameField.getText());
        if (name.isEmpty()) {
            showMessage("Inserisci un nome giocatore.");
            return null;
        }
        return name;
    }

    /** Rimuove spazi esterni e il separatore riservato dal protocollo. */
    private String cleanName(String name) {
        return name.trim().replace(';', ' ');
    }

    /** Scrive un comando completo sul socket, proteggendo l'accesso concorrente al flusso. */
    private synchronized void send(String command) {
        if (out == null || socket == null || socket.isClosed()) {
            showMessage("Non sei connesso al server.");
            return;
        }
        try {
            out.write(command);
            out.newLine();
            out.flush();
        } catch (IOException e) {
            showMessage("Invio non riuscito: " + e.getMessage());
        }
    }

    /** Aggiunge un messaggio all'area di testo e porta la vista in fondo. */
    private void appendMessage(String message) {
        messages.append(message + "\n");
        messages.setCaretPosition(messages.getDocument().getLength());
    }

    /** Pianifica la visualizzazione del messaggio sul thread grafico di Swing. */
    private void showMessage(String message) {
        SwingUtilities.invokeLater(() -> appendMessage(message));
    }

    /** Chiude il socket e azzera i riferimenti ai flussi. */
    private synchronized void closeConnection() {
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException e) {
            showMessage("Errore durante la chiusura della connessione.");
        } finally {
            socket = null;
            out = null;
        }
    }

    /** Rappresentazione dei dati di una stanza restituita dal server. */
    private static class RoomEntry {
        /** ID dell'host, usato dal comando di ingresso. */
        private final int hostID;
        /** Nome dell'host mostrato nella lista. */
        private final String host;
        /** Numero attuale di partecipanti. */
        private final int players;
        /** Capienza massima della stanza. */
        private final int maxPlayers;
        /** Indica se la partita è già iniziata. */
        private final boolean started;
        /** Distingue la riga informativa da una stanza selezionabile. */
        private final boolean placeholder;

        /** Crea una voce che descrive una stanza reale. */
        private RoomEntry(int hostID, String host, int players, int maxPlayers, boolean started) {
            this.hostID = hostID;
            this.host = host;
            this.players = players;
            this.maxPlayers = maxPlayers;
            this.started = started;
            this.placeholder = false;
        }

        /** Crea la voce non selezionabile mostrata quando non ci sono stanze. */
        private RoomEntry() {
            this.hostID = -1;
            this.host = "Nessuna stanza disponibile";
            this.players = 0;
            this.maxPlayers = 0;
            this.started = false;
            this.placeholder = true;
        }

        /** Restituisce la voce informativa vuota per la lista. */
        static RoomEntry empty() {
            return new RoomEntry();
        }

        /** Restituisce l'ID dell'host della stanza. */
        int getHostID() { return hostID; }
        /** Restituisce il numero di partecipanti attuali. */
        int getPlayers() { return players; }
        /** Restituisce la capienza massima della stanza. */
        int getMaxPlayers() { return maxPlayers; }
        /** Indica se la partita è iniziata. */
        boolean isStarted() { return started; }
        /** Indica se la voce è solo un messaggio informativo. */
        boolean isPlaceholder() { return placeholder; }

        /** Formatta la voce della stanza come testo leggibile nella lista Swing. */
        @Override
        public String toString() {
            if (placeholder) {
                return host;
            }
            String state = "";
            // Mostra prima lo stato di partita; altrimenti segnala se la stanza è piena.
            if(started){
                state = " — partita iniziata";
            }else if(players >= maxPlayers){
                state = " — piena";
            }
            return host + " — " + players + "/" + maxPlayers + " giocatori" + state;
        }
    }

    /** Copia dei dati di un partecipante usata per disegnare la schermata di gioco. */
    private static class GamePlayer {
        /** ID usato per distinguere il giocatore e la sua postazione. */
        private final int id;
        /** Nome visibile sotto la postazione. */
        private final String name;
        /** Vite visualizzate accanto alla carta. */
        private final int lives;
        /** Indica se il partecipante è il mazziere. */
        private final boolean dealer;
        /** Indica se la carta è visibile agli altri client. */
        private final boolean faceUp;
        /** Seme o nome della carta speciale, se visibile. */
        private final String suit;
        /** Valore della carta, se visibile. */
        private final int value;

        /** Crea la fotografia dello stato di un giocatore ricevuta dal server. */
        private GamePlayer(int id, String name, int lives, boolean dealer,
                boolean faceUp, String suit, int value) {
            this.id = id;
            this.name = name;
            this.lives = lives;
            this.dealer = dealer;
            this.faceUp = faceUp;
            this.suit = suit;
            this.value = value;
        }
    }

    /** Pannello che disegna il tavolo ellittico e dispone i giocatori attorno ad esso. */
    private static class GameTablePanel extends JPanel {
        /** Larghezza fissa della scheda di ciascun giocatore. */
        private static final int SEAT_WIDTH = 150;
        /** Altezza fissa della scheda di ciascun giocatore. */
        private static final int SEAT_HEIGHT = 155;
        /** Risorse grafiche per i volti e i dorsi delle carte. */
        private final CardImageAtlas cardImages;
        /** Dati correnti mostrati attorno al tavolo. */
        private List<GamePlayer> players = new ArrayList<>();
        /** Carte mostrate temporaneamente durante la rivelazione di fine mano. */
        private List<GamePlayer> handReveal = new ArrayList<>();
        /** ID del giocatore il cui turno è in corso. */
        private int currentPlayerID = -1;

        /** Imposta il disegno assoluto e le dimensioni preferite del tavolo. */
        GameTablePanel(CardImageAtlas cardImages) {
            this.cardImages = cardImages;
            setLayout(null);
            setPreferredSize(new Dimension(850, 530));
            setOpaque(true);
            setBackground(new Color(38, 42, 43));
        }

        /** Aggiorna i dati dei giocatori e ricostruisce le postazioni visive. */
        void setGamePlayers(List<GamePlayer> players, int currentPlayerID) {
            this.players = new ArrayList<>(players);
            this.currentPlayerID = currentPlayerID;
            rebuildSeats();
        }

        /** Mostra temporaneamente le carte rivelate alla fine della mano. */
        void showHandReveal(List<GamePlayer> revealedPlayers) {
            this.handReveal = new ArrayList<>(revealedPlayers);
            rebuildSeats();
        }

        /** Rimuove la rivelazione temporanea e ripristina le informazioni correnti. */
        void clearHandReveal() {
            handReveal.clear();
            rebuildSeats();
        }

        /** Ricrea ogni postazione con nome, ruolo, vite e carta appropriata. */
        private void rebuildSeats() {
            removeAll();
            for (GamePlayer player : players) {
                GamePlayer revealed = find(handReveal, player.id);
                boolean faceUp = player.faceUp;
                String suit = player.suit;
                int value = player.value;
                // La rivelazione temporanea di fine mano prevale sullo stato corrente.
                if(revealed != null){
                    faceUp = true;
                    suit = revealed.suit;
                    value = revealed.value;
                }

                JPanel seat = new JPanel(new BorderLayout(2, 2));
                seat.setOpaque(true);
                seat.setBackground(new Color(27, 55, 42));
                boolean active = player.id == currentPlayerID;
                Color highlight = new Color(190, 200, 190);
                int borderWidth = 1;
                // Il giallo evidenzia il giocatore che deve agire.
                if(active){
                    highlight = Color.YELLOW;
                    borderWidth = 3;
                }
                seat.setBorder(BorderFactory.createLineBorder(highlight, borderWidth));

                String name = player.name;
                // Il ruolo del dealer appare accanto al nome.
                if(player.dealer){
                    name += " (dealer)";
                }
                JLabel nameLabel = new JLabel(name, JLabel.CENTER);
                if(active){
                    nameLabel.setForeground(Color.YELLOW);
                }else{
                    nameLabel.setForeground(Color.WHITE);
                }
                JLabel cardLabel = new JLabel();
                cardLabel.setHorizontalAlignment(JLabel.CENTER);
                cardLabel.setVerticalAlignment(JLabel.CENTER);
                if (cardImages != null) {
                    try {
                        BufferedImage image;
                        // Le carte coperte usano il dorso; le altre mostrano il volto ritagliato.
                        if(faceUp && value > 0 && !suit.isEmpty()){
                            image = cardImages.getFace(new Card(suit, value));
                        }else{
                            image = cardImages.getBack();
                        }
                        //riadatta la scala dell'immagine e la imposta come icona del label
                        cardLabel.setIcon(new ImageIcon(image.getScaledInstance(62, 108, Image.SCALE_SMOOTH)));
                    } catch (IllegalArgumentException e) {
                        cardLabel.setText("Carta");
                        cardLabel.setForeground(Color.WHITE);
                    }
                } else {
                    cardLabel.setText("Carta");
                    cardLabel.setForeground(Color.WHITE);
                }
                JLabel livesLabel = new JLabel("Vite: " + player.lives, JLabel.CENTER);
                livesLabel.setForeground(Color.WHITE);
                seat.add(nameLabel, BorderLayout.NORTH);
                seat.add(cardLabel, BorderLayout.CENTER);
                seat.add(livesLabel, BorderLayout.SOUTH);
                //aggiunge la postazione al gameTablePanel
                add(seat);
            }
            revalidate();
            repaint();
        }

        /** Cerca un giocatore in un elenco usando il suo ID. */
        private GamePlayer find(List<GamePlayer> source, int id) {
            for (GamePlayer player : source) {
                if (player.id == id) {
                    return player;
                }
            }
            return null;
        }

        @Override
        /** Disegna il piano verde del tavolo dietro alle schede dei partecipanti. */
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int tableWidth = (int) (getWidth() * 0.62);
            int tableHeight = (int) (getHeight() * 0.54);
            int x = (getWidth() - tableWidth) / 2;
            int y = (getHeight() - tableHeight) / 2;
            g2.setColor(new Color(34, 125, 68));
            g2.fill(new Ellipse2D.Double(x, y, tableWidth, tableHeight));
            g2.setColor(new Color(20, 75, 43));
            g2.draw(new Ellipse2D.Double(x, y, tableWidth, tableHeight));
            g2.dispose();
        }

        @Override
        /** Distribuisce le schede in modo uniforme lungo un'ellisse. */
        public void doLayout() {
            int count = getComponentCount();
            if (count == 0) {
                return;
            }
            double centerX = getWidth() / 2.0;
            double centerY = getHeight() / 2.0;
            double radiusX = Math.max(0, getWidth() / 2.0 - SEAT_WIDTH / 2.0 - 8);
            double radiusY = Math.max(0, getHeight() / 2.0 - SEAT_HEIGHT / 2.0 - 8);
            for (int i = 0; i < count; i++) {
                double angle = -Math.PI / 2 + (2 * Math.PI * i / count);
                int x = (int) Math.round(centerX + radiusX * Math.cos(angle) - SEAT_WIDTH / 2.0);
                int y = (int) Math.round(centerY + radiusY * Math.sin(angle) - SEAT_HEIGHT / 2.0);
                getComponent(i).setBounds(x, y, SEAT_WIDTH, SEAT_HEIGHT);
            }
        }
    }

    /** Punto di ingresso alternativo per avviare direttamente la finestra client. */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new ClientGUI().setVisible(true));
    }
}

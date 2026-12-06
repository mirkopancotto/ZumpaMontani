package Client;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.Ellipse2D;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.ImageIcon;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import Model.Card;

public class ClientGUI extends JFrame {
    private static final String SERVER_HOST = "localhost";
    private static final int SERVER_PORT = 5000;

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel screens = new JPanel(cardLayout);
    private final CardImageAtlas cardImages;
    private final GameTablePanel gameTable;
    private final List<GamePlayer> gamePlayers = new ArrayList<>();
    private final List<GamePlayer> handRevealPlayers = new ArrayList<>();
    private final DefaultListModel<RoomEntry> roomModel = new DefaultListModel<>();
    private final DefaultListModel<String> playerModel = new DefaultListModel<>();
    private final JList<RoomEntry> roomList = new JList<>(roomModel);
    private final JList<String> playerList = new JList<>(playerModel);
    private final JTextArea messages = new JTextArea(5, 50);
    private final JLabel connectionStatus = new JLabel("Connessione in corso...");
    private final JButton startButton = new JButton("Inizia partita");
    private final JButton hitButton = new JButton("HIT");
    private final JButton stayButton = new JButton("STAY");
    private final JLabel turnStatus = new JLabel("In attesa della partita");

    private volatile Socket socket;
    private BufferedWriter out;
    private boolean inRoom;
    private boolean currentPlayerIsHost;
    private boolean connectionAttemptInProgress;
    private boolean gameOverPending;
    private int clientID = -1;
    private int currentPlayerID = -1;
    private Timer handRevealTimer;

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
        add(connectionStatus, BorderLayout.NORTH);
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

    private JScrollPane createMessagesPanel() {
        JScrollPane pane = new JScrollPane(messages);
        pane.setBorder(BorderFactory.createTitledBorder("Messaggi"));
        return pane;
    }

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
                SwingUtilities.invokeLater(() -> {
                    connectionStatus.setText("Connesso al server");
                    refreshRooms();
                });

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
                SwingUtilities.invokeLater(() -> connectionStatus.setText("Disconnesso"));
            }
        }, "client-gui-connection");
        connectionThread.setDaemon(true);
        connectionThread.start();
    }

    private void handleServerMessage(String message) {
        if (message.startsWith("CLIENT_ID;")) {
            try {
                clientID = Integer.parseInt(message.substring("CLIENT_ID;".length()));
            } catch (NumberFormatException e) {
                appendMessage("ID client non valido.");
            }
        } else if (message.equals("ROOMS_BEGIN")) {
            roomModel.clear();
        } else if (message.equals("ROOM_PLAYERS_BEGIN")) {
            playerModel.clear();
            currentPlayerIsHost = false;
            startButton.setEnabled(false);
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
        } else if (message.startsWith("ROOM_PLAYER;")) {
            String[] parts = message.split(";", 4);
            if (parts.length == 4) {
                playerModel.addElement(parts[1] + (Boolean.parseBoolean(parts[2]) ? " (host)" : ""));
                if (Boolean.parseBoolean(parts[3])) {
                    currentPlayerIsHost = Boolean.parseBoolean(parts[2]);
                    startButton.setEnabled(currentPlayerIsHost);
                }
            }
        } else if (message.equals("ROOMS_END")) {
            if (roomModel.isEmpty()) {
                roomModel.addElement(RoomEntry.empty());
            }
        } else if (message.equals("ROOM_PLAYERS_END")) {
            if (playerModel.isEmpty()) {
                playerModel.addElement("Nessun giocatore nella stanza");
            }
        } else if (message.equals("ROOM_JOINED")) {
            inRoom = true;
            currentPlayerIsHost = false;
            playerModel.clear();
            startButton.setEnabled(false);
            cardLayout.show(screens, "room");
        } else if (message.equals("ROOM_UPDATED")) {
            if (inRoom) {
                playerModel.clear();
                currentPlayerIsHost = false;
                startButton.setEnabled(false);
                send("GET_ROOM_PLAYERS");
            }
        } else if (message.equals("ROOM_LEFT") || message.equals("ROOM_CLOSED")) {
            inRoom = false;
            currentPlayerIsHost = false;
            playerModel.clear();
            startButton.setEnabled(false);
            cardLayout.show(screens, "lobby");
            refreshRooms();
        } else if (message.equals("ROOMS_UPDATED")) {
            if (!inRoom) {
                refreshRooms();
            }
        } else if (message.equals("GAME_STARTED")) {
            startButton.setEnabled(false);
            gamePlayers.clear();
            handRevealPlayers.clear();
            gameTable.setGamePlayers(gamePlayers, -1);
            turnStatus.setText("Partita iniziata");
            cardLayout.show(screens, "game");
            appendMessage("La partita è iniziata.");
        } else if (message.startsWith("GAME_STATE_BEGIN;")) {
            try {
                currentPlayerID = Integer.parseInt(message.substring("GAME_STATE_BEGIN;".length()));
                gamePlayers.clear();
            } catch (NumberFormatException e) {
                appendMessage("Stato della partita non valido.");
            }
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
        } else if (message.equals("HAND_REVEAL_BEGIN")) {
            handRevealPlayers.clear();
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
        } else if (message.equals("GAME_OVER")) {
            hitButton.setEnabled(false);
            stayButton.setEnabled(false);
            gameOverPending = true;
            if (handRevealTimer == null || !handRevealTimer.isRunning()) {
                returnToRoom();
            }
        } else if (message.equals("GAME_STATE_END")) {
            gameTable.setGamePlayers(gamePlayers, currentPlayerID);
            GamePlayer current = findGamePlayer(currentPlayerID);
            boolean myTurn = currentPlayerID >= 0 && currentPlayerID == clientID;
            turnStatus.setText(myTurn ? "È il tuo turno" :
                    current == null ? "Mano terminata" : "Turno di " + current.name);
            hitButton.setEnabled(myTurn);
            stayButton.setEnabled(myTurn);
        } else {
            appendMessage(message);
        }
    }

    private GamePlayer findGamePlayer(int id) {
        for (GamePlayer player : gamePlayers) {
            if (player.id == id) {
                return player;
            }
        }
        return null;
    }

    private void returnToRoom() {
        gameOverPending = false;
        turnStatus.setText("Partita terminata");
        startButton.setEnabled(currentPlayerIsHost);
        cardLayout.show(screens, "room");
        appendMessage("Partita conclusa. Ritorno alla stanza.");
    }

    private void refreshRooms() {
        if (inRoom) {
            return;
        }
        roomModel.clear();
        send("GET_ROOMS");
    }

    private void joinRoom(RoomEntry room) {
        if (room.isPlaceholder()) {
            return;
        }
        if (room.isStarted() || room.getPlayers() >= room.getMaxPlayers()) {
            showMessage("Questa stanza non è più disponibile.");
            refreshRooms();
            return;
        }
        String name = askName();
        if (name != null) {
            send("JOIN_ROOM;" + room.getHostID() + ";" + cleanName(name));
        }
    }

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

    private String cleanName(String name) {
        return name.trim().replace(';', ' ');
    }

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

    private void appendMessage(String message) {
        messages.append(message + "\n");
        messages.setCaretPosition(messages.getDocument().getLength());
    }

    private void showMessage(String message) {
        SwingUtilities.invokeLater(() -> appendMessage(message));
    }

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

    private static class RoomEntry {
        private final int hostID;
        private final String host;
        private final int players;
        private final int maxPlayers;
        private final boolean started;
        private final boolean placeholder;

        private RoomEntry(int hostID, String host, int players, int maxPlayers, boolean started) {
            this.hostID = hostID;
            this.host = host;
            this.players = players;
            this.maxPlayers = maxPlayers;
            this.started = started;
            this.placeholder = false;
        }

        private RoomEntry() {
            this.hostID = -1;
            this.host = "Nessuna stanza disponibile";
            this.players = 0;
            this.maxPlayers = 0;
            this.started = false;
            this.placeholder = true;
        }

        static RoomEntry empty() {
            return new RoomEntry();
        }

        int getHostID() { return hostID; }
        int getPlayers() { return players; }
        int getMaxPlayers() { return maxPlayers; }
        boolean isStarted() { return started; }
        boolean isPlaceholder() { return placeholder; }

        @Override
        public String toString() {
            if (placeholder) {
                return host;
            }
            String state = started ? " — partita iniziata" :
                    (players >= maxPlayers ? " — piena" : "");
            return host + " — " + players + "/" + maxPlayers + " giocatori" + state;
        }
    }

    private static class GamePlayer {
        private final int id;
        private final String name;
        private final int lives;
        private final boolean dealer;
        private final boolean faceUp;
        private final String suit;
        private final int value;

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

    private static class GameTablePanel extends JPanel {
        private static final int SEAT_WIDTH = 150;
        private static final int SEAT_HEIGHT = 155;
        private final CardImageAtlas cardImages;
        private List<GamePlayer> players = new ArrayList<>();
        private List<GamePlayer> handReveal = new ArrayList<>();
        private int currentPlayerID = -1;

        GameTablePanel(CardImageAtlas cardImages) {
            this.cardImages = cardImages;
            setLayout(null);
            setPreferredSize(new Dimension(850, 530));
            setOpaque(true);
            setBackground(new Color(38, 42, 43));
        }

        void setGamePlayers(List<GamePlayer> players, int currentPlayerID) {
            this.players = new ArrayList<>(players);
            this.currentPlayerID = currentPlayerID;
            rebuildSeats();
        }

        void showHandReveal(List<GamePlayer> revealedPlayers) {
            this.handReveal = new ArrayList<>(revealedPlayers);
            rebuildSeats();
        }

        void clearHandReveal() {
            handReveal.clear();
            rebuildSeats();
        }

        private void rebuildSeats() {
            removeAll();
            for (GamePlayer player : players) {
                GamePlayer revealed = find(handReveal, player.id);
                boolean faceUp = revealed != null || player.faceUp;
                String suit = revealed != null ? revealed.suit : player.suit;
                int value = revealed != null ? revealed.value : player.value;

                JPanel seat = new JPanel(new BorderLayout(2, 2));
                seat.setOpaque(true);
                seat.setBackground(new Color(27, 55, 42));
                boolean active = player.id == currentPlayerID;
                Color highlight = active ? Color.YELLOW : new Color(190, 200, 190);
                seat.setBorder(BorderFactory.createLineBorder(highlight, active ? 3 : 1));

                String name = player.name + (player.dealer ? " (dealer)" : "");
                JLabel nameLabel = new JLabel(name, JLabel.CENTER);
                nameLabel.setForeground(active ? Color.YELLOW : Color.WHITE);
                JLabel cardLabel = new JLabel();
                cardLabel.setHorizontalAlignment(JLabel.CENTER);
                cardLabel.setVerticalAlignment(JLabel.CENTER);
                if (cardImages != null) {
                    try {
                        java.awt.image.BufferedImage image = faceUp && value > 0 && !suit.isEmpty()
                                ? cardImages.getFace(new Card(suit, value))
                                : cardImages.getBack();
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
                add(seat);
            }
            revalidate();
            repaint();
        }

        private GamePlayer find(List<GamePlayer> source, int id) {
            for (GamePlayer player : source) {
                if (player.id == id) {
                    return player;
                }
            }
            return null;
        }

        @Override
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

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new ClientGUI().setVisible(true));
    }
}

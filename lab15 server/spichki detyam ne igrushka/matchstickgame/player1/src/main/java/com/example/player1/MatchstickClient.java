package com.example;

import com.fasterxml.jackson.databind.ObjectMapper;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Stage;

import java.io.*;
import java.net.Socket;

public class MatchstickClient extends Application {

    // Элементы интерфейса
    private Label titleLabel;
    private Label matchesLabel;
    private Label statusLabel;
    private Label playerInfoLabel;
    private Button[] matchButtons;
    private Button connectButton;
    private VBox buttonBox;
    private TextArea logArea;

    // Сетевое подключение
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private volatile boolean connected = false;

    // Игровые данные
    private int playerId = 0;
    private int remainingMatches = 37;
    private int currentPlayer = 0;
    private boolean gameOver = false;
    private String winner = "";
    private int maxTake = 5;

    private final ObjectMapper mapper = new ObjectMapper();

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage primaryStage) {
        primaryStage.setTitle("Игра '37 спичек'");

        // Создаем элементы интерфейса
        titleLabel = new Label("37 СПИЧЕК");
        titleLabel.setFont(Font.font("Arial", FontWeight.BOLD, 28));
        titleLabel.setTextFill(Color.DARKRED);

        matchesLabel = new Label("Осталось спичек: 37");
        matchesLabel.setFont(Font.font("Arial", FontWeight.BOLD, 20));

        statusLabel = new Label("Подключитесь к серверу");
        statusLabel.setFont(Font.font("Arial", 16));

        playerInfoLabel = new Label("");
        playerInfoLabel.setFont(Font.font("Arial", FontWeight.BOLD, 18));

        // Кнопки для взятия спичек (1-5)
        matchButtons = new Button[5];
        buttonBox = new VBox(10);
        buttonBox.setAlignment(Pos.CENTER);

        for (int i = 0; i < 5; i++) {
            final int matches = i + 1;
            matchButtons[i] = new Button("Взять " + matches + " спичек");
            matchButtons[i].setPrefWidth(250);
            matchButtons[i].setPrefHeight(40);
            matchButtons[i].setFont(Font.font("Arial", FontWeight.BOLD, 14));
            matchButtons[i].setDisable(true);
            matchButtons[i].setOnAction(e -> takeMatches(matches));
            buttonBox.getChildren().add(matchButtons[i]);
        }

        connectButton = new Button("Подключиться к серверу");
        connectButton.setOnAction(e -> connectToServer());
        connectButton.setPrefWidth(250);
        connectButton.setPrefHeight(40);
        connectButton.setFont(Font.font("Arial", FontWeight.BOLD, 14));
        connectButton.setStyle("-fx-background-color: #4CAF50; -fx-text-fill: white;");

        // Текстовое поле для логов
        logArea = new TextArea();
        logArea.setPrefHeight(150);
        logArea.setEditable(false);
        logArea.setWrapText(true);
        logArea.setPromptText("Здесь будут отображаться логи игры...");

        // Создаем основной макет
        VBox mainLayout = new VBox(15);
        mainLayout.setPadding(new Insets(20));
        mainLayout.setAlignment(Pos.TOP_CENTER);
        mainLayout.getChildren().addAll(
                titleLabel, matchesLabel, playerInfoLabel,
                statusLabel, buttonBox, connectButton, logArea
        );

        Scene scene = new Scene(mainLayout, 500, 700);
        primaryStage.setScene(scene);
        primaryStage.show();

        // Обработка закрытия окна
        primaryStage.setOnCloseRequest(e -> {
            try {
                disconnectFromServer();
            } catch (IOException ex) {
                ex.printStackTrace();
            }
        });
    }

    private void connectToServer() {
        if (connected) {
            log("Уже подключено к серверу");
            return;
        }

        Thread connectionThread = new Thread(() -> {
            try {
                log("Подключение к серверу localhost:12346...");
                socket = new Socket("localhost", 12346);
                out = new PrintWriter(socket.getOutputStream(), true);
                in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                connected = true;

                Platform.runLater(() -> {
                    connectButton.setDisable(true);
                    connectButton.setText("Подключено");
                    connectButton.setStyle("-fx-background-color: #2196F3; -fx-text-fill: white;");
                    statusLabel.setText("Ожидание второго игрока...");
                    statusLabel.setTextFill(Color.BLUE);
                });

                log("Подключение успешно!");

                // Получаем информацию об игроке
                String infoJson = in.readLine();
                log("Получена информация от сервера: " + infoJson);
                PlayerInfo info = mapper.readValue(infoJson, PlayerInfo.class);
                playerId = info.getPlayerId();
                maxTake = info.getMaxTake();

                Platform.runLater(() -> {
                    playerInfoLabel.setText("Вы - Игрок " + playerId);
                    playerInfoLabel.setTextFill(playerId == 1 ? Color.BLUE : Color.GREEN);
                });

                log("Вы - Игрок " + playerId);

                // Запускаем слушатель сообщений от сервера
                startGameListener();

            } catch (IOException e) {
                Platform.runLater(() -> {
                    showError("Не удалось подключиться к серверу: " + e.getMessage());
                    connectButton.setDisable(false);
                });
                log("Ошибка подключения: " + e.getMessage());
            }
        });
        connectionThread.setDaemon(true);
        connectionThread.start();
    }

    private void startGameListener() {
        Thread listener = new Thread(() -> {
            try {
                String line;
                while (connected && (line = in.readLine()) != null) {
                    log("Получено от сервера: " + line);

                    try {
                        GameState state = mapper.readValue(line, GameState.class);
                        updateGameState(state);
                    } catch (Exception e) {
                        log("Ошибка парсинга JSON: " + e.getMessage());
                    }
                }
            } catch (IOException e) {
                if (connected) {
                    Platform.runLater(() -> {
                        showError("Соединение с сервером потеряно: " + e.getMessage());
                        connected = false;
                        connectButton.setDisable(false);
                        connectButton.setText("Переподключиться");
                        connectButton.setStyle("-fx-background-color: #f44336; -fx-text-fill: white;");
                    });
                    log("Соединение с сервером потеряно: " + e.getMessage());
                }
            }
        });
        listener.setDaemon(true);
        listener.start();
    }

    private void updateGameState(GameState state) {
        Platform.runLater(() -> {
            remainingMatches = state.getRemainingMatches();
            currentPlayer = state.getCurrentPlayer();
            gameOver = state.isGameOver();
            winner = state.getWinner();
            maxTake = state.getMaxTake();

            // Обновляем интерфейс
            matchesLabel.setText("Осталось спичек: " + remainingMatches);

            if (gameOver) {
                statusLabel.setText("Игра окончена!");
                statusLabel.setTextFill(Color.PURPLE);
                disableAllButtons();

                if (winner.equals("Игрок " + playerId)) {
                    showVictory("ПОБЕДА! Вы взяли последнюю спичку!");
                    log("=== ВЫ ПОБЕДИЛИ! ===");
                } else {
                    showDefeat("ПОРАЖЕНИЕ! Последнюю спичку взял " + winner);
                    log("=== ВЫ ПРОИГРАЛИ. Победил " + winner + " ===");
                }
            } else {
                if (currentPlayer == playerId) {
                    statusLabel.setText("ВАШ ХОД! Выберите сколько спичек взять (1-" + Math.min(maxTake, remainingMatches) + ")");
                    statusLabel.setTextFill(Color.RED);
                    enableButtons(Math.min(maxTake, remainingMatches));
                    log("--- Ваш ход! Можно взять от 1 до " + Math.min(maxTake, remainingMatches) + " спичек ---");
                } else {
                    statusLabel.setText("Ход игрока " + currentPlayer + ". Ожидайте...");
                    statusLabel.setTextFill(Color.GRAY);
                    disableAllButtons();
                    log("--- Ход игрока " + currentPlayer + ". Ожидание... ---");
                }
            }
        });
    }

    private void takeMatches(int matches) {
        if (!connected || currentPlayer != playerId || matches < 1 || matches > maxTake) {
            log("Невозможно сделать ход!");
            return;
        }

        if (matches > remainingMatches) {
            showError("Нельзя взять больше спичек, чем осталось!");
            return;
        }

        try {
            PlayerMove move = new PlayerMove();
            move.setMatchesTaken(matches);
            String json = mapper.writeValueAsString(move);
            out.println(json);

            disableAllButtons();
            statusLabel.setText("Ход отправлен. Ожидаем ответа сервера...");
            log("Отправлен ход: взято " + matches + " спичек");

        } catch (Exception e) {
            showError("Ошибка отправки хода: " + e.getMessage());
            log("Ошибка отправки хода: " + e.getMessage());
        }
    }

    private void enableButtons(int max) {
        for (int i = 0; i < matchButtons.length; i++) {
            boolean enabled = (i < max) && (i < remainingMatches);
            matchButtons[i].setDisable(!enabled);

            if (enabled) {
                matchButtons[i].setStyle("-fx-background-color: lightgreen; -fx-font-weight: bold;");
            } else {
                matchButtons[i].setStyle("");
            }
        }
    }

    private void disableAllButtons() {
        for (Button btn : matchButtons) {
            btn.setDisable(true);
            btn.setStyle("");
        }
    }

    private void showVictory(String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("ПОБЕДА!");
        alert.setHeaderText("Поздравляем!");
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void showDefeat(String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("ПОРАЖЕНИЕ");
        alert.setHeaderText("Игра окончена");
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void showError(String message) {
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Ошибка");
            alert.setHeaderText(null);
            alert.setContentText(message);
            alert.showAndWait();
        });
    }

    private void log(String message) {
        Platform.runLater(() -> {
            logArea.appendText(message + "\n");
        });
    }

    private void disconnectFromServer() throws IOException {
        connected = false;
        if (out != null) out.close();
        if (in != null) in.close();
        if (socket != null) socket.close();
        log("Отключено от сервера");
    }

    // Классы для передачи данных
    public static class GameState {
        private int remainingMatches;
        private int currentPlayer;
        private boolean gameOver;
        private String winner;
        private int maxTake;

        public int getRemainingMatches() { return remainingMatches; }
        public void setRemainingMatches(int remainingMatches) { this.remainingMatches = remainingMatches; }

        public int getCurrentPlayer() { return currentPlayer; }
        public void setCurrentPlayer(int currentPlayer) { this.currentPlayer = currentPlayer; }

        public boolean isGameOver() { return gameOver; }
        public void setGameOver(boolean gameOver) { this.gameOver = gameOver; }

        public String getWinner() { return winner; }
        public void setWinner(String winner) { this.winner = winner; }

        public int getMaxTake() { return maxTake; }
        public void setMaxTake(int maxTake) { this.maxTake = maxTake; }
    }

    public static class PlayerInfo {
        private int playerId;
        private int totalMatches;
        private int maxTake;

        public int getPlayerId() { return playerId; }
        public void setPlayerId(int playerId) { this.playerId = playerId; }

        public int getTotalMatches() { return totalMatches; }
        public void setTotalMatches(int totalMatches) { this.totalMatches = totalMatches; }

        public int getMaxTake() { return maxTake; }
        public void setMaxTake(int maxTake) { this.maxTake = maxTake; }
    }

    public static class PlayerMove {
        private int matchesTaken;

        public int getMatchesTaken() { return matchesTaken; }
        public void setMatchesTaken(int matchesTaken) { this.matchesTaken = matchesTaken; }
    }
}
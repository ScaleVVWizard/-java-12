package com.example;

import com.fasterxml.jackson.databind.ObjectMapper;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.io.*;
import java.net.Socket;

public class ProgressClient extends Application {

    private ProgressBar progressBar;
    private Button startButton;
    private Button pauseButton;
    private Button stopButton;
    private volatile Socket socket;
    private volatile PrintWriter out;
    private volatile BufferedReader in;
    private volatile boolean isPaused = false;
    private volatile boolean connected = false;
    private final ObjectMapper mapper = new ObjectMapper();

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage primaryStage) {
        primaryStage.setTitle("Прогресс бар клиент");

        progressBar = new ProgressBar(0);
        progressBar.setPrefWidth(300);

        startButton = new Button("Старт");
        pauseButton = new Button("Пауза");
        stopButton = new Button("Стоп");

        // Изначально кнопки отключены до подключения
        startButton.setDisable(true);
        pauseButton.setDisable(true);
        stopButton.setDisable(true);

        startButton.setOnAction(e -> startProgress());
        pauseButton.setOnAction(e -> togglePause());
        stopButton.setOnAction(e -> stopProgress());

        VBox vbox = new VBox(10, progressBar, startButton, pauseButton, stopButton);
        vbox.setPadding(new Insets(15));
        Scene scene = new Scene(vbox, 350, 200);
        primaryStage.setScene(scene);
        primaryStage.show();

        // Пытаемся подключиться к серверу
        connectToServer();

        primaryStage.setOnCloseRequest(e -> {
            try {
                disconnectFromServer();
            } catch (IOException ex) {
                ex.printStackTrace();
            }
        });
    }

    private void startProgress() {
        // Сбрасываем состояние паузы при новом старте
        isPaused = false;
        pauseButton.setText("Пауза");
        sendCommand("START");
    }

    private void togglePause() {
        if (!isPaused) {
            sendCommand("PAUSE");
            pauseButton.setText("Продолжить");
            isPaused = true;
        } else {
            sendCommand("RESUME");
            pauseButton.setText("Пауза");
            isPaused = false;
        }
    }

    private void stopProgress() {
        sendCommand("STOP");
        Platform.runLater(() -> {
            progressBar.setProgress(0);
            // Сбрасываем состояние паузы при остановке
            pauseButton.setText("Пауза");
            isPaused = false;
        });
    }

    private void connectToServer() {
        Thread connectionThread = new Thread(() -> {
            int attempts = 0;
            final int maxAttempts = 10;

            while (!connected && attempts < maxAttempts) {
                Socket currentSocket = null;
                PrintWriter currentOut = null;
                BufferedReader currentIn = null;

                try {
                    currentSocket = new Socket("localhost", 12345);
                    currentOut = new PrintWriter(currentSocket.getOutputStream(), true);
                    currentIn = new BufferedReader(new InputStreamReader(currentSocket.getInputStream()));

                    // Присваиваем volatile переменным
                    socket = currentSocket;
                    out = currentOut;
                    in = currentIn;
                    connected = true;

                    Platform.runLater(() -> {
                        showInfo("Подключено к серверу");
                        startButton.setDisable(false);
                        pauseButton.setDisable(false);
                        stopButton.setDisable(false);
                        // Убеждаемся, что кнопка в правильном состоянии
                        pauseButton.setText("Пауза");
                        isPaused = false;
                    });

                    System.out.println("Успешно подключено к серверу");
                    startProgressListener();

                } catch (IOException e) {
                    attempts++;
                    final int currentAttempt = attempts;
                    Platform.runLater(() -> {
                        System.out.println("Попытка " + currentAttempt + "/" + maxAttempts + " не удалась");
                    });
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            }

            if (!connected) {
                Platform.runLater(() -> {
                    showError("Не удалось подключиться к серверу после " + maxAttempts + " попыток");
                });
            }
        });
        connectionThread.setDaemon(true);
        connectionThread.start();
    }

    private void sendCommand(String action) {
        if (out != null && connected) {
            try {
                CommandMessage cmd = new CommandMessage();
                cmd.setAction(action);
                String json = mapper.writeValueAsString(cmd);
                out.println(json);
                System.out.println("Отправлено серверу: " + json);
            } catch (Exception e) {
                System.err.println("Ошибка отправки команды: " + e.getMessage());
            }
        } else {
            Platform.runLater(() -> showError("Нет подключения к серверу"));
        }
    }

    private void startProgressListener() {
        Thread listener = new Thread(() -> {
            BufferedReader currentIn = in;

            try {
                String line;
                while (connected && (line = currentIn.readLine()) != null) {
                    System.out.println("Получено от сервера: " + line);

                    try {
                        ProgressMessage msg = mapper.readValue(line, ProgressMessage.class);
                        final double progressValue = msg.getProgress();

                        Platform.runLater(() -> {
                            progressBar.setProgress(progressValue);
                            System.out.println("Прогресс установлен: " + progressValue);

                            // Если прогресс достиг 1.0 (100%), сбрасываем состояние паузы
                            if (progressValue >= 1.0) {
                                pauseButton.setText("Пауза");
                                isPaused = false;
                            }
                        });

                    } catch (Exception e) {
                        System.err.println("Ошибка парсинга JSON: " + e.getMessage() + " для строки: " + line);
                    }
                }
            } catch (IOException e) {
                if (connected) {
                    System.err.println("Ошибка чтения: " + e.getMessage());
                    Platform.runLater(() -> {
                        showError("Соединение с сервером потеряно");
                        connected = false;
                        startButton.setDisable(true);
                        pauseButton.setDisable(true);
                        stopButton.setDisable(true);
                    });
                }
            }
        });
        listener.setDaemon(true);
        listener.start();
    }

    private void disconnectFromServer() throws IOException {
        connected = false;
        if (out != null) {
            out.close();
            out = null;
        }
        if (in != null) {
            in.close();
            in = null;
        }
        if (socket != null && !socket.isClosed()) {
            socket.close();
            socket = null;
        }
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

    private void showInfo(String message) {
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Информация");
            alert.setHeaderText(null);
            alert.setContentText(message);
            alert.showAndWait();
        });
    }

    @Override
    public void stop() throws Exception {
        disconnectFromServer();
        super.stop();
    }

    // Класс для команд клиента
    static class CommandMessage {
        private String action;

        public String getAction() {
            return action;
        }

        public void setAction(String action) {
            this.action = action;
        }
    }

    // Класс для сообщений о прогрессе
    static class ProgressMessage {
        private double progress;

        public double getProgress() {
            return progress;
        }

        public void setProgress(double progress) {
            this.progress = progress;
        }
    }
}
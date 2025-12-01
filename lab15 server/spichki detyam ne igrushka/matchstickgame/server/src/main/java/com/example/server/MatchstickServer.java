package com.example;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class MatchstickServer {
    private static final int TOTAL_MATCHES = 37;
    private static final int MAX_TAKE = 5;
    private static final int PORT = 12346;

    private static int remainingMatches = TOTAL_MATCHES;
    private static int currentPlayer = 1; // 1 или 2
    private static boolean gameOver = false;
    private static String winner = "";

    private static List<ClientHandler> clients = new ArrayList<>();
    private static final ObjectMapper mapper = new ObjectMapper();

    public static void main(String[] args) throws IOException {
        ServerSocket serverSocket = new ServerSocket(PORT);
        System.out.println("Сервер игры '37 спичек' запущен на порту " + PORT);
        System.out.println("Ожидание подключения двух игроков...");

        ExecutorService executor = Executors.newFixedThreadPool(2);

        int playerId = 1;
        while (clients.size() < 2) {
            Socket clientSocket = serverSocket.accept();
            ClientHandler client = new ClientHandler(clientSocket, playerId);
            clients.add(client);
            executor.execute(client);
            System.out.println("Игрок " + playerId + " подключен");
            playerId++;

            if (clients.size() == 2) {
                System.out.println("Оба игрока подключены. Начинаем игру!");
                broadcastGameState();
            }
        }

        serverSocket.close();
    }

    private static synchronized void processMove(int player, int matchesTaken) {
        if (gameOver || player != currentPlayer || matchesTaken < 1 || matchesTaken > MAX_TAKE) {
            return;
        }

        remainingMatches -= matchesTaken;
        System.out.println("Игрок " + player + " взял " + matchesTaken + " спичек. Осталось: " + remainingMatches);

        if (remainingMatches <= 0) {
            gameOver = true;
            winner = "Игрок " + player;
            System.out.println("Игра окончена! Победил " + winner);
        } else {
            currentPlayer = (currentPlayer == 1) ? 2 : 1;
        }

        broadcastGameState();
    }

    private static void broadcastGameState() {
        GameState state = new GameState();
        state.setRemainingMatches(remainingMatches);
        state.setCurrentPlayer(currentPlayer);
        state.setGameOver(gameOver);
        state.setWinner(winner);
        state.setMaxTake(MAX_TAKE);

        try {
            String json = mapper.writeValueAsString(state);
            System.out.println("Отправка состояния игры: " + json);

            for (ClientHandler client : clients) {
                client.sendMessage(json);
            }
        } catch (IOException e) {
            System.err.println("Ошибка при отправке состояния игры: " + e.getMessage());
        }
    }

    private static class ClientHandler implements Runnable {
        private Socket socket;
        private PrintWriter out;
        private BufferedReader in;
        private int playerId;

        public ClientHandler(Socket socket, int playerId) {
            this.socket = socket;
            this.playerId = playerId;
        }

        @Override
        public void run() {
            try {
                out = new PrintWriter(socket.getOutputStream(), true);
                in = new BufferedReader(new InputStreamReader(socket.getInputStream()));

                // Отправляем игроку его ID
                PlayerInfo info = new PlayerInfo();
                info.setPlayerId(playerId);
                info.setTotalMatches(TOTAL_MATCHES);
                info.setMaxTake(MAX_TAKE);
                String infoJson = mapper.writeValueAsString(info);
                out.println(infoJson);

                String inputLine;
                while ((inputLine = in.readLine()) != null) {
                    System.out.println("Получено от игрока " + playerId + ": " + inputLine);

                    try {
                        PlayerMove move = mapper.readValue(inputLine, PlayerMove.class);
                        processMove(playerId, move.getMatchesTaken());
                    } catch (Exception e) {
                        System.err.println("Ошибка парсинга хода игрока " + playerId + ": " + e.getMessage());
                    }
                }
            } catch (IOException e) {
                System.err.println("Игрок " + playerId + " отключился: " + e.getMessage());
            } finally {
                try {
                    socket.close();
                } catch (IOException e) {
                    e.printStackTrace();
                }
                clients.remove(this);
            }
        }

        public void sendMessage(String message) {
            if (out != null) {
                out.println(message);
            }
        }
    }

    static class GameState {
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

    static class PlayerInfo {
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

    static class PlayerMove {
        private int matchesTaken;

        public int getMatchesTaken() { return matchesTaken; }
        public void setMatchesTaken(int matchesTaken) { this.matchesTaken = matchesTaken; }
    }
}
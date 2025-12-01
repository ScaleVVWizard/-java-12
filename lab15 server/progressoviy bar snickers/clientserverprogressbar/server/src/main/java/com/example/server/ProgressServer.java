package com.example;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.*;
import java.net.*;

public class ProgressServer {
    private static volatile boolean running = false;
    private static volatile boolean paused = false;
    private static volatile int progress = 0;
    private static volatile Thread workerThread = null;
    private static volatile PrintWriter clientOut = null;
    private static final ObjectMapper mapper = new ObjectMapper();

    public static void main(String[] args) throws IOException {
        ServerSocket serverSocket = new ServerSocket(12345);
        System.out.println("Сервер запущен на порту 12345");

        while (true) {
            try (Socket clientSocket = serverSocket.accept();
                 BufferedReader in = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()))) {

                final PrintWriter currentOut = new PrintWriter(clientSocket.getOutputStream(), true);
                clientOut = currentOut;
                System.out.println("Клиент подключен");

                String inputLine;
                while ((inputLine = in.readLine()) != null) {
                    System.out.println("Получено от клиента: " + inputLine);
                    ClientCommand command = mapper.readValue(inputLine, ClientCommand.class);
                    handleCommand(command);
                }
            } catch (IOException e) {
                System.out.println("Клиент отключился: " + e.getMessage());
                stopWorker();
                clientOut = null;
            }
        }
    }

    private static synchronized void handleCommand(ClientCommand command) {
        switch (command.getAction()) {
            case "START":
                startWorker();
                break;
            case "PAUSE":
                paused = true;
                System.out.println("Пауза установлена");
                break;
            case "RESUME":
                paused = false;
                synchronized (ProgressServer.class) {
                    ProgressServer.class.notify();
                }
                System.out.println("Продолжение работы");
                break;
            case "STOP":
                stopWorker();
                break;
        }
    }

    private static synchronized void startWorker() {
        stopWorker(); // останавливаем предыдущий, если был

        running = true;
        paused = false;
        progress = 0;

        workerThread = new Thread(() -> {
            final PrintWriter currentClientOut = clientOut;

            for (int i = 1; i <= 1000 && running; i++) {
                if (paused) {
                    synchronized (ProgressServer.class) {
                        try {
                            ProgressServer.class.wait();
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            return;
                        }
                    }
                }

                progress = i;
                double perc = progress / 1000.0;

                // Отправляем прогресс клиенту в правильном JSON формате
                if (currentClientOut != null) {
                    try {
                        ProgressMessage msg = new ProgressMessage();
                        msg.setProgress(perc);
                        String json = mapper.writeValueAsString(msg);
                        currentClientOut.println(json);
                        System.out.println("Отправлено клиенту: " + json);
                    } catch (Exception e) {
                        System.err.println("Ошибка создания JSON: " + e.getMessage());
                    }
                }

                try {
                    Thread.sleep(20);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
            running = false;
            System.out.println("Работа цикла завершена");

            // После завершения цикла отправляем финальное значение
            if (currentClientOut != null) {
                try {
                    ProgressMessage msg = new ProgressMessage();
                    msg.setProgress(1.0);
                    String json = mapper.writeValueAsString(msg);
                    currentClientOut.println(json);
                    System.out.println("Отправлен завершающий прогресс: " + json);
                } catch (Exception e) {
                    System.err.println("Ошибка отправки финального прогресса: " + e.getMessage());
                }
            }
        });

        workerThread.start();
        System.out.println("Поток запущен");
    }

    private static synchronized void stopWorker() {
        running = false;
        paused = false;

        // Пробуждаем поток, если он в состоянии ожидания
        synchronized (ProgressServer.class) {
            ProgressServer.class.notifyAll();
        }

        if (workerThread != null) {
            workerThread.interrupt();
            try {
                workerThread.join(1000);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
            workerThread = null;
        }
        progress = 0;
        System.out.println("Поток остановлен");

        // Отправляем клиенту сообщение о сбросе прогресса
        if (clientOut != null) {
            try {
                ProgressMessage msg = new ProgressMessage();
                msg.setProgress(0.0);
                String json = mapper.writeValueAsString(msg);
                clientOut.println(json);
                System.out.println("Отправлен сброс прогресса клиенту");
            } catch (Exception e) {
                System.err.println("Ошибка отправки сброса прогресса: " + e.getMessage());
            }
        }
    }

    // Класс для команд от клиента
    static class ClientCommand {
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
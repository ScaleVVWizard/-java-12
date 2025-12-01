import java.io.*;
import java.net.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CalculatorServer {
    private static final int PORT = 12345;
    private ServerSocket serverSocket;
    private ExecutorService threadPool;
    private boolean running;

    public CalculatorServer() {
        this.threadPool = Executors.newFixedThreadPool(10);
        this.running = true;
    }

    public void start() {
        try {
            serverSocket = new ServerSocket(PORT);
            System.out.println("Калькулятор сервер запущен на порту " + PORT);
            System.out.println("Ожидание подключений...");

            while (running) {
                Socket clientSocket = serverSocket.accept();
                System.out.println("Новое подключение: " + clientSocket.getInetAddress());

                // Обрабатываем каждого клиента в отдельном потоке
                threadPool.execute(new ClientHandler(clientSocket));
            }
        } catch (IOException e) {
            System.err.println("Ошибка сервера: " + e.getMessage());
        } finally {
            stop();
        }
    }

    public void stop() {
        running = false;
        threadPool.shutdown();
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException e) {
            System.err.println("Ошибка при закрытии сервера: " + e.getMessage());
        }
        System.out.println("Сервер остановлен");
    }

    private static class ClientHandler implements Runnable {
        private Socket clientSocket;
        private BufferedReader in;
        private PrintWriter out;

        public ClientHandler(Socket socket) {
            this.clientSocket = socket;
        }

        @Override
        public void run() {
            try {
                in = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
                out = new PrintWriter(clientSocket.getOutputStream(), true);

                out.println("Добро пожаловать в калькулятор! Формат: число операция число (например: 5 + 3)");
                out.println("Доступные операции: +, -, *, /");
                out.println("Для выхода введите 'exit'");

                String input;
                while ((input = in.readLine()) != null) {
                    if ("exit".equalsIgnoreCase(input.trim())) {
                        out.println("До свидания!");
                        break;
                    }

                    try {
                        String result = calculate(input);
                        out.println("Результат: " + result);
                    } catch (IllegalArgumentException e) {
                        out.println("Ошибка: " + e.getMessage());
                    } catch (Exception e) {
                        out.println("Ошибка: Неверный формат ввода");
                    }
                }
            } catch (IOException e) {
                System.err.println("Ошибка обработки клиента: " + e.getMessage());
            } finally {
                closeConnection();
            }
        }

        private String calculate(String expression) {
            // Убираем лишние пробелы и разделяем выражение
            expression = expression.trim();
            String[] parts = expression.split("\\s+");

            if (parts.length != 3) {
                throw new IllegalArgumentException("Неверный формат. Используйте: число операция число");
            }

            double num1, num2;
            try {
                num1 = Double.parseDouble(parts[0]);
                num2 = Double.parseDouble(parts[2]);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Неверный формат чисел");
            }

            String operator = parts[1];
            double result;

            switch (operator) {
                case "+":
                    result = num1 + num2;
                    break;
                case "-":
                    result = num1 - num2;
                    break;
                case "*":
                    result = num1 * num2;
                    break;
                case "/":
                    if (num2 == 0) {
                        throw new IllegalArgumentException("Деление на ноль невозможно");
                    }
                    result = num1 / num2;
                    break;
                default:
                    throw new IllegalArgumentException("Неизвестная операция: " + operator +
                            ". Доступные операции: +, -, *, /");
            }


            if (result == (long) result) {
                return String.valueOf((long) result);
            } else {
                return String.format("%.4f", result);
            }
        }

        private void closeConnection() {
            try {
                if (in != null) in.close();
                if (out != null) out.close();
                if (clientSocket != null) clientSocket.close();
            } catch (IOException e) {
                System.err.println("Ошибка при закрытии соединения: " + e.getMessage());
            }
        }
    }

    public static void main(String[] args) {
        CalculatorServer server = new CalculatorServer();


        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\nЗавершение работы сервера...");
            server.stop();
        }));

        server.start();
    }
}
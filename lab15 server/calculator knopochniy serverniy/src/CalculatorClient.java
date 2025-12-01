import java.io.*;
import java.net.*;
import java.util.Scanner;

public class CalculatorClient {
    private static final String SERVER_HOST = "localhost";
    private static final int SERVER_PORT = 12345;

    private Socket socket;
    private BufferedReader in;
    private PrintWriter out;
    private Scanner scanner;

    public void start() {
        try {
            socket = new Socket(SERVER_HOST, SERVER_PORT);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new PrintWriter(socket.getOutputStream(), true);
            scanner = new Scanner(System.in);

            System.out.println("Подключение к калькулятору установлено!");

            // Поток для чтения сообщений от сервера
            Thread readerThread = new Thread(this::readServerMessages);
            readerThread.setDaemon(true);
            readerThread.start();


            handleUserInput();

        } catch (ConnectException e) {
            System.err.println("Не удалось подключиться к серверу. Убедитесь, что сервер запущен.");
        } catch (IOException e) {
            System.err.println("Ошибка подключения: " + e.getMessage());
        } finally {
            closeConnection();
        }
    }

    private void readServerMessages() {
        try {
            String message;
            while ((message = in.readLine()) != null) {
                System.out.println(message);
            }
        } catch (IOException e) {
            if (!socket.isClosed()) {
                System.err.println("Ошибка при чтении сообщений от сервера: " + e.getMessage());
            }
        }
    }

    private void handleUserInput() {
        System.out.println("\nВведите выражения в формате: число операция число");
        System.out.println("Пример: 5 + 3, -2.5 * 4, 10 / -2");
        System.out.println("Для выхода введите 'exit'");

        while (true) {
            System.out.print("> ");
            String input = scanner.nextLine().trim();

            if ("exit".equalsIgnoreCase(input)) {
                out.println("exit");
                break;
            }

            if (!input.isEmpty()) {
                out.println(input);
            }
        }
    }

    private void closeConnection() {
        try {
            if (scanner != null) scanner.close();
            if (in != null) in.close();
            if (out != null) out.close();
            if (socket != null) socket.close();
        } catch (IOException e) {
            System.err.println("Ошибка при закрытии соединения: " + e.getMessage());
        }
    }

    public static void main(String[] args) {
        CalculatorClient client = new CalculatorClient();
        client.start();
    }
}
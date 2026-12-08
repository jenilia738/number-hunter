import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Number Hunt - a number guessing game.
 *
 * Java handles ALL of the game logic (the secret number, the hints, the
 * attempt count). The web page (index.html) only displays what Java tells it.
 *
 * Run it with:   java GameServer.java      (needs Java 11 or newer)
 * Then open:     http://localhost:8080
 */
public class GameServer {

    // ---------------------------------------------------------------
    // 1. THE GAME LOGIC - one NumberGame object per player
    // ---------------------------------------------------------------
    static class NumberGame {
        static final int MIN = 1;

        final int max;            // biggest possible number (depends on the level)
        final int maxAttempts;    // how many tries the player gets
        private final int secret; // the hidden number

        int attempts = 0;         // guesses (and hints) used so far
        int low = MIN;            // smallest number the answer could still be
        int high;                 // largest number the answer could still be
        boolean won = false;
        boolean lost = false;
        boolean hintUsed = false;

        NumberGame(int max, int maxAttempts) {
            this.max = max;
            this.maxAttempts = maxAttempts;
            this.high = max;
            // pick a random number between 1 and max
            this.secret = new Random().nextInt(max - MIN + 1) + MIN;
        }

        /** Checks a guess and returns "low", "high", "correct" or "lost". */
        String guess(int g) {
            attempts++;
            if (g == secret) {
                won = true;
                low = g;
                high = g;
                return "correct";
            }
            if (g < secret) low = Math.max(low, g + 1);
            else high = Math.min(high, g - 1);

            if (attempts >= maxAttempts) {   // out of tries
                lost = true;
                return "lost";
            }
            return g < secret ? "low" : "high";
        }

        /** Hint: says if the secret is odd or even. Costs one attempt. */
        String hint() {
            attempts++;
            hintUsed = true;
            return secret % 2 == 0 ? "even" : "odd";
        }

        int reveal() { return secret; }

        /** 0.0 = far away (cold), 1.0 = exactly right (hot). */
        double heat(int g) {
            double closeness = 1.0 - Math.abs(g - secret) / (double) (max - MIN);
            return Math.pow(closeness, 3);
        }
    }

    // All running games, found by a random id
    static final Map<String, NumberGame> games = new ConcurrentHashMap<>();

    // ---------------------------------------------------------------
    // 2. THE WEB SERVER
    // ---------------------------------------------------------------
    public static void main(String[] args) throws IOException {
        int port = 8080;
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", GameServer::serveHome);
        server.createContext("/api/new", GameServer::newGame);
        server.createContext("/api/guess", GameServer::guess);
        server.createContext("/api/hint", GameServer::hint);
        server.start();
        System.out.println("Number Hunt is running. Open http://localhost:" + port);
    }

    /** Sends index.html (it must sit in the same folder). */
    static void serveHome(HttpExchange ex) throws IOException {
        if (!ex.getRequestURI().getPath().equals("/")) {
            send(ex, 404, "text/plain", "Not found");
            return;
        }
        Path page = Path.of("index.html");
        if (!Files.exists(page)) {
            send(ex, 500, "text/plain", "index.html not found. Run the server from its folder.");
            return;
        }
        send(ex, 200, "text/html; charset=utf-8", new String(Files.readAllBytes(page), StandardCharsets.UTF_8));
    }

    /** Starts a new game. The level sets the number range and the tries allowed. */
    static void newGame(HttpExchange ex) throws IOException {
        if (games.size() > 1000) games.clear();   // keep memory small
        NumberGame game;
        switch (params(ex).getOrDefault("level", "medium")) {
            case "easy": game = new NumberGame(50, 10);  break;   // 1-50,  10 tries
            case "hard": game = new NumberGame(500, 11); break;   // 1-500, 11 tries
            default:     game = new NumberGame(100, 9);           // 1-100, 9 tries
        }
        String id = UUID.randomUUID().toString();
        games.put(id, game);
        send(ex, 200, "application/json",
                "{\"id\":\"" + id + "\",\"min\":" + NumberGame.MIN + ",\"max\":" + game.max
                        + ",\"maxAttempts\":" + game.maxAttempts + "}");
    }

    /** Checks one guess. Validates the input before using it. */
    static void guess(HttpExchange ex) throws IOException {
        Map<String, String> p = params(ex);
        NumberGame game = games.get(p.getOrDefault("id", ""));

        if (game == null) {
            send(ex, 404, "application/json", invalid("Game not found. Press Restart game."));
            return;
        }
        if (game.won || game.lost) {
            send(ex, 200, "application/json", invalid("This game is over. Press Restart game to play again."));
            return;
        }

        int value;
        try {
            value = Integer.parseInt(p.getOrDefault("value", "").trim());
        } catch (NumberFormatException e) {
            send(ex, 200, "application/json", invalid("Enter a whole number, like 42."));
            return;
        }
        if (value < NumberGame.MIN || value > game.max) {
            send(ex, 200, "application/json", invalid("Pick a number from 1 to " + game.max + "."));
            return;
        }

        String result = game.guess(value);
        String json = String.format(Locale.US,
                "{\"result\":\"%s\",\"attempts\":%d,\"low\":%d,\"high\":%d,\"heat\":%.3f",
                result, game.attempts, game.low, game.high, game.heat(value));
        if (result.equals("lost")) json += ",\"secret\":" + game.reveal();   // show the answer
        send(ex, 200, "application/json", json + "}");
    }

    /** Gives an odd/even hint. It costs one attempt and can be used once per game. */
    static void hint(HttpExchange ex) throws IOException {
        NumberGame game = games.get(params(ex).getOrDefault("id", ""));

        if (game == null) {
            send(ex, 404, "application/json", invalid("Game not found. Press Restart game."));
            return;
        }
        if (game.won || game.lost) {
            send(ex, 200, "application/json", invalid("This game is over."));
            return;
        }
        if (game.hintUsed) {
            send(ex, 200, "application/json", invalid("You already used your hint."));
            return;
        }
        if (game.maxAttempts - game.attempts < 2) {
            send(ex, 200, "application/json", invalid("Not enough tries left for a hint."));
            return;
        }
        String parity = game.hint();
        send(ex, 200, "application/json",
                "{\"result\":\"hint\",\"parity\":\"" + parity + "\",\"attempts\":" + game.attempts + "}");
    }

    // ---------------------------------------------------------------
    // 3. SMALL HELPERS
    // ---------------------------------------------------------------
    static String invalid(String message) {
        return "{\"result\":\"invalid\",\"message\":\"" + message + "\"}";
    }

    static Map<String, String> params(HttpExchange ex) {
        Map<String, String> map = new HashMap<>();
        String query = ex.getRequestURI().getRawQuery();
        if (query == null) return map;
        for (String pair : query.split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2) map.put(kv[0], kv[1]);
        }
        return map;
    }

    static void send(HttpExchange ex, int status, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", type);
        ex.sendResponseHeaders(status, bytes.length);
        try (var out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }
        }

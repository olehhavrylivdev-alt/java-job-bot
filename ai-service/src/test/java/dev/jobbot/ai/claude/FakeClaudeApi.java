package dev.jobbot.ai.claude;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** Stands in for the Claude API on localhost, so the real SDK builds the requests and reads the answers. */
class FakeClaudeApi implements AutoCloseable {

    record ReceivedRequest(String method, String path, Headers headers, String body) {
    }

    private record Answer(int status, String body) {
    }

    private final HttpServer server;
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final CountDownLatch closed = new CountDownLatch(1);
    private final List<ReceivedRequest> requests = new ArrayList<>();
    private final Deque<Answer> answers = new ArrayDeque<>();

    FakeClaudeApi() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.setExecutor(executor);
        server.start();
    }

    String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    void willAnswer(String json) {
        willAnswer(200, json);
    }

    /** Answers are given in the order they were added, and the last one repeats. With none, the server is silent. */
    synchronized void willAnswer(int status, String json) {
        answers.add(new Answer(status, json));
    }

    synchronized List<ReceivedRequest> requests() {
        return List.copyOf(requests);
    }

    @Override
    public void close() {
        closed.countDown();
        server.stop(0);
        executor.shutdown();
    }

    private void handle(HttpExchange exchange) throws IOException {
        var request = new ReceivedRequest(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
                exchange.getRequestHeaders(),
                new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        Answer answer = record(request);
        if (answer == null) {
            awaitClose();
            return;
        }
        byte[] body = answer.body().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("content-type", "application/json");
        // Keeps the SDK's pause between retries short.
        exchange.getResponseHeaders().add("retry-after-ms", "1");
        exchange.sendResponseHeaders(answer.status(), body.length);
        try (var response = exchange.getResponseBody()) {
            response.write(body);
        }
    }

    private synchronized Answer record(ReceivedRequest request) {
        requests.add(request);
        return answers.size() > 1 ? answers.poll() : answers.peek();
    }

    private void awaitClose() {
        try {
            closed.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

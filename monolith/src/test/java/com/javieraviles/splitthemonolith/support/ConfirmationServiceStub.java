package com.javieraviles.splitthemonolith.support;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpServer;

// Real HTTP stand-in for ConfirmationMS (README: "ConfirmationMS ... optional"); records every request it receives.
public class ConfirmationServiceStub implements AutoCloseable {

	public static class RecordedRequest {
		public final String method;
		public final String path;
		public final String contentType;
		public final String body;

		RecordedRequest(final String method, final String path, final String contentType, final String body) {
			this.method = method;
			this.path = path;
			this.contentType = contentType;
			this.body = body;
		}
	}

	public final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
	public final String baseUrl;
	private final HttpServer server;
	private volatile int responseStatus = 201;

	public ConfirmationServiceStub() {
		try {
			server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		} catch (final IOException e) {
			throw new IllegalStateException(e);
		}
		server.createContext("/", exchange -> {
			try (InputStream in = exchange.getRequestBody()) {
				requests.add(new RecordedRequest(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
						exchange.getRequestHeaders().getFirst("Content-Type"),
						new String(in.readAllBytes(), StandardCharsets.UTF_8)));
			}
			exchange.sendResponseHeaders(responseStatus, -1);
			exchange.close();
		});
		server.start();
		baseUrl = "http://localhost:" + server.getAddress().getPort() + "/";
	}

	public void reset(final int status) {
		requests.clear();
		responseStatus = status;
	}

	@Override
	public void close() {
		server.stop(0);
	}
}

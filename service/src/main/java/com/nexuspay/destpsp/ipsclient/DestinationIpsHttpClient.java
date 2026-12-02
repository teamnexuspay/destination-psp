package com.nexuspay.destpsp.ipsclient;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component("destinationIpsHttp")
public class DestinationIpsHttpClient implements DestinationIpsClient {
    private static final Pattern SAFE_PATH = Pattern.compile("/(?:[A-Za-z0-9_-]+/)*[A-Za-z0-9_-]+");

    private final HttpClient http;
    private final URI baseUrl;
    private final Duration timeout;

    public DestinationIpsHttpClient(
            @Value("${destination-psp.destination-ips.base-url}") String baseUrl,
            @Value("${destination-psp.destination-ips.timeout:10s}") Duration timeout) {
        this.timeout = timeout;
        URI configured = URI.create(baseUrl);
        if (!SAFE_SCHEME(configured.getScheme()) || configured.getUserInfo() != null) {
            throw new IllegalArgumentException("DESTINATION_IPS_URL must use http or https without user information");
        }
        this.baseUrl = URI.create(configured.toString().replaceAll("/+$", ""));
        this.http = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    private static boolean SAFE_SCHEME(String scheme) {
        return "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
    }

    @Override
    public Response deliver(byte[] xml, boolean demoMode) {
        URI uri = uri("/iso20022/pacs.008");
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                .timeout(timeout)
                .header("Content-Type", "application/xml")
                .POST(HttpRequest.BodyPublishers.ofByteArray(xml));
        if (demoMode) {
            builder.header("X-Demo-Mode", "true");
        }
        try {
            HttpResponse<byte[]> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
            return new Response(response.statusCode(), response.body());
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Destination IPS unreachable", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Destination IPS call interrupted", e);
        }
    }

    private URI uri(String path) {
        if (!SAFE_PATH.matcher(path).matches()) {
            throw new IllegalArgumentException("Invalid Destination IPS path");
        }
        return URI.create(baseUrl + path);
    }
}

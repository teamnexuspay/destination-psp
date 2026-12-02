package com.nexuspay.destpsp.ipsclient;

import java.io.IOException;
import java.io.InputStream;
import org.springframework.stereotype.Component;

@Component("destinationIpsStub")
public class DestinationIpsStub implements DestinationIpsClient {
    @Override
    public Response deliver(byte[] xml, boolean demoMode) {
        try (InputStream in = DestinationIpsStub.class.getResourceAsStream("/nexus/samples/pacs.002.001.15_outbound.xml")) {
            if (in == null) {
                throw new IllegalStateException("Missing pacs.002 mock sample");
            }
            return new Response(202, in.readAllBytes());
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load pacs.002 mock sample", e);
        }
    }
}

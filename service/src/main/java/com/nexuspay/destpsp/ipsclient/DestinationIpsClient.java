package com.nexuspay.destpsp.ipsclient;

public interface DestinationIpsClient {
    record Response(int status, byte[] body) {
        public boolean ok() {
            return status >= 200 && status < 300;
        }
    }

    Response deliver(byte[] xml, boolean demoMode);
}

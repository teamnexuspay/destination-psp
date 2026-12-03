package com.nexuspay.destpsp.api;

/** The mode headers every NexusPay service carries: X-Test-Mode (mock) and X-Demo-Mode (demo book). */
final class Modes {

    private Modes() {
    }

    static boolean on(String header) {
        return "true".equalsIgnoreCase(header);
    }
}

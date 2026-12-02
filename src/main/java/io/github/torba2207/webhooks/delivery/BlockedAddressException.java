package io.github.torba2207.webhooks.delivery;

import java.net.UnknownHostException;

class BlockedAddressException extends UnknownHostException {

    BlockedAddressException(String host) {
        super("Host resolves to a non-public address: " + host);
    }
}

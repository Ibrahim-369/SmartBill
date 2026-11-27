package com.smartbill.model;

import com.smartbill.util.Json;
import java.util.Locale;

/** A registered account. Salt and hash never leave the server. */
public record User(String consumerNumber, String fullName, String meterNumber,
                   String connectionType, double loadKw, byte[] salt, byte[] passwordHash) {

    public String toJson() {
        return String.format(Locale.US,
            "{\"consumerNumber\":%s,\"fullName\":%s,\"meterNumber\":%s,\"connectionType\":%s,\"loadKw\":%.1f}",
            Json.quote(consumerNumber), Json.quote(fullName), Json.quote(meterNumber),
            Json.quote(connectionType), loadKw);
    }
}

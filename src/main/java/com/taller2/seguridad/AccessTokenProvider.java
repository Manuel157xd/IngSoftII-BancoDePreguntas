package com.taller2.seguridad;

import java.util.concurrent.atomic.AtomicReference;

public final class AccessTokenProvider {
    private final AtomicReference<String> accessToken = new AtomicReference<>();

    public void set(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("El token de acceso es obligatorio.");
        }
        accessToken.set(token);
    }

    public String get() {
        return accessToken.get();
    }

    public void clear() {
        accessToken.set(null);
    }
}

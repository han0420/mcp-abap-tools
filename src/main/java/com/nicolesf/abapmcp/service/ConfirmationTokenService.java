/*
 * Copyright 2026 吴德涵, 汪晓峰, 汪刚
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.nicolesf.abapmcp.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ConfirmationTokenService {

    private final Clock clock;
    private final Map<String, IssuedToken> tokens = new ConcurrentHashMap<>();

    public ConfirmationTokenService() {
        this(Clock.systemUTC());
    }

    public ConfirmationTokenService(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public IssuedToken issue(String subject, long ttlSeconds) {
        if (ttlSeconds <= 0) {
            throw new IllegalArgumentException("ttlSeconds must be positive");
        }
        var value = UUID.randomUUID().toString();
        var issuedAt = clock.instant();
        var expiresAt = issuedAt.plusSeconds(ttlSeconds);
        var token = new IssuedToken(value, subject, issuedAt, expiresAt);
        tokens.put(value, token);
        return token;
    }

    public boolean verify(String tokenValue, String subject) {
        var token = tokens.get(tokenValue);
        if (token == null) {
            return false;
        }
        if (!token.subject().equals(subject)) {
            return false;
        }
        if (clock.instant().isAfter(token.expiresAt())) {
            tokens.remove(tokenValue);
            return false;
        }
        return tokens.remove(tokenValue) != null;
    }

    public String requireValid(String tokenValue, String subject) {
        if (!verify(tokenValue, subject)) {
            throw new IllegalStateException("Confirmation token is invalid or expired");
        }
        return tokenValue;
    }

    public record IssuedToken(String value, String subject, Instant issuedAt, Instant expiresAt) {
    }
}

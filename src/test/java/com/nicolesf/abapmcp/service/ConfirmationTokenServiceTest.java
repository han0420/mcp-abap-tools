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

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfirmationTokenServiceTest {

    @Test
    void tokenIsSingleUseAndExpires() {
        var clock = new MutableClock(Instant.parse("2026-07-13T10:00:00Z"), ZoneOffset.UTC);
        var service = new ConfirmationTokenService(clock);

        var token = service.issue("ZCL_DEMO", 60);

        assertNotNull(token.value());
        assertTrue(service.verify(token.value(), "ZCL_DEMO"));
        assertFalse(service.verify(token.value(), "ZCL_DEMO"));

        var expiringClock = new MutableClock(Instant.parse("2026-07-13T10:00:00Z"), ZoneOffset.UTC);
        var expiredService = new ConfirmationTokenService(expiringClock);
        var expiredToken = expiredService.issue("ZCL_DEMO", 60);
        expiringClock.advanceSeconds(61);

        assertThrows(IllegalStateException.class, () -> expiredService.requireValid(expiredToken.value(), "ZCL_DEMO"));
    }

    private static final class MutableClock extends Clock {
        private Instant instant;
        private final ZoneId zoneId;

        private MutableClock(Instant instant, ZoneId zoneId) {
            this.instant = instant;
            this.zoneId = zoneId;
        }

        void advanceSeconds(long seconds) {
            instant = instant.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return zoneId;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableClock(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}

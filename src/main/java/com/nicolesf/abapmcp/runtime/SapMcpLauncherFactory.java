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

package com.nicolesf.abapmcp.runtime;

import java.util.Objects;

public class SapMcpLauncherFactory {

    private final SapMcpApplicationConfig config;

    public SapMcpLauncherFactory(SapMcpApplicationConfig config) {
        this.config = Objects.requireNonNull(config, "config");
    }

    public SapMcpLauncher createLauncher() {
        return switch (config.mode()) {
            case RFC -> new RfcProxyLauncher(config.rfc());
            case ADT -> new AdtMcpLauncher(config.adt());
        };
    }
}

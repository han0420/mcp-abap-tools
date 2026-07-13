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

import com.nicolesf.abapmcp.config.SapAdtRuntimeConfig;

import java.util.Map;
import java.util.Objects;

public record SapMcpApplicationConfig(
        SapMcpMode mode,
        RfcProxyConfig rfc,
        SapAdtRuntimeConfig adt
) {

    public static SapMcpApplicationConfig fromEnvironment(Map<String, String> environment) {
        Objects.requireNonNull(environment, "environment");
        return new SapMcpApplicationConfig(
                SapMcpMode.fromValue(environment.get("SAP_MCP_MODE")),
                RfcProxyConfig.fromEnvironment(environment),
                SapAdtRuntimeConfig.fromEnvironment(environment)
        );
    }
}

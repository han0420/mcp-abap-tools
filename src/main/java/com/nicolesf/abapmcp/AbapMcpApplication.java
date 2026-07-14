/*
 * Copyright 2026 吴德涵, 汪晓丰, 汪刚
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

package com.nicolesf.abapmcp;

import com.nicolesf.abapmcp.runtime.AdtMcpLauncher;
import com.nicolesf.abapmcp.runtime.SapMcpApplicationConfig;
import com.nicolesf.abapmcp.runtime.SapMcpLauncher;
import com.nicolesf.abapmcp.runtime.SapMcpMode;
import com.nicolesf.abapmcp.runtime.RfcProxyLauncher;

public final class AbapMcpApplication {

    private AbapMcpApplication() {
    }

    public static void main(String[] args) {
        var appConfig = SapMcpApplicationConfig.fromEnvironment(System.getenv());
        var launcher = createLauncher(appConfig);
        launcher.run();
    }

    private static SapMcpLauncher createLauncher(SapMcpApplicationConfig appConfig) {
        return switch (appConfig.mode()) {
            case RFC -> new RfcProxyLauncher(appConfig.rfc());
            case ADT -> new AdtMcpLauncher(appConfig.adt());
        };
    }
}

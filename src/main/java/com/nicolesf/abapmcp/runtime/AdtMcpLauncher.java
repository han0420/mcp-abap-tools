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

package com.nicolesf.abapmcp.runtime;

import com.nicolesf.abapmcp.adt.RemoteSapAdtGateway;
import com.nicolesf.abapmcp.config.SapAdtRuntimeConfig;
import com.nicolesf.abapmcp.service.ConfirmationTokenService;
import com.nicolesf.abapmcp.service.SapDdicService;
import com.nicolesf.abapmcp.service.SapLearningService;
import com.nicolesf.abapmcp.service.SapSnapshotService;
import com.nicolesf.abapmcp.service.SapSyncJournalService;
import com.nicolesf.abapmcp.service.SapSourceSyncService;
import com.nicolesf.abapmcp.service.SapVersionService;
import com.nicolesf.abapmcp.server.McpServerFactory;
import com.nicolesf.abapmcp.tool.McpToolHandlers;

import java.util.Objects;

public class AdtMcpLauncher implements SapMcpLauncher {

    private final SapAdtRuntimeConfig config;

    public AdtMcpLauncher(SapAdtRuntimeConfig config) {
        this.config = Objects.requireNonNull(config, "config");
    }

    @Override
    public void run() {
        var gateway = new RemoteSapAdtGateway(config);
        var stateDir = java.nio.file.Path.of(config.stateDir());
        var exportDir = java.nio.file.Path.of(config.exportDir());
        var syncJournal = new SapSyncJournalService(stateDir, exportDir);
        var snapshotService = new SapSnapshotService(stateDir, exportDir);
        var learningService = new SapLearningService(gateway, snapshotService, stateDir);
        var toolHandlers = new McpToolHandlers(
                gateway,
                new ConfirmationTokenService(),
                new SapSourceSyncService(gateway, exportDir, syncJournal),
                new SapDdicService(gateway),
                new SapVersionService(gateway),
                learningService,
                snapshotService,
                syncJournal
        );
        var factory = new McpServerFactory(gateway, toolHandlers);
        factory.createStdioServer();
    }
}

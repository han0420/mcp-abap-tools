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

import com.nicolesf.abapmcp.rfc.JcoSapRfcGateway;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema;

public class RfcProxyLauncher implements SapMcpLauncher {

    private final RfcProxyConfig config;

    public RfcProxyLauncher(RfcProxyConfig config) {
        this.config = config;
    }

    @Override
    public void run() {
        var gateway = new JcoSapRfcGateway(config);
        var toolHandlers = new RfcToolHandlers(gateway);
        createServer(toolHandlers);
    }

    private McpSyncServer createServer(RfcToolHandlers toolHandlers) {
        var transport = new StdioServerTransportProvider(McpJsonDefaults.getMapper(), System.in, System.out);
        return McpServer.sync(transport)
                .serverInfo("sap-abap-mcp", "0.3.0")
                .instructions("Java SAP ABAP MCP server backed by SAP JCo")
                .capabilities(McpSchema.ServerCapabilities.builder()
                        .tools(true)
                        .logging()
                        .build())
                .tools(toolHandlers.toolSpecifications())
                .build();
    }
}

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

package com.nicolesf.abapmcp.server;

import com.nicolesf.abapmcp.adt.SapAdtGateway;
import com.nicolesf.abapmcp.tool.McpToolHandlers;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema;

import java.io.InputStream;
import java.io.OutputStream;

public class McpServerFactory {

    private final SapAdtGateway gateway;
    private final McpToolHandlers toolHandlers;

    public McpServerFactory(SapAdtGateway gateway, McpToolHandlers toolHandlers) {
        this.gateway = gateway;
        this.toolHandlers = toolHandlers;
    }

    public McpSyncServer createStdioServer() {
        return createStdioServer(System.in, System.out);
    }

    public McpSyncServer createStdioServer(InputStream inputStream, OutputStream outputStream) {
        var transport = new StdioServerTransportProvider(McpJsonDefaults.getMapper(), inputStream, outputStream);
        return McpServer.sync(transport)
                .serverInfo("sap-abap-mcp", "0.2.0")
                .instructions("Standalone SAP ABAP MCP server for ADT and RFC")
                .capabilities(McpSchema.ServerCapabilities.builder()
                        .tools(true)
                        .logging()
                        .build())
                .tools(toolHandlers.toolSpecifications())
                .build();
    }

    public SapAdtGateway gateway() {
        return gateway;
    }
}

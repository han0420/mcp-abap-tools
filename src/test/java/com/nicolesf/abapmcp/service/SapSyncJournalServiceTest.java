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

package com.nicolesf.abapmcp.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SapSyncJournalServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void recordsRecentSyncChangesAndStatus() throws Exception {
        var service = new SapSyncJournalService(tempDir, tempDir.resolve("export"));
        Files.createDirectories(tempDir.resolve("export/Z_DEMO/se24"));
        Files.writeString(tempDir.resolve("export/Z_DEMO/se24/ZCL_HELLO.abap"), "source");

        service.recordObject("scope", "CLASS", "ZCL_HELLO", "Z_DEMO", tempDir.resolve("export/Z_DEMO/se24/ZCL_HELLO.abap"), 123, true);
        service.recordSummary("PACKAGE", "Z_DEMO", List.of(
                new SapSourceSyncService.SourceSyncResult("CLASS", "ZCL_HELLO", "Z_DEMO", tempDir.resolve("export/Z_DEMO/se24/ZCL_HELLO.abap"), 123, true)
        ));

        var recent = service.recentChanges(10, null);
        var status = service.status();

        assertEquals(2, recent.size());
        assertTrue(recent.get(0).action().length() > 0);
        assertEquals(1L, status.fileCount());
        assertEquals(2L, status.eventCount());
    }
}

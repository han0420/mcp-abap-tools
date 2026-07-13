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
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SapSnapshotServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void createSnapshotRecordsManifestAndListableEntry() throws Exception {
        var stateDir = tempDir.resolve("state");
        var exportDir = tempDir.resolve("export");
        Files.createDirectories(stateDir.resolve("learned/class"));
        Files.writeString(stateDir.resolve("learned/class/ZCL_HELLO.md"), "v1");
        Files.writeString(stateDir.resolve("CHANGELOG.md"), "entry");
        Files.createDirectories(exportDir.resolve("Z_DEMO/se24"));
        Files.writeString(exportDir.resolve("Z_DEMO/se24/ZCL_HELLO.abap"), "source-v1");

        var service = new SapSnapshotService(stateDir, exportDir);
        var snapshotId = service.createSnapshot("learned", "manual", Map.of("label", "before"));

        assertFalse(snapshotId.isBlank());
        assertTrue(Files.exists(stateDir.resolve("snapshots").resolve(snapshotId).resolve("manifest.json")));
        var snapshots = service.listSnapshots(10);
        assertEquals(1, snapshots.size());
        assertEquals(snapshotId, snapshots.get(0).snapshotId());
        assertEquals("learned", snapshots.get(0).scope());
    }

    @Test
    void rollbackLearnedRestoresLearningStateWithoutTouchingExport() throws Exception {
        var stateDir = tempDir.resolve("state");
        var exportDir = tempDir.resolve("export");
        Files.createDirectories(stateDir.resolve("learned/class"));
        Files.writeString(stateDir.resolve("learned/class/ZCL_HELLO.md"), "v1");
        Files.writeString(stateDir.resolve("CHANGELOG.md"), "entry-v1");
        Files.createDirectories(exportDir.resolve("Z_DEMO/se24"));
        Files.writeString(exportDir.resolve("Z_DEMO/se24/ZCL_HELLO.abap"), "source-v1");

        var service = new SapSnapshotService(stateDir, exportDir);
        var snapshotId = service.createSnapshot("learned", "manual", Map.of());

        Files.writeString(stateDir.resolve("learned/class/ZCL_HELLO.md"), "v2");
        Files.writeString(stateDir.resolve("CHANGELOG.md"), "entry-v2");
        Files.writeString(exportDir.resolve("Z_DEMO/se24/ZCL_HELLO.abap"), "source-v2");

        var result = service.rollback(snapshotId, "learned");

        assertTrue(result.restoredFiles().stream().anyMatch(path -> path.contains("learned")));
        assertEquals("v1", Files.readString(stateDir.resolve("learned/class/ZCL_HELLO.md")));
        assertEquals("entry-v1", Files.readString(stateDir.resolve("CHANGELOG.md")));
        assertEquals("source-v2", Files.readString(exportDir.resolve("Z_DEMO/se24/ZCL_HELLO.abap")));
    }

    @Test
    void rollbackSyncRestoresExportTree() throws Exception {
        var stateDir = tempDir.resolve("state");
        var exportDir = tempDir.resolve("export");
        Files.createDirectories(exportDir.resolve("Z_DEMO/se24"));
        Files.writeString(exportDir.resolve("Z_DEMO/se24/ZCL_HELLO.abap"), "source-v1");

        var service = new SapSnapshotService(stateDir, exportDir);
        var snapshotId = service.createSnapshot("sync", "manual", Map.of("label", "sync-before"));

        Files.writeString(exportDir.resolve("Z_DEMO/se24/ZCL_HELLO.abap"), "source-v2");

        var result = service.rollback(snapshotId, "sync");

        assertTrue(result.restoredFiles().stream().anyMatch(path -> path.contains("export")));
        assertEquals("source-v1", Files.readString(exportDir.resolve("Z_DEMO/se24/ZCL_HELLO.abap")));
    }
}

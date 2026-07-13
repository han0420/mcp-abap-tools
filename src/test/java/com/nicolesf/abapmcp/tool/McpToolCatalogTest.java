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

package com.nicolesf.abapmcp.tool;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class McpToolCatalogTest {

    @Test
    void includesCoreReadAndChangeTools() {
        var catalog = new McpToolCatalog();

        assertTrue(catalog.toolNames().contains("sap_connect"));
        assertTrue(catalog.toolNames().contains("sap_search_objects"));
        assertTrue(catalog.toolNames().contains("sap_get_source"));
        assertTrue(catalog.toolNames().contains("sap_get_class_source"));
        assertTrue(catalog.toolNames().contains("sap_get_program_source"));
        assertTrue(catalog.toolNames().contains("sap_get_package_objects"));
        assertTrue(catalog.toolNames().contains("sap_get_ddic_object"));
        assertTrue(catalog.toolNames().contains("sap_where_used"));
        assertTrue(catalog.toolNames().contains("sap_resolve_scope"));
        assertTrue(catalog.toolNames().contains("sap_get_sap_version"));
        assertTrue(catalog.toolNames().contains("sap_sync_scope"));
        assertTrue(catalog.toolNames().contains("sap_sync_function_group"));
        assertTrue(catalog.toolNames().contains("sap_sync_object"));
        assertTrue(catalog.toolNames().contains("sap_sync_package"));
        assertTrue(catalog.toolNames().contains("sap_sync_repository"));
        assertTrue(catalog.toolNames().contains("sap_sync_status"));
        assertTrue(catalog.toolNames().contains("sap_sync_recent_changes"));
        assertTrue(catalog.toolNames().contains("sap_learn_from_object"));
        assertTrue(catalog.toolNames().contains("sap_learn_status"));
        assertTrue(catalog.toolNames().contains("sap_learn_recent_discoveries"));
        assertTrue(catalog.toolNames().contains("sap_skill_learn_insight"));
        assertTrue(catalog.toolNames().contains("sap_skill_create_snapshot"));
        assertTrue(catalog.toolNames().contains("sap_skill_list_snapshots"));
        assertTrue(catalog.toolNames().contains("sap_skill_changelog"));
        assertTrue(catalog.toolNames().contains("sap_skill_rollback"));
        assertTrue(catalog.toolNames().contains("sap_preview_update"));
        assertTrue(catalog.toolNames().contains("sap_update_and_activate"));
    }
}

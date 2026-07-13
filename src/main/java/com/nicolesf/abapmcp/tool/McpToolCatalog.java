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

import java.util.List;

public class McpToolCatalog {

    private static final List<String> TOOL_NAMES = List.of(
            "sap_connect",
            "sap_disconnect",
            "sap_ping",
            "sap_get_system_info",
            "sap_search_objects",
            "sap_get_source",
            "sap_get_class_source",
            "sap_get_program_source",
            "sap_get_metadata",
            "sap_get_package_objects",
            "sap_get_ddic_object",
            "sap_where_used",
            "sap_resolve_scope",
            "sap_get_sap_version",
            "sap_preview_update",
            "sap_update_and_activate",
            "sap_check_source",
            "sap_sync_scope",
            "sap_sync_function_group",
            "sap_sync_object",
            "sap_sync_package",
            "sap_sync_repository",
            "sap_sync_status",
            "sap_sync_recent_changes",
            "sap_learn_from_object",
            "sap_learn_status",
            "sap_learn_recent_discoveries",
            "sap_skill_learn_insight",
            "sap_skill_create_snapshot",
            "sap_skill_list_snapshots",
            "sap_skill_changelog",
            "sap_skill_rollback"
    );

    public List<String> toolNames() {
        return TOOL_NAMES;
    }
}

/*
 * SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
 * SPDX-License-Identifier: Apache-2.0
 *
 * Copyright (C) 2026 movblock. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * You may not use this file under the Apache License except in
 * compliance with that License. You may obtain a copy at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the Apache License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the Apache License for the specific language governing permissions
 * and limitations under the License.
 */

package com.hbm.interfaces.injected;

import com.hbm.packet.ChunkTrackerIndex;
import com.hbm.packet.OutboundBatch;
import com.hbm.packet.action.ServerActions;
import org.jspecify.annotations.Nullable;

public interface SyncRecipient {

    ChunkTrackerIndex.@Nullable Sent hbm$syncSent();

    void hbm$setSyncSent(ChunkTrackerIndex.@Nullable Sent sent);

    @Nullable OutboundBatch hbm$syncBatch();

    void hbm$setSyncBatch(@Nullable OutboundBatch batch);

    ServerActions.@Nullable SentDiagnostics hbm$rbmkDiagnostics();

    void hbm$setRbmkDiagnostics(ServerActions.SentDiagnostics sent);
}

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

package com.hbm.client;

import com.hbm.packet.PacketWire;
import com.hbm.packet.layout.SyncRequestLayout;
import com.hbm.util.ChunkUtil;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class ClientSyncRecovery {
    private static int tick;

    private final Long2ObjectOpenHashMap<Pending> pending = new Long2ObjectOpenHashMap<>();

    public static void request(Level current, BlockPos pos, int type) {
        request(current, pos, type, 1);
    }

    public static void request(Level current, BlockPos pos, int type, int parts) {
        var requests =
                ((com.hbm.interfaces.injected.ClientLevelExtension) (((ClientLevel) current)))
                        .hbm$syncRecovery()
                        .pending;
        Pending pending = requests.get(pos.asLong());
        if (pending == null || pending.type != type)
            requests.put(pos.asLong(), new Pending(pos, type, tick, parts));
        else pending.parts |= parts;
    }

    public static void received(BlockPos pos) {
        received(pos, 1);
    }

    public static void received(BlockPos pos, int parts) {
        var requests =
                ((com.hbm.interfaces.injected.ClientLevelExtension) (Minecraft.getInstance().level))
                        .hbm$syncRecovery()
                        .pending;
        Pending pending = requests.get(pos.asLong());
        if (pending != null && (pending.parts &= ~parts) == 0) requests.remove(pos.asLong());
    }

    public static void tick() {
        ClientLevel current = Minecraft.getInstance().level;
        tick++;
        if (current == null) return;
        var requests =
                ((com.hbm.interfaces.injected.ClientLevelExtension) (current))
                        .hbm$syncRecovery()
                        .pending;
        if (requests.isEmpty()) return;
        var entries = requests.values().iterator();
        while (entries.hasNext()) {
            Pending pending = entries.next();
            if (tick - pending.created > 200) {
                entries.remove();
                continue;
            }
            if (tick < pending.next) continue;
            BlockEntity be = ChunkUtil.blockEntityIfLoaded(current, pending.pos);
            if (be == null
                    || BuiltInRegistries.BLOCK_ENTITY_TYPE.getId(be.getType()) != pending.type)
                continue;
            PacketWire.sendToServer(SyncRequestLayout.encode(pending.pos));
            pending.next = tick + 20;
        }
    }

    private static final class Pending {
        final BlockPos pos;
        final int type, created;
        int next;
        int parts;

        Pending(BlockPos pos, int type, int tick, int parts) {
            this.pos = pos;
            this.type = type;
            this.created = tick;
            this.parts = parts;
        }
    }
}

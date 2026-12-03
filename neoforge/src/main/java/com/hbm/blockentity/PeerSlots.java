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

package com.hbm.blockentity;

import com.hbm.interfaces.injected.TransitionHost;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

public final class PeerSlots<T extends BlockEntity> implements TransitionWatch.Watcher {

    private final BlockEntity[] peers;

    public PeerSlots(int size) {
        peers = new BlockEntity[size];
    }

    public int size() {
        return peers.length;
    }

    @SuppressWarnings("unchecked")
    public @Nullable T get(int slot) {
        return (T) peers[slot];
    }

    public void set(int slot, @Nullable T peer) {
        BlockEntity held = peers[slot];
        if (held == peer) return;
        if (held != null) leave(held);
        peers[slot] = peer;
        if (peer != null)
            ((TransitionHost) peer.getLevel())
                    .hbm$transitions()
                    .watch(peer.getBlockPos().asLong(), this);
    }

    public void clear() {
        for (int i = 0; i < peers.length; i++) {
            BlockEntity held = peers[i];
            if (held == null) continue;
            peers[i] = null;
            leave(held);
        }
    }

    @Override
    public void gone(BlockEntity be, boolean expired) {
        for (int i = 0; i < peers.length; i++) {
            if (peers[i] == be) {
                peers[i] = null;
                leave(be);
                return;
            }
        }
    }

    private void leave(BlockEntity peer) {
        ((TransitionHost) peer.getLevel())
                .hbm$transitions()
                .unwatch(peer.getBlockPos().asLong(), this);
    }
}

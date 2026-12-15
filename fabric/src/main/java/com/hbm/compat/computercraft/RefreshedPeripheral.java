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

package com.hbm.compat.computercraft;

import net.minecraft.world.level.block.entity.BlockEntity;

public abstract class RefreshedPeripheral<BE extends BlockEntity>
        extends BlockEntityPeripheral<BE> {

    int refreshIndex;

    protected RefreshedPeripheral(BE machine, String type) {
        super(machine, type);
    }

    protected abstract void refresh();

    final void issue() {
        refresh();
        SnapshotRefresh.of(target).add(this);
    }

    @Override
    public void sever() {
        SnapshotRefresh.of(target).remove(this);
        super.sever();
    }

    @Override
    public void rearm(BlockEntity be) {
        super.rearm(be);
        SnapshotRefresh.of(be).add(this);
    }
}

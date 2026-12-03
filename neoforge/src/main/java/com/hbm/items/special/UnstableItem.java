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

package com.hbm.items.special;

import com.hbm.entity.logic.NukeExplosionMK5Entity;
import com.hbm.handler.UnstableFuses;
import com.hbm.interfaces.DroppedItemUpdateHandler;
import com.hbm.items.ModDataComponents;
import com.hbm.sound.ModSounds;
import com.hbm.util.GameTime;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import org.jspecify.annotations.Nullable;

public class UnstableItem extends Item implements DroppedItemUpdateHandler {

    public static final int RADIUS = 350;
    public static final int TIMER = 200;

    private final int fuseTicks;

    public UnstableItem(Properties properties) {
        this(properties, TIMER);
    }

    protected UnstableItem(Properties properties, int fuseTicks) {
        super(properties);
        if (fuseTicks <= 0)
            throw new IllegalArgumentException("Nonpositive unstable fuse duration");
        this.fuseTicks = fuseTicks;
    }

    protected final int elapsedTicks(ItemStack stack, long gameTime) {
        Long ends = stack.get(ModDataComponents.UNSTABLE_AT.get());
        if (ends == null) return 0;
        return (int) Math.max(0L, Math.min(fuseTicks, fuseTicks - (ends - gameTime)));
    }

    public static boolean hasSpentFuse(ItemStack stack, long gameTime) {
        return gameTime >= fuseEnd(stack);
    }

    public static long fuseEnd(ItemStack stack) {
        if (!(stack.getItem() instanceof UnstableItem)) return Long.MAX_VALUE;
        Long ends = stack.get(ModDataComponents.UNSTABLE_AT.get());
        return ends == null ? Long.MAX_VALUE : ends;
    }

    public void expire(
            ServerLevel level, double x, double y, double z, int count, @Nullable Entity carrier) {
        detonate(level, x, y, z);
    }

    public static void detonate(ServerLevel level, double x, double y, double z) {
        level.addFreshEntity(NukeExplosionMK5Entity.statFac(level, RADIUS, x, y, z));
        level.playSound(
                null,
                BlockPos.containing(x, y, z),
                ModSounds.OLD_EXPLOSION.get(),
                SoundSource.PLAYERS,
                1.0F,
                1.0F);
    }

    private void arm(ItemStack stack, ServerLevel level, Entity owner) {
        if (stack.isEmpty()) return;
        long now = level.getGameTime();
        Long ends = stack.get(ModDataComponents.UNSTABLE_AT.get());
        if (ends == null) {
            ends = now + fuseTicks - 1;
            stack.set(ModDataComponents.UNSTABLE_AT.get(), ends);
        }
        UnstableFuses.arm(owner, ends);
    }

    @Override
    public void inventoryTick(
            ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
        arm(stack, level, entity);
    }

    @Override
    public boolean updateDroppedItem(ItemEntity entity) {
        if (entity.level() instanceof ServerLevel level) arm(entity.getItem(), level, entity);
        return false;
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> adder,
            TooltipFlag flag) {
        adder.accept(
                Component.translatable(
                        "desc.item.unstable.decay",
                        (elapsedTicks(stack, GameTime.ticks()) * 100 / fuseTicks) + "%"));
    }
}

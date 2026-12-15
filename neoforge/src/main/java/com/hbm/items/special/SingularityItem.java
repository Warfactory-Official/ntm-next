/*
 * SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
 * SPDX-FileCopyrightText: HbmMods (The Bobcat)
 * SPDX-License-Identifier: LGPL-3.0-only
 *
 * Copyright (C) 2026 movblock. All rights reserved.
 * Copyright (C) HbmMods (The Bobcat). All rights reserved.
 * DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS FILE HEADER.
 *
 * This code is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License version 3 only,
 * as published by the Free Software Foundation.
 * This code is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public
 * License for more details.
 * 
 * You should have received a copy of the GNU Lesser General Public License
 * along with this code. If not, see <https://www.gnu.org/licenses/>.
 *
 * Under GPLv3 §7(c) and §7(e), these additional terms apply to LGPL-covered
 * material authored by movblock:
 *
 * - the license grants no rights to the name "NTM NEXT";
 * - a modified version must not be named NTM NEXT or presented as the
 *   official release, and must be marked as different from it.
 *
 * Accurately identifying a work as derived from NTM NEXT does not violate
 * these additional terms, provided it is clearly distinguished from the
 * official release and does not imply endorsement. Ports are encouraged to
 * acknowledge NTM NEXT as their upstream project and provide a link to it.
 */

package com.hbm.items.special;

import com.hbm.data.ItemData;
import com.hbm.entity.effect.BlackHoleEntity;
import com.hbm.entity.effect.RagingVortexEntity;
import com.hbm.entity.effect.VortexEntity;
import com.hbm.explosion.vanillant.ComposableExplosion;
import com.hbm.explosion.vanillant.standard.SmallExplosionEffect;
import com.hbm.explosion.vanillant.standard.WeaponExplosionEntityProcessor;
import com.hbm.interfaces.DroppedItemUpdateHandler;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

public class SingularityItem extends Item implements DroppedItemUpdateHandler {

    public enum EnumSingularityType {
        PROTO,
        STANDARD,
        BHOLE,
        SPARK
    }

    private final EnumSingularityType type;

    public SingularityItem(Properties properties, EnumSingularityType type) {
        super(properties);
        this.type = type;
    }

    @Override
    public boolean updateDroppedItem(ItemEntity entity) {
        if (!entity.onGround() || !ItemData.DROP_SINGULARITY.get()) return false;

        Level level = entity.level();
        switch (type) {
            case PROTO ->
                    new ComposableExplosion(level, entity.getX(), entity.getY(), entity.getZ(), 5F)
                            .entityProcessor(
                                    new WeaponExplosionEntityProcessor(0.5, 250F)
                                            .piercing(15F, 0.5F))
                            .effects(new SmallExplosionEffect(5, 1F, 0.5F))
                            .explode();
            case STANDARD -> spawn(entity, new VortexEntity(level, 1.5F));
            case BHOLE -> spawn(entity, new BlackHoleEntity(level, 1.5F));
            case SPARK -> spawn(entity, new RagingVortexEntity(level, 3.5F));
        }
        entity.discard();
        return true;
    }

    private static void spawn(ItemEntity at, Entity well) {
        well.setPos(at.getX(), at.getY(), at.getZ());
        at.level().addFreshEntity(well);
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> adder,
            TooltipFlag flag) {
        adder.accept(
                Component.literal("[")
                        .append(Component.translatable("trait.drop"))
                        .append("]")
                        .withStyle(ChatFormatting.RED));
    }
}

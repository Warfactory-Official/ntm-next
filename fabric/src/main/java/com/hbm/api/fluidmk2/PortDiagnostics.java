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

package com.hbm.api.fluidmk2;

import com.hbm.api.energymk2.EnergyHandler;
import com.hbm.blockentity.machine.ChimneyBaseBlockEntity;
import com.hbm.blockentity.machine.CustomMachineBlockEntity;
import com.hbm.blockentity.machine.PWRControllerBlockEntity;
import com.hbm.blockentity.machine.storage.FluidBarrelBlockEntity;
import com.hbm.blocks.machine.RadioboxBlock;
import com.hbm.blocks.machine.rbmk.RBMKBlock;
import com.hbm.blocks.machine.rbmk.RBMKLoaderBlock;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.capability.MachineCaps;
import com.hbm.capability.NtmCapabilities.CapRole;
import com.hbm.capability.port.CapabilityPortProvider;
import com.hbm.config.HbmConfig;
import com.hbm.config.RuntimeConfig;
import com.hbm.handler.threading.TargetPoint;
import com.hbm.inventory.fluid.NTMFluidProperties;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.packet.ClientEventConstants;
import com.hbm.packet.PacketWire;
import com.hbm.packet.layout.DebugParticleLayout;
import com.hbm.packet.threading.EncodedPayload;
import com.hbm.platform.ServerEvents;
import com.hbm.uninos.graph.EndpointRegistry;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.Fluids;

public final class PortDiagnostics {
    private static final CapRole[] ROLES = {
        CapRole.POWER_IN, CapRole.POWER_OUT, CapRole.FLUID_IN, CapRole.FLUID_OUT
    };

    private PortDiagnostics() {}

    public static void configChanged() {
        if (!((RuntimeConfig) HbmConfig.RUNTIME).debugPorts()) return;
        var server = ServerEvents.getCurrentServer();
        if (server == null) return;
        if (!server.isSameThread()) {
            server.execute(PortDiagnostics::configChanged);
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                    .hbm$endpoints()
                    .forEachOwner(
                            level,
                            MachineCaps.POWER_IN,
                            owner ->
                                    RadioboxBlock.scheduleDiagnostics(
                                            level, owner.getBlockPos(), owner.getBlockState()));
        }
    }

    public static void tick(BlockEntity owner) {
        tick(owner, PacketWire::sendToAllAround);
    }

    static void tick(BlockEntity owner, BiConsumer<EncodedPayload, TargetPoint> visitor) {
        if (!((RuntimeConfig) HbmConfig.RUNTIME).debugPorts()) return;
        if (!(owner.getLevel() instanceof ServerLevel level)) return;
        int domains = MachineCaps.declaredDomains(owner);
        if ((domains
                        & (MachineCaps.POWER_IN
                                | MachineCaps.POWER_OUT
                                | MachineCaps.FLUID_IN
                                | MachineCaps.FLUID_OUT))
                == 0) return;
        BlockPos core = owner.getBlockPos();
        if (owner instanceof CustomMachineBlockEntity custom && !custom.assembled) return;
        if (owner instanceof PWRControllerBlockEntity pwr && !pwr.assembled) return;
        for (CapRole role : ROLES) {
            if ((domains & role.bit) == 0) continue;
            Long2IntOpenHashMap seen = new Long2IntOpenHashMap();
            faces(
                    level,
                    owner,
                    role,
                    (cell, side) -> {
                        long key = cell.asLong();
                        int bit = 1 << side.ordinal();
                        int previous = seen.get(key);
                        if ((previous & bit) != 0) return;
                        seen.put(key, previous | bit);
                        LevelChunk cellChunk =
                                MultiblockCoreBlock.readableChunk(level, cell.getX(), cell.getZ());
                        if (cellChunk == null) return;
                        if (!cell.equals(core)) {
                            EndpointRegistry.Endpoint endpoint =
                                    ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                                            .hbm$endpoints()
                                            .declared(key);
                            if (endpoint != null) {
                                if (endpoint.owner() != core.asLong()
                                        || (endpoint.domains() & role.bit) == 0
                                        || !endpoint.isOpen(side)) return;
                            } else if (MultiblockSurface.recordedCorePacked(
                                            level, cell.getX(), cell.getY(), cell.getZ())
                                    != core.asLong()) return;
                        }
                        boolean receiving = role == CapRole.POWER_IN || role == CapRole.FLUID_IN;
                        if (role == CapRole.POWER_IN || role == CapRole.POWER_OUT) {
                            if (!MachineCaps.accepts(owner, side, role)) return;
                            EnergyHandler handler =
                                    owner instanceof EnergyHandler energy ? energy : null;
                            if (owner instanceof CapabilityPortProvider host) {
                                var port = host.energyAccess(cell, side);
                                if (port != null) handler = port.as(EnergyHandler.class, role);
                            }
                            if (handler == null) return;
                            emit(level, cell, side, receiving, false, 0xFFFFFF, visitor);
                        } else {
                            FluidHandler handler =
                                    owner instanceof FluidHandler fluid ? fluid : null;
                            if (owner instanceof CapabilityPortProvider host) {
                                var port = host.fluidAccess(cell, side);
                                if (port != null) handler = port.as(FluidHandler.class, role);
                            }
                            if (handler == null || receiving && !handler.netSubscribed()) return;
                            if (!MachineCaps.accepts(owner, FluidFace.any(side), role)) return;
                            if (handler instanceof ChimneyBaseBlockEntity) {
                                for (var fluid : FluidPipeGraph.smokes()) {
                                    if (!MachineCaps.accepts(
                                            owner, FluidFace.of(side, fluid), role)) continue;
                                    var property = NTMFluidProperties.get(fluid);
                                    assert property != null;
                                    emit(
                                            level,
                                            cell,
                                            side,
                                            receiving,
                                            true,
                                            property.color(),
                                            visitor);
                                }
                            } else
                                visitDiagnosticTanks(
                                        handler,
                                        role,
                                        tank -> {
                                            var fluid = tank.getDeclaredFluid();
                                            if (fluid == null || fluid == Fluids.EMPTY) return;
                                            if (!MachineCaps.accepts(
                                                    owner, FluidFace.of(side, fluid), role)) return;
                                            var property =
                                                    NTMFluidProperties.get(tank.getTankType());
                                            assert property != null;
                                            emit(
                                                    level,
                                                    cell,
                                                    side,
                                                    receiving,
                                                    true,
                                                    property.color(),
                                                    visitor);
                                        });
                        }
                    });
        }
    }

    private static void visitDiagnosticTanks(
            FluidHandler handler, CapRole role, Consumer<FluidTankNTM> visitor) {
        if (handler instanceof FluidBarrelBlockEntity barrel) {
            for (int i = 0; i < barrel.tankCount(); i++) visitor.accept(barrel.tank(i));
        } else FluidPassthrough.visitTanks(handler, role, visitor);
    }

    private static void faces(
            ServerLevel level,
            BlockEntity owner,
            CapRole role,
            MultiblockSurface.ActiveFaceVisitor visitor) {
        BlockPos core = owner.getBlockPos();
        boolean fluid = role == CapRole.FLUID_IN || role == CapRole.FLUID_OUT;
        if (fluid && owner.getBlockState().getBlock() instanceof RBMKBlock) {
            RBMKLoaderBlock.visitFluidContacts(level, core, true, visitor::face);
        } else if (owner.getBlockState().getBlock() instanceof MultiblockCoreBlock folded) {
            MultiblockSurface.forEachActiveFace(
                    folded,
                    core,
                    MultiblockCoreBlock.coreFacing(owner.getBlockState()),
                    role,
                    visitor);
        } else if (owner instanceof CustomMachineBlockEntity custom) {
            custom.visitFluidContactCells(
                    cell -> {
                        for (Direction side : Direction.VALUES) visitor.face(cell, side);
                    });
        } else if (fluid && owner instanceof FluidFlushSender sender) {
            FlushLanes lanes = new FlushLanes(sender);
            sender.declareFlush(lanes);
            if (lanes.lanes().isEmpty()) {
                for (Direction side : Direction.VALUES) visitor.face(core, side);
            } else
                for (FlushLane lane : lanes.lanes()) {
                    lane.faces()
                            .collect(
                                    level,
                                    core,
                                    (contact, targetSide) ->
                                            visitor.face(
                                                    contact.relative(targetSide),
                                                    targetSide.getOpposite()));
                }
        } else {
            for (Direction side : Direction.VALUES) visitor.face(core, side);
        }
    }

    private static void emit(
            ServerLevel level,
            BlockPos cell,
            Direction side,
            boolean receiving,
            boolean fluid,
            int color,
            BiConsumer<EncodedPayload, TargetPoint> visitor) {
        BlockPos connection = cell.relative(side);
        BlockPos offset = connection.relative(side);
        int x = offset.getX(), y = offset.getY(), z = offset.getZ();
        if (!receiving) {
            x -= side.getStepX();
            y -= side.getStepY();
            z -= side.getStepZ();
        }
        double px = x + 0.5 - side.getStepX() * 0.5 + level.getRandom().nextDouble() * 0.5 - 0.25;
        double py = y + 0.5 - side.getStepY() * 0.5 + level.getRandom().nextDouble() * 0.5 - 0.25;
        double pz = z + 0.5 - side.getStepZ() * 0.5 + level.getRandom().nextDouble() * 0.5 - 0.25;
        double motion = receiving ? -0.1 : 0.1;
        visitor.accept(
                DebugParticleLayout.encode(
                        px,
                        py,
                        pz,
                        side.getStepX() * motion,
                        side.getStepY() * motion,
                        side.getStepZ() * motion,
                        fluid
                                ? ClientEventConstants.DEBUG_MODE_NETWORK_FLUID
                                : ClientEventConstants.DEBUG_MODE_NETWORK_POWER,
                        color,
                        1F,
                        ""),
                new TargetPoint(level, px, py, pz, 25));
    }
}

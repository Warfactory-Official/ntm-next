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

import com.hbm.api.fluidmk2.FluidPipeTintData;
import com.hbm.client.ClientGameTime;
import com.hbm.client.ClientSyncRecovery;
import com.hbm.client.model.SectionGeometryIndex;
import com.hbm.client.particle.ContrailEffect;
import com.hbm.client.particle.DebrisEffect;
import com.hbm.client.particle.RadiationFogEffect;
import com.hbm.client.particle.RocketFlameEffect;
import com.hbm.client.render.AssemblyMarkers;
import com.hbm.client.render.MultiblockOutline;
import com.hbm.client.render.sky.SkyEffect;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

public interface ClientLevelExtension extends ClientCoreHintAccess, TransitionHost {
    SectionGeometryIndex hbm$sectionGeometryIndex();

    MultiblockOutline hbm$multiblockOutline();

    @Nullable BlockEntity hbm$retainedBlockEntity(BlockPos pos);

    ClientSyncRecovery hbm$syncRecovery();

    Long2LongOpenHashMap hbm$no9Written();

    Long2ObjectOpenHashMap<AssemblyMarkers.Marker> hbm$assemblyMarkers();

    ClientGameTime.Floors hbm$clockFloors();

    List<RocketFlameEffect> hbm$rocketFlames();

    List<RadiationFogEffect> hbm$radFogs();

    List<ContrailEffect> hbm$contrails();

    List<DebrisEffect> hbm$debrisEffects();

    List<SkyEffect> hbm$skyEffects();

    FluidPipeTintData.Cache hbm$pipeTints();
}

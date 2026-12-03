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

package com.hbm.client.model;

import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.registration.Registrar;
import com.hbm.registration.RegistryHandle;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

public final class OccluderMasks {
    static final double SOLID = 0.9;
    private static final int SAMPLES = 8;
    private static final float[] JITTER = {0.0137F, 0.0071F, 0.0103F};
    private static final float TIE = 1.0E-4F;
    private static final int CUTOUT_ALPHA = 128;
    private static final double MIN_PROJECTED_AREA = 3.6;
    private static volatile IdentityHashMap<BlockState, Mask> published = new IdentityHashMap<>();

    private OccluderMasks() {}

    record Mask(int x0, int y0, int z0, int sx, int sy, int sz, BitSet solid) {
        static final Mask EMPTY = new Mask(0, 0, 0, 0, 0, 0, new BitSet());

        boolean solid(int x, int y, int z) {
            x -= x0;
            y -= y0;
            z -= z0;
            return x >= 0
                    && y >= 0
                    && z >= 0
                    && x < sx
                    && y < sy
                    && z < sz
                    && solid.get((x * sy + y) * sz + z);
        }
    }

    record Derived(
            IdentityHashMap<BlockState, Mask> masks,
            IdentityHashMap<BlockStateModel, SectionGeometry.Mesh> meshes) {}

    static Derived derive(Map<BlockState, BlockStateModel> models) {
        var distinct = new IdentityHashMap<BlockStateModel, Integer>();
        var owners = new ArrayList<BlockState>();
        for (RegistryHandle<? extends Block> handle : Registrar.registeredBlocks) {
            for (BlockState state : handle.get().getStateDefinition().getPossibleStates()) {
                BlockStateModel model = models.get(state);
                if (model != null
                        && state.getRenderShape() == RenderShape.MODEL
                        && !distinct.containsKey(model)) {
                    distinct.put(model, owners.size());
                    owners.add(state);
                }
            }
        }
        MeshKey[] meshes = new MeshKey[owners.size()];
        var byParts = new ConcurrentHashMap<PartsKey, MeshKey>();
        IntStream.range(0, meshes.length)
                .parallel()
                .forEach(
                        i -> {
                            BlockState state = owners.get(i);
                            List<BlockStateModelPart> parts = new ArrayList<>();
                            models.get(state).collectParts(RandomSource.create(0), parts);
                            meshes[i] =
                                    byParts.computeIfAbsent(
                                            new PartsKey(parts),
                                            key -> {
                                                List<TextureAtlasSprite> sprites =
                                                        new ArrayList<>();
                                                return new MeshKey(
                                                        SectionGeometry.mesh(parts, state, sprites),
                                                        sprites);
                                            });
                        });
        var unique = new HashMap<MeshKey, Integer>();
        int[] maskOf = new int[meshes.length];
        for (int i = 0; i < meshes.length; i++)
            maskOf[i] = unique.computeIfAbsent(meshes[i], key -> unique.size());
        MeshKey[] keys = new MeshKey[unique.size()];
        unique.forEach((key, index) -> keys[index] = key);
        Mask[] masks = new Mask[keys.length];
        IntStream.range(0, masks.length)
                .parallel()
                .forEach(i -> masks[i] = mask(keys[i].mesh(), keys[i].sprites()));
        var result = new IdentityHashMap<BlockState, Mask>();
        for (RegistryHandle<? extends Block> handle : Registrar.registeredBlocks) {
            for (BlockState state : handle.get().getStateDefinition().getPossibleStates()) {
                BlockStateModel model = models.get(state);
                if (model == null) continue;
                result.put(
                        state,
                        state.getRenderShape() == RenderShape.MODEL
                                ? masks[maskOf[distinct.get(model)]]
                                : Mask.EMPTY);
            }
        }
        var captured = new IdentityHashMap<BlockStateModel, SectionGeometry.Mesh>();
        distinct.forEach((model, index) -> captured.put(model, meshes[index].mesh()));
        return new Derived(result, captured);
    }

    static void publish(IdentityHashMap<BlockState, Mask> masks) {
        published = masks;
    }

    private record PartsKey(List<BlockStateModelPart> parts) {
        @Override
        public boolean equals(Object other) {
            if (!(other instanceof PartsKey key) || parts.size() != key.parts.size()) return false;
            for (int i = 0; i < parts.size(); i++)
                if (parts.get(i) != key.parts.get(i)) return false;
            return true;
        }

        @Override
        public int hashCode() {
            int hash = 1;
            for (var part : parts) hash = hash * 31 + System.identityHashCode(part);
            return hash;
        }
    }

    private record MeshKey(SectionGeometry.Mesh mesh, List<TextureAtlasSprite> sprites) {
        private static final int CUTOUT = ChunkSectionLayer.CUTOUT.ordinal();

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof MeshKey key)) return false;
            byte[] layers = mesh.layers();
            if (!Arrays.equals(layers, key.mesh.layers())) return false;
            float[] vertices = mesh.vertices(), compared = key.mesh.vertices();
            for (int quad = 0; quad < layers.length; quad++) {
                boolean cutout = layers[quad] == CUTOUT;
                if (cutout && !Objects.equals(sprites.get(quad), key.sprites.get(quad)))
                    return false;
                int components = cutout ? 5 : 3;
                for (int vertex = 0; vertex < 4; vertex++) {
                    int base = (quad * 4 + vertex) * 5;
                    for (int component = 0; component < components; component++) {
                        if (Float.floatToIntBits(vertices[base + component])
                                != Float.floatToIntBits(compared[base + component])) return false;
                    }
                }
            }
            return true;
        }

        @Override
        public int hashCode() {
            byte[] layers = mesh.layers();
            float[] vertices = mesh.vertices();
            int hash = Arrays.hashCode(layers);
            for (int quad = 0; quad < layers.length; quad++) {
                boolean cutout = layers[quad] == CUTOUT;
                if (cutout) hash = 31 * hash + Objects.hashCode(sprites.get(quad));
                int components = cutout ? 5 : 3;
                for (int vertex = 0; vertex < 4; vertex++) {
                    int base = (quad * 4 + vertex) * 5;
                    for (int component = 0; component < components; component++) {
                        hash = 31 * hash + Float.floatToIntBits(vertices[base + component]);
                    }
                }
            }
            return hash;
        }
    }

    public static float shade(BlockState state, BlockGetter level, BlockPos pos) {
        var table = published;
        Mask own = table.get(state);
        if (own == null) return Float.NaN;
        if (own.solid(0, 0, 0)) return 0.2F;
        if (MultiblockSurface.isFoldedCell(state)) {
            BlockPos core = MultiblockSurface.clientCoreOf(level, pos);
            Mask owner = core == null ? null : table.get(level.getBlockState(core));
            if (owner != null
                    && owner.solid(
                            pos.getX() - core.getX(),
                            pos.getY() - core.getY(),
                            pos.getZ() - core.getZ())) {
                return 0.2F;
            }
        }
        return 1.0F;
    }

    static Mask mask(SectionGeometry.Mesh mesh, List<TextureAtlasSprite> sprites) {
        float[] vertices = mesh.vertices();
        byte[] layers = mesh.layers();
        int translucent = ChunkSectionLayer.TRANSLUCENT.ordinal();
        int cutout = ChunkSectionLayer.CUTOUT.ordinal();

        int count = 0;
        for (byte layer : layers) if (layer != translucent) count += 2;
        if (count == 0) return Mask.EMPTY;
        float[] p = new float[count * 9];
        float[] uv = new float[count * 6];
        TextureAtlasSprite[] alpha = new TextureAtlasSprite[count];
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, minZ = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
        int t = 0;
        for (int q = 0; q < layers.length; q++) {
            if (layers[q] == translucent) continue;
            for (int[] corners : SPLIT) {
                for (int c = 0; c < 3; c++) {
                    int base = (q * 4 + corners[c]) * 5;
                    float x = vertices[base], y = vertices[base + 1], z = vertices[base + 2];
                    int at = t * 9 + c * 3;
                    p[at] = x;
                    p[at + 1] = y;
                    p[at + 2] = z;
                    minX = Math.min(minX, x);
                    maxX = Math.max(maxX, x);
                    minY = Math.min(minY, y);
                    maxY = Math.max(maxY, y);
                    minZ = Math.min(minZ, z);
                    maxZ = Math.max(maxZ, z);
                    uv[t * 6 + c * 2] = vertices[base + 3];
                    uv[t * 6 + c * 2 + 1] = vertices[base + 4];
                }
                if (layers[q] == cutout) alpha[t] = sprites.get(q);
                t++;
            }
        }

        float[] min = {minX, minY, minZ}, max = {maxX, maxY, maxZ};
        int[] lo = new int[3], size = new int[3];
        for (int axis = 0; axis < 3; axis++) {
            lo[axis] = (int) Math.floor(min[axis]);
            size[axis] = (int) Math.ceil(max[axis]) - lo[axis];
            if (size[axis] <= 0) return Mask.EMPTY;
        }
        if (size[0] == 1
                && size[1] == 1
                && size[2] == 1
                && projectedArea(p, count) < MIN_PROJECTED_AREA) {
            return Mask.EMPTY;
        }
        byte[] role = sheets(p, count);
        int[] n = {size[0] * SAMPLES, size[1] * SAMPLES, size[2] * SAMPLES};
        float[][] samples = new float[3][];
        for (int axis = 0; axis < 3; axis++) {
            samples[axis] = new float[n[axis]];
            for (int i = 0; i < n[axis]; i++) samples[axis][i] = sample(lo, axis, i);
        }
        int[] stride = {n[1] * n[2], n[2], 1};
        byte[] votes = new byte[n[0] * n[1] * n[2]];
        Line line = new Line(count);
        int[] range = new int[count * 4];
        float[] edges = new float[count * 10];
        for (int axis = 0; axis < 3; axis++) {
            int u = (axis + 1) % 3, w = (axis + 2) % 3;
            int columns = n[w] + 1;
            int[] start = candidates(p, role, count, axis, u, w, lo, n, range, edges);
            line.index(start[start.length - 1], start.length - 1);
            rasterize(
                    line,
                    start,
                    columns,
                    range,
                    edges,
                    uv,
                    alpha,
                    role,
                    count,
                    samples[u],
                    samples[w]);
            float[] along = samples[axis];
            boolean uInner = stride[u] < stride[w];
            int outer = uInner ? n[w] : n[u], inner = uInner ? n[u] : n[w];
            for (int o = 0; o < outer; o++) {
                for (int i = 0; i < inner; i++) {
                    int iu = uInner ? i : o, iw = uInner ? o : i;
                    int index = iu * columns + iw;
                    int hits = line.filled[index];
                    if (hits == 0) continue;
                    line.group(start[index], hits);
                    if (line.groups == 0 && line.sheets == 0) continue;
                    line.vote(votes, along, iu * stride[u] + iw * stride[w], stride[axis]);
                }
            }
        }
        return new Mask(lo[0], lo[1], lo[2], size[0], size[1], size[2], solid(votes, n, size));
    }

    private static int[] candidates(
            float[] p,
            byte[] role,
            int count,
            int axis,
            int u,
            int w,
            int[] lo,
            int[] n,
            int[] range,
            float[] edges) {
        int columns = n[w] + 1;
        int[] start = new int[(n[u] + 1) * columns + 1];
        for (int tri = 0; tri < count; tri++) {
            range[tri * 4] = 1;
            range[tri * 4 + 1] = 0;
            if (role[tri] == PARTNER) continue;
            int b = tri * 9, e = tri * 10;
            float au = p[b + u], aw = p[b + w];
            float e1u = p[b + 3 + u] - au, e1w = p[b + 3 + w] - aw;
            float e2u = p[b + 6 + u] - au, e2w = p[b + 6 + w] - aw;
            float area = e1u * e2w - e1w * e2u;
            if (Math.abs(area) < 1.0E-12F) continue;
            float a = p[b + axis];
            edges[e] = au;
            edges[e + 1] = aw;
            edges[e + 2] = e1u;
            edges[e + 3] = e1w;
            edges[e + 4] = e2u;
            edges[e + 5] = e2w;
            edges[e + 6] = area;
            edges[e + 7] = a;
            edges[e + 8] = p[b + 3 + axis] - a;
            edges[e + 9] = p[b + 6 + axis] - a;
            int u0 = first(tri, p, u, lo, n), u1 = last(tri, p, u, lo, n);
            int w0 = first(tri, p, w, lo, n), w1 = last(tri, p, w, lo, n);
            range[tri * 4] = u0;
            range[tri * 4 + 1] = u1;
            range[tri * 4 + 2] = w0;
            range[tri * 4 + 3] = w1;
            if (u0 > u1 || w0 > w1) continue;
            start[u0 * columns + w0]++;
            start[u0 * columns + w1 + 1]--;
            start[(u1 + 1) * columns + w0]--;
            start[(u1 + 1) * columns + w1 + 1]++;
        }
        for (int iu = 0; iu <= n[u]; iu++) {
            for (int iw = 0; iw <= n[w]; iw++) {
                int i = iu * columns + iw;
                if (iu > 0) start[i] += start[i - columns];
                if (iw > 0) start[i] += start[i - 1];
                if (iu > 0 && iw > 0) start[i] -= start[i - columns - 1];
            }
        }
        int total = 0;
        for (int i = 0; i < start.length - 1; i++) {
            int candidates = start[i];
            start[i] = total;
            total += candidates;
        }
        start[start.length - 1] = total;
        return start;
    }

    private static void rasterize(
            Line line,
            int[] start,
            int columns,
            int[] range,
            float[] edges,
            float[] uv,
            TextureAtlasSprite[] alpha,
            byte[] role,
            int count,
            float[] su,
            float[] sw) {
        for (int tri = 0; tri < count; tri++) {
            int u0 = range[tri * 4], u1 = range[tri * 4 + 1];
            if (u0 > u1) continue;
            int w0 = range[tri * 4 + 2], w1 = range[tri * 4 + 3];
            int e = tri * 10;
            float au = edges[e], aw = edges[e + 1], e1u = edges[e + 2], e1w = edges[e + 3];
            float e2u = edges[e + 4], e2w = edges[e + 5], area = edges[e + 6];
            float a = edges[e + 7], da1 = edges[e + 8], da2 = edges[e + 9];
            TextureAtlasSprite sprite = alpha[tri];
            byte kind = role[tri] == SHEET ? 0 : area < 0 ? (byte) 1 : (byte) -1;
            for (int iu = u0; iu <= u1; iu++) {
                float du = su[iu] - au;
                for (int iw = w0; iw <= w1; iw++) {
                    float dw = sw[iw] - aw;
                    float l1 = (du * e2w - dw * e2u) / area, l2 = (e1u * dw - e1w * du) / area;
                    if (l1 < 0 || l2 < 0 || l1 + l2 > 1) continue;
                    if (sprite != null && !opaque(sprite, uv, tri * 6, l1, l2)) continue;
                    int index = iu * columns + iw;
                    int slot = start[index] + line.filled[index]++;
                    line.dist[slot] = a + l1 * da1 + l2 * da2;
                    line.kind[slot] = kind;
                }
            }
        }
    }

    private static boolean opaque(
            TextureAtlasSprite sprite, float[] uv, int c, float l1, float l2) {
        float tu = uv[c] + l1 * (uv[c + 2] - uv[c]) + l2 * (uv[c + 4] - uv[c]);
        float tv = uv[c + 1] + l1 * (uv[c + 3] - uv[c + 1]) + l2 * (uv[c + 5] - uv[c + 1]);
        return alpha(sprite, tu, tv) >= CUTOUT_ALPHA;
    }

    private static BitSet solid(byte[] votes, int[] n, int[] size) {
        BitSet solid = new BitSet(size[0] * size[1] * size[2]);
        int required = (int) Math.ceil(SOLID * 2 * SAMPLES * SAMPLES * SAMPLES);
        for (int cx = 0; cx < size[0]; cx++) {
            for (int cy = 0; cy < size[1]; cy++) {
                for (int cz = 0; cz < size[2]; cz++) {
                    int score = 0;
                    for (int kx = 0; kx < SAMPLES; kx++) {
                        for (int ky = 0; ky < SAMPLES; ky++) {
                            for (int kz = 0; kz < SAMPLES; kz++) {
                                int vote =
                                        votes[
                                                ((cx * SAMPLES + kx) * n[1] + cy * SAMPLES + ky)
                                                                * n[2]
                                                        + cz * SAMPLES
                                                        + kz];
                                score += vote > 3 ? 2 : vote == 3 ? 1 : 0;
                            }
                        }
                    }
                    if (score >= required) solid.set((cx * size[1] + cy) * size[2] + cz);
                }
            }
        }
        return solid;
    }

    private static final int[][] SPLIT = {{0, 1, 2}, {0, 2, 3}};
    private static final byte ORIENTED = 0, SHEET = 1, PARTNER = 2;

    private static double projectedArea(float[] p, int count) {
        double area = 0;
        for (int tri = 0; tri < count; tri++) {
            int b = tri * 9;
            float e1x = p[b + 3] - p[b], e1y = p[b + 4] - p[b + 1], e1z = p[b + 5] - p[b + 2];
            float e2x = p[b + 6] - p[b], e2y = p[b + 7] - p[b + 1], e2z = p[b + 8] - p[b + 2];
            area +=
                    Math.abs(e1y * e2z - e1z * e2y)
                            + Math.abs(e1z * e2x - e1x * e2z)
                            + Math.abs(e1x * e2y - e1y * e2x);
        }
        return area / 2;
    }

    private static byte[] sheets(float[] p, int count) {
        byte[] role = new byte[count];
        var unpaired = new Long2IntOpenHashMap(count);
        unpaired.defaultReturnValue(-1);
        int[] key = new int[9], other = new int[9];
        for (int tri = 0; tri < count; tri++) {
            long reversed = canonical(p, tri, true, key);
            int partner = unpaired.get(reversed);
            if (partner >= 0) {
                canonical(p, partner, false, other);
                if (Arrays.equals(key, other)) {
                    unpaired.remove(reversed);
                    role[partner] = SHEET;
                    role[tri] = PARTNER;
                    continue;
                }
            }
            unpaired.putIfAbsent(canonical(p, tri, false, key), tri);
        }
        return role;
    }

    private static long canonical(float[] p, int tri, boolean reversed, int[] key) {
        int first = 0;
        for (int i = 1; i < 3; i++) {
            for (int axis = 0; axis < 3; axis++) {
                int candidate = corner(p, tri, reversed, i, axis),
                        least = corner(p, tri, reversed, first, axis);
                if (candidate != least) {
                    if (candidate < least) first = i;
                    break;
                }
            }
        }
        long hash = 0xCBF29CE484222325L;
        for (int i = 0; i < 9; i++) {
            key[i] = corner(p, tri, reversed, (first + i / 3) % 3, i % 3);
            hash = (hash ^ key[i]) * 0x100000001B3L;
        }
        return hash;
    }

    private static int corner(float[] p, int tri, boolean reversed, int i, int axis) {
        int from = reversed ? (3 - i) % 3 : i;
        return Math.round(p[tri * 9 + from * 3 + axis] * 1.0E4F);
    }

    private static int first(int tri, float[] p, int axis, int[] lo, int[] n) {
        float value =
                Math.min(p[tri * 9 + axis], Math.min(p[tri * 9 + 3 + axis], p[tri * 9 + 6 + axis]));
        return Math.clamp(
                (long) Math.ceil((value - lo[axis] - JITTER[axis]) * SAMPLES - 0.5F), 0, n[axis]);
    }

    private static int last(int tri, float[] p, int axis, int[] lo, int[] n) {
        float value =
                Math.max(p[tri * 9 + axis], Math.max(p[tri * 9 + 3 + axis], p[tri * 9 + 6 + axis]));
        return Math.clamp(
                (long) Math.floor((value - lo[axis] - JITTER[axis]) * SAMPLES - 0.5F),
                -1,
                n[axis] - 1);
    }

    private static float sample(int[] lo, int axis, int index) {
        return lo[axis] + (index + 0.5F) / SAMPLES + JITTER[axis];
    }

    private static final class Line {
        float[] dist = new float[0];
        byte[] kind = new byte[0];
        int[] filled = new int[0];
        float[] groupDist;
        boolean[] forwardExit, backwardExit;
        float[] sheetDist;
        int groups, sheets;

        Line(int capacity) {
            int length = Math.min(capacity, 64);
            groupDist = new float[length];
            forwardExit = new boolean[length];
            backwardExit = new boolean[length];
            sheetDist = new float[length];
        }

        void index(int entries, int lines) {
            if (dist.length < entries) {
                dist = new float[entries];
                kind = new byte[entries];
            }
            if (filled.length < lines) filled = new int[lines];
            else Arrays.fill(filled, 0, lines, 0);
        }

        void group(int from, int hits) {
            int to = from + hits;
            for (int i = from + 1; i < to; i++) {
                float d = dist[i];
                byte k = kind[i];
                int j = i - 1;
                for (; j >= from && dist[j] > d; j--) {
                    dist[j + 1] = dist[j];
                    kind[j + 1] = kind[j];
                }
                dist[j + 1] = d;
                kind[j + 1] = k;
            }
            if (groupDist.length < hits) {
                int length = Math.max(hits, groupDist.length * 2);
                groupDist = new float[length];
                forwardExit = new boolean[length];
                backwardExit = new boolean[length];
                sheetDist = new float[length];
            }
            groups = 0;
            sheets = 0;
            for (int i = from; i < to; ) {
                if (kind[i] == 0) {
                    sheetDist[sheets++] = dist[i++];
                    continue;
                }
                float start = dist[i];
                boolean forward = false, backward = false;
                for (; i < to && dist[i] - start < TIE; i++) {
                    if (kind[i] == 0) sheetDist[sheets++] = dist[i];
                    else if (kind[i] < 0) forward = true;
                    else backward = true;
                }
                groupDist[groups] = start;
                forwardExit[groups] = forward;
                backwardExit[groups++] = backward;
            }
        }

        void vote(byte[] votes, float[] along, int voxel, int step) {
            int group = 0, behind = 0;
            byte vote = 0;
            for (int ia = 0; ia < along.length; ia++, voxel += step) {
                float pa = along[ia];
                if (ia == 0
                        || group < groups && groupDist[group] <= pa
                        || behind < sheets && sheetDist[behind] <= pa) {
                    while (group < groups && groupDist[group] <= pa) group++;
                    while (behind < sheets && sheetDist[behind] <= pa) behind++;
                    int ahead =
                            group < groups ? (forwardExit[group] ? 1 : 0) : (sheets - behind) & 1;
                    int back = group > 0 ? (backwardExit[group - 1] ? 1 : 0) : behind & 1;
                    vote = (byte) (ahead + back);
                }
                if (vote != 0) votes[voxel] += vote;
            }
        }
    }

    private static int alpha(TextureAtlasSprite sprite, float u, float v) {
        var contents = sprite.contents();
        int width = contents.width(), height = contents.height();
        int x =
                Math.clamp(
                        (long)
                                Math.floor(
                                        (u - sprite.getU0())
                                                / (sprite.getU1() - sprite.getU0())
                                                * width),
                        0,
                        width - 1);
        int y =
                Math.clamp(
                        (long)
                                Math.floor(
                                        (v - sprite.getV0())
                                                / (sprite.getV1() - sprite.getV0())
                                                * height),
                        0,
                        height - 1);
        return ARGB.alpha(contents.originalImage.getPixel(x, y));
    }
}

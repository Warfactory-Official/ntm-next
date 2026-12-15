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

package com.hbm.handler.radio;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

public final class RadioSystem {
    public static final String TEST_CHANNEL = "2012-08-06";

    private static final RadioSignal.Text[] MELODY =
            melody(
                    """
            0 4:6:0
            8 4:8:0-4:11:0-4:3:0
            16 4:8:0-4:11:0-4:3:0
            24 4:6:0
            32 4:10:0-4:1:0-4:5:0
            48 4:8:0
            56 4:11:0-4:3:0-4:6:1
            64 4:11:0-4:3:0-4:6:1
            72 4:6:0
            80 4:10:0-4:1:0-4:5:0
            96 4:6:0
            104 4:8:0-4:11:0-4:3:0
            112 4:8:0-4:11:0-4:3:0
            120 4:6:0
            128 4:10:0-4:1:0-4:5:0
            144 4:8:0
            152 4:8:0-4:11:0-4:3:0
            160 4:8:0-4:11:0-4:3:0
            168 4:6:0
            176 4:10:0-4:1:0-4:5:0
            192 4:6:0-7:8:0
            200 7:11:0
            208 4:8:0-4:11:0-4:3:0-7:8:1
            216 4:8:0-4:11:0-4:3:0
            224 4:6:0-7:8:0
            232 7:11:0
            240 4:10:0-4:1:0-4:5:0-7:8:1
            256 4:8:0-7:10:1
            264 4:11:0-4:3:0-4:6:1
            268 7:11:1
            272 4:11:0-4:3:0-4:6:1-7:10:1
            276 7:11:1
            280 4:6:0-7:10:1
            284 7:5:1
            288 4:10:0-4:1:0-4:5:0-7:3:1
            304 4:1:0-7:3:1
            312 4:8:0-4:11:0-4:5:1-7:8:0
            320 4:8:0-4:11:0-4:5:1-7:11:0
            324 7:1:1
            328 4:8:0-7:3:1
            336 4:6:0-4:11:0-4:3:0
            352 4:1:0-7:3:1
            360 4:8:0-4:11:0-4:5:1-7:8:0
            368 4:8:0-4:11:0-4:5:1-7:11:0
            372 4:5:1-7:1:1
            376 4:11:0-7:10:0
            384 4:6:0-4:11:0-4:3:0
            400 4:6:0-7:8:0
            404 7:11:0
            408 4:8:0-4:11:0-4:5:1-7:8:1
            416 4:8:0-4:11:0-4:5:1
            424 4:6:0-7:8:0
            428 7:11:0
            432 4:10:0-4:1:0-4:5:1-7:8:1
            448 4:8:0-7:10:1
            456 4:11:0-4:3:0-4:6:1
            460 7:11:1
            464 4:11:0-4:3:0-4:6:1-7:10:1
            468 7:11:1
            472 4:6:0-7:10:1
            476 7:6:1
            480 4:10:0-4:1:0-4:5:1-7:3:1
            496 4:1:0-7:3:1
            504 4:8:0-4:11:0-4:3:1-7:8:0
            512 4:8:0-4:11:0-4:3:1-7:11:0
            516 7:1:1
            520 4:11:0-7:3:1
            528 4:6:0-4:10:0-4:3:1-4:1:0
            536 7:3:1
            544 4:6:0-7:8:0
            552 4:8:0-4:11:0-4:3:1
            560 4:8:0-4:11:0-4:3:1
            """);

    private static final VarHandle SESSION;
    private static Session session = new Session();

    static {
        try {
            SESSION =
                    MethodHandles.lookup()
                            .findStaticVarHandle(RadioSystem.class, "session", Session.class);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private RadioSystem() {}

    private static final class Session {
        final ConcurrentHashMap<ResourceKey<Level>, Table> tables = new ConcurrentHashMap<>();
    }

    public static Object session() {
        return SESSION.getAcquire();
    }

    public static boolean sessionValid(Object expected) {
        return expected == SESSION.getAcquire();
    }

    public static void onServerStopping() {
        var previous = (Session) SESSION.getAndSet(new Session());
        previous.tables.clear();
    }

    public static final class Table {
        private final ConcurrentHashMap<String, RadioChannel> channels = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<String, RadioSignal> queue = new ConcurrentHashMap<>();

        private RadioChannel channel(String name) {
            return channels.computeIfAbsent(name, _ -> new RadioChannel());
        }
    }

    public static void attach(ServerLevel level) {
        var current = (Session) SESSION.getAcquire();
        var table = ((com.hbm.interfaces.injected.ServerLevelExtension) (level)).hbm$radio();
        if (current.tables.get(level.dimension()) != table)
            current.tables.put(level.dimension(), table);
    }

    public static void send(Level level, String channel, String text) {
        send(level, channel, new RadioSignal.Text(text));
    }

    public static void send(Level level, String channel, char value) {
        send(level, channel, new RadioSignal.Char(value));
    }

    public static void send(Level level, String channel, int value) {
        send(level, channel, new RadioSignal.Int32(value));
    }

    public static void send(Level level, String channel, long value) {
        send(level, channel, new RadioSignal.Int64(value));
    }

    public static void send(Level level, String channel, double value) {
        send(level, channel, new RadioSignal.Decimal(value));
    }

    public static void send(Level level, String channel, RadioSignal signal) {
        queue(table(level), channel, signal);
    }

    public static void send(
            Object expected, ResourceKey<Level> dimension, String channel, Object signal) {
        var current = (Session) expected;
        if (!sessionValid(current)) return;
        var table = current.tables.get(dimension);
        if (table == null) return;
        RadioSignal value =
                switch (signal) {
                    case RadioSignal typed -> typed;
                    case String text -> new RadioSignal.Text(text);
                    case Character character -> new RadioSignal.Char(character);
                    case Integer number -> new RadioSignal.Int32(number);
                    case Long number -> new RadioSignal.Int64(number);
                    case Number number -> new RadioSignal.Decimal(number.doubleValue());
                    default -> new RadioSignal.Value(signal);
                };
        table.queue.compute(
                channel,
                (_, previous) ->
                        sessionValid(current) ? combine(previous, value) : previous);
    }

    private static void queue(Table table, String channel, RadioSignal signal) {
        table.queue.compute(
                channel, (_, previous) -> combine(previous, signal));
    }

    private static RadioSignal combine(@Nullable RadioSignal previous, RadioSignal signal) {
        return previous != null && integral(previous) && integral(signal)
                ? new RadioSignal.Text(sum(integerValue(previous), integerValue(signal)))
                : signal;
    }

    public static @Nullable RadioChannel read(Level level, String channel) {
        var found = table(level).channels.get(channel);
        return found != null && found.readable() ? found : null;
    }

    public static @Nullable RadioChannel read(
            Object expected, ResourceKey<Level> dimension, String channel) {
        if (!sessionValid(expected)) return null;
        var table = ((Session) expected).tables.get(dimension);
        if (table == null) return null;
        var found = table.channels.get(channel);
        return found != null && found.readable() ? found : null;
    }

    public static void publish(MinecraftServer server) {
        for (var level : server.getAllLevels()) {
            attach(level);
            var table = ((com.hbm.interfaces.injected.ServerLevelExtension) (level)).hbm$radio();
            long time = level.getGameTime();
            for (var name : table.queue.keySet()) {
                table.queue.computeIfPresent(
                        name,
                        (_, signal) -> {
                            table.channel(name).publish(time, signal);
                            return null;
                        });
            }
            table.channel(TEST_CHANNEL).publish(time, testTransmission(time));
        }
    }

    public static RadioSignal.Text testTransmission(long gameTime) {
        return MELODY[(int) Math.floorMod(gameTime, MELODY.length)];
    }

    public static void seed(Level level, String channel, long stamp, RadioSignal signal) {
        table(level).channel(channel).publish(stamp, signal);
    }

    public static @Nullable RadioSignal queued(Level level, String channel) {
        return table(level).queue.get(channel);
    }

    public static @Nullable RadioSignal unqueue(Level level, String channel) {
        return table(level).queue.remove(channel);
    }

    public static void forget(Level level, String channel) {
        var table = table(level);
        table.channels.remove(channel);
        table.queue.remove(channel);
    }

    private static Table table(Level level) {
        return ((com.hbm.interfaces.injected.ServerLevelExtension) (((ServerLevel) level)))
                .hbm$radio();
    }

    private static boolean integral(RadioSignal signal) {
        return switch (signal) {
            case RadioSignal.Int32 _,
                    RadioSignal.Int64 _ ->
                    true;
            case RadioSignal.Char character -> character.value() >= '0' && character.value() <= '9';
            case RadioSignal.Text text -> integerText(text.text());
            case RadioSignal.Decimal _,
                    RadioSignal.Value _ ->
                    false;
        };
    }

    private static long integerValue(RadioSignal signal) {
        return switch (signal) {
            case RadioSignal.Int32 number -> number.value();
            case RadioSignal.Int64 number -> number.value();
            case RadioSignal.Char character -> character.value() - '0';
            case RadioSignal.Text text -> Long.parseLong(text.text());
            case RadioSignal.Decimal _,
                    RadioSignal.Value _ ->
                    throw new IllegalArgumentException("not an integer");
        };
    }

    static boolean integerText(String text) {
        int length = text.length();
        int start = length > 0 && (text.charAt(0) == '-' || text.charAt(0) == '+') ? 1 : 0;
        if (start == length) return false;
        char maxDigit = text.charAt(start) == '0' ? '7' : '9';
        long limit = text.charAt(0) == '-' ? Long.MIN_VALUE : -Long.MAX_VALUE;
        long floor = limit / 10;
        long negated = 0;
        for (int i = start; i < length; i++) {
            char c = text.charAt(i);
            if (c < '0' || c > maxDigit) return false;
            int digit = c - '0';
            if (negated < floor) return false;
            negated *= 10;
            if (negated < limit + digit) return false;
            negated -= digit;
        }
        return true;
    }

    private static String sum(long a, long b) {
        long sum = a + b;
        if (((a ^ sum) & (b ^ sum)) < 0)
            return BigInteger.valueOf(a).add(BigInteger.valueOf(b)).toString();
        return Long.toString(sum);
    }

    private static RadioSignal.Text[] melody(String chords) {
        var melody = new RadioSignal.Text[640];
        Arrays.fill(melody, new RadioSignal.Text(""));
        for (var row : chords.split("\n")) {
            int split = row.indexOf(' ');
            melody[Integer.parseInt(row.substring(0, split))] =
                    new RadioSignal.Text(row.substring(split + 1));
        }
        return melody;
    }
}

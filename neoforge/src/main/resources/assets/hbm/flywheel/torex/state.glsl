#ifndef HBM_TOREX_STATE_GLSL
#define HBM_TOREX_STATE_GLSL

struct TorexCloudlet {
    double x;
    double y;
    double z;
    double previousX;
    double previousY;
    double previousZ;
    double red;
    double green;
    double blue;
    double previousRed;
    double previousGreen;
    double previousBlue;
    double motionMultiplier;
    float angle;
    float rangeModifier;
    float colorModifier;
    float startingScale;
    float growingScale;
    uint lifetime;
    uint age;
    uint kind;
    uint alive;
    uint reserved;
};

layout(std430, binding = 0) buffer TorexState {
    TorexCloudlet clouds[];
};
layout(std430, binding = 1) buffer TorexControl {
    uint count;
    uint tick;
    uint sortNeeded;
    uint capacity;
    uint seedLow;
    uint seedHigh;
    uint hasGaussian;
    uint freeCount;
    double gaussian;
    double coreHeight;
    double torusWidth;
    double rollerSize;
    double convectionHeight;
    double heat;
    double lastSpawnY;
    uint nextUnused;
    uint reservedControl[9];
} control;
layout(std430, binding = 2) readonly buffer TorexParameters {
    double blastX;
    double blastY;
    double blastZ;
    double scale;
    double cameraX;
    double cameraY;
    double cameraZ;
    double originX;
    double originY;
    double originZ;
    float forwardX;
    float forwardY;
    float forwardZ;
    float partialTick;
    float humidity;
    int maxAge;
    int actualAge;
    int type;
    int terrainMinX;
    int terrainMinZ;
    int terrainBaseY;
    uint initialSeedLow;
    uint initialSeedHigh;
    uint initialHasGaussian;
    double initialGaussian;
    uint terrainAvailable;
    uint initialTick;
    uint initialCount;
    uint reservedParameter;
    double initialCoreHeight;
    double initialTorusWidth;
    double initialRollerSize;
    double initialConvectionHeight;
    double initialHeat;
    double initialLastSpawnY;
    float flareGaussian[9];
} parameters;
layout(std430, binding = 3) buffer TorexOutput {
    uint outputWords[];
};
layout(std430, binding = 4) readonly buffer TorexAddresses {
    uint addresses[];
};
layout(std430, binding = 5) buffer TorexSortKeys {
    uvec4 keys[];
};
layout(std430, binding = 6) buffer TorexOrder {
    uint order[];
};
layout(std430, binding = 7) buffer TorexAuxiliary {
    uint auxiliary[];
};

uniform uint flw_phase;
uniform uint flw_tick;
uniform uint flw_capacity;

const uint TOREX_STANDARD = 0u;
const uint TOREX_RING = 1u;
const uint TOREX_CONDENSATION = 2u;
const uint TOREX_SHOCK = 3u;
const uint TOREX_TERRAIN_OFFSET = 65536u;
const uint TOREX_FREE_OFFSET = 274385u;
const int TOREX_TERRAIN_WIDTH = 457;
const double TOREX_PI = 3.141592653589793LF;

float torexSin(double angle) {
    double index = angle * 10430.378350470453LF;
    if (isnan(index)) return uintBitsToFloat(auxiliary[0]);
    if (isinf(index) || abs(index) >= 9223372036854775808.0LF) {
        return uintBitsToFloat(auxiliary[index > 0.0LF ? 65535u : 0u]);
    }
    return uintBitsToFloat(auxiliary[uint(mod(trunc(index), 65536.0LF)) & 65535u]);
}

float torexCos(double angle) {
    double index = angle * 10430.378350470453LF + 16384.0LF;
    if (isnan(index)) return uintBitsToFloat(auxiliary[0]);
    if (isinf(index) || abs(index) >= 9223372036854775808.0LF) {
        return uintBitsToFloat(auxiliary[index > 0.0LF ? 65535u : 0u]);
    }
    return uintBitsToFloat(auxiliary[uint(mod(trunc(index), 65536.0LF)) & 65535u]);
}

double torexSimulationSpeed() {
    int slow = parameters.maxAge / 4;
    int age = int(flw_tick);
    if (age > parameters.maxAge) return 0.0LF;
    if (age > slow) return 1.0LF - double(age - slow) / double(parameters.maxAge - slow);
    return 1.0LF;
}

int torexSurface(int x, int z) {
    uint index = TOREX_TERRAIN_OFFSET + uint(z - parameters.terrainMinZ) * 457u
            + uint(x - parameters.terrainMinX);
    return int(auxiliary[index]);
}

double torexImportedDouble(uint word) {
    return packDouble2x32(uvec2(auxiliary[word], auxiliary[word + 1u]));
}

#endif

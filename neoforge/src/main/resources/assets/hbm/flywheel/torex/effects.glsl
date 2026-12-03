bool torexEffectKeys(uint slot) {
    if (flw_phase != 0u) return false;
    keys[slot] = uvec4(0u, 0u, slot, 1u);
    return true;
}

void torexEffectHeader(uint address, float alpha, uint light) {
    uint packedAlpha = uint(floor(alpha * 255.0));
    outputWords[address] = 0x00ffffffu | (packedAlpha << 24u);
    outputWords[address + 1u] = 0x000a0000u;
    outputWords[address + 2u] = light;
}

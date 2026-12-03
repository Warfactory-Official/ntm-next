#ifndef HBM_TOREX_MATH_GLSL
#define HBM_TOREX_MATH_GLSL


float torexFloatDivide(float numerator, float denominator) {
    precise double quotient = double(numerator) / double(denominator);
    return float(quotient);
}


double torexLog(double value) {
    int exponent;
    precise double mantissa = frexp(value, exponent);
    if (mantissa < 0.70710678118654752440LF) {
        mantissa *= 2.0LF;
        exponent--;
    }
    precise double ratio = (mantissa - 1.0LF) / (mantissa + 1.0LF);
    precise double square = ratio * ratio;
    precise double term = ratio;
    precise double result = term;
    for (int denominator = 3; denominator <= 43; denominator += 2) {
        term *= square;
        result += term / double(denominator);
    }
    return (double(exponent) * 0.69314718036912381649LF + 2.0LF * result)
            + double(exponent) * 1.90821492927058770002e-10LF;
}

double torexExp(double value) {
    if (value > 709.782712893383973096LF) return packDouble2x32(uvec2(0u, 0x7ff00000u));
    if (value < -745.13321910194110842LF) return 0.0LF;
    int exponent = int(round(value * 1.4426950408889634074LF));
    precise double reduced = (value - double(exponent) * 0.69314718036912381649LF)
            - double(exponent) * 1.90821492927058770002e-10LF;
    precise double term = 1.0LF;
    precise double result = 1.0LF;
    for (int denominator = 1; denominator <= 24; denominator++) {
        term *= reduced / double(denominator);
        result += term;
    }
    return ldexp(result, exponent);
}

double torexPowPositive(double value, double exponent) {
    if (value == 0.0LF) return 0.0LF;
    return torexExp(torexLog(value) * exponent);
}

double torexAtanUnit(double value) {
    bool reduced = value > 0.41421356237309504880LF;
    precise double x = reduced ? (value - 1.0LF) / (value + 1.0LF) : value;
    precise double square = x * x;
    precise double term = x;
    precise double result = term;
    for (int denominator = 3; denominator <= 99; denominator += 2) {
        term *= -square;
        result += term / double(denominator);
    }
    return reduced ? 0.78539816339744830962LF + result : result;
}

double torexAcos(double value) {
    double x = abs(value);
    double y = sqrt((1.0LF - x) * (1.0LF + x));
    double angle;
    if (x > y) angle = torexAtanUnit(y / x);
    else angle = 1.57079632679489661923LF - torexAtanUnit(x / y);
    return value < 0.0LF ? 3.14159265358979323846LF - angle : angle;
}

uint torexNextBits(uint bits) {
    uint highProduct;
    uint lowProduct;
    umulExtended(control.seedLow, 0xdeece66du, highProduct, lowProduct);
    uint high = highProduct + control.seedLow * 5u + control.seedHigh * 0xdeece66du;
    uint low = lowProduct + 11u;
    if (low < lowProduct) high++;
    control.seedLow = low;
    control.seedHigh = high & 65535u;
    if (bits <= 16u) return control.seedHigh >> (16u - bits);
    return (control.seedHigh << (bits - 16u)) | (control.seedLow >> (48u - bits));
}

float torexNextFloat() {
    return float(torexNextBits(24u)) * 5.9604644775390625e-8;
}

double torexNextDouble() {
    uint first = torexNextBits(26u);
    uint second = torexNextBits(27u);
#ifdef TOREX_FLOAT_NEXT_DOUBLE
    precise float rounded = float(double(first) * 134217728.0LF + double(second));
    return double(rounded) * 1.1102230246251565e-16LF;
#else
    return (double(first) * 134217728.0LF + double(second)) * 1.1102230246251565e-16LF;
#endif
}

double torexNextGaussian() {
    if (control.hasGaussian != 0u) {
        control.hasGaussian = 0u;
        return control.gaussian;
    }
    precise double x;
    precise double y;
    precise double square;
    do {
        x = 2.0LF * torexNextDouble() - 1.0LF;
        y = 2.0LF * torexNextDouble() - 1.0LF;
        square = x * x + y * y;
    } while (square >= 1.0LF || square == 0.0LF);
    precise double multiplier = sqrt(-2.0LF * torexLog(square) / square);
    control.gaussian = y * multiplier;
    control.hasGaussian = 1u;
    return x * multiplier;
}

#endif

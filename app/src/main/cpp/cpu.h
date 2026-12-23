#pragma once
#include <cstdint>
#include <cstddef>

/** Interpretador mínimo para demonstração, não compatível com programas x86 reais. */
struct TinyCpu {
    uint32_t reg[8]{};
    size_t ip = 0;
    const unsigned char* code = nullptr;
    size_t size = 0;
    bool halted = false;

    void load(const unsigned char* data, size_t length) {
        code = data; size = length; ip = 0; halted = false;
        for (auto &r : reg) r = 0;
    }

    void run(size_t maxSteps) {
        for (size_t step = 0; step < maxSteps && !halted && ip < size; ++step) {
            const unsigned char op = code[ip++];
            if (op >= 0xB8 && op <= 0xBF && ip + 4 <= size) {
                const unsigned i = op - 0xB8;
                reg[i] = static_cast<uint32_t>(code[ip]) |
                         (static_cast<uint32_t>(code[ip+1]) << 8) |
                         (static_cast<uint32_t>(code[ip+2]) << 16) |
                         (static_cast<uint32_t>(code[ip+3]) << 24);
                ip += 4;
            } else if (op == 0xF4) {
                halted = true;
            } else {
                halted = true; // instrução não suportada
            }
        }
    }
};

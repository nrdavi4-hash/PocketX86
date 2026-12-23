#pragma once
#include <cstdint>
#include <cstddef>
#include <vector>

// Informações básicas de um .exe (formato PE)
struct PE {
    bool valido = false;
    bool bits64 = false;
    uint32_t entrada = 0;   // RVA: onde o código começa, na memória
};

// Lê n bytes (o menor vem primeiro); o chamador já conferiu o tamanho
inline uint32_t ler(const std::vector<uint8_t>& d, size_t pos, int n) {
    uint32_t v = 0;
    for (int i = 0; i < n; i++) v |= (uint32_t)d[pos + i] << (8 * i);
    return v;
}

inline PE lerPE(const std::vector<uint8_t>& d) {
    PE r;
    if (d.size() < 64 || d[0] != 'M' || d[1] != 'Z') return r;  // assinatura DOS
    size_t pe = ler(d, 0x3C, 4);                 // onde fica o cabeçalho PE
    if (pe > d.size() || d.size() - pe < 44) return r;
    if (ler(d, pe, 4) != 0x00004550) return r;   // "PE\0\0"
    uint32_t tipo = ler(d, pe + 24, 2);          // 0x10B = 32 bits, 0x20B = 64
    if (tipo != 0x10B && tipo != 0x20B) return r;
    r.bits64 = tipo == 0x20B;
    r.entrada = ler(d, pe + 40, 4);
    r.valido = true;
    return r;
}

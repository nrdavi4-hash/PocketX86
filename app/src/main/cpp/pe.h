#pragma once
#include <string>
#include <vector>
#include <cstdint>

inline uint32_t read_u32(const std::vector<unsigned char>& b, size_t p) {
    if (p + 4 > b.size()) return 0;
    return static_cast<uint32_t>(b[p]) |
           (static_cast<uint32_t>(b[p+1]) << 8) |
           (static_cast<uint32_t>(b[p+2]) << 16) |
           (static_cast<uint32_t>(b[p+3]) << 24);
}

inline std::string inspect_pe(const std::vector<unsigned char>& b) {
    if (b.size() < 64 || b[0] != 'M' || b[1] != 'Z') return "Não parece ser um executável PE válido (assinatura MZ ausente).";
    const uint32_t pe = read_u32(b, 0x3C);
    if (pe + 6 > b.size()) return "Cabeçalho PE incompleto nos dados lidos.";
    if (b[pe] != 'P' || b[pe+1] != 'E' || b[pe+2] != 0 || b[pe+3] != 0) return "Assinatura PE inválida.";
    const uint16_t machine = static_cast<uint16_t>(b[pe+4] | (b[pe+5] << 8));
    std::string arch = "desconhecida";
    if (machine == 0x014c) arch = "x86 (32 bits)";
    else if (machine == 0x8664) arch = "x86-64";
    else if (machine == 0xAA64) arch = "ARM64";
    return "Cabeçalho PE reconhecido. Arquitetura: " + arch + ". Análise apenas; não executa o arquivo.";
}

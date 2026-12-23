#pragma once
#include <cstdint>   // tipos com tamanho fixo (uint8_t, uint32_t)
#include <cstddef>   // size_t
#include <cstdio>    // printf
#include <vector>    // lista de bytes

struct CPU {
    uint32_t reg[8] = {0};  // EAX, ECX, EDX, EBX, ESP, EBP, ESI, EDI
    size_t ip = 0;          // posição da próxima instrução
};

// Executa o programa; devolve false se algo der errado
bool executar(CPU& cpu, const std::vector<uint8_t>& mem) {
    for (int passos = 0; passos < 1000; passos++) {   // evita laço infinito
        if (cpu.ip >= mem.size()) return true;        // fim do programa
        uint8_t op = mem[cpu.ip++];                   // lê o opcode
        size_t resta = mem.size() - cpu.ip;           // bytes que sobram

        if (op >= 0xB8 && op <= 0xBF) {               // MOV reg, número de 32 bits
            if (resta < 4) return false;
            uint32_t v = 0;
            for (int i = 0; i < 4; i++)               // o byte menor vem primeiro
                v |= (uint32_t)mem[cpu.ip++] << (8 * i);
            cpu.reg[op - 0xB8] = v;
        } else if (op == 0x83) {                      // ADD reg, número de 8 bits
            if (resta < 2) return false;
            uint8_t modrm = mem[cpu.ip++];
            if ((modrm & 0xF8) != 0xC0) return false; // só ADD em registrador
            int8_t v = (int8_t)mem[cpu.ip++];         // pode ser negativo
            cpu.reg[modrm & 7] += (uint32_t)(int32_t)v;
        } else if (op == 0xEB) {                      // JMP curto
            if (resta < 1) return false;
            int8_t salto = (int8_t)mem[cpu.ip++];
            cpu.ip += salto;                          // pula para frente ou para trás
        } else if (op == 0xF4) {                      // HLT: parar
            return true;
        } else {
            printf("Instrucao desconhecida: %02X\n", op);
            return false;
        }
    }
    return false;                                     // passou do limite
}


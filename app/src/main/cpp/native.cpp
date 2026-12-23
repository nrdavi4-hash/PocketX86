#include <jni.h>
#include <sstream>
#include <string>
#include "cpu.h"

// Ponte entre o Java e o C++: recebe bytes em hexadecimal e devolve EAX
extern "C" JNIEXPORT jstring JNICALL
Java_com_nrda_pocketx86_MainActivity_rodar(JNIEnv* env, jobject, jstring texto) {
    const char* c = env->GetStringUTFChars(texto, nullptr);
    std::istringstream in(c);
    env->ReleaseStringUTFChars(texto, c);

    std::vector<uint8_t> mem;
    std::string t;
    while (in >> t) {
        if (t.size() > 2 || t.find_first_not_of("0123456789abcdefABCDEF") != std::string::npos)
            return env->NewStringUTF("Byte invalido");
        mem.push_back((uint8_t)std::stoi(t, nullptr, 16));
    }
    CPU cpu;
    std::string r = executar(cpu, mem) ? "EAX = " + std::to_string(cpu.reg[0])
                                       : "Erro ao executar";
    return env->NewStringUTF(r.c_str());
}

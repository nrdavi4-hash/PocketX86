#include <jni.h>
#include <sstream>
#include <string>
#include "cpu.h"
#include "pe.h"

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

// Recebe o começo do arquivo .exe e devolve as informações
extern "C" JNIEXPORT jstring JNICALL
Java_com_nrda_pocketx86_MainActivity_analisar(JNIEnv* env, jobject, jbyteArray dados) {
    std::vector<uint8_t> d(env->GetArrayLength(dados));
    env->GetByteArrayRegion(dados, 0, (jsize)d.size(), reinterpret_cast<jbyte*>(d.data()));
    PE p = lerPE(d);
    std::string r = "Arquivo nao reconhecido como .exe";
    if (p.valido)
        r = std::string(".exe de ") + (p.bits64 ? "64" : "32") +
            " bits\nInicio do codigo (RVA): " + std::to_string(p.entrada);
    return env->NewStringUTF(r.c_str());
}

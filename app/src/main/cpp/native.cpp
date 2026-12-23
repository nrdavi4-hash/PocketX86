#include <jni.h>
#include <string>
#include <vector>
#include "pe.h"
#include "cpu.h"

extern "C" JNIEXPORT jstring JNICALL
Java_com_nrda_pocketx86_MainActivity_nativeAnalyze(JNIEnv* env, jobject, jbyteArray input) {
    if (input == nullptr) return env->NewStringUTF("Arquivo vazio.");
    const jsize length = env->GetArrayLength(input);
    std::vector<unsigned char> bytes(static_cast<size_t>(length));
    env->GetByteArrayRegion(input, 0, length, reinterpret_cast<jbyte*>(bytes.data()));
    const std::string result = inspect_pe(bytes);
    return env->NewStringUTF(result.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_nrda_pocketx86_MainActivity_nativeSelfTest(JNIEnv* env, jobject) {
    TinyCpu cpu;
    const unsigned char program[] = {0xB8, 0x2A, 0x00, 0x00, 0x00, 0xF4};
    cpu.load(program, sizeof(program));
    cpu.run(32);
    const std::string result = "Teste didático concluído. EAX=" + std::to_string(cpu.reg[0]) +
                               ". Isto não é uma CPU x86 completa.";
    return env->NewStringUTF(result.c_str());
}


#include <jni.h>
#include <cstdint>
#include <string>

static uint16_t read16(const unsigned char* p) {
    return static_cast<uint16_t>(
        p[0] | (p[1] << 8)
    );
}

static uint32_t read32(const unsigned char* p) {
    return static_cast<uint32_t>(
        p[0] |
        (p[1] << 8) |
        (p[2] << 16) |
        (p[3] << 24)
    );
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_nrda_pocketx86_MainActivity_nativeValidateExe(
        JNIEnv* env,
        jobject,
        jbyteArray input) {

    if (input == nullptr) {
        return env->NewStringUTF("ERRO: Arquivo vazio.");
    }

    jsize length = env->GetArrayLength(input);

    if (length < 64) {
        return env->NewStringUTF("ERRO: Arquivo muito pequeno.");
    }

    jbyte* raw = env->GetByteArrayElements(input, nullptr);
    if (raw == nullptr) {
        return env->NewStringUTF("ERRO: Memória insuficiente.");
    }

    const auto* data =
        reinterpret_cast<const unsigned char*>(raw);

    std::string result;

    if (data[0] != 'M' || data[1] != 'Z') {
        result = "ERRO: Assinatura MZ inválida.";
    } else {
        uint32_t peOffset = read32(data + 0x3C);

        if (peOffset > static_cast<uint32_t>(length - 6)) {
            result = "ERRO: Cabeçalho PE incompleto.";
        } else if (
            data[peOffset] != 'P' ||
            data[peOffset + 1] != 'E' ||
            data[peOffset + 2] != 0 ||
            data[peOffset + 3] != 0) {

            result = "ERRO: Assinatura PE inválida.";
        } else {
            uint16_t machine = read16(data + peOffset + 4);

            switch (machine) {
                case 0x8664:
                    result = "EXE PE x86-64 identificado.";
                    break;

                case 0x014c:
                    result = "EXE PE x86 de 32 bits identificado.";
                    break;

                case 0xAA64:
                    result = "EXE PE ARM64 identificado.";
                    break;

                default:
                    result = "EXE PE identificado; arquitetura não reconhecida.";
                    break;
            }
        }
    }

    env->ReleaseByteArrayElements(input, raw, JNI_ABORT);
    return env->NewStringUTF(result.c_str());
}

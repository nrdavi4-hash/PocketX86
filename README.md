# PocketX86 — projeto inicial Android

PocketX86 é um protótipo Android para organizar e analisar executáveis Windows.
**Esta versão ainda NÃO executa jogos ou programas Windows.** Ela oferece uma base
de aplicativo, seleção de arquivos EXE, inspeção básica de cabeçalhos PE, logs e
estrutura nativa CMake/JNI.

## Requisitos
- Android Studio recente
- JDK 17
- Android SDK 34
- NDK e CMake instalados pelo SDK Manager
- Gradle 8.7 ou compatível com Android Gradle Plugin 8.5.2

## Compilar
Abra a pasta no Android Studio e aguarde a sincronização do Gradle. Se preferir
terminal com Gradle instalado:
```bash
gradle assembleDebug
```
APK esperado: `app/build/outputs/apk/debug/app-debug.apk`.

## Situação real das funcionalidades
- Selecionar um EXE: implementado.
- Ler e identificar o cabeçalho PE: implementado de forma básica.
- Teste do pequeno interpretador didático: implementado.
- Emulação x86/x86-64 real: NÃO implementada.
- Box64/Box86, Wine, DXVK e VKD3D: NÃO incluídos nem compilados.
- Execução de jogos Windows: NÃO disponível nesta versão.

## Próximas etapas técnicas
1. Adicionar um runtime ARM64 compatível e testar sua licença/versão.
2. Integrar Box64/Box86 e suas dependências por builds NDK reproduzíveis.
3. Integrar Wine para Android/ARM64 de forma compatível.
4. Implementar diretórios de prefixo, instalação e inicialização de programas.
5. Só depois adicionar DXVK/VKD3D e selecionar a camada Vulkan apropriada.
6. Implementar controles na tela, configurações e relatórios de falhas.

Não selecione drivers Adreno/Turnip para um aparelho com GPU Mali. O caminho gráfico
deve ser validado para a GPU e versão Vulkan do aparelho.

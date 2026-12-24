# PocketX86 — pacote de integração de runtime (ARM64)

Este ZIP é um **pacote de código-fonte, scripts de integração e validação** para aplicar ao repositório PocketX86. Ele NÃO contém binários pré-compilados de Box64, Wine, DXVK, VKD3D-Proton ou um RootFS completo.

## Alvo
- Android ARM64 (`arm64-v8a`)
- Galaxy A17 4G / Helio G99 / Mali-G57 como alvo de validação
- Prioridade inicial: executáveis Windows x86-64 simples

## Componentes e estado
- Box64: script para localizar/validar um build ARM64 Linux compatível; não incluído como binário.
- RootFS/glibc: instalação deve ser feita em ambiente privado e compatível; não é seguro presumir que um `chroot` Linux comum funcione no Android sem mecanismo de execução adequado.
- Wine: precisa de build Android compatível e dependências correspondentes; não incluído.
- DXVK: só pode ser habilitado depois de Wine e Vulkan funcionais; DLLs não são o driver Vulkan.
- VKD3D-Proton: só pode ser habilitado depois de validar as extensões Vulkan exigidas; DLLs não criam suporte Vulkan ausente.
- Launcher: exemplo Java para copiar o EXE selecionado para o diretório privado e iniciar o script do runtime. Requer que o runtime tenha sido instalado e validado.

## Instalação no repositório
1. Faça backup/commit do seu projeto.
2. Extraia este ZIP na raiz do repositório, preservando os caminhos.
3. Confira `app/src/main/java/com/nrda/pocketx86/RuntimeInstaller.java` e `GameLauncher.java`.
4. Integre a chamada do launcher à sua Activity após copiar o EXE para armazenamento privado.
5. Não marque o runtime como pronto até `scripts/check-runtime.sh` terminar sem erros.

## Limitações importantes
O Android usa Bionic; um binário Linux/glibc não é automaticamente executável como app Android. O projeto precisa de uma camada de execução/rootfs compatível. Não use `su` nem altere partições para iniciar jogos. Não instale Turnip/Adreno na Mali-G57. O Vulkan disponível no aparelho e as extensões do driver determinam se DXVK/VKD3D podem funcionar.

## Teste em etapas
1. Validar arquitetura e permissões dos binários.
2. Validar execução de Box64 e Wine dentro do ambiente escolhido.
3. Criar um prefixo Wine limpo.
4. Executar um EXE Windows simples e legalmente obtido.
5. Só depois testar DXVK; depois VKD3D.
6. Guardar logs de cada etapa.

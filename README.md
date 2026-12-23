# PocketX86 — scripts de integração do runtime

Este pacote adiciona scripts de integração para Box64, Box86, Wine, DXVK e VKD3D-Proton.

## Importante: o que este pacote faz e não faz

- `run-exe.sh` prepara o ambiente e inicia um EXE usando um Wine já instalado.
- `install-dxvk.sh` e `install-vkd3d.sh` instalam DLLs dentro de um prefixo Wine.
- `check-runtime.sh` verifica os componentes e o Vulkan disponíveis.
- `build-sources.sh` baixa as fontes upstream e registra as revisões usadas.

**Não é um runtime pronto.** O Box64, Box86 e Wine precisam estar compilados para o ambiente ARM64/Android usado pelo PocketX86 e empacotados com um rootfs glibc compatível. Um `git clone` não produz esses binários. O build genérico de Wine para Linux desktop não pode ser copiado diretamente para Android.

## Layout esperado dentro do diretório privado do app

```text
files/pocketx86/
  rootfs/                 # rootfs glibc ARM64 preparado para Android
  bin/box64
  bin/box86               # opcional
  wine/bin/wine
  wine/bin/wineboot
  dxvk/x64/*.dll
  vkd3d/x64/*.dll
  prefixes/default/
```

Os caminhos podem ser ajustados pelas variáveis de ambiente nos scripts.

## Chamada pelo app

O app deve copiar os scripts para o armazenamento privado, marcar `run-exe.sh` como executável e iniciá-lo com o caminho absoluto do EXE. Não execute EXEs desconhecidos. Não use `su`/root para iniciar jogos.

Exemplo de argumentos:
`run-exe.sh /caminho/privado/jogo.exe`

## Mali-G57

Não instale Turnip/Adreno. DXVK/VKD3D só funcionam se o driver Vulkan Mali expuser os recursos necessários. VKD3D-Proton pode exigir Vulkan 1.3 e extensões adicionais; o script apenas verifica e não promete compatibilidade.

# Plano mínimo de testes

1. Confirmar ABI Android `arm64-v8a`.
2. Confirmar que o mecanismo de execução consegue iniciar o loader glibc dentro do RootFS.
3. Executar `box64 --version` no ambiente correto.
4. Executar `wine --version` no mesmo ambiente.
5. Criar um prefixo win64 limpo com `wineboot`.
6. Executar um EXE de teste simples e verificar logs.
7. Validar `vulkaninfo --summary` e extensões disponíveis.
8. Testar DXVK apenas em um jogo Direct3D 9/10/11 compatível.
9. Testar VKD3D-Proton apenas se os requisitos Vulkan estiverem presentes.
10. Registrar falhas, versão de cada componente e temperatura/desempenho do aparelho.

Não considerar o emulador pronto apenas porque o APK compila ou porque o EXE foi reconhecido pelo analisador PE.

# Wine no Android: status técnico

O repositório Wine upstream é a fonte oficial do Wine, mas não é correto presumir que
um `cmake --build` genérico produza um runtime Android ARM64 pronto. Wine possui um
sistema de configuração e dependências próprio, e a integração Android exige toolchain,
bibliotecas, patches e um ambiente de execução compatíveis.

Este pacote baixa a fonte upstream e preserva-a em `upstream/wine`. Não inventa um
comando de compilação que possa gerar um binário inválido. Antes de criar um build
Wine para Android, é necessário escolher uma implementação/projeto Android compatível,
fixar uma revisão, validar licenças e reproduzir o build em CI.

Não copie DLLs ou bibliotecas aleatórias de instalações Windows para tentar completar
o runtime. Isso não substitui Wine nem resolve dependências.

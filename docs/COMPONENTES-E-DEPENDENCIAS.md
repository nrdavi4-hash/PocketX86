# Componentes externos — obtenção e validação

Este projeto não redistribui binários de terceiros neste pacote. Obtenha cada componente apenas de suas fontes oficiais e respeite as licenças.

- Box64: código-fonte upstream; compile para o ambiente Linux ARM64/glibc escolhido. Um binário Linux ARM64 não é automaticamente um executável Android.
- Wine: use uma distribuição/build explicitamente compatível com Android e com a arquitetura do Box64. Um Wine desktop genérico não é suficiente.
- DXVK: requer Vulkan funcional e driver compatível. Instalar DLLs não instala Vulkan.
- VKD3D-Proton: requer recursos/extensões Vulkan adicionais. Não habilite antes de validar o driver.
- Vulkan: use a implementação/driver fornecida para o dispositivo. No Mali-G57, não use Turnip, que é voltado a Adreno.

Não misture DLLs de versões diferentes sem validar o conjunto. Registre versão, origem, licença e hash SHA-256 de cada artefato.

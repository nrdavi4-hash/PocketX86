# Integração Java

Copie `scripts/` para `context.getFilesDir()/pocketx86/scripts/` durante a instalação do app.
Copie também o runtime validado para o layout descrito no README e preserve permissões executáveis.

`RuntimeCommand.startExe()` é apenas a ponte Java de processo. Ele não cria um rootfs, não implementa chroot/proot e não torna binários Linux compatíveis com Android por si só. A aplicação ainda precisa fornecer um mecanismo de execução glibc/loader compatível, armazenamento privado e captura dos logs do processo.

Não invoque `su`, não altere partições e não solicite root para executar jogos.

# GPU e dispositivo

O Galaxy A17 4G citado no projeto usa MediaTek Helio G99 e GPU Mali-G57.
Adreno Turnip é um driver destinado a GPUs Qualcomm Adreno; não é o driver apropriado
para a Mali-G57. Box64/Box86 não substituem a camada gráfica. DXVK/VKD3D só devem ser
adicionados depois que a base Vulkan/Wine estiver corretamente integrada e testada.

package com.nrda.pocketx86;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.io.InputStream;
import java.util.Arrays;

public class MainActivity extends Activity {
    static { System.loadLibrary("pocketx86"); }
    private native String rodar(String bytes);
    private native String analisar(byte[] dados);

    private TextView saida;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        tela.setPadding(48, 120, 48, 48);

        tela.addView(texto("PocketX86", 32));
        tela.addView(botao("Abrir .exe", v -> escolher()));

        tela.addView(texto("Teste do processador", 18));
        EditText entrada = new EditText(this);
        entrada.setText("B8 05 00 00 00 83 C0 03 F4");
        entrada.setTextColor(Color.WHITE);
        tela.addView(entrada);
        tela.addView(botao("Executar bytes",
                v -> saida.setText(rodar(entrada.getText().toString()))));

        saida = texto("Escolha um arquivo .exe", 20);
        tela.addView(saida);

        ScrollView rolagem = new ScrollView(this);
        rolagem.setBackgroundColor(Color.rgb(18, 18, 24));
        rolagem.addView(tela);
        setContentView(rolagem);
    }

    private TextView texto(String s, int tamanho) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(tamanho);
        t.setTextColor(Color.WHITE);
        t.setPadding(0, 32, 0, 16);
        return t;
    }

    private Button botao(String s, View.OnClickListener acao) {
        Button bt = new Button(this);
        bt.setText(s);
        bt.setOnClickListener(acao);
        return bt;
    }

    private void escolher() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, 1);
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent dados) {
        super.onActivityResult(pedido, resultado, dados);
        if (pedido != 1 || resultado != RESULT_OK || dados == null) return;
        Uri arquivo = dados.getData();
        try (InputStream in = getContentResolver().openInputStream(arquivo)) {
            byte[] buf = new byte[65536];
            int total = 0, n;
            while (total < buf.length && (n = in.read(buf, total, buf.length - total)) > 0)
                total += n;
            saida.setText(analisar(Arrays.copyOf(buf, total)));
        } catch (Exception e) {
            saida.setText("Não foi possível ler: " + e.getMessage());
        }
    }
}

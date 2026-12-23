package com.nrda.pocketx86;

import android.app.Activity;
import android.os.Bundle;
import android.widget.*;

public class MainActivity extends Activity {
    static { System.loadLibrary("pocketx86"); }
    private native String rodar(String bytes);

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        tela.setPadding(40, 120, 40, 40);
        EditText entrada = new EditText(this);
        entrada.setText("B8 05 00 00 00 83 C0 03 F4");
        Button botao = new Button(this);
        botao.setText("Executar");
        TextView saida = new TextView(this);
        saida.setTextSize(24);
        botao.setOnClickListener(v -> saida.setText(rodar(entrada.getText().toString())));
        tela.addView(entrada);
        tela.addView(botao);
        tela.addView(saida);
        setContentView(tela);
    }
}

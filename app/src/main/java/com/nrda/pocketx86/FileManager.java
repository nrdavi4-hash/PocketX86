package com.nrda.pocketx86;

import android.net.Uri;

/** Mantém o URI selecionado pelo Storage Access Framework. */
public class FileManager {
    private Uri selected;
    public void setSelected(Uri uri) { selected = uri; }
    public Uri getSelected() { return selected; }
}

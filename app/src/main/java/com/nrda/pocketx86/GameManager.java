package com.nrda.pocketx86;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class GameManager {
    private final List<String> entries = new ArrayList<>();
    public void add(String displayName) {
        if (displayName != null && !displayName.trim().isEmpty()) entries.add(displayName.trim());
    }
    public List<String> getEntries() { return Collections.unmodifiableList(entries); }
    public String describe() {
        return "Biblioteca local ainda vazia. A seleção de EXE está disponível; " +
               "instalação e execução Windows ainda não foram implementadas.";
    }
}

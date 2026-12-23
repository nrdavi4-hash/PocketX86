package com.nrda.pocketx86;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class LogManager {
    public String format(String message) {
        String time = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        return "[" + time + "] " + message;
    }
}

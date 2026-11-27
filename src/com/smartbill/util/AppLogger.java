package com.smartbill.util;

import java.io.IOException;
import java.util.logging.*;

/** Central logging setup: console + smartbill.log file. */
public final class AppLogger {
    private static boolean initialised = false;

    private AppLogger() { }

    public static synchronized Logger get(Class<?> type) {
        if (!initialised) {
            Logger root = Logger.getLogger("com.smartbill");
            root.setUseParentHandlers(false);
            root.setLevel(Level.INFO);
            root.addHandler(new ConsoleHandler());
            initialised = true;
        }
        return Logger.getLogger(type.getName());
    }
}

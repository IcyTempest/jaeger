package com.dib.tracing;

import java.io.File;
import java.net.URL;
import java.security.CodeSource;

public class JarResolver {

    public static String resolveJarFromClasspath(String hint) {
        try {
            ClassLoader cl = Thread.currentThread().getContextClassLoader();

            for (URL url : ((java.net.URLClassLoader) cl).getURLs()) {
                if (url.toString().contains(hint) && url.toString().endsWith(".jar")) {
                    return new File(url.toURI()).getAbsolutePath();
                }
            }

            throw new RuntimeException("Jar not found: " + hint);

        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

}
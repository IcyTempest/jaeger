package com.dib.tracing;

import java.io.File;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public class JarResolver {

    public static String resolveJarFromClasspath(String hint) {
        try {
            ClassLoader cl = Thread.currentThread().getContextClassLoader();
            if (cl instanceof java.net.URLClassLoader) {
                for (URL url : ((java.net.URLClassLoader) cl).getURLs()) {
                    if (url.toString().contains(hint) && url.toString().endsWith(".jar")) {
                        return new File(url.toURI()).getAbsolutePath();
                    }
                }
            }
        } catch (Exception e) {
            // fall through
        }
        return null;
    }

}
package com.dib.tracing;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public class JarResolver {

    /**
     * Resolves the absolute path of a JAR whose URL contains the given hint.
     * Falls back to extracting a bundled JAR resource (e.g. /otel-netty-plugin.jar)
     * when the JAR is not present on the classpath.
     *
     * @return absolute path to the resolved JAR, or {@code null} if it cannot be found
     */
    public static String resolveJarFromClasspath(String hint) {
        String classpathPath = resolveFromClasspath(hint);
        if (classpathPath != null) {
            return classpathPath;
        }

        String bundledPath = extractBundledJar("/" + hint + ".jar");
        if (bundledPath != null) {
            return bundledPath;
        }

        return null;
    }

    private static String resolveFromClasspath(String hint) {
        ClassLoader cl = Thread.currentThread().getContextClassLoader();
        if (!(cl instanceof URLClassLoader)) {
            return null;
        }

        try {
            for (URL url : ((URLClassLoader) cl).getURLs()) {
                String urlString = url.toString();
                if (urlString.contains(hint) && urlString.endsWith(".jar")) {
                    return new File(url.toURI()).getAbsolutePath();
                }
            }
        } catch (Exception e) {
            // ignore and let the bundled-resource fallback run
        }
        return null;
    }

    private static String extractBundledJar(String resourcePath) {
        try (InputStream in = JarResolver.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                return null;
            }

            String fileName = resourcePath.substring(resourcePath.lastIndexOf('/') + 1);
            String baseName = fileName.substring(0, fileName.lastIndexOf('.'));
            String extension = fileName.substring(fileName.lastIndexOf('.'));
            Path jarFile = Files.createTempFile(baseName + "-", extension);
            Files.copy(in, jarFile, StandardCopyOption.REPLACE_EXISTING);
            jarFile.toFile().deleteOnExit();
            return jarFile.toAbsolutePath().toString();
        } catch (IOException e) {
            throw new RuntimeException("Failed to extract bundled JAR resource: " + resourcePath, e);
        }
    }

}
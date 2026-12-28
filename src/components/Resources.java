package components;

import javax.swing.*;
import java.io.File;
import java.net.MalformedURLException;
import java.net.URL;

/**
 * Loads images and audio from the JAR classpath with a local filesystem fallback.
 */
public final class Resources {

    private Resources() {
    }

    public static URL url(String path) {
        String normalized = normalizeClasspathPath(path);
        URL resourceUrl = Resources.class.getResource(normalized);
        if (resourceUrl != null) {
            return resourceUrl;
        }

        File file = new File(path);
        if (file.exists()) {
            try {
                return file.toURI().toURL();
            } catch (MalformedURLException ignored) {
            }
        }
        return null;
    }

    public static ImageIcon icon(String path) {
        URL resourceUrl = url(path);
        if (resourceUrl != null) {
            return new ImageIcon(resourceUrl);
        }
        return new ImageIcon(path);
    }

    private static String normalizeClasspathPath(String path) {
        String p = path.replace('\\', '/');
        if (p.startsWith("src/")) {
            p = p.substring(3);
        }
        if (!p.startsWith("/")) {
            p = "/" + p;
        }
        return p;
    }
}

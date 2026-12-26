package net.irisshaders.iris;

public final class Iris {
    private static final Config CONFIG = new Config();

    private Iris() {
    }

    public static Config getIrisConfig() {
        return CONFIG;
    }

    public static final class Config {
        private boolean debug;

        public boolean areDebugOptionsEnabled() {
            return debug;
        }

        public void setDebugEnabled(boolean enabled) {
            debug = enabled;
        }
    }
}

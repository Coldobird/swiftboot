package dev.swiftboot.game.shaders;

import org.anarres.cpp.Preprocessor;
import org.anarres.cpp.Token;

/** One preprocessor run. Either returns the cached result as a single token or records the output. */
public final class PreprocessorRun {
    private final PreprocessedShaders shaders;
    private final String key;
    private final PreprocessedShaders.Output cached;
    private final StringBuilder body = new StringBuilder();
    private boolean finished;

    public PreprocessorRun(PreprocessedShaders shaders, String source, Iterable<?> macros) {
        this.shaders = shaders;
        key = shaders.key(source, macros);
        cached = shaders.find(key);
    }

    public Token next(Preprocessor preprocessor) throws Exception {
        if (!(preprocessor.getListener() instanceof CollectedLines lines)) {
            return preprocessor.token();
        }
        if (cached == null) {
            return store(preprocessor.token(), lines);
        }
        if (finished) {
            return null;
        }
        finished = true;
        lines.swiftboot$restore(cached.header());
        return new Token(Token.IDENTIFIER, 0, 0, cached.body());
    }

    private Token store(Token token, CollectedLines lines) {
        if (token == null || token.getType() == Token.EOF) {
            shaders.add(key, new PreprocessedShaders.Output(lines.swiftboot$get(), body.toString()));
        } else {
            body.append(token.getText());
        }
        return token;
    }
}

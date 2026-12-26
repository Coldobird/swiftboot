package dev.swiftboot.game.shaders.mixin;

import dev.swiftboot.game.shaders.CollectedLines;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.preprocessor.GlslCollectingListener", remap = false)
abstract class GlslCollectingListenerMixin implements CollectedLines {
    @Shadow
    @Final
    private StringBuilder builder;

    @Override
    public String swiftboot$get() {
        return builder.toString();
    }

    @Override
    public void swiftboot$restore(String lines) {
        builder.append(lines);
    }
}

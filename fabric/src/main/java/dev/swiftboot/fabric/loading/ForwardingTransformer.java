package dev.swiftboot.fabric.loading;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.mixin.transformer.ext.IExtensionRegistry;

abstract class ForwardingTransformer implements IMixinTransformer {
    // null on the older Mixin versions that don't have this method
    private static final MethodHandle COULD_TRANSFORM = couldTransform();

    protected final IMixinTransformer mixin;

    ForwardingTransformer(IMixinTransformer mixin) {
        this.mixin = mixin;
    }

    @Override
    public byte[] transformClassBytes(String name, String transformedName, byte[] original) {
        return mixin.transformClassBytes(name, transformedName, original);
    }

    @Override
    public void audit(MixinEnvironment environment) {
        mixin.audit(environment);
    }

    @Override
    public List<String> reload(String mixinClass, ClassNode node) {
        return mixin.reload(mixinClass, node);
    }

    @Override
    public boolean computeFramesForClass(MixinEnvironment environment, String name, ClassNode node) {
        return mixin.computeFramesForClass(environment, name, node);
    }

    /** Only exists in newer Mixin versions, so no @Override. */
    public boolean couldTransformClass(MixinEnvironment environment, String name) {
        if (COULD_TRANSFORM == null) {
            return true;
        }
        try {
            return (boolean) COULD_TRANSFORM.invokeExact(mixin, environment, name);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    private static MethodHandle couldTransform() {
        try {
            return MethodHandles.publicLookup().findVirtual(IMixinTransformer.class, "couldTransformClass",
                MethodType.methodType(boolean.class, MixinEnvironment.class, String.class));
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    @Override
    public byte[] transformClass(MixinEnvironment environment, String name, byte[] bytes) {
        return mixin.transformClass(environment, name, bytes);
    }

    @Override
    public boolean transformClass(MixinEnvironment environment, String name, ClassNode node) {
        return mixin.transformClass(environment, name, node);
    }

    @Override
    public byte[] generateClass(MixinEnvironment environment, String name) {
        return mixin.generateClass(environment, name);
    }

    @Override
    public boolean generateClass(MixinEnvironment environment, String name, ClassNode node) {
        return mixin.generateClass(environment, name, node);
    }

    @Override
    public IExtensionRegistry getExtensions() {
        return mixin.getExtensions();
    }
}

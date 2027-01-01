package dev.swiftboot.fabric.loading;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * Java creates a class for each lambda the moment the code reaches it, and thousands of them add up to seconds on the
 * thread that starts the mods. This writes these classes in advance, so that other threads can load them.
 */
final class LambdaClasses {
    /** @param type the class that now uses {@code lambdas}, which are named with dots */
    record Result(byte[] type, Map<String, byte[]> lambdas) {
    }

    private static final String FACTORY = "java/lang/invoke/LambdaMetafactory";
    private static final String INSTANCE = "INSTANCE";

    private final ClassReader reader;
    private final String owner;
    private final boolean isInterface;
    private final Set<String> wanted;
    private final Map<String, Integer> methods = new HashMap<>();
    // methods with the code of a lambda that its new class has to reach
    private final Set<String> opened = new HashSet<>();
    private final Map<String, byte[]> lambdas = new LinkedHashMap<>();

    private LambdaClasses(byte[] type, Set<String> wanted) {
        this.wanted = wanted;
        reader = new ClassReader(type);
        owner = reader.getClassName();
        isInterface = (reader.getAccess() & Opcodes.ACC_INTERFACE) != 0;
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                methods.put(name + descriptor, access);
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    }

    /** Tells the lambdas of a class apart. Short, because a start creates tens of thousands. */
    static String key(String method, String factory, String codeOwner, String codeName, String codeType) {
        return Integer.toHexString((method + factory + codeOwner + "." + codeName + codeType).hashCode());
    }

    /** @param wanted the {@link #key keys} of the lambdas to write, the others stay what they are */
    static Result write(byte[] type, Set<String> wanted) {
        return new LambdaClasses(type, wanted).write(type);
    }

    private Result write(byte[] type) {
        // which methods change their name has to be known before the first one is written
        reader.accept(new Calls(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9) {
                };
            }
        }), ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        if (lambdas.isEmpty()) {
            return new Result(type, Map.of());
        }
        lambdas.clear();
        ClassWriter writer = new ClassWriter(reader, 0);
        reader.accept(new Calls(writer), 0);
        return new Result(writer.toByteArray(), lambdas);
    }

    private final class Calls extends ClassVisitor {
        Calls(ClassVisitor next) {
            super(Opcodes.ASM9, next);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
            int newAccess = opened.contains(name + descriptor)
                ? access & ~Opcodes.ACC_PRIVATE | (isInterface ? Opcodes.ACC_PUBLIC : 0) : access;
            return new MethodVisitor(Opcodes.ASM9, super.visitMethod(newAccess, newName(name, descriptor), descriptor, signature, exceptions)) {
                @Override
                public void visitInvokeDynamicInsn(String method, String factory, Handle bootstrap, Object... arguments) {
                    if (isLambda(bootstrap) && replace(method, factory, (Type) arguments[0], (Handle) arguments[1], (Type) arguments[2])) {
                        String lambda = nameOf(lambdas.size() - 1);
                        if (Type.getArgumentTypes(factory).length == 0) {
                            super.visitFieldInsn(Opcodes.GETSTATIC, lambda, INSTANCE, Type.getReturnType(factory).getDescriptor());
                        } else {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, lambda, "make", factory, false);
                        }
                        return;
                    }
                    Object[] renamed = arguments.clone();
                    for (int i = 0; i < renamed.length; i++) {
                        renamed[i] = renamed[i] instanceof Handle handle ? renamed(handle) : renamed[i];
                    }
                    super.visitInvokeDynamicInsn(method, factory, bootstrap, renamed);
                }

                @Override
                public void visitMethodInsn(int opcode, String target, String method, String type, boolean onInterface) {
                    boolean isOpened = target.equals(owner) && !method.equals(newName(method, type));
                    int call = isOpened && opcode == Opcodes.INVOKESPECIAL ? (isInterface ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL) : opcode;
                    super.visitMethodInsn(call, target, isOpened ? newName(method, type) : method, type, onInterface);
                }

                @Override
                public void visitLdcInsn(Object value) {
                    super.visitLdcInsn(value instanceof Handle handle ? renamed(handle) : value);
                }
            };
        }
    }

    private static boolean isLambda(Handle bootstrap) {
        return bootstrap.getOwner().equals(FACTORY) && bootstrap.getName().equals("metafactory");
    }

    private String nameOf(int number) {
        return owner + "$$Lambda$Swiftboot" + number;
    }

    // Subclasses can have a method with the same name. As long as it was private, they didn't replace this one.
    private String newName(String name, String descriptor) {
        String method = name + descriptor;
        return opened.contains(method) && (methods.get(method) & Opcodes.ACC_STATIC) == 0
            ? uniqueName(name) : name;
    }

    private String uniqueName(String name) {
        return name + "$" + Integer.toHexString(owner.hashCode());
    }

    private Handle renamed(Handle handle) {
        String name = handle.getOwner().equals(owner) ? newName(handle.getName(), handle.getDesc()) : handle.getName();
        if (name.equals(handle.getName())) {
            return handle;
        }
        int kind = handle.getTag() != Opcodes.H_INVOKESPECIAL ? handle.getTag() : isInterface ? Opcodes.H_INVOKEINTERFACE : Opcodes.H_INVOKEVIRTUAL;
        return new Handle(kind, owner, name, handle.getDesc(), handle.isInterface());
    }

    /** Adds the class for a lambda, or returns false if it has to stay a normal one. */
    private boolean replace(String method, String factory, Type erased, Handle code, Type types) {
        if (!wanted.contains(key(method, factory, code.getOwner(), code.getName(), code.getDesc())) || !canReach(code)) {
            return false;
        }
        byte[] lambda = new Lambda(nameOf(lambdas.size()), method, factory, erased, code, types).write();
        if (lambda == null) {
            return false;
        }
        String member = code.getName() + code.getDesc();
        if (code.getOwner().equals(owner) && (methods.get(member) & Opcodes.ACC_PRIVATE) != 0) {
            opened.add(member);
        }
        lambdas.put(nameOf(lambdas.size()).replace('/', '.'), lambda);
        return true;
    }

    // The new class is in the same package, but can't use anything private.
    private boolean canReach(Handle code) {
        if (!code.getOwner().equals(owner)) {
            return code.getTag() != Opcodes.H_INVOKESPECIAL && !code.getOwner().startsWith("[") && !outermost(code.getOwner()).equals(outermost(owner));
        }
        Integer access = methods.get(code.getName() + code.getDesc());
        if (access == null) {
            return false;
        }
        boolean isPrivate = (access & Opcodes.ACC_PRIVATE) != 0;
        return isPrivate ? (access & Opcodes.ACC_SYNTHETIC) != 0 && code.getName().contains("lambda$") : code.getTag() != Opcodes.H_INVOKESPECIAL;
    }

    private static String outermost(String type) {
        int end = type.indexOf('$', type.lastIndexOf('/') + 2);
        return end < 0 ? type : type.substring(0, end);
    }

    /** One class with a field for each value the lambda uses from outside. */
    private final class Lambda {
        private final String name;
        private final String method;
        private final String factory;
        private final Type erased;
        private final Handle code;
        private final Type types;
        private boolean isPossible = true;

        Lambda(String name, String method, String factory, Type erased, Handle code, Type types) {
            this.name = name;
            this.method = method;
            this.factory = factory;
            this.erased = erased;
            this.code = code;
            this.types = types;
        }

        /** Null for the rare conversions that this doesn't know. */
        byte[] write() {
            Type[] outside = Type.getArgumentTypes(factory);
            Type functional = Type.getReturnType(factory);
            ClassWriter type = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            type.visit(Opcodes.V1_8, Opcodes.ACC_FINAL | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC, name, null, "java/lang/Object",
                new String[] {functional.getInternalName()});
            writeConstructor(type, outside);
            MethodVisitor maker = outside.length == 0
                ? type.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null) : type.visitMethod(Opcodes.ACC_STATIC, "make", factory, null, null);
            maker.visitCode();
            maker.visitTypeInsn(Opcodes.NEW, name);
            maker.visitInsn(Opcodes.DUP);
            int slot = 0;
            for (Type value : outside) {
                maker.visitVarInsn(value.getOpcode(Opcodes.ILOAD), slot);
                slot += value.getSize();
            }
            maker.visitMethodInsn(Opcodes.INVOKESPECIAL, name, "<init>", Type.getMethodDescriptor(Type.VOID_TYPE, outside), false);
            if (outside.length == 0) {
                type.visitField(Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, INSTANCE, functional.getDescriptor(), null, null).visitEnd();
                maker.visitFieldInsn(Opcodes.PUTSTATIC, name, INSTANCE, functional.getDescriptor());
                maker.visitInsn(Opcodes.RETURN);
            } else {
                maker.visitInsn(Opcodes.ARETURN);
            }
            maker.visitMaxs(0, 0);
            maker.visitEnd();
            writeMethod(type, outside);
            type.visitEnd();
            return isPossible ? type.toByteArray() : null;
        }

        private void writeConstructor(ClassWriter type, Type[] outside) {
            MethodVisitor constructor = type.visitMethod(Opcodes.ACC_PRIVATE, "<init>", Type.getMethodDescriptor(Type.VOID_TYPE, outside), null, null);
            constructor.visitCode();
            constructor.visitVarInsn(Opcodes.ALOAD, 0);
            constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
            int slot = 1;
            for (int i = 0; i < outside.length; i++) {
                type.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, "value" + i, outside[i].getDescriptor(), null, null).visitEnd();
                constructor.visitVarInsn(Opcodes.ALOAD, 0);
                constructor.visitVarInsn(outside[i].getOpcode(Opcodes.ILOAD), slot);
                constructor.visitFieldInsn(Opcodes.PUTFIELD, name, "value" + i, outside[i].getDescriptor());
                slot += outside[i].getSize();
            }
            constructor.visitInsn(Opcodes.RETURN);
            constructor.visitMaxs(0, 0);
            constructor.visitEnd();
        }

        private void writeMethod(ClassWriter type, Type[] outside) {
            MethodVisitor body = type.visitMethod(Opcodes.ACC_PUBLIC, method, erased.getDescriptor(), null, null);
            body.visitCode();
            boolean isConstructor = code.getTag() == Opcodes.H_NEWINVOKESPECIAL;
            Type[] parameters = parameters(isConstructor);
            Type[] given = erased.getArgumentTypes();
            if (parameters.length != outside.length + given.length) {
                isPossible = false;
                return;
            }
            if (isConstructor) {
                body.visitTypeInsn(Opcodes.NEW, code.getOwner());
                body.visitInsn(Opcodes.DUP);
            }
            for (int i = 0; i < outside.length; i++) {
                body.visitVarInsn(Opcodes.ALOAD, 0);
                body.visitFieldInsn(Opcodes.GETFIELD, name, "value" + i, outside[i].getDescriptor());
                // the receiver can be a more general type than the method's owner
                convert(body, outside[i], parameters[i]);
            }
            int slot = 1;
            for (int i = 0; i < given.length; i++) {
                body.visitVarInsn(given[i].getOpcode(Opcodes.ILOAD), slot);
                slot += given[i].getSize();
                convert(body, checked(body, given[i], types.getArgumentTypes()[i]), parameters[outside.length + i]);
            }
            call(body);
            Type result = isConstructor ? Type.getObjectType(code.getOwner()) : Type.getReturnType(code.getDesc());
            Type expected = erased.getReturnType();
            if (expected.getSort() == Type.VOID) {
                if (result.getSort() != Type.VOID) {
                    body.visitInsn(result.getSize() == 2 ? Opcodes.POP2 : Opcodes.POP);
                }
            } else {
                convert(body, result, expected);
            }
            body.visitInsn(expected.getOpcode(Opcodes.IRETURN));
            body.visitMaxs(0, 0);
            body.visitEnd();
        }

        private Type[] parameters(boolean isConstructor) {
            Type[] declared = Type.getArgumentTypes(code.getDesc());
            if (isConstructor || code.getTag() == Opcodes.H_INVOKESTATIC) {
                return declared;
            }
            Type[] all = new Type[declared.length + 1];
            all[0] = Type.getObjectType(code.getOwner());
            System.arraycopy(declared, 0, all, 1, declared.length);
            return all;
        }

        private void call(MethodVisitor body) {
            boolean isOwn = code.getOwner().equals(owner);
            boolean opens = isOwn && (methods.get(code.getName() + code.getDesc()) & (Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC)) == Opcodes.ACC_PRIVATE;
            String target = opens ? uniqueName(code.getName()) : code.getName();
            int opcode = switch (code.getTag()) {
                case Opcodes.H_INVOKESTATIC -> Opcodes.INVOKESTATIC;
                case Opcodes.H_NEWINVOKESPECIAL -> Opcodes.INVOKESPECIAL;
                case Opcodes.H_INVOKEINTERFACE -> Opcodes.INVOKEINTERFACE;
                default -> code.isInterface() ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL;
            };
            body.visitMethodInsn(opcode, code.getOwner(), target, code.getDesc(), code.isInterface());
        }

        /** Fails like Java's lambdas if an argument isn't what the generic types say, and returns what it is now known to be. */
        private Type checked(MethodVisitor body, Type from, Type generic) {
            if (from.getSort() < Type.ARRAY || generic.getSort() < Type.ARRAY || from.equals(generic)) {
                return from;
            }
            body.visitTypeInsn(Opcodes.CHECKCAST, generic.getInternalName());
            return generic;
        }

        private void convert(MethodVisitor body, Type from, Type to) {
            boolean fromObject = from.getSort() >= Type.ARRAY;
            boolean toObject = to.getSort() >= Type.ARRAY;
            if (from.equals(to)) {
                return;
            }
            if (fromObject && toObject) {
                if (!to.getInternalName().equals("java/lang/Object")) {
                    body.visitTypeInsn(Opcodes.CHECKCAST, to.getInternalName());
                }
            } else if (fromObject && from.getInternalName().equals(box(to))) {
                body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, box(to), to.getClassName() + "Value", "()" + to.getDescriptor(), false);
            } else if (toObject && from.getSort() != Type.VOID) {
                body.visitMethodInsn(Opcodes.INVOKESTATIC, box(from), "valueOf", "(" + from.getDescriptor() + ")L" + box(from) + ";", false);
            } else {
                isPossible = false;
            }
        }

        private String box(Type primitive) {
            return switch (primitive.getSort()) {
                case Type.BOOLEAN -> "java/lang/Boolean";
                case Type.CHAR -> "java/lang/Character";
                case Type.BYTE -> "java/lang/Byte";
                case Type.SHORT -> "java/lang/Short";
                case Type.INT -> "java/lang/Integer";
                case Type.FLOAT -> "java/lang/Float";
                case Type.LONG -> "java/lang/Long";
                case Type.DOUBLE -> "java/lang/Double";
                default -> "";
            };
        }
    }
}

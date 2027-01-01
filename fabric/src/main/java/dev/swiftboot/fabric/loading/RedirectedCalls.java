package dev.swiftboot.fabric.loading;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Lets mods download through {@link dev.swiftboot.fabric.network.EarlyRequests}. */
final class RedirectedCalls {
    private static final String CLIENT = "java/net/http/HttpClient";
    private static final String REQUESTS = "dev/swiftboot/fabric/network/EarlyRequests";
    private static final String SEND = "(Ljava/net/http/HttpRequest;Ljava/net/http/HttpResponse$BodyHandler;)Ljava/net/http/HttpResponse;";
    private static final ByteSearch USES_CLIENT = new ByteSearch(List.of(SEND.getBytes(StandardCharsets.UTF_8)));

    private RedirectedCalls() {
    }

    /** Returns the same array if there's nothing to change. */
    static byte[] in(byte[] type) {
        if (type == null || !USES_CLIENT.isIn(type)) {
            return type;
        }
        ClassReader reader = new ClassReader(type);
        boolean[] changed = {false};
        ClassWriter writer = new ClassWriter(reader, 0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, name, descriptor, signature, exceptions)) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String method, String type, boolean isInterface) {
                        if (opcode == Opcodes.INVOKEVIRTUAL && owner.equals(CLIENT) && method.equals("send") && type.equals(SEND)) {
                            changed[0] = true;
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, REQUESTS, method, "(L" + CLIENT + ";" + SEND.substring(1), false);
                        } else {
                            super.visitMethodInsn(opcode, owner, method, type, isInterface);
                        }
                    }
                };
            }
        }, 0);
        return changed[0] ? writer.toByteArray() : type;
    }
}

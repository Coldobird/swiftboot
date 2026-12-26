package dev.swiftboot.early;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.annotation.ElementType;
import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraftforge.fml.loading.moddiscovery.ModAnnotation;
import net.minecraftforge.forgespi.language.ModFileScanData;
import org.objectweb.asm.Type;

/** Strings are stored once per mod file. */
final class ScanCodec {
    private static final ElementType[] ELEMENT_TYPES = ElementType.values();

    private ScanCodec() {
    }

    static byte[] encode(ModFileScanData data) throws IOException {
        return new Encoder().encode(data);
    }

    static ModFileScanData decode(byte[] bytes) throws IOException {
        return new Decoder(bytes).decode();
    }

    private static final class Encoder {
        private final Map<String, Integer> texts = new LinkedHashMap<>();
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private final DataOutputStream output = new DataOutputStream(bytes);

        byte[] encode(ModFileScanData data) throws IOException {
            output.writeInt(data.getClasses().size());
            for (ModFileScanData.ClassData type : data.getClasses()) {
                text(type.clazz().getInternalName());
                text(type.parent() == null ? null : type.parent().getInternalName());
                output.writeInt(type.interfaces().size());
                for (Type parent : type.interfaces()) {
                    text(parent.getInternalName());
                }
            }
            output.writeInt(data.getAnnotations().size());
            for (ModFileScanData.AnnotationData annotation : data.getAnnotations()) {
                text(annotation.annotationType().getDescriptor());
                output.writeByte(annotation.targetType().ordinal());
                text(annotation.clazz().getInternalName());
                text(annotation.memberName());
                map(annotation.annotationData());
            }
            ByteArrayOutputStream result = new ByteArrayOutputStream();
            DataOutputStream table = new DataOutputStream(result);
            table.writeInt(texts.size());
            for (String text : texts.keySet()) {
                table.writeUTF(text);
            }
            bytes.writeTo(table);
            return result.toByteArray();
        }

        // index 0 = null
        private void text(String text) throws IOException {
            output.writeInt(text == null ? 0 : texts.computeIfAbsent(text, key -> texts.size() + 1));
        }

        private void map(Map<?, ?> values) throws IOException {
            output.writeInt(values.size());
            for (Map.Entry<?, ?> entry : values.entrySet()) {
                text((String) entry.getKey());
                value(entry.getValue());
            }
        }

        private void value(Object value) throws IOException {
            if (value instanceof String text) {
                output.writeByte('s');
                text(text);
            } else if (value instanceof Type type) {
                output.writeByte('t');
                text(type.getDescriptor());
            } else if (value instanceof ModAnnotation.EnumHolder constant) {
                output.writeByte('e');
                text(constant.getDesc());
                text(constant.getValue());
            } else if (value instanceof Map<?, ?> values) {
                output.writeByte('m');
                map(values);
            } else if (value instanceof List<?> values) {
                output.writeByte('l');
                output.writeInt(values.size());
                for (Object element : values) {
                    value(element);
                }
            } else if (value == null) {
                throw new IOException("null in an annotation");
            } else {
                primitive(value);
            }
        }

        private void primitive(Object value) throws IOException {
            if (value instanceof Boolean number) {
                output.writeByte('Z');
                output.writeBoolean(number);
            } else if (value instanceof Byte number) {
                output.writeByte('B');
                output.writeByte(number);
            } else if (value instanceof Character number) {
                output.writeByte('C');
                output.writeChar(number);
            } else if (value instanceof Short number) {
                output.writeByte('S');
                output.writeShort(number);
            } else if (value instanceof Integer number) {
                output.writeByte('I');
                output.writeInt(number);
            } else if (value instanceof Long number) {
                output.writeByte('J');
                output.writeLong(number);
            } else if (value instanceof Float number) {
                output.writeByte('F');
                output.writeFloat(number);
            } else if (value instanceof Double number) {
                output.writeByte('D');
                output.writeDouble(number);
            } else {
                array(value);
            }
        }

        private void array(Object values) throws IOException {
            Class<?> element = values.getClass().getComponentType();
            if (element == null || !element.isPrimitive()) {
                throw new IOException("unexpected " + values.getClass() + " in an annotation");
            }
            output.writeByte('[');
            output.writeByte(element.descriptorString().charAt(0));
            output.writeInt(Array.getLength(values));
            for (int i = 0; i < Array.getLength(values); i++) {
                value(Array.get(values, i));
            }
        }
    }

    private static final class Decoder {
        private final DataInputStream input;
        private final String[] texts;
        private final Type[] objects;
        private final Type[] descriptors;

        Decoder(byte[] bytes) throws IOException {
            input = new DataInputStream(new ByteArrayInputStream(bytes));
            texts = new String[input.readInt() + 1];
            objects = new Type[texts.length];
            descriptors = new Type[texts.length];
            for (int i = 1; i < texts.length; i++) {
                texts[i] = input.readUTF();
            }
        }

        ModFileScanData decode() throws IOException {
            ModFileScanData data = new ModFileScanData();
            for (int i = input.readInt(); i > 0; i--) {
                Type type = object();
                Type parent = object();
                Set<Type> interfaces = new HashSet<>();
                for (int j = input.readInt(); j > 0; j--) {
                    interfaces.add(object());
                }
                data.getClasses().add(new ModFileScanData.ClassData(type, parent, interfaces));
            }
            for (int i = input.readInt(); i > 0; i--) {
                data.getAnnotations().add(new ModFileScanData.AnnotationData(
                    descriptor(), ELEMENT_TYPES[input.readByte()], object(), text(), map()));
            }
            return data;
        }

        private String text() throws IOException {
            return texts[input.readInt()];
        }

        private Type object() throws IOException {
            int index = input.readInt();
            if (objects[index] == null && index > 0) {
                objects[index] = Type.getObjectType(texts[index]);
            }
            return objects[index];
        }

        private Type descriptor() throws IOException {
            int index = input.readInt();
            if (descriptors[index] == null) {
                descriptors[index] = Type.getType(texts[index]);
            }
            return descriptors[index];
        }

        private Map<String, Object> map() throws IOException {
            Map<String, Object> values = new HashMap<>();
            for (int i = input.readInt(); i > 0; i--) {
                values.put(text(), value());
            }
            return values;
        }

        private Object value() throws IOException {
            byte kind = input.readByte();
            return switch (kind) {
                case 's' -> text();
                case 't' -> descriptor();
                case 'e' -> new ModAnnotation.EnumHolder(text(), text());
                case 'm' -> map();
                case 'l' -> {
                    List<Object> values = new ArrayList<>();
                    for (int i = input.readInt(); i > 0; i--) {
                        values.add(value());
                    }
                    yield values;
                }
                case 'Z' -> input.readBoolean();
                case 'B' -> input.readByte();
                case 'C' -> input.readChar();
                case 'S' -> input.readShort();
                case 'I' -> input.readInt();
                case 'J' -> input.readLong();
                case 'F' -> input.readFloat();
                case 'D' -> input.readDouble();
                case '[' -> array();
                default -> throw new IOException("unknown value " + kind);
            };
        }

        private Object array() throws IOException {
            Class<?> element = switch (input.readByte()) {
                case 'Z' -> boolean.class;
                case 'B' -> byte.class;
                case 'C' -> char.class;
                case 'S' -> short.class;
                case 'I' -> int.class;
                case 'J' -> long.class;
                case 'F' -> float.class;
                case 'D' -> double.class;
                default -> throw new IOException("unknown array");
            };
            Object values = Array.newInstance(element, input.readInt());
            for (int i = 0; i < Array.getLength(values); i++) {
                Array.set(values, i, value());
            }
            return values;
        }
    }
}
